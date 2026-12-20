const encoder = new TextEncoder();
const decoder = new TextDecoder();
const FIREBASE_JWKS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
const GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";
const FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
const MAX_DEVICE_TOKENS = 40;
const allowedRoutes = new Set(["/register", "/unregister", "/send", "/cloudinary/sign"]);

let firebaseJwksCache;
let firebaseJwksExpiresAt = 0;
let googleAccessTokenCache;
let googleAccessTokenExpiresAt = 0;

export default {
  async fetch(request, env) {
    const corsHeaders = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Authorization, Content-Type",
      "Content-Type": "application/json",
    };
    const route = new URL(request.url).pathname;

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: corsHeaders });
    }
    if (request.method !== "POST" || !allowedRoutes.has(route)) {
      return jsonResponse({ error: "Not found." }, 404, corsHeaders);
    }
    if (Number(request.headers.get("Content-Length") || 0) > 4096) {
      return jsonResponse({ error: "Request body is too large." }, 413, corsHeaders);
    }

    try {
      const idToken = request.headers.get("Authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
      if (!idToken) return jsonResponse({ error: "Authentication required." }, 401, corsHeaders);

      let claims;
      try {
        claims = await verifyFirebaseIdToken(idToken, env.FIREBASE_PROJECT_ID);
      } catch (error) {
        if (error instanceof UnauthorizedError) {
          return jsonResponse({ error: "Invalid Firebase authentication token." }, 401, corsHeaders);
        }
        throw error;
      }

      const rawBody = await request.text();
      if (rawBody.length > 4096) return jsonResponse({ error: "Request body is too large." }, 413, corsHeaders);
      let body;
      try {
        body = JSON.parse(rawBody);
      } catch {
        return jsonResponse({ error: "Request body must be valid JSON." }, 400, corsHeaders);
      }
      if (!body || typeof body !== "object" || Array.isArray(body)) {
        return jsonResponse({ error: "Request body must be a JSON object." }, 400, corsHeaders);
      }
      if (route === "/cloudinary/sign") {
        const kind = body.kind;
        if (!["profile", "chat", "voice"].includes(kind)) {
          return jsonResponse({ error: "A valid upload kind is required." }, 400, corsHeaders);
        }
        const cloudName = env.CLOUDINARY_CLOUD_NAME;
        const apiKey = env.CLOUDINARY_API_KEY;
        const apiSecret = env.CLOUDINARY_API_SECRET;
        const uploadPreset = kind === "voice"
          ? env.CLOUDINARY_VIDEO_UPLOAD_PRESET
          : env.CLOUDINARY_IMAGE_UPLOAD_PRESET;
        if (![cloudName, apiKey, apiSecret, uploadPreset].every((value) => typeof value === "string" && value.length > 0)) {
          throw new Error("Cloudflare Worker Cloudinary settings are incomplete.");
        }
        if (!/^[a-zA-Z0-9_-]+$/.test(cloudName) || !/^\d+$/.test(apiKey)) {
          throw new Error("Cloudflare Worker Cloudinary settings are invalid.");
        }
        const timestamp = Math.floor(Date.now() / 1000);
        const userFolder = await sha256Hex(claims.sub);
        const folder = `exchat/${userFolder}/${kind === "voice" ? "voice" : kind === "profile" ? "profiles" : "chat"}`;
        const publicId = crypto.randomUUID();
        const resourceType = kind === "voice" ? "video" : "image";
        const params = { folder, overwrite: "false", public_id: publicId, timestamp, upload_preset: uploadPreset };
        const signature = await signCloudinaryParams(params, apiSecret);
        return jsonResponse({ cloudName, apiKey, uploadPreset, timestamp, folder, publicId, overwrite: false, resourceType, signature }, 200, corsHeaders);
      }

      if (!env.PUSH_TOKENS) throw new Error("Cloudflare PUSH_TOKENS KV binding is missing.");

      if (route === "/register" || route === "/unregister") {
        const token = body.token;
        if (typeof token !== "string" || token.length < 20 || token.length > 4096) {
          return jsonResponse({ error: "A valid device token is required." }, 400, corsHeaders);
        }
        const key = `device:${await sha256Hex(`${claims.sub}:${token}`)}`;
        if (route === "/register") {
          await env.PUSH_TOKENS.put(`${claims.sub}:${key}`, token);
        } else {
          await env.PUSH_TOKENS.delete(`${claims.sub}:${key}`);
        }
        return jsonResponse({ ok: true }, 200, corsHeaders);
      }

      const { roomId, messageId, receiverId } = body;
      if (![roomId, messageId].every((value) => typeof value === "string" && value.length > 0 && value.length <= 256)) {
        return jsonResponse({ error: "Valid roomId and messageId are required." }, 400, corsHeaders);
      }
      if (!env.PUSH_DEDUPE) throw new Error("Cloudflare PUSH_DEDUPE KV binding is missing.");

      const message = await getDatabaseValue(env, idToken, `messages/${roomId}/${messageId}`);
      const chatRoom = await getDatabaseValue(env, idToken, `chatMembers/${roomId}`);
      if (!message || message.messageId !== messageId || message.senderId !== claims.sub) {
        return jsonResponse({ error: "The authenticated user did not send this message." }, 403, corsHeaders);
      }
      const hasText = typeof message.text === "string" && message.text.trim().length > 0;
      const hasImage = message.type === "image" && typeof message.imageUrl === "string" && message.imageUrl.startsWith("https://");
      const hasVoice = message.type === "voice" && typeof message.audioUrl === "string" && message.audioUrl.startsWith("https://");
      if (!hasText && !hasImage && !hasVoice) {
        return jsonResponse({ error: "The message has no supported content." }, 400, corsHeaders);
      }

      let recipientIds;
      if (chatRoom?.type === "group") {
        const members = chatRoom.members;
        if (!members || members[claims.sub] !== true || message.receiverId !== roomId) {
          return jsonResponse({ error: "The sender is not a member of this group." }, 403, corsHeaders);
        }
        recipientIds = Object.keys(members).filter((uid) => members[uid] === true && uid !== claims.sub);
      } else {
        if (typeof receiverId !== "string" || receiverId.length === 0 || receiverId.length > 256) {
          return jsonResponse({ error: "A valid receiverId is required." }, 400, corsHeaders);
        }
        if (receiverId === claims.sub || message.receiverId !== receiverId) {
          return jsonResponse({ error: "The authenticated user did not send this message." }, 403, corsHeaders);
        }
        recipientIds = [receiverId];
      }
      if (recipientIds.length === 0) return jsonResponse({ sent: 0 }, 200, corsHeaders);

      const maxTokensPerRecipient = Math.max(1, Math.floor(MAX_DEVICE_TOKENS / recipientIds.length));
      const tokenEntries = [];
      for (const recipientId of recipientIds) {
        const tokenList = await env.PUSH_TOKENS.list({
          prefix: `${recipientId}:`,
          limit: maxTokensPerRecipient + 1,
        });
        if (tokenList.keys.length > maxTokensPerRecipient || !tokenList.list_complete) {
          return jsonResponse({ error: `Group push is limited to ${MAX_DEVICE_TOKENS} devices per message.` }, 413, corsHeaders);
        }
        const entries = (await Promise.all(tokenList.keys.map(async ({ name }) => ({
          key: name,
          token: await env.PUSH_TOKENS.get(name),
        })))).filter(({ token }) => typeof token === "string" && token.length > 0);
        tokenEntries.push(...entries);
      }
      if (tokenEntries.length === 0) return jsonResponse({ sent: 0 }, 200, corsHeaders);

      const senderName = await getDatabaseValue(env, idToken, `users/${claims.sub}/displayName`);
      const accessToken = await getGoogleAccessToken(env);
      const dedupeKey = `sent:${await sha256Hex(`${claims.sub}:${roomId}:${messageId}`)}`;
      if (await env.PUSH_DEDUPE.get(dedupeKey)) {
        return jsonResponse({ sent: 0, duplicate: true }, 200, corsHeaders);
      }
      await env.PUSH_DEDUPE.put(dedupeKey, "1", { expirationTtl: 86400 });

      const preview = hasText ? message.text.trim()
        : hasImage ? "📷 Photo"
          : "🎤 Voice message";
      const bodyText = preview.length > 180 ? `${preview.slice(0, 177)}...` : preview;
      const senderTitle = typeof senderName === "string" && senderName.trim() ? senderName.trim() : "New message";
      const notificationTitle = chatRoom?.type === "group" && typeof chatRoom.name === "string" && chatRoom.name.trim()
        ? `${senderTitle} · ${chatRoom.name.trim()}`
        : senderTitle;
      const results = await Promise.all(tokenEntries.map(async ({ key, token }) => ({
        key,
        ...(await sendFcmMessage(env, accessToken, token, {
          title: notificationTitle,
          body: bodyText,
          roomId,
          senderId: claims.sub,
        })),
      })));

      const invalidKeys = results.filter((result) => result.invalid).map((result) => result.key);
      if (invalidKeys.length > 0) {
        await Promise.all(invalidKeys.map((key) => env.PUSH_TOKENS.delete(key)));
      }
      const failures = results.filter((result) => result.error);
      if (failures.length > 0) {
        console.error("One or more FCM sends failed", failures.map(({ error }) => error));
        return jsonResponse({ error: "Push delivery failed." }, 502, corsHeaders);
      }

      return jsonResponse({ sent: results.filter((result) => result.sent).length }, 200, corsHeaders);
    } catch (error) {
      console.error("Worker request failed", error);
      return jsonResponse({
        error: route === "/cloudinary/sign"
          ? "Secure upload signing could not be completed."
          : "Push delivery could not be completed.",
      }, 500, corsHeaders);
    }
  },
};

