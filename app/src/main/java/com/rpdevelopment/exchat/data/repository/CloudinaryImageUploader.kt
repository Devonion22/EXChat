package com.rpdevelopment.exchat.data.repository

import android.content.Context
import android.net.Uri
import com.rpdevelopment.exchat.BuildConfig
import com.rpdevelopment.exchat.R
import com.rpdevelopment.exchat.ui.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CloudinaryImageUploader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun uploadProfilePhoto(imageUri: Uri): String = uploadImage(
        imageUri = imageUri,
        uploadPreset = BuildConfig.CLOUDINARY_IMAGE_UPLOAD_PRESET,
        filename = "profile-image",
        maxSizeBytes = MAX_PROFILE_PHOTO_SIZE_BYTES,
        sizeErrorMessage = AppLanguage.getString(context, R.string.profile_photo_size_limit),
    )

    suspend fun uploadChatImage(imageUri: Uri): String = uploadImage(
        imageUri = imageUri,
        uploadPreset = BuildConfig.CLOUDINARY_IMAGE_UPLOAD_PRESET,
        filename = "chat-image",
        maxSizeBytes = MAX_CHAT_IMAGE_SIZE_BYTES,
        sizeErrorMessage = AppLanguage.getString(context, R.string.chat_photo_size_limit),
    )

    suspend fun uploadVoiceMessage(audioUri: Uri): String {
        val contentType = context.contentResolver.getType(audioUri)
            ?.takeIf { it.startsWith("audio/") }
            ?: if (audioUri.path?.endsWith(".m4a", ignoreCase = true) == true || audioUri.lastPathSegment?.endsWith(".m4a", ignoreCase = true) == true) {
                "audio/mp4"
            } else {
                throw IllegalArgumentException(AppLanguage.getString(context, R.string.valid_voice_recording_required))
            }
        return uploadFile(
            fileUri = audioUri,
            uploadPreset = BuildConfig.CLOUDINARY_VIDEO_UPLOAD_PRESET,
            resourceType = "video",
            filename = "voice-message.m4a",
            contentType = contentType,
            maxSizeBytes = MAX_VOICE_MESSAGE_SIZE_BYTES,
            sizeErrorMessage = AppLanguage.getString(context, R.string.voice_message_size_limit),
        )
    }

    private suspend fun uploadImage(
        imageUri: Uri,
        uploadPreset: String,
        filename: String,
        maxSizeBytes: Long,
        sizeErrorMessage: String,
    ): String {
        val contentType = context.contentResolver.getType(imageUri)
            ?.takeIf { it.startsWith("image/") }
            ?: throw IllegalArgumentException(AppLanguage.getString(context, R.string.valid_image_required))
        return uploadFile(
            fileUri = imageUri,
            uploadPreset = uploadPreset,
            resourceType = "image",
            filename = filename,
            contentType = contentType,
            maxSizeBytes = maxSizeBytes,
            sizeErrorMessage = sizeErrorMessage,
        )
    }

    private suspend fun uploadFile(
        fileUri: Uri,
        uploadPreset: String,
        resourceType: String,
        filename: String,
        contentType: String,
        maxSizeBytes: Long,
        sizeErrorMessage: String,
    ): String = withContext(Dispatchers.IO) {
        val cloudName = BuildConfig.CLOUDINARY_CLOUD_NAME
        require(cloudName.matches(CLOUD_NAME_PATTERN) && uploadPreset.isNotBlank()) {
            AppLanguage.getString(context, R.string.cloudinary_upload_not_configured)
        }
        val connection = URL("https://api.cloudinary.com/v1_1/$cloudName/$resourceType/upload")
            .openConnection() as HttpURLConnection
        val boundary = "EXChat${UUID.randomUUID().toString().replace("-", "")}"
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.setChunkedStreamingMode(STREAM_BUFFER_SIZE)
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

        try {
            connection.outputStream.use { output ->
                writeField(output, boundary, "upload_preset", uploadPreset)
                output.write(
                    (
                        "--$boundary\r\n" +
                            "Content-Disposition: form-data; name=\"file\"; filename=\"$filename\"\r\n" +
                            "Content-Type: $contentType\r\n\r\n"
                    ).toByteArray(StandardCharsets.UTF_8),
                )
                val input = context.contentResolver.openInputStream(fileUri)
                    ?: throw IllegalArgumentException(AppLanguage.getString(context, R.string.selected_media_unavailable))
                input.use { copyUpload(it, output, maxSizeBytes, sizeErrorMessage) }
                output.write("\r\n--$boundary--\r\n".toByteArray(StandardCharsets.UTF_8))
            }

            val responseCode = connection.responseCode
            val responseStream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
            val responseBody = responseStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (responseCode !in 200..299) {
                val cloudinaryMessage = runCatching {
                    JSONObject(responseBody).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf(String::isNotBlank)
                throw IllegalStateException(cloudinaryMessage ?: "Cloudinary upload failed (HTTP $responseCode).")
            }

            val secureUrl = JSONObject(responseBody).optString("secure_url")
            require(secureUrl.startsWith("https://res.cloudinary.com/$cloudName/$resourceType/upload/")) {
                "Cloudinary did not return a secure media URL."
            }
            secureUrl
        } finally {
            connection.disconnect()
        }
    }

    private fun copyUpload(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        maxSizeBytes: Long,
        sizeErrorMessage: String,
    ) {
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        var totalBytes = 0L
        while (true) {
            val bytesRead = input.read(buffer)
            if (bytesRead < 0) return
            totalBytes += bytesRead
            require(totalBytes <= maxSizeBytes) { sizeErrorMessage }
            output.write(buffer, 0, bytesRead)
        }
    }

    private fun writeField(
        output: java.io.OutputStream,
        boundary: String,
        name: String,
        value: String,
    ) {
        output.write(
            (
                "--$boundary\r\n" +
                    "Content-Disposition: form-data; name=\"$name\"\r\n\r\n" +
                    "$value\r\n"
            ).toByteArray(StandardCharsets.UTF_8),
        )
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 60_000
        const val STREAM_BUFFER_SIZE = 64 * 1024
        const val MAX_PROFILE_PHOTO_SIZE_BYTES = 5L * 1024 * 1024
        const val MAX_CHAT_IMAGE_SIZE_BYTES = 10L * 1024 * 1024
        const val MAX_VOICE_MESSAGE_SIZE_BYTES = 15L * 1024 * 1024
        val CLOUD_NAME_PATTERN = Regex("[a-zA-Z0-9_-]+")
    }
}
