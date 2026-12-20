package com.rpdevelopment.exchat.ui.home

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rpdevelopment.exchat.data.model.ChatItem
import com.rpdevelopment.exchat.data.model.Contact
import com.rpdevelopment.exchat.data.model.Message
import com.rpdevelopment.exchat.data.model.User
import com.rpdevelopment.exchat.R
import com.rpdevelopment.exchat.data.model.UserSearchResult
import com.rpdevelopment.exchat.data.repository.ChatRepository
import com.rpdevelopment.exchat.data.repository.CloudinaryImageUploader
import com.rpdevelopment.exchat.data.repository.UserRepository
import com.rpdevelopment.exchat.ui.AppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

sealed interface ChatListUiState {
    data object Loading : ChatListUiState
    data class Content(val chats: List<ChatItem>) : ChatListUiState
    data class Error(val message: String) : ChatListUiState
}

sealed interface ContactsUiState {
    data object Loading : ContactsUiState
    data class Content(val contacts: List<Contact>) : ContactsUiState
    data class Error(val message: String) : ContactsUiState
}

sealed interface ContactRemovalUiState {
    data object Idle : ContactRemovalUiState
    data class Removing(val uid: String) : ContactRemovalUiState
    data class Error(val message: String) : ContactRemovalUiState
}

sealed interface ContactLookupUiState {
    data object Idle : ContactLookupUiState
    data object Searching : ContactLookupUiState
    data object NotFound : ContactLookupUiState
    data class Results(val users: List<UserSearchResult>) : ContactLookupUiState
    data class Added(val user: User) : ContactLookupUiState
    data class Error(val message: String) : ContactLookupUiState
}

sealed interface UsernameUpdateUiState {
    data object Idle : UsernameUpdateUiState
    data object Saving : UsernameUpdateUiState
    data class Saved(val username: String) : UsernameUpdateUiState
    data class Error(val message: String) : UsernameUpdateUiState
}

sealed interface NameUpdateUiState {
    data object Idle : NameUpdateUiState
    data object Saving : NameUpdateUiState
    data class Saved(val displayName: String) : NameUpdateUiState
    data class Error(val message: String) : NameUpdateUiState
}

sealed interface ProfileUiState {
    data object Loading : ProfileUiState
    data class Content(val profile: User?) : ProfileUiState
    data class Error(val message: String) : ProfileUiState
}

sealed interface MessagesUiState {
    data object Loading : MessagesUiState
    data class Content(val messages: List<Message>) : MessagesUiState
    data class Error(val message: String) : MessagesUiState
}

sealed interface ProfilePhotoUploadUiState {
    data object Idle : ProfilePhotoUploadUiState
    data object Uploading : ProfilePhotoUploadUiState
    data object Saved : ProfilePhotoUploadUiState
    data class Error(val message: String) : ProfilePhotoUploadUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
    private val userRepository: UserRepository,
    private val mediaUploader: CloudinaryImageUploader,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _chatListState = MutableStateFlow<ChatListUiState>(ChatListUiState.Loading)
    val chatListState: StateFlow<ChatListUiState> = _chatListState.asStateFlow()

    private val _contactsState = MutableStateFlow<ContactsUiState>(ContactsUiState.Loading)
    val contactsState: StateFlow<ContactsUiState> = _contactsState.asStateFlow()

    private val _contactRemovalState = MutableStateFlow<ContactRemovalUiState>(ContactRemovalUiState.Idle)
    val contactRemovalState: StateFlow<ContactRemovalUiState> = _contactRemovalState.asStateFlow()

    private val _lookupState = MutableStateFlow<ContactLookupUiState>(ContactLookupUiState.Idle)
    val lookupState: StateFlow<ContactLookupUiState> = _lookupState.asStateFlow()

    private val _profileState = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val profileState: StateFlow<ProfileUiState> = _profileState.asStateFlow()

    private val _usernameUpdateState = MutableStateFlow<UsernameUpdateUiState>(UsernameUpdateUiState.Idle)
    val usernameUpdateState: StateFlow<UsernameUpdateUiState> = _usernameUpdateState.asStateFlow()