async function signCloudinaryParams(params, apiSecret) {
  const canonicalParams = Object.entries(params)
    .sort(([left], [right]) => left.localeCompare(right))
    .map(([key, value]) => `${key}=${value}`)
    .join("&");
  const digest = new Uint8Array(await crypto.subtle.digest(
    "SHA-1",
    encoder.encode(`${canonicalParams}${apiSecret}`),
  ));
  return [...digest].map((byte) => byte.toString(16).padStart(2, "0")).join("");
}

async function verifyFirebaseIdToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3 || !projectId) throw new UnauthorizedError("Invalid Firebase ID token.");

  let header;
  let claims;
  try {
    header = decodeJson(parts[0]);
    claims = decodeJson(parts[1]);
  } catch {
    throw new UnauthorizedError("Malformed Firebase ID token.");
  }
  if (header.alg !== "RS256" || typeof header.kid !== "string") {
    throw new UnauthorizedError("Unsupported Firebase ID token.");
  }

  const keys = await getFirebaseSigningKeys();
  const jwk = keys.find((key) => key.kid === header.kid);
  if (!jwk) throw new UnauthorizedError("Firebase signing key not found.");
  const publicKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
  const signedContent = encoder.encode(`${parts[0]}.${parts[1]}`);
  const signatureIsValid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    publicKey,
    decodeBase64Url(parts[2]),
    signedContent,
  );
  const now = Math.floor(Date.now() / 1000);
  if (
    !signatureIsValid ||
    claims.aud !== projectId ||
    claims.iss !== `https://securetoken.google.com/${projectId}` ||
    typeof claims.sub !== "string" ||
    claims.sub.length === 0 ||
    typeof claims.exp !== "number" ||
    claims.exp <= now ||
    typeof claims.iat !== "number" ||
    claims.iat > now + 60
  ) {
    throw new UnauthorizedError("Firebase ID token validation failed.");
  }
  return claims;
}

