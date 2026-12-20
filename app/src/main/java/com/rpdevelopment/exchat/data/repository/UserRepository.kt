package com.rpdevelopment.exchat.data.repository

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import com.rpdevelopment.exchat.data.model.Contact
import com.rpdevelopment.exchat.data.model.PublicProfile
import com.rpdevelopment.exchat.data.model.User
import com.rpdevelopment.exchat.data.model.UserSearchResult
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class UserRepository @Inject constructor(
    database: FirebaseDatabase,
    private val imageUploader: CloudinaryImageUploader,
) {
    private val rootRef = database.reference
    private val usersRef = database.getReference("users")
    private val publicProfilesRef = database.getReference("publicProfiles")
    private val usernamesRef = database.getReference("usernames")
    private val contactsRef = database.getReference("contacts")

    suspend fun saveUser(user: User): Result<Unit> {
        val username = normalizeUsername(user.username)
            ?: return Result.failure(IllegalArgumentException("Username must be 3-20 letters, numbers, or underscores."))
        val claim = claimUsername(username, user.uid)
        if (claim.isFailure) return claim

        return try {
            val normalizedUser = user.copy(
                username = username,
                usernameChangedAt = 0L,
                displayNameLowercase = user.displayName.trim().lowercase(),
            )
            val updates = mutableMapOf<String, Any?>(
                "users/${user.uid}" to normalizedUser,
                "publicProfiles/${user.uid}" to normalizedUser.toPublicProfile(),
            )
            rootRef.updateChildren(updates).await()
            Result.success(Unit)
        } catch (error: Exception) {
            releaseUsername(username, user.uid)
            Result.failure(error)
        }
    }

    suspend fun completeProfile(
        uid: String,
        email: String,
        displayName: String,
        requestedUsername: String,
    ): Result<User> {
        if (displayName.isBlank()) {
            return Result.failure(IllegalArgumentException("Name cannot be empty."))
        }
        val username = normalizeUsername(requestedUsername)
            ?: return Result.failure(IllegalArgumentException("Use 3-20 letters, numbers, or underscores."))
        val existing = getUserProfile(uid)
        val profile = when {
            (existing == null) || existing.username.isBlank() -> User(
                uid = uid,
                email = email,
                displayName = displayName.trim(),
                displayNameLowercase = displayName.trim().lowercase(),
                username = username,
            )
            existing.username.equals(username, ignoreCase = true) -> existing.copy(
                email = email.ifBlank { existing.email },
                displayName = displayName.trim(),
                displayNameLowercase = displayName.trim().lowercase(),
            )
            else -> {
                val result = updateUsername(uid, username)
                if (result.isFailure) return Result.failure(result.exceptionOrNull()!!)
                result.getOrThrow().copy(
                    email = email.ifBlank { existing.email },
                    displayName = displayName.trim(),
                    displayNameLowercase = displayName.trim().lowercase(),
                )
            }
        }

        if (existing == null || existing.username.isBlank()) {
            return saveUser(profile).map { profile }
        }

        return try {
            val updates = mutableMapOf<String, Any?>(
                "users/$uid/email" to profile.email,
                "users/$uid/displayName" to profile.displayName,
                "users/$uid/displayNameLowercase" to profile.displayNameLowercase,
                "publicProfiles/$uid/displayName" to profile.displayName,
                "publicProfiles/$uid/displayNameLowercase" to profile.displayNameLowercase,
            )
            rootRef.updateChildren(updates).await()
            Result.success(profile)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun updateDisplayName(uid: String, newDisplayName: String): Result<User> {
        val name = newDisplayName.trim()
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException("Name cannot be empty."))
        }
        val currentUser = getUserProfile(uid)
            ?: return Result.failure(IllegalStateException("Could not load your profile."))

        val nameLowercase = name.lowercase()
        val updates = mutableMapOf<String, Any?>(
            "users/$uid/displayName" to name,
            "users/$uid/displayNameLowercase" to nameLowercase,
            "publicProfiles/$uid/displayName" to name,
            "publicProfiles/$uid/displayNameLowercase" to nameLowercase,
        )

        return try {
            rootRef.updateChildren(updates).await()
            Result.success(currentUser.copy(displayName = name, displayNameLowercase = nameLowercase))
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun isUsernameAvailable(requestedUsername: String): Result<Boolean> {
        val username = normalizeUsername(requestedUsername)
            ?: return Result.failure(IllegalArgumentException("Use 3-20 letters, numbers, or underscores."))
        return try {
            val currentUid = usernamesRef.child(username).get().await().getValue(String::class.java)
            Result.success(currentUid == null)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun getUserProfile(uid: String): User? {
        return try {
            usersRef.child(uid).get().await().getValue(User::class.java)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun uploadProfilePhoto(uid: String, imageUri: Uri): Result<String> {
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("You must be signed in to upload a profile picture."))
        return try {
            val photoUrl = imageUploader.uploadProfilePhoto(imageUri)
            rootRef.updateChildren(
                mapOf(
                    "users/$uid/photoUrl" to photoUrl,
                    "publicProfiles/$uid/photoUrl" to photoUrl,
                ),
            ).await()
            Result.success(photoUrl)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun ensurePublicProfile(user: User): Result<Unit> {
        return try {
            publicProfilesRef.child(user.uid).setValue(user.toPublicProfile()).await()
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun backfillDisplayNameIndex(uid: String, displayName: String): Result<Unit> {
        if (displayName.isBlank()) return Result.success(Unit)
        val normalizedName = displayName.trim().lowercase()
        return try {
            rootRef.updateChildren(
                mapOf(
                    "users/$uid/displayNameLowercase" to normalizedName,
                    "publicProfiles/$uid/displayNameLowercase" to normalizedName,
                ),
            ).await()
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    fun getUserProfileFlow(uid: String): Flow<User?> = callbackFlow {
        val userRef = usersRef.child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(User::class.java))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        userRef.addValueEventListener(listener)
        awaitClose { userRef.removeEventListener(listener) }
    }

    suspend fun findUser(identifier: String): User? {
        val username = normalizeUsername(identifier) ?: return null
        val match = publicProfilesRef.orderByChild("username")
            .equalTo(username)
            .limitToFirst(1)
            .get()
            .await()
            .children
            .firstOrNull() ?: return null
        val profile = match.getValue(PublicProfile::class.java) ?: return null
        return profile.copy(uid = profile.uid.ifBlank { match.key.orEmpty() }).toUser()
    }

    suspend fun searchUsers(query: String): List<UserSearchResult> {
        val input = query.trim()
        val normalizedInput = input.removePrefix("@")
        if (normalizedInput.isBlank() || normalizedInput.contains('@')) return emptyList()

        val prefix = normalizedInput.lowercase()
        if (prefix.length < 2) return emptyList()

        val usernameDistances = mutableMapOf<String, Int>()
        val usernameByUid = mutableMapOf<String, String>()
        val usernameIndexMatches = usernamesRef.orderByKey()
            .startAt(prefix)
            .endAt("$prefix\uF8FF")
            .limitToFirst(MAX_SEARCH_RESULTS)
            .get()
            .await()
        for (match in usernameIndexMatches.children) {
            val uid = match.getValue(String::class.java) ?: continue
            val username = match.key ?: continue
            usernameDistances[uid] = 0
            usernameByUid.putIfAbsent(uid, username)
        }

        val profileUsernameMatches = try {
            publicProfilesRef.orderByChild("username")
                .startAt(prefix)
                .endAt("$prefix\uF8FF")
                .limitToFirst(MAX_SEARCH_RESULTS)
                .get()
                .await()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            publicProfilesRef.get().await()
        }
        for (match in profileUsernameMatches.children) {
            val profile = match.getValue(PublicProfile::class.java) ?: continue
            if (profile.username.startsWith(prefix, ignoreCase = true)) {
                val uid = profile.uid.ifBlank { match.key.orEmpty() }
                if (uid.isNotBlank()) {
                    usernameDistances[uid] = 0
                    usernameByUid.putIfAbsent(uid, profile.username)
                }
            }
        }

        if (usernameDistances.isEmpty()) {
            val maxDistance = ((prefix.length + 2) / 3).coerceIn(1, 3)
            val allUsernames = usernamesRef.get().await()
            for (entry in allUsernames.children) {
                val uid = entry.getValue(String::class.java) ?: continue
                val username = entry.key ?: continue
                val distance = usernameDistance(prefix, username)
                if (distance <= maxDistance) {
                    val previousDistance = usernameDistances[uid]
                    usernameDistances[uid] = minOf(previousDistance ?: Int.MAX_VALUE, distance)
                    usernameByUid.putIfAbsent(uid, username)
                }
            }
            val allProfiles = publicProfilesRef.get().await()
            for (entry in allProfiles.children) {
                val profile = entry.getValue(PublicProfile::class.java) ?: continue
                val username = profile.username.lowercase()
                if (username.isBlank()) continue
                val distance = usernameDistance(prefix, username)
                if (distance <= maxDistance) {
                    val uid = profile.uid.ifBlank { entry.key.orEmpty() }
                    if (uid.isNotBlank()) {
                        val previousDistance = usernameDistances[uid]
                        usernameDistances[uid] = minOf(previousDistance ?: Int.MAX_VALUE, distance)
                        usernameByUid.putIfAbsent(uid, username)
                    }
                }
            }
        }

        val results = linkedMapOf<String, UserSearchResult>()
        usernameDistances.entries
            .sortedBy { it.value }
            .take(MAX_SEARCH_RESULTS)
            .forEach { (uid, distance) ->
                val profile = publicProfilesRef.child(uid).get().await().getValue(PublicProfile::class.java)
                val indexedUsername = usernameByUid[uid]
                if (profile == null) {
                    if (!indexedUsername.isNullOrBlank()) {
                        results[uid] = UserSearchResult(User(uid = uid, username = indexedUsername), distance)
                    }
                } else if (
                    indexedUsername == null || profile.username.isBlank() ||
                    profile.username.equals(indexedUsername, ignoreCase = true)
                ) {
                    val user = profile.copy(
                        uid = profile.uid.ifBlank { uid },
                        username = profile.username.ifBlank { indexedUsername.orEmpty() },
                    ).toUser()
                    results[user.uid] = UserSearchResult(user, distance)
                }
            }

        if (!input.startsWith("@")) {
            val nameMatches = try {
                publicProfilesRef.orderByChild("displayNameLowercase")
                    .startAt(prefix)
                    .endAt("$prefix\uF8FF")
                    .limitToFirst(MAX_SEARCH_RESULTS)
                    .get()
                    .await()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                publicProfilesRef.get().await()
            }
            var foundNameMatch = false
            for (match in nameMatches.children) {
                val profile = match.getValue(PublicProfile::class.java) ?: continue
                if (!profile.displayName.startsWith(input, ignoreCase = true)) continue
                val user = profile.toUser()
                results.putIfAbsent(user.uid, UserSearchResult(user))
                foundNameMatch = true
            }
            if (!foundNameMatch) {
                val legacyProfiles = publicProfilesRef.get().await()
                for (entry in legacyProfiles.children) {
                    val profile = entry.getValue(PublicProfile::class.java) ?: continue
                    if (profile.displayName.startsWith(input, ignoreCase = true)) {
                        val user = profile.toUser()
                        results.putIfAbsent(user.uid, UserSearchResult(user))
                    }
                }
            }
        }

        return results.values
            .sortedWith(
                compareBy<UserSearchResult> { it.usernameDistance == null }
                    .thenBy { it.usernameDistance ?: Int.MAX_VALUE }
                    .thenBy { it.user.displayName.lowercase() },
            )
            .take(MAX_SEARCH_RESULTS)
    }

    private fun User.toPublicProfile() = PublicProfile(
        uid = uid,
        displayName = displayName,
        displayNameLowercase = displayNameLowercase,
        username = username,
        photoUrl = photoUrl,
    )

    private fun PublicProfile.toUser() = User(
        uid = uid,
        displayName = displayName,
        displayNameLowercase = displayNameLowercase,
        username = username,
        photoUrl = photoUrl,
    )

    private fun usernameDistance(first: String, second: String): Int {
        var previousRow = IntArray(second.length + 1) { it }
        for (firstIndex in first.indices) {
            val currentRow = IntArray(second.length + 1)
            currentRow[0] = firstIndex + 1
            for (secondIndex in second.indices) {
                val substitutionCost = if (first[firstIndex] == second[secondIndex]) 0 else 1
                currentRow[secondIndex + 1] = minOf(
                    currentRow[secondIndex] + 1,
                    previousRow[secondIndex + 1] + 1,
                    previousRow[secondIndex] + substitutionCost,
                )
            }
            previousRow = currentRow
        }
        return previousRow[second.length]
    }

    suspend fun updateUsername(uid: String, requestedUsername: String): Result<User> {
        val username = normalizeUsername(requestedUsername)
            ?: return Result.failure(IllegalArgumentException("Use 3-20 letters, numbers, or underscores."))
        val currentUser = getUserProfile(uid)
            ?: return Result.failure(IllegalStateException("Could not load your profile."))
        if (username == currentUser.username.lowercase()) return Result.success(currentUser)

        val now = System.currentTimeMillis()
        val nextChangeAt = currentUser.usernameChangedAt + USERNAME_CHANGE_INTERVAL_MS
        if (currentUser.usernameChangedAt > 0L && now < nextChangeAt) {
            return Result.failure(IllegalStateException(
                "You can change your username again on ${java.text.DateFormat.getDateInstance().format(java.util.Date(nextChangeAt))}.",
            ))
        }

        val claim = claimUsername(username, uid)
        if (claim.isFailure) return Result.failure(claim.exceptionOrNull()!!)

        val updates = mutableMapOf<String, Any?>(
            "users/$uid/username" to username,
            "users/$uid/usernameChangedAt" to now,
            "publicProfiles/$uid/username" to username,
        )
        if (currentUser.username.isNotBlank()) {
            updates["usernames/${currentUser.username.lowercase()}"] = null
        }

        return try {
            rootRef.updateChildren(updates).await()
            Result.success(currentUser.copy(username = username, usernameChangedAt = now))
        } catch (error: Exception) {
            val rollback = releaseUsername(username, uid)
            if (rollback.isFailure) {
                Result.failure(
                    IllegalStateException(
                        "The profile update failed and the new username reservation could not be released.",
                        error,
                    ),
                )
            } else {
                Result.failure(error)
            }
        }
    }

    suspend fun removeContact(ownerUid: String, contactUid: String): Result<Unit> {
        if (ownerUid.isBlank() || contactUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Contact information is missing."))
        }
        if (ownerUid == contactUid) {
            return Result.failure(IllegalArgumentException("You cannot remove yourself."))
        }
        return try {
            contactsRef.child(ownerUid).child(contactUid).removeValue().await()
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun addContact(ownerUid: String, user: User): Result<Unit> {
        if (ownerUid == user.uid) {
            return Result.failure(IllegalArgumentException("You cannot add yourself."))
        }
        return try {
            contactsRef.child(ownerUid).child(user.uid).setValue(
                Contact(
                    uid = user.uid,
                    displayName = user.displayName,
                    username = user.username,
                    photoUrl = user.photoUrl,
                ),
            ).await()
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    fun getContactsFlow(ownerUid: String): Flow<List<Contact>> = callbackFlow {
        val userContactsRef = contactsRef.child(ownerUid)
        var currentContacts = emptyList<Contact>()
        val latestPhotoUrls = mutableMapOf<String, String>()
        val profileListeners = mutableMapOf<String, Pair<DatabaseReference, ValueEventListener>>()
        fun emitContacts() {
            trySend(
                currentContacts.map { contact ->
                    latestPhotoUrls[contact.uid]?.let { photoUrl -> contact.copy(photoUrl = photoUrl) } ?: contact
                }.sortedBy { it.displayName.lowercase() },
            )
        }
        fun updateProfileListeners(profileUids: Set<String>) {
            (profileListeners.keys - profileUids).forEach { uid ->
                val (profileRef, profileListener) = profileListeners.remove(uid) ?: return@forEach
                profileRef.removeEventListener(profileListener)
                latestPhotoUrls.remove(uid)
            }
            profileUids.forEach { uid ->
                if (uid in profileListeners) return@forEach
                val photoRef = publicProfilesRef.child(uid).child("photoUrl")
                val profileListener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        if (profileListeners[uid]?.second !== this) return
                        snapshot.getValue(String::class.java)?.let { latestPhotoUrls[uid] = it }
                        emitContacts()
                    }

                    override fun onCancelled(error: DatabaseError) = Unit
                }
                profileListeners[uid] = photoRef to profileListener
                photoRef.addValueEventListener(profileListener)
            }
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                currentContacts = snapshot.children.mapNotNull { it.getValue(Contact::class.java) }
                emitContacts()
                updateProfileListeners(currentContacts.mapNotNull { it.uid.takeIf(String::isNotBlank) }.toSet())
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        userContactsRef.addValueEventListener(listener)
        awaitClose {
            userContactsRef.removeEventListener(listener)
            profileListeners.values.forEach { (profileRef, profileListener) ->
                profileRef.removeEventListener(profileListener)
            }
        }
    }

    private suspend fun claimUsername(username: String, uid: String): Result<Unit> =
        updateUsernameIndex(username, uid, release = false)

    private suspend fun releaseUsername(username: String, uid: String): Result<Unit> =
        updateUsernameIndex(username, uid, release = true)

    private suspend fun updateUsernameIndex(
        username: String,
        uid: String,
        release: Boolean,
    ): Result<Unit> = suspendCancellableCoroutine { continuation ->
        usernamesRef.child(username).runTransaction(object : Transaction.Handler {
            override fun doTransaction(currentData: MutableData): Transaction.Result {
                val currentUid = currentData.getValue(String::class.java)
                if (release) {
                    if (currentUid == uid) currentData.value = null
                    return Transaction.success(currentData)
                }
                if (currentUid != null && currentUid != uid) return Transaction.abort()
                currentData.value = uid
                return Transaction.success(currentData)
            }

            override fun onComplete(
                error: DatabaseError?,
                committed: Boolean,
                currentData: DataSnapshot?,
            ) {
                if (!continuation.isActive) return
                val result = when {
                    error != null -> Result.failure(error.toException())
                    committed -> Result.success(Unit)
                    else -> Result.failure(IllegalArgumentException("That username is already taken."))
                }
                continuation.resume(result)
            }
        }, false)
    }

    private fun normalizeUsername(value: String): String? {
        val normalized = value.trim().removePrefix("@").lowercase()
        return normalized.takeIf { USERNAME_PATTERN.matches(it) }
    }

    private companion object {
        const val USERNAME_CHANGE_INTERVAL_MS = 7L * 24 * 60 * 60 * 1000
        const val MAX_SEARCH_RESULTS = 20
        val USERNAME_PATTERN = Regex("[a-z0-9_]{3,20}")
    }
}