    private val _nameUpdateState = MutableStateFlow<NameUpdateUiState>(NameUpdateUiState.Idle)
    val nameUpdateState: StateFlow<NameUpdateUiState> = _nameUpdateState.asStateFlow()

    private val _messagesState = MutableStateFlow<MessagesUiState>(MessagesUiState.Loading)
    val messagesState: StateFlow<MessagesUiState> = _messagesState.asStateFlow()

    private val _typingUsers = MutableStateFlow<List<String>>(emptyList())
    val typingUsers: StateFlow<List<String>> = _typingUsers.asStateFlow()

    private val _incomingMessageAlerts = MutableSharedFlow<ChatItem>(extraBufferCapacity = 8)
    val incomingMessageAlerts: SharedFlow<ChatItem> = _incomingMessageAlerts.asSharedFlow()

    private val _profilePhotoUploadState = MutableStateFlow<ProfilePhotoUploadUiState>(ProfilePhotoUploadUiState.Idle)
    val profilePhotoUploadState: StateFlow<ProfilePhotoUploadUiState> = _profilePhotoUploadState.asStateFlow()

    private var chatsJob: Job? = null
    private var contactsJob: Job? = null
    private var profileJob: Job? = null
    private var messagesJob: Job? = null
    private var typingJob: Job? = null
    private var observedChatsUserId: String? = null
    private var hasInitialChatSnapshot = false
    private val lastMessageIdByChat = mutableMapOf<String, String>()
    private val pendingReadMessageIdsByRoom = mutableMapOf<String, MutableSet<String>>()

    fun observeUserData(userId: String) {
        chatsJob?.cancel()
        contactsJob?.cancel()
        profileJob?.cancel()
        if (userId.isBlank()) return
        if (observedChatsUserId != userId) {
            observedChatsUserId = userId
            hasInitialChatSnapshot = false
            lastMessageIdByChat.clear()
        }
        _chatListState.value = ChatListUiState.Loading
        chatsJob = chatRepository.getChatsFlow(userId)
            .onEach { chats ->
                if (hasInitialChatSnapshot) {
                    chats.forEach { chat ->
                        val previousMessageId = lastMessageIdByChat[chat.chatId]
                        val isNewMessage = chat.lastMessageId.isNotBlank() &&
                            (chat.lastMessageId != previousMessageId) &&
                            chat.lastMessageSenderId.isNotBlank() &&
                            (chat.lastMessageSenderId != userId)
                        if (isNewMessage) {
                            _incomingMessageAlerts.tryEmit(chat)
                        }
                    }
                }
                chats.forEach { chat ->
                    lastMessageIdByChat[chat.chatId] = chat.lastMessageId
                }
                hasInitialChatSnapshot = true
                _chatListState.value = ChatListUiState.Content(chats)
            }
            .catch { error ->
                _chatListState.value = ChatListUiState.Error(
                    error.localizedMessage ?: localizedString(R.string.home_chats_load_failed),
                )
            }
            .launchIn(viewModelScope)

        _contactsState.value = ContactsUiState.Loading
        contactsJob = userRepository.getContactsFlow(userId)
            .onEach { contacts -> _contactsState.value = ContactsUiState.Content(contacts) }
            .catch { error ->
                _contactsState.value = ContactsUiState.Error(
                    error.localizedMessage ?: localizedString(R.string.home_contacts_load_failed),
                )
            }
            .launchIn(viewModelScope)

        _profileState.value = ProfileUiState.Loading
        profileJob = userRepository.getUserProfileFlow(userId)
            .onEach { profile -> _profileState.value = ProfileUiState.Content(profile) }
            .catch { error ->
                _profileState.value = ProfileUiState.Error(
                    error.localizedMessage ?: localizedString(R.string.home_profile_load_failed),
                )
            }
            .launchIn(viewModelScope)
    }