async function getFirebaseSigningKeys() {
  if (firebaseJwksCache && firebaseJwksExpiresAt > Date.now()) return firebaseJwksCache;
  const response = await fetch(FIREBASE_JWKS_URL, { cf: { cacheTtl: 3600 } });
  if (!response.ok) throw new Error("Could not load Firebase signing keys.");
  const body = await response.json();
  firebaseJwksCache = body.keys || [];
  firebaseJwksExpiresAt = Date.now() + 50 * 60 * 1000;
  return firebaseJwksCache;
}

async function getGoogleAccessToken(env) {
  if (googleAccessTokenCache && googleAccessTokenExpiresAt > Date.now()) return googleAccessTokenCache;
  const email = env.FIREBASE_SERVICE_ACCOUNT_EMAIL;
  const privateKey = env.FIREBASE_SERVICE_ACCOUNT_PRIVATE_KEY;
  if (!email || !privateKey || !env.FIREBASE_PROJECT_ID) {
    throw new Error("Cloudflare Worker FCM settings are incomplete.");
  }

  const now = Math.floor(Date.now() / 1000);
  const header = base64UrlEncode(encoder.encode(JSON.stringify({ alg: "RS256", typ: "JWT" })));
  const payload = base64UrlEncode(encoder.encode(JSON.stringify({
    iss: email,
    scope: FCM_SCOPE,
    aud: GOOGLE_TOKEN_URL,
    iat: now,
    exp: now + 3600,
  })));
  const unsignedJwt = `${header}.${payload}`;
  const key = await importPrivateKey(privateKey);
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, encoder.encode(unsignedJwt));
  const assertion = `${unsignedJwt}.${base64UrlEncode(new Uint8Array(signature))}`;
  const response = await fetch(GOOGLE_TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  const body = await response.json();
  if (!response.ok || typeof body.access_token !== "string") {
    throw new Error("Google rejected the Cloudflare Worker service account.");
  }
  googleAccessTokenCache = body.access_token;
  googleAccessTokenExpiresAt = Date.now() + Math.max(60, (body.expires_in || 3600) - 60) * 1000;
  return googleAccessTokenCache;
}

