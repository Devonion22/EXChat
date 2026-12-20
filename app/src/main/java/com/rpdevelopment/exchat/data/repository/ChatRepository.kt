package com.rpdevelopment.exchat.data.repository

import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.rpdevelopment.exchat.data.model.ChatItem
import com.rpdevelopment.exchat.data.model.ChatRoom
import com.rpdevelopment.exchat.data.model.Contact
import com.rpdevelopment.exchat.data.model.Message
import com.rpdevelopment.exchat.data.model.User
import com.rpdevelopment.exchat.data.model.withLatestProfilePhotos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class SentMessageReceipt(val roomId: String, val messageId: String)

@Singleton
class ChatRepository @Inject constructor(
    database: FirebaseDatabase,
) {
    private val rootRef = database.reference
    private val chatsRef = database.getReference("chats")
    private val publicProfilesRef = database.getReference("publicProfiles")
    private val chatMembersRef = database.getReference("chatMembers")
    private val messagesRef = database.getReference("messages")
    private val typingRef = database.getReference("typing")

    private fun getDirectChatRoomId(user1: String, user2: String): String =
        if (user1 < user2) "${user1}_$user2" else "${user2}_$user1"

    suspend fun ensureChatRoom(senderId: String, receiverId: String): Result<String> {
        if (senderId.isBlank() || receiverId.isBlank() || senderId == receiverId) {
            return Result.failure(IllegalArgumentException("Chat participants are invalid."))
        }
        val roomId = getDirectChatRoomId(senderId, receiverId)
        val participants = listOf(senderId, receiverId).sorted()
        return try {
            chatMembersRef.child(roomId).setValue(
                ChatRoom(participant1 = participants[0], participant2 = participants[1]),
            ).await()
            Result.success(roomId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun createGroupChat(
        creator: User,
        name: String,
        contacts: List<Contact>,
        groupPhotoUrl: String = "",
    ): Result<ChatItem> {
        val normalizedName = name.trim()
        val selectedContacts = contacts.distinctBy(Contact::uid).filter { it.uid != creator.uid }
        if (creator.uid.isBlank() || normalizedName.length !in 2..40 || selectedContacts.isEmpty()) {
            return Result.failure(IllegalArgumentException("Add a group name and at least one contact."))
        }
        if (selectedContacts.size + 1 > MAX_GROUP_MEMBERS) {
            return Result.failure(IllegalArgumentException("Groups can have up to $MAX_GROUP_MEMBERS members."))
        }
        if (selectedContacts.any { it.uid.isBlank() }) {
            return Result.failure(IllegalArgumentException("One or more selected contacts are invalid."))
        }

        return try {
            val key = chatMembersRef.push().key ?: throw IllegalStateException("Could not create a group ID.")
            val roomId = "group_$key"
            val members = (selectedContacts.map { it.uid } + creator.uid).associateWith { true }
            val memberNames = selectedContacts.associate { it.uid to it.displayName } +
                (creator.uid to creator.displayName)
            val memberPhotos = selectedContacts.associate { it.uid to it.photoUrl } +
                (creator.uid to creator.photoUrl)
            val room = ChatRoom(
                type = "group",
                name = normalizedName,
                creatorUid = creator.uid,
                groupPhotoUrl = groupPhotoUrl,
                members = members,
                memberNames = memberNames,
                memberPhotoUrls = memberPhotos,
            )
            val chat = groupChatItem(
                roomId = roomId,
                name = normalizedName,
                adminUid = creator.uid,
                groupPhotoUrl = groupPhotoUrl,
                members = members,
                memberNames = memberNames,
                memberPhotos = memberPhotos,
            )
            val updates = mutableMapOf<String, Any>("chatMembers/$roomId" to room)
            members.keys.forEach { uid ->
                updates["chats/$uid/$roomId"] = chat.toDatabaseValue(ServerValue.TIMESTAMP)
            }
            rootRef.updateChildren(updates).await()
            Result.success(chat)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun updateGroupMembers(
        adminUid: String,
        chat: ChatItem,
        addContacts: List<Contact>,
        removeUids: Set<String>,
    ): Result<Unit> {
        if (!chat.isGroup || chat.chatId.isBlank() || chat.adminUid != adminUid) {
            return Result.failure(IllegalArgumentException("Only this group's admin can manage members."))
        }
        return try {
            val room = chatMembersRef.child(chat.chatId).get().await().getValue(ChatRoom::class.java)
                ?: throw IllegalStateException("Group no longer exists.")
            require(room.type == "group" && room.creatorUid == adminUid) {
                "Only this group's admin can manage members."
            }
            val members = room.members.filterValues { it }.toMutableMap()
            val names = room.memberNames.toMutableMap()
            val photos = room.memberPhotoUrls.toMutableMap()
            removeUids.forEach { uid ->
                require(uid != adminUid) { "The group admin cannot be removed." }
                members.remove(uid)
                names.remove(uid)
                photos.remove(uid)
            }
            addContacts.distinctBy(Contact::uid).forEach { contact ->
                require(contact.uid.isNotBlank()) { "A selected contact is invalid." }
                members[contact.uid] = true
                names[contact.uid] = contact.displayName
                photos[contact.uid] = contact.photoUrl
            }
            require(members.size in 2..MAX_GROUP_MEMBERS) {
                "Groups must have at least 2 and no more than $MAX_GROUP_MEMBERS members."
            }
            val updatedRoom = room.copy(members = members, memberNames = names, memberPhotoUrls = photos)
            val baseChat = chatsRef.child(adminUid).child(chat.chatId).get().await()
                .getValue(ChatItem::class.java) ?: chat
            val updatedChat = baseChat.copy(memberIds = members, memberNames = names, memberPhotoUrls = photos)
            val updates = mutableMapOf<String, Any?>("chatMembers/${chat.chatId}" to updatedRoom)
            (room.members.keys - members.keys).forEach { uid ->
                updates["chats/$uid/${chat.chatId}"] = null
            }
            members.keys.forEach { uid ->
                updates["chats/$uid/${chat.chatId}"] = updatedChat.toDatabaseValue()
            }
            rootRef.updateChildren(updates).await()
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun leaveGroup(currentUserId: String, chat: ChatItem): Result<Unit> {
        if (!chat.isGroup || chat.chatId.isBlank() || currentUserId.isBlank()) {
            return Result.failure(IllegalArgumentException("Group or user is invalid."))
        }
        return try {
            val room = chatMembersRef.child(chat.chatId).get().await().getValue(ChatRoom::class.java)
                ?: throw IllegalStateException("Group no longer exists.")
            require(room.type == "group" && room.creatorUid != currentUserId && room.members[currentUserId] == true) {
                "Only a non-admin group member can leave this group."
            }
            val remainingMembers = room.members.filterValues { it }.keys - currentUserId
            val updates = mutableMapOf<String, Any?>(
                "chatMembers/${chat.chatId}/members/$currentUserId" to null,
                "chatMembers/${chat.chatId}/memberNames/$currentUserId" to null,
                "chatMembers/${chat.chatId}/memberPhotoUrls/$currentUserId" to null,
                "chats/$currentUserId/${chat.chatId}" to null,
                "typing/${chat.chatId}/$currentUserId" to null,
            )
            remainingMembers.forEach { uid ->
                updates["chats/$uid/${chat.chatId}/memberIds/$currentUserId"] = null
                updates["chats/$uid/${chat.chatId}/memberNames/$currentUserId"] = null
                updates["chats/$uid/${chat.chatId}/memberPhotoUrls/$currentUserId"] = null
            }
            rootRef.updateChildren(updates).await()
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun deleteConversation(currentUserId: String, chat: ChatItem): Result<Unit> {
        if (
            currentUserId.isBlank() || chat.isGroup || chat.chatId.isBlank()
        ) {
            return Result.failure(IllegalArgumentException("This conversation cannot be deleted."))
        }
        return try {
            chatsRef.child(currentUserId).child(chat.chatId).removeValue().await()
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun renameGroup(adminUid: String, chat: ChatItem, name: String): Result<Unit> {
        val normalizedName = name.trim()
        if (!chat.isGroup || chat.adminUid != adminUid || normalizedName.length !in 2..40) {
            return Result.failure(IllegalArgumentException("Enter a group name between 2 and 40 characters."))
        }
        return try {
            val roomSnapshot = chatMembersRef.child(chat.chatId).get().await()
            val room = roomSnapshot.getValue(ChatRoom::class.java)
                ?: throw IllegalStateException("Group no longer exists.")
            require(room.type == "group" && room.creatorUid == adminUid) {
                "Only this group's admin can rename it."
            }
            val updatedRoom = room.copy(name = normalizedName)
            val baseChat = chatsRef.child(adminUid).child(chat.chatId).get().await()
                .getValue(ChatItem::class.java) ?: chat
            val updatedChat = baseChat.copy(recipientName = normalizedName)
            val updates = mutableMapOf<String, Any>("chatMembers/${chat.chatId}" to updatedRoom)
            room.members.filterValues { it }.keys.forEach { uid ->
                updates["chats/$uid/${chat.chatId}"] = updatedChat.toDatabaseValue()
            }
            rootRef.updateChildren(updates).await()
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun updateGroupPhoto(adminUid: String, chat: ChatItem, photoUrl: String): Result<Unit> {
        if (!chat.isGroup || chat.chatId.isBlank() || chat.adminUid != adminUid) {
            return Result.failure(IllegalArgumentException("Only this group's admin can change its picture."))
        }
        return try {
            val room = chatMembersRef.child(chat.chatId).get().await().getValue(ChatRoom::class.java)
                ?: throw IllegalStateException("Group no longer exists.")
            require(room.type == "group" && room.creatorUid == adminUid) {
                "Only this group's admin can change its picture."
            }
            val updatedRoom = room.copy(groupPhotoUrl = photoUrl)
            val baseChat = chatsRef.child(adminUid).child(chat.chatId).get().await()
                .getValue(ChatItem::class.java) ?: chat
            val updatedChat = baseChat.copy(groupPhotoUrl = photoUrl)
            val updates = mutableMapOf<String, Any>("chatMembers/${chat.chatId}" to updatedRoom)
            room.members.filterValues { it }.keys.forEach { uid ->
                updates["chats/$uid/${chat.chatId}"] = updatedChat.toDatabaseValue()
            }
            rootRef.updateChildren(updates).await()
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun sendMessage(
        senderId: String,
        senderName: String,
        senderPhotoUrl: String,
        receiverId: String,
        receiverName: String,
        receiverEmail: String,
        receiverPhotoUrl: String,
        text: String,
        type: String = "text",
        audioUrl: String = "",
        imageUrl: String = "",
        durationMs: Long = 0L,
        previewText: String = text,
        directRoomId: String = "",
        isGroup: Boolean = false,
        groupId: String = "",
        replyTo: Message? = null,
        replyToText: String = "",
    ): Result<SentMessageReceipt> {
        if (!isGroup && senderId == receiverId) {
            return Result.failure(IllegalArgumentException("You cannot message yourself."))
        }
        if (text.isBlank() && audioUrl.isBlank() && imageUrl.isBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        if (isGroup && groupId.isBlank()) {
            return Result.failure(IllegalArgumentException("Group room is invalid."))
        }
        return try {
            val groupRoom = if (isGroup) {
                chatMembersRef.child(groupId).get().await().getValue(ChatRoom::class.java)
                    ?.takeIf { it.type == "group" && it.members[senderId] == true }
                    ?: throw IllegalStateException("You are not a member of this group.")
            } else {
                null
            }
            val roomId = when {
                isGroup -> groupId
                directRoomId.isNotBlank() -> directRoomId
                else -> ensureChatRoom(senderId, receiverId).getOrElse { return Result.failure(it) }
            }
            val messageId = messagesRef.child(roomId).push().key
                ?: return Result.failure(IllegalStateException("Could not create a message ID."))
            val messageValues = mapOf(
                "messageId" to messageId,
                "senderId" to senderId,
                "receiverId" to if (isGroup) roomId else receiverId,
                "text" to text,
                "type" to type,
                "audioUrl" to audioUrl,
                "imageUrl" to imageUrl,
                "durationMs" to durationMs,
                "timestamp" to ServerValue.TIMESTAMP,
                "replyToMessageId" to replyTo?.messageId.orEmpty(),
                "replyToSenderId" to replyTo?.senderId.orEmpty(),
                "replyToText" to replyToText,
            )
            val groupSummary = if (isGroup) {
                groupChatItem(
                    roomId = roomId,
                    name = groupRoom?.name.orEmpty(),
                    adminUid = groupRoom?.creatorUid.orEmpty(),
                    groupPhotoUrl = groupRoom?.groupPhotoUrl.orEmpty(),
                    members = groupRoom?.members.orEmpty().filterValues { it },
                    memberNames = groupRoom?.memberNames.orEmpty(),
                    memberPhotos = groupRoom?.memberPhotoUrls.orEmpty(),
                    preview = previewText.ifBlank { text },
                    senderId = senderId,
                    messageId = messageId,
                )
            } else {
                null
            }
            messagesRef.child(roomId).child(messageId).setValue(messageValues).await()
            if (groupSummary != null) {
                groupRoom?.members.orEmpty().filterValues { it }.keys.forEach { uid ->
                    updateChatSummary(uid, roomId, groupSummary.toDatabaseValue(ServerValue.TIMESTAMP))
                }
            } else {
                updateChatSummary(senderId, roomId, directChatItem(
                    roomId, receiverId, receiverName.ifBlank { receiverEmail }, receiverEmail,
                    previewText.ifBlank { text }, senderId, messageId, receiverPhotoUrl,
                ).toDatabaseValue(ServerValue.TIMESTAMP))
                updateChatSummary(receiverId, roomId, directChatItem(
                    roomId, senderId, senderName, "", previewText.ifBlank { text },
                    senderId, messageId, senderPhotoUrl,
                ).toDatabaseValue(ServerValue.TIMESTAMP))
            }
            Result.success(SentMessageReceipt(roomId, messageId))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private suspend fun updateChatSummary(uid: String, roomId: String, summary: Map<String, Any>) {
        try {
            chatsRef.child(uid).child(roomId).setValue(summary).await()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not update chat summary for $uid in $roomId", error)
        }
    }

    fun getChatsFlow(userId: String): Flow<List<ChatItem>> = callbackFlow {
        val userChatsRef = chatsRef.child(userId)
        var currentChats = emptyList<ChatItem>()
        val latestPhotoUrls = mutableMapOf<String, String>()
        val profileListeners = mutableMapOf<String, Pair<DatabaseReference, ValueEventListener>>()
        fun emitChats() {
            trySend(
                currentChats.map { it.withLatestProfilePhotos(latestPhotoUrls) }
                    .sortedByDescending(ChatItem::timestamp),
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
                        emitChats()
                    }

                    override fun onCancelled(error: DatabaseError) = Unit
                }
                profileListeners[uid] = photoRef to profileListener
                photoRef.addValueEventListener(profileListener)
            }
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                currentChats = snapshot.children.mapNotNull { child ->
                    child.getValue(ChatItem::class.java)?.copy(chatId = child.key ?: "")
                }
                emitChats()
                val profileUids = currentChats.flatMap { chat ->
                    if (chat.isGroup) {
                        chat.memberIds.filterValues { it }.keys + chat.memberPhotoUrls.keys
                    } else {
                        listOf(chat.recipientUid)
                    }
                }.filter(String::isNotBlank).distinct()
                updateProfileListeners(profileUids.toSet())
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        userChatsRef.addValueEventListener(listener)
        awaitClose {
            userChatsRef.removeEventListener(listener)
            profileListeners.values.forEach { (profileRef, profileListener) ->
                profileRef.removeEventListener(profileListener)
            }
        }
    }

    fun getMessagesFlow(currentUserId: String, chat: ChatItem): Flow<List<Message>> = callbackFlow {
        val roomId = if (chat.isGroup || chat.chatId.isNotBlank()) chat.chatId else {
            val roomIdResult = ensureChatRoom(currentUserId, chat.recipientUid)
            if (roomIdResult.isFailure) {
                close(roomIdResult.exceptionOrNull() ?: IllegalStateException("Could not authorize this chat."))
                return@callbackFlow
            }
            roomIdResult.getOrThrow()
        }
        val roomMessagesRef = messagesRef.child(roomId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val messages = snapshot.children.mapNotNull { it.getValue(Message::class.java) }
                trySend(messages.sortedWith(compareBy<Message> { it.timestamp }.thenBy { it.messageId }))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        roomMessagesRef.addValueEventListener(listener)
        awaitClose { roomMessagesRef.removeEventListener(listener) }
    }

    fun getTypingFlow(currentUserId: String, chat: ChatItem): Flow<List<String>> = callbackFlow {
        val roomId = if (chat.isGroup || chat.chatId.isNotBlank()) {
            chat.chatId
        } else {
            val roomIdResult = ensureChatRoom(currentUserId, chat.recipientUid)
            if (roomIdResult.isFailure) {
                close(roomIdResult.exceptionOrNull() ?: IllegalStateException("Could not authorize this chat."))
                return@callbackFlow
            }
            roomIdResult.getOrThrow()
        }
        val roomTypingRef = typingRef.child(roomId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val typingUsers = snapshot.children
                    .filter { it.key != currentUserId && it.getValue(Boolean::class.java) == true }
                    .mapNotNull(DataSnapshot::getKey)
                trySend(typingUsers)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        roomTypingRef.addValueEventListener(listener)
        awaitClose { roomTypingRef.removeEventListener(listener) }
    }

    suspend fun setTyping(currentUserId: String, chat: ChatItem, isTyping: Boolean): Result<Unit> {
        if (currentUserId.isBlank()) return Result.failure(IllegalArgumentException("A signed-in user is required."))
        val roomId = when {
            chat.chatId.isNotBlank() -> chat.chatId
            chat.isGroup -> return Result.failure(IllegalArgumentException("Group room is invalid."))
            else -> ensureChatRoom(currentUserId, chat.recipientUid).getOrElse { return Result.failure(it) }
        }
        return try {
            val userRef = typingRef.child(roomId).child(currentUserId)
            if (isTyping) {
                userRef.onDisconnect().removeValue().await()
                userRef.setValue(true).await()
            } else {
                userRef.onDisconnect().cancel().await()
                userRef.removeValue().await()
            }
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun toggleReaction(currentUserId: String, roomId: String, messageId: String, emoji: String): Result<Unit> = try {
        val reactionRef = messagesRef.child(roomId).child(messageId).child("reactions").child(currentUserId)
        val existing = reactionRef.get().await().getValue(String::class.java)
        if (existing == emoji) reactionRef.removeValue().await() else reactionRef.setValue(emoji).await()
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    suspend fun markMessagesRead(currentUserId: String, roomId: String, messageIds: List<String>): Result<Unit> {
        if (messageIds.isEmpty()) return Result.success(Unit)
        return try {
            val updates = messageIds.associate { messageId ->
                "$messageId/readBy/$currentUserId" to ServerValue.TIMESTAMP
            }
            messagesRef.child(roomId).updateChildren(updates).await()
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private fun directChatItem(
        roomId: String,
        recipientUid: String,
        recipientName: String,
        recipientEmail: String,
        lastMessage: String,
        senderId: String,
        messageId: String,
        recipientPhotoUrl: String,
    ) = ChatItem(
        chatId = roomId,
        recipientUid = recipientUid,
        recipientName = recipientName,
        recipientEmail = recipientEmail,
        lastMessage = lastMessage,
        lastMessageSenderId = senderId,
        lastMessageId = messageId,
        timestamp = System.currentTimeMillis(),
        recipientPhotoUrl = recipientPhotoUrl,
    )

    private fun groupChatItem(
        roomId: String,
        name: String,
        adminUid: String,
        groupPhotoUrl: String = "",
        members: Map<String, Boolean>,
        memberNames: Map<String, String>,
        memberPhotos: Map<String, String>,
        preview: String = "",
        senderId: String = "",
        messageId: String = "",
    ) = ChatItem(
        chatId = roomId,
        recipientUid = roomId,
        recipientName = name,
        lastMessage = preview,
        lastMessageSenderId = senderId,
        lastMessageId = messageId,
        timestamp = System.currentTimeMillis(),
        isGroup = true,
        adminUid = adminUid,
        groupPhotoUrl = groupPhotoUrl,
        memberIds = members,
        memberNames = memberNames,
        memberPhotoUrls = memberPhotos,
    )

    private fun ChatItem.toDatabaseValue(timestampOverride: Any? = null): Map<String, Any> = mapOf(
        "chatId" to chatId,
        "recipientUid" to recipientUid,
        "recipientName" to recipientName,
        "recipientEmail" to recipientEmail,
        "lastMessage" to lastMessage,
        "lastMessageSenderId" to lastMessageSenderId,
        "lastMessageId" to lastMessageId,
        "timestamp" to (timestampOverride ?: timestamp),
        "recipientPhotoUrl" to recipientPhotoUrl,
        "isGroup" to isGroup,
        "adminUid" to adminUid,
        "groupPhotoUrl" to groupPhotoUrl,
        "memberIds" to memberIds,
        "memberNames" to memberNames,
        "memberPhotoUrls" to memberPhotoUrls,
    )

    companion object {
        const val TAG = "ChatRepository"
        const val MAX_GROUP_MEMBERS = 20
    }
}