    fun searchContact(currentUserId: String, query: String) {
        if (query.isBlank()) {
            _lookupState.value = ContactLookupUiState.Error(localizedString(R.string.home_search_input_required))
            return
        }
        _lookupState.value = ContactLookupUiState.Searching
        viewModelScope.launch {
            try {
                val users = userRepository.searchUsers(query)
                    .filterNot { it.user.uid == currentUserId }
                _lookupState.value = if (users.isEmpty()) {
                    ContactLookupUiState.NotFound
                } else {
                    ContactLookupUiState.Results(users)
                }
            } catch (error: Exception) {
                _lookupState.value = ContactLookupUiState.Error(
                    error.localizedMessage ?: localizedString(R.string.home_users_search_failed),
                )
            }
        }
    }

    fun clearContactSearch() {
        _lookupState.value = ContactLookupUiState.Idle
    }

    fun addContact(currentUserId: String, user: User) {
        viewModelScope.launch {
            userRepository.addContact(currentUserId, user)
                .onSuccess { _lookupState.value = ContactLookupUiState.Added(user) }
                .onFailure { error ->
                    _lookupState.value = ContactLookupUiState.Error(
                        error.localizedMessage ?: localizedString(R.string.home_contact_add_failed),
                    )
                }
        }
    }

    fun removeContact(ownerUid: String, contactUid: String) {
        _contactRemovalState.value = ContactRemovalUiState.Removing(contactUid)
        viewModelScope.launch {
            userRepository.removeContact(ownerUid, contactUid)
                .onSuccess {
                    _contactRemovalState.value = ContactRemovalUiState.Idle
                    val lookup = _lookupState.value
                    if (lookup is ContactLookupUiState.Added && lookup.user.uid == contactUid) {
                        _lookupState.value = ContactLookupUiState.Results(
                            listOf(UserSearchResult(lookup.user)),
                        )
                    }
                }
                .onFailure { error ->
                    _contactRemovalState.value = ContactRemovalUiState.Error(
                        error.localizedMessage ?: localizedString(R.string.home_contact_remove_failed),
                    )
                }
        }
    }

    fun clearMessages() {
        messagesJob?.cancel()
        messagesJob = null
        typingJob?.cancel()
        typingJob = null
        _typingUsers.value = emptyList()
        _messagesState.value = MessagesUiState.Content(emptyList())
    }

    fun observeMessages(currentUserId: String, chat: ChatItem) {
        messagesJob?.cancel()
        _messagesState.value = MessagesUiState.Loading
        messagesJob = chatRepository.getMessagesFlow(currentUserId, chat)
            .onEach { messages ->
                _messagesState.value = MessagesUiState.Content(messages)
                val roomId = chat.chatId.ifBlank {
                    listOf(currentUserId, chat.recipientUid).sorted().joinToString("_")
                }
                val pendingReadIds = pendingReadMessageIdsByRoom[roomId].orEmpty()
                val unreadMessageIds = messages.asSequence()
                    .filter { it.senderId != currentUserId && currentUserId !in it.readBy }
                    .map { it.messageId }
                    .filterNot(pendingReadIds::contains)
                    .toList()
                if (unreadMessageIds.isNotEmpty()) {
                    val roomPendingIds = pendingReadMessageIdsByRoom.getOrPut(roomId) { mutableSetOf() }
                    roomPendingIds.addAll(unreadMessageIds)
                    viewModelScope.launch {
                        chatRepository.markMessagesRead(currentUserId, roomId, unreadMessageIds)
                            .onFailure { error ->
                                Log.w("HomeViewModel", "Could not mark messages as read", error)
                            }
                        roomPendingIds.removeAll(unreadMessageIds.toSet())
                        if (roomPendingIds.isEmpty()) pendingReadMessageIdsByRoom.remove(roomId)
                    }
                }
            }
            .catch { error ->
                _messagesState.value = MessagesUiState.Error(
                    error.localizedMessage ?: localizedString(R.string.home_messages_load_failed),
                )
            }
            .launchIn(viewModelScope)
    }