async function importPrivateKey(pem) {
  const base64 = pem.replace(/\\n/g, "\n").replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, "");
  const bytes = Uint8Array.from(atob(base64), (character) => character.charCodeAt(0));
  return crypto.subtle.importKey(
    "pkcs8",
    bytes,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
}

async function getDatabaseValue(env, idToken, path) {
  if (!env.FIREBASE_DATABASE_URL) throw new Error("FIREBASE_DATABASE_URL is missing.");
  const baseUrl = env.FIREBASE_DATABASE_URL.replace(/\/+$/, "");
  const encodedPath = path.split("/").map(encodeURIComponent).join("/");
  const response = await fetch(`${baseUrl}/${encodedPath}.json?auth=${encodeURIComponent(idToken)}`);
  if (!response.ok) throw new Error(`Realtime Database read failed (${response.status}).`);
  return response.json();
}

async function sendFcmMessage(env, accessToken, token, notification) {
  const response = await fetch(
    `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(env.FIREBASE_PROJECT_ID)}/messages:send`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        message: {
          token,
          notification: { title: notification.title, body: notification.body },
          data: {
            type: "chat_message",
            roomId: notification.roomId,
            senderId: notification.senderId,
          },
          android: {
            priority: "HIGH",
            notification: { channelId: "chat_messages", sound: "default" },
          },
        },
      }),
    },
  );
  const body = await response.json().catch(() => ({}));
  const fcmError = body.error;
  const errorCode = (fcmError?.details || []).find((detail) => detail.errorCode)?.errorCode;
  if (response.ok) return { sent: true };
  if (fcmError?.status === "NOT_FOUND" || errorCode === "UNREGISTERED") {
    return { invalid: true };
  }
  return { error: fcmError?.message || `FCM returned HTTP ${response.status}.` };
}

async function sha256Hex(value) {
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", encoder.encode(value)));
  return [...digest].map((byte) => byte.toString(16).padStart(2, "0")).join("");
}

function decodeJson(segment) {
  return JSON.parse(decoder.decode(decodeBase64Url(segment)));
}

function decodeBase64Url(value) {
  const base64 = value.replace(/-/g, "+").replace(/_/g, "/");
  const padded = base64.padEnd(Math.ceil(base64.length / 4) * 4, "=");
  return Uint8Array.from(atob(padded), (character) => character.charCodeAt(0));
}

function base64UrlEncode(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

function jsonResponse(body, status, headers) {
  return new Response(JSON.stringify(body), { status, headers });
}

class UnauthorizedError extends Error {}