    fun observeTypingUsers(currentUserId: String, chat: ChatItem) {
        typingJob?.cancel()
        _typingUsers.value = emptyList()
        typingJob = chatRepository.getTypingFlow(currentUserId, chat)
            .onEach { _typingUsers.value = it }
            .catch { error -> Log.w("HomeViewModel", "Could not load typing state", error) }
            .launchIn(viewModelScope)
    }

    fun setTyping(currentUserId: String, chat: ChatItem, isTyping: Boolean) {
        viewModelScope.launch {
            chatRepository.setTyping(currentUserId, chat, isTyping)
                .onFailure { error -> Log.w("HomeViewModel", "Could not update typing state", error) }
        }
    }

    suspend fun createGroupChat(
        creator: User,
        name: String,
        contacts: List<Contact>,
        groupPhotoUri: Uri? = null,
    ): Result<ChatItem> {
        val groupPhotoUrl = if (groupPhotoUri == null) {
            ""
        } else {
            try {
                mediaUploader.uploadChatImage(groupPhotoUri)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                return Result.failure(error)
            }
        }
        return chatRepository.createGroupChat(creator, name, contacts, groupPhotoUrl)
    }

    suspend fun updateGroupPhoto(adminUid: String, chat: ChatItem, imageUri: Uri): Result<String> {
        val groupPhotoUrl = try {
            mediaUploader.uploadChatImage(imageUri)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            return Result.failure(error)
        }
        return chatRepository.updateGroupPhoto(adminUid, chat, groupPhotoUrl).map { groupPhotoUrl }
    }

    suspend fun updateGroupMembers(
        adminUid: String,
        chat: ChatItem,
        addContacts: List<Contact>,
        removeUids: Set<String>,
    ): Result<Unit> = chatRepository.updateGroupMembers(adminUid, chat, addContacts, removeUids)

    suspend fun leaveGroup(currentUserId: String, chat: ChatItem): Result<Unit> =
        chatRepository.leaveGroup(currentUserId, chat)

    suspend fun deleteConversation(currentUserId: String, chat: ChatItem): Result<Unit> =
        chatRepository.deleteConversation(currentUserId, chat)

    suspend fun renameGroup(adminUid: String, chat: ChatItem, name: String): Result<Unit> =
        chatRepository.renameGroup(adminUid, chat, name)

    suspend fun toggleReaction(currentUserId: String, chat: ChatItem, messageId: String, emoji: String): Result<Unit> {
        val roomId = chat.chatId.ifBlank { listOf(currentUserId, chat.recipientUid).sorted().joinToString("_") }
        return chatRepository.toggleReaction(currentUserId, roomId, messageId, emoji)
    }

    suspend fun sendMessage(sender: User, chat: ChatItem, text: String, replyTo: Message? = null): Result<Unit> {
        if (text.isBlank()) return Result.failure(IllegalArgumentException(localizedString(R.string.message_send_failed)))
        return chatRepository.sendMessage(
            senderId = sender.uid,
            senderName = sender.displayName,
            senderPhotoUrl = sender.photoUrl,
            receiverId = chat.recipientUid,
            receiverName = chat.recipientName,
            receiverEmail = chat.recipientEmail,
            receiverPhotoUrl = chat.recipientPhotoUrl,
            text = text,
            isGroup = chat.isGroup,
            groupId = chat.chatId,
            replyTo = replyTo,
            replyToText = localizedReplyPreview(replyTo),
            directRoomId = chat.chatId,
        ).map { }
    }

    suspend fun sendVoiceMessage(
        sender: User,
        chat: ChatItem,
        audioUri: Uri,
        durationMs: Long,
        replyTo: Message? = null,
    ): Result<Unit> {
        if (durationMs <= 0L) return Result.failure(IllegalArgumentException(localizedString(R.string.voice_recording_failed)))
        val audioUrl = try {
            mediaUploader.uploadVoiceMessage(audioUri)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            return Result.failure(error)
        }
        return chatRepository.sendMessage(
            senderId = sender.uid,
            senderName = sender.displayName,
            senderPhotoUrl = sender.photoUrl,
            receiverId = chat.recipientUid,
            receiverName = chat.recipientName,
            receiverEmail = chat.recipientEmail,
            receiverPhotoUrl = chat.recipientPhotoUrl,
            text = "",
            type = "voice",
            audioUrl = audioUrl,
            durationMs = durationMs,
            previewText = "🎤 ${localizedString(R.string.voice_message)}",
            isGroup = chat.isGroup,
            groupId = chat.chatId,
            replyTo = replyTo,
            replyToText = localizedReplyPreview(replyTo),
            directRoomId = chat.chatId,
        ).map { }
    }

    suspend fun sendImageMessage(
        sender: User,
        chat: ChatItem,
        imageUri: Uri,
        caption: String,
        replyTo: Message? = null,
    ): Result<Unit> {
        val imageUrl = try {
            mediaUploader.uploadChatImage(imageUri)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            return Result.failure(error)
        }
        return chatRepository.sendMessage(
            senderId = sender.uid,
            senderName = sender.displayName,
            senderPhotoUrl = sender.photoUrl,
            receiverId = chat.recipientUid,
            receiverName = chat.recipientName,
            receiverEmail = chat.recipientEmail,
            receiverPhotoUrl = chat.recipientPhotoUrl,
            text = caption.trim(),
            type = "image",
            imageUrl = imageUrl,
            previewText = caption.trim().ifBlank { "📷 ${localizedString(R.string.photo_message_description)}" },
            isGroup = chat.isGroup,
            groupId = chat.chatId,
            replyTo = replyTo,
            replyToText = localizedReplyPreview(replyTo),
            directRoomId = chat.chatId,
        ).map { }
    }

    private fun localizedString(resourceId: Int): String = AppLanguage.getString(context, resourceId)

    private fun localizedReplyPreview(message: Message?): String = when {
        message == null -> ""
        message.type == "image" -> message.text.ifBlank { localizedString(R.string.photo_message_description) }
        message.type == "voice" -> localizedString(R.string.voice_message)
        else -> message.text
    }.take(100)

    fun uploadProfilePhoto(userId: String, imageUri: Uri) {
        _profilePhotoUploadState.value = ProfilePhotoUploadUiState.Uploading
        viewModelScope.launch {
            userRepository.uploadProfilePhoto(userId, imageUri)
                .onSuccess { _profilePhotoUploadState.value = ProfilePhotoUploadUiState.Saved }
                .onFailure { error ->
                    _profilePhotoUploadState.value = ProfilePhotoUploadUiState.Error(
                        error.localizedMessage ?: localizedString(R.string.home_profile_photo_upload_failed),
                    )
                }
        }
    }

    fun updateUsername(userId: String, username: String) {
        _usernameUpdateState.value = UsernameUpdateUiState.Saving
        viewModelScope.launch {
            userRepository.updateUsername(userId, username)
                .onSuccess { profile ->
                    _usernameUpdateState.value = UsernameUpdateUiState.Saved(profile.username)
                }
                .onFailure { error ->
                    _usernameUpdateState.value = UsernameUpdateUiState.Error(
                        error.localizedMessage ?: localizedString(R.string.home_username_update_failed),
                    )
                }
        }
    }

    fun updateDisplayName(userId: String, name: String) {
        if (name.isBlank()) {
            _nameUpdateState.value = NameUpdateUiState.Error(localizedString(R.string.home_name_required))
            return
        }
        _nameUpdateState.value = NameUpdateUiState.Saving
        viewModelScope.launch {
            userRepository.updateDisplayName(userId, name)
                .onSuccess { profile ->
                    _nameUpdateState.value = NameUpdateUiState.Saved(profile.displayName)
                }
                .onFailure { error ->
                    _nameUpdateState.value = NameUpdateUiState.Error(
                        error.localizedMessage ?: localizedString(R.string.home_name_update_failed),
                    )
                }
        }
    }
}
