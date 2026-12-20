package com.rpdevelopment.exchat.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.rpdevelopment.exchat.R
import com.rpdevelopment.exchat.data.model.ChatItem
import com.rpdevelopment.exchat.data.model.Contact
import com.rpdevelopment.exchat.data.model.User
import com.rpdevelopment.exchat.data.repository.EmulatorShowcase
import com.rpdevelopment.exchat.ui.auth.LoginBackground
import com.rpdevelopment.exchat.ui.chats.ConversationPage
import com.rpdevelopment.exchat.ui.components.AppLanguageSelector
import com.rpdevelopment.exchat.ui.components.ProfileAvatar
import com.rpdevelopment.exchat.ui.theme.EXChatTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HomeTab(
    val titleRes: Int,
    val icon: ImageVector,
) {
    Chats(R.string.tab_chats, Icons.Default.Email),
    Contacts(R.string.tab_contacts, Icons.Default.Person),
    Settings(R.string.tab_settings, Icons.Default.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomePage(
    modifier: Modifier = Modifier,
    userId: String = "",
    displayName: String = "",
    userEmail: String? = null,
    initialChatId: String = "",
    onLogout: () -> Unit = {},
    viewModel: HomeViewModel? = if (LocalInspectionMode.current) null else hiltViewModel(),
) {
    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.Chats) }
    var activeChat by remember { mutableStateOf<ChatItem?>(null) }
    var chatToDelete by remember { mutableStateOf<ChatItem?>(null) }
    var chatToLeave by remember { mutableStateOf<ChatItem?>(null) }
    var showCreateGroupDialog by rememberSaveable { mutableStateOf(false) }
    var showGroupManagementDialog by rememberSaveable { mutableStateOf(false) }
    var showLeaveGroupDialog by rememberSaveable { mutableStateOf(false) }
    val currentChat = activeChat
    val coroutineScope = rememberCoroutineScope()
    val chatListState by viewModel?.chatListState?.collectAsState()
        ?: remember { mutableStateOf(ChatListUiState.Content(emptyList())) }
    val contactsState by viewModel?.contactsState?.collectAsState()
        ?: remember { mutableStateOf(ContactsUiState.Content(emptyList())) }
    val contactRemovalState by viewModel?.contactRemovalState?.collectAsState()
        ?: remember { mutableStateOf(ContactRemovalUiState.Idle) }
    val lookupState by viewModel?.lookupState?.collectAsState()
        ?: remember { mutableStateOf(ContactLookupUiState.Idle) }
    val profileState by viewModel?.profileState?.collectAsState()
        ?: remember { mutableStateOf(ProfileUiState.Content(null)) }
    val usernameUpdateState by viewModel?.usernameUpdateState?.collectAsState()
        ?: remember { mutableStateOf(UsernameUpdateUiState.Idle) }
    val nameUpdateState by viewModel?.nameUpdateState?.collectAsState()
        ?: remember { mutableStateOf(NameUpdateUiState.Idle) }
    val messagesState by viewModel?.messagesState?.collectAsState()
        ?: remember { mutableStateOf(MessagesUiState.Content(emptyList())) }
    val typingUsers by viewModel?.typingUsers?.collectAsState()
        ?: remember { mutableStateOf(emptyList()) }
    val profilePhotoUploadState by viewModel?.profilePhotoUploadState?.collectAsState()
        ?: remember { mutableStateOf(ProfilePhotoUploadUiState.Idle) }
    val context = LocalContext.current
    val compactNavigation = LocalConfiguration.current.fontScale >= 1.15f
    val snackbarHostState = remember { SnackbarHostState() }
    val openChatLabel = stringResource(R.string.open_chat)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    LaunchedEffect(userId) {
        if ((userId.isBlank()) || (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)) return@LaunchedEffect
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            return@LaunchedEffect
        }
        val preferences = context.getSharedPreferences("notification_permissions", 0)
        if (!preferences.getBoolean("requested", false)) {
            preferences.edit { putBoolean("requested", true) }
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var initialChatOpened by rememberSaveable(userId, initialChatId) { mutableStateOf(false) }
    LaunchedEffect(userId, viewModel) {
        viewModel?.observeUserData(userId)
    }
    LaunchedEffect(userId, initialChatId, chatListState) {
        if (initialChatOpened || initialChatId.isBlank()) return@LaunchedEffect
        val chats = (chatListState as? ChatListUiState.Content)?.chats ?: return@LaunchedEffect
        val target = chats.firstOrNull { it.chatId == initialChatId || it.recipientUid == initialChatId }
        if (target != null) activeChat = target
        initialChatOpened = true
    }
    LaunchedEffect(chatListState, currentChat?.chatId) {
        val latestChat = (chatListState as? ChatListUiState.Content)?.chats
            ?.firstOrNull { it.chatId == currentChat?.chatId }
        if (latestChat != null && latestChat != currentChat) activeChat = latestChat
    }
    LaunchedEffect(userId, currentChat?.chatId, currentChat?.recipientUid, currentChat?.isGroup, viewModel) {
        if (currentChat == null) viewModel?.clearMessages()
        else {
            viewModel?.observeMessages(userId, currentChat)
            viewModel?.observeTypingUsers(userId, currentChat)
        }
    }
    LaunchedEffect(viewModel, currentChat?.chatId, currentChat?.recipientUid) {
        viewModel?.incomingMessageAlerts?.collect { chat ->
            if (chat.chatId != currentChat?.chatId) {
                com.rpdevelopment.exchat.notifications.NotificationHelper.showNotification(
                    context = context,
                    title = chat.recipientName,
                    message = chat.lastMessage,
                    recipientUid = chat.chatId.ifBlank { chat.recipientUid },
                    recipientName = chat.recipientName,
                )
                val result = snackbarHostState.showSnackbar(
                    message = "${chat.recipientName}: ${chat.lastMessage}",
                    actionLabel = openChatLabel,
                    withDismissAction = true,
                )
                if (result == SnackbarResult.ActionPerformed) activeChat = chat
            }
        }
    }
    BackHandler(enabled = currentChat != null) { activeChat = null }

    Box(modifier = modifier.fillMaxSize()) {
        LoginBackground(modifier = Modifier.fillMaxSize())

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    navigationIcon = {
                        if (currentChat != null) {
                            IconButton(onClick = { activeChat = null }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.back_to_chats),
                                )
                            }
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = currentChat?.recipientName ?: stringResource(selectedTab.titleRes),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (currentChat == null && displayName.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.welcome_user, displayName),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    actions = {
                        currentChat?.let { chat ->
                            if (chat.isGroup) {
                                if (!EmulatorShowcase.isShowcaseChat(chat)) {
                                    IconButton(
                                        onClick = {
                                            if (chat.adminUid == userId) showGroupManagementDialog = true
                                            else showLeaveGroupDialog = true
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (chat.adminUid == userId) {
                                                Icons.Default.Settings
                                            } else {
                                                Icons.AutoMirrored.Filled.ExitToApp
                                            },
                                            contentDescription = stringResource(
                                                if (chat.adminUid == userId) R.string.manage_group else R.string.leave_group,
                                            ),
                                        )
                                    }
                                }
                                ChatAvatar(
                                    chat = chat,
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(40.dp),
                                )
                            }
                            if (!chat.isGroup) {
                                ProfileAvatar(
                                    photoUrl = chat.recipientPhotoUrl,
                                    displayName = chat.recipientName,
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(40.dp),
                                )
                            }
                        } ?: run {
                            val userProfile = (profileState as? ProfileUiState.Content)?.profile
                            if (selectedTab == HomeTab.Settings && userProfile != null) {
                                ProfileAvatar(
                                    photoUrl = userProfile.photoUrl,
                                    displayName = displayName,
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .size(36.dp)
                                )
                            }
                        }
                    },
                )
            },
            floatingActionButton = {
                if (currentChat == null && selectedTab == HomeTab.Chats) {
                    FloatingActionButton(onClick = { showCreateGroupDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = stringResource(R.string.create_group),
                        )
                    }
                }
            },
            bottomBar = {
                if (currentChat == null) {
                    NavigationBar(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        HomeTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.titleRes),
                                    )
                                },
                                label = if (compactNavigation) null else {
                                    {
                                        Text(
                                            text = stringResource(tab.titleRes),
                                            fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding(),
            ) {
                AnimatedContent(
                    targetState = currentChat,
                    contentKey = { chat ->
                        chat?.let {
                            if (it.isGroup) "group:${it.chatId}" else "direct:${it.recipientUid.ifBlank { it.chatId }}"
                        }
                    },
                    transitionSpec = {
                        if (targetState != null) {
                            (slideInVertically { height -> height } + fadeIn(animationSpec = tween(300))) togetherWith
                                    (slideOutVertically { height -> -height / 3 } + fadeOut(animationSpec = tween(300)))
                        } else {
                            (slideInVertically { height -> -height / 3 } + fadeIn(animationSpec = tween(300))) togetherWith
                                    (slideOutVertically { height -> height } + fadeOut(animationSpec = tween(300)))
                        }
                    },
                    label = "ConversationTransition",
                ) { targetChat ->
                    if (targetChat != null) {
                        val activeTypingLabel = when {
                            typingUsers.isEmpty() -> null
                            typingUsers.size > 1 -> stringResource(R.string.multiple_people_typing)
                            targetChat.isGroup -> stringResource(
                                R.string.person_is_typing,
                                targetChat.memberNames[typingUsers.first()].orEmpty().ifBlank { stringResource(R.string.someone) },
                            )
                            else -> stringResource(R.string.person_is_typing, targetChat.recipientName)
                        }
                        ConversationPage(
                            currentUserId = userId,
                            currentUserName = (profileState as? ProfileUiState.Content)?.profile?.displayName.orEmpty().ifBlank { displayName },
                            chat = targetChat,
                            messagesState = messagesState,
                            typingLabel = activeTypingLabel,
                            onTyping = { isTyping -> viewModel?.setTyping(userId, targetChat, isTyping) },
                            onSendMessage = { text, replyTo ->
                                val sender = (profileState as? ProfileUiState.Content)?.profile
                                    ?.copy(uid = userId)
                                    ?: User(uid = userId, email = userEmail.orEmpty(), displayName = displayName)
                                viewModel?.sendMessage(sender, targetChat, text, replyTo)
                                    ?: Result.failure(IllegalStateException(context.getString(R.string.message_send_failed)))
                            },
                            onSendVoiceMessage = { audioUri, durationMs, replyTo ->
                                val sender = (profileState as? ProfileUiState.Content)?.profile
                                    ?.copy(uid = userId)
                                    ?: User(uid = userId, email = userEmail.orEmpty(), displayName = displayName)
                                viewModel?.sendVoiceMessage(sender, targetChat, audioUri, durationMs, replyTo)
                                    ?: Result.failure(IllegalStateException(context.getString(R.string.message_send_failed)))
                            },
                            onSendImageMessage = { imageUri, caption, replyTo ->
                                val sender = (profileState as? ProfileUiState.Content)?.profile
                                    ?.copy(uid = userId)
                                    ?: User(uid = userId, email = userEmail.orEmpty(), displayName = displayName)
                                viewModel?.sendImageMessage(sender, targetChat, imageUri, caption, replyTo)
                                    ?: Result.failure(IllegalStateException(context.getString(R.string.message_send_failed)))
                            },
                            onToggleReaction = { messageId, emoji ->
                                coroutineScope.launch {
                                    viewModel?.toggleReaction(userId, targetChat, messageId, emoji)
                                        ?.onFailure { error -> snackbarHostState.showSnackbar(error.localizedMessage ?: context.getString(R.string.home_reaction_failed)) }
                                }
                            },
                        )
                    } else {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                if (targetState.ordinal > initialState.ordinal) {
                                    (slideInHorizontally { width -> width } + fadeIn(animationSpec = tween(250))) togetherWith
                                            (slideOutHorizontally { width -> -width } + fadeOut(animationSpec = tween(250)))
                                } else {
                                    (slideInHorizontally { width -> -width } + fadeIn(animationSpec = tween(250))) togetherWith
                                            (slideOutHorizontally { width -> width } + fadeOut(animationSpec = tween(250)))
                                }
                            },
                            label = "TabTransition",
                        ) { targetTab ->
                            when (targetTab) {
                                HomeTab.Chats -> ChatListContent(
                                    state = chatListState,
                                    onChatClick = { chat -> activeChat = chat },
                                    onChatLongPress = { chat ->
                                        if (!EmulatorShowcase.isShowcaseChat(chat)) {
                                            if (chat.isGroup) {
                                                if (chat.adminUid != userId) chatToLeave = chat
                                            } else {
                                                chatToDelete = chat
                                            }
                                        }
                                    },
                                    onStartNewChat = { selectedTab = HomeTab.Contacts },
                                )
                                HomeTab.Contacts -> ContactsContent(
                                    contactsState = contactsState,
                                    contactRemovalState = contactRemovalState,
                                    lookupState = lookupState,
                                    onSearch = { query -> viewModel?.searchContact(userId, query) },
                                    onClearSearch = { viewModel?.clearContactSearch() },
                                    onAddContact = { user -> viewModel?.addContact(userId, user) },
                                    onRemoveContact = { contact -> viewModel?.removeContact(userId, contact.uid) },
                                    onOpenChat = { contact ->
                                        activeChat = ChatItem(
                                            recipientUid = contact.uid,
                                            recipientName = contact.displayName,
                                            recipientPhotoUrl = contact.photoUrl,
                                        )
                                    },
                                )
                                HomeTab.Settings -> SettingsContent(
                                    displayName = displayName,
                                    userEmail = userEmail,
                                    profileState = profileState,
                                    usernameUpdateState = usernameUpdateState,
                                    nameUpdateState = nameUpdateState,
                                    profilePhotoUploadState = profilePhotoUploadState,
                                    onProfilePhotoSelected = { uri -> viewModel?.uploadProfilePhoto(userId, uri) },
                                    onUsernameUpdate = { username -> viewModel?.updateUsername(userId, username) },
                                    onNameUpdate = { newName -> viewModel?.updateDisplayName(userId, newName) },
                                    onLogout = onLogout,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        val creator = (profileState as? ProfileUiState.Content)?.profile
            ?: User(uid = userId, email = userEmail.orEmpty(), displayName = displayName)
        GroupChatDialog(
            contacts = (contactsState as? ContactsUiState.Content)?.contacts.orEmpty(),
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { name, selectedContacts, groupPhotoUri ->
                viewModel?.createGroupChat(creator, name, selectedContacts, groupPhotoUri)
                    ?: Result.failure(IllegalStateException(context.getString(R.string.home_group_create_failed)))
            },
            onCreated = { chat ->
                showCreateGroupDialog = false
                activeChat = chat
            },
        )
    }

    val managedGroup = currentChat?.takeIf { showGroupManagementDialog && it.isGroup && it.adminUid == userId }
    if (managedGroup != null) {
        GroupManagementDialog(
            chat = managedGroup,
            contacts = (contactsState as? ContactsUiState.Content)?.contacts.orEmpty(),
            onDismiss = { showGroupManagementDialog = false },
            onSave = { name, addContacts, removeUids, groupPhotoUri ->
                val memberResult = viewModel?.updateGroupMembers(userId, managedGroup, addContacts, removeUids)
                    ?: Result.failure(IllegalStateException(context.getString(R.string.home_group_update_failed)))
                if (memberResult.isFailure) {
                    Result.failure(memberResult.exceptionOrNull() ?: IllegalStateException(context.getString(R.string.home_group_update_failed)))
                } else {
                    val renameResult = if (name.trim() != managedGroup.recipientName) {
                        viewModel?.renameGroup(userId, managedGroup, name)
                            ?: Result.failure(IllegalStateException(context.getString(R.string.home_group_update_failed)))
                    } else {
                        Result.success(Unit)
                    }
                    if (renameResult.isFailure) {
                        Result.failure(renameResult.exceptionOrNull() ?: IllegalStateException(context.getString(R.string.home_group_update_failed)))
                    } else {
                        val photoResult = if (groupPhotoUri != null) {
                            viewModel?.updateGroupPhoto(userId, managedGroup, groupPhotoUri)
                                ?: Result.failure(IllegalStateException(context.getString(R.string.home_group_update_failed)))
                        } else {
                            Result.success(managedGroup.groupPhotoUrl)
                        }
                        photoResult.map { groupPhotoUrl ->
                            val nextMembers = (managedGroup.memberIds.filterValues { it } - removeUids).toMutableMap()
                            addContacts.forEach { nextMembers[it.uid] = true }
                            val nextNames = (managedGroup.memberNames - removeUids).toMutableMap()
                            val nextPhotos = (managedGroup.memberPhotoUrls - removeUids).toMutableMap()
                            addContacts.forEach {
                                nextNames[it.uid] = it.displayName
                                nextPhotos[it.uid] = it.photoUrl
                            }
                            managedGroup.copy(
                                recipientName = name.trim(),
                                groupPhotoUrl = groupPhotoUrl,
                                memberIds = nextMembers,
                                memberNames = nextNames,
                                memberPhotoUrls = nextPhotos,
                            )
                        }
                    }
                }
            },
            onSaved = { updatedChat ->
                activeChat = updatedChat
                showGroupManagementDialog = false
            },
        )
    }

    val leavingGroup = chatToLeave ?: currentChat?.takeIf {
        showLeaveGroupDialog && it.isGroup && it.adminUid != userId
    }
    if (leavingGroup != null) {
        LeaveGroupDialog(
            groupName = leavingGroup.recipientName,
            onDismiss = {
                chatToLeave = null
                showLeaveGroupDialog = false
            },
            onLeave = {
                viewModel?.leaveGroup(userId, leavingGroup)
                    ?: Result.failure(IllegalStateException(context.getString(R.string.home_group_leave_failed)))
            },
            onLeft = {
                chatToLeave = null
                showLeaveGroupDialog = false
                if (currentChat?.chatId == leavingGroup.chatId) activeChat = null
            },
        )
    }

    chatToDelete?.let { chat ->
        AlertDialog(
            onDismissRequest = { chatToDelete = null },
            title = { Text(stringResource(R.string.delete_conversation_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.delete_conversation_prompt,
                        chat.recipientName.ifBlank { stringResource(R.string.unknown_user) },
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        chatToDelete = null
                        coroutineScope.launch {
                            val result = viewModel?.deleteConversation(userId, chat)
                                ?: Result.failure(IllegalStateException(context.getString(R.string.home_conversation_delete_failed)))
                            val message = if (result.isSuccess) {
                                context.getString(R.string.conversation_deleted)
                            } else {
                                result.exceptionOrNull()?.localizedMessage
                                    ?: context.getString(R.string.home_conversation_delete_failed)
                            }
                            snackbarHostState.showSnackbar(message)
                        }
                    },
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { chatToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun GroupChatDialog(
    contacts: List<Contact>,
    onDismiss: () -> Unit,
    onCreate: suspend (String, List<Contact>, Uri?) -> Result<ChatItem>,
    onCreated: (ChatItem) -> Unit,
) {
    var groupName by remember { mutableStateOf("") }
    var groupPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val createGroupFailed = stringResource(R.string.home_group_create_failed)
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        groupPhotoUri = it
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(stringResource(R.string.create_group)) },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it.take(40) },
                    label = { Text(stringResource(R.string.group_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(
                        photoUrl = groupPhotoUri?.toString(),
                        displayName = groupName,
                        modifier = Modifier.size(44.dp),
                    )
                    TextButton(onClick = { photoPicker.launch("image/*") }) {
                        Text(stringResource(R.string.choose_group_picture))
                    }
                }
                Text(
                    text = stringResource(R.string.select_group_contacts, selectedIds.size),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
                if (contacts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.empty_contacts_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(contacts, key = Contact::uid) { contact ->
                            ContactCheckboxRow(
                                name = contact.displayName,
                                detail = contact.username.takeIf(String::isNotBlank)?.let { "@$it" }.orEmpty(),
                                photoUrl = contact.photoUrl,
                                checked = contact.uid in selectedIds,
                                enabled = contact.uid in selectedIds || selectedIds.size < 19,
                                onCheckedChange = { checked ->
                                    selectedIds = if (checked) selectedIds + contact.uid else selectedIds - contact.uid
                                },
                            )
                        }
                    }
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && groupName.trim().length >= 2 && selectedIds.isNotEmpty(),
                onClick = {
                    isSaving = true
                    errorMessage = null
                    scope.launch {
                        val selectedContacts = contacts.filter { it.uid in selectedIds }
                        onCreate(groupName, selectedContacts, groupPhotoUri)
                            .onSuccess(onCreated)
                            .onFailure { errorMessage = it.localizedMessage ?: createGroupFailed }
                        isSaving = false
                    }
                },
            ) {
                if (isSaving) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.create_group))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun GroupManagementDialog(
    chat: ChatItem,
    contacts: List<Contact>,
    onDismiss: () -> Unit,
    onSave: suspend (String, List<Contact>, Set<String>, Uri?) -> Result<ChatItem>,
    onSaved: (ChatItem) -> Unit,
) {
    var groupName by remember(chat.chatId) { mutableStateOf(chat.recipientName) }
    var groupPhotoUri by remember(chat.chatId) { mutableStateOf<Uri?>(null) }
    var selectedAddIds by remember(chat.chatId) { mutableStateOf(emptySet<String>()) }
    var selectedRemoveIds by remember(chat.chatId) { mutableStateOf(emptySet<String>()) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val updateGroupFailed = stringResource(R.string.home_group_update_failed)
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        groupPhotoUri = it
    }
    val currentMemberIds = chat.memberIds.filterValues { it }.keys
    val availableContacts = contacts.filter { it.uid !in currentMemberIds }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(stringResource(R.string.manage_group)) },
        text = {
            Column(modifier = Modifier.heightIn(max = 460.dp)) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it.take(40) },
                    label = { Text(stringResource(R.string.group_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(
                        photoUrl = groupPhotoUri?.toString() ?: chat.groupPhotoUrl,
                        displayName = groupName,
                        modifier = Modifier.size(44.dp),
                    )
                    TextButton(onClick = { photoPicker.launch("image/*") }) {
                        Text(stringResource(R.string.choose_group_picture))
                    }
                }
                Text(
                    text = stringResource(R.string.group_members),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                    items(currentMemberIds.toList(), key = { it }) { uid ->
                        val memberName = chat.memberNames[uid].orEmpty().ifBlank { uid }
                        ContactCheckboxRow(
                            name = if (uid == chat.adminUid) "$memberName · ${stringResource(R.string.group_admin)}" else memberName,
                            detail = "",
                            photoUrl = chat.memberPhotoUrls[uid].orEmpty(),
                            checked = uid !in selectedRemoveIds,
                            enabled = uid != chat.adminUid,
                            onCheckedChange = { keep ->
                                selectedRemoveIds = if (keep) selectedRemoveIds - uid else selectedRemoveIds + uid
                            },
                        )
                    }
                }
                if (availableContacts.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.add_group_members),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                        items(availableContacts, key = Contact::uid) { contact ->
                            ContactCheckboxRow(
                                name = contact.displayName,
                                detail = contact.username.takeIf(String::isNotBlank)?.let { "@$it" }.orEmpty(),
                                photoUrl = contact.photoUrl,
                                checked = contact.uid in selectedAddIds,
                                enabled = contact.uid in selectedAddIds ||
                                    currentMemberIds.size - selectedRemoveIds.size + selectedAddIds.size < 20,
                                onCheckedChange = { checked ->
                                    selectedAddIds = if (checked) selectedAddIds + contact.uid else selectedAddIds - contact.uid
                                },
                            )
                        }
                    }
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && groupName.trim().length >= 2,
                onClick = {
                    isSaving = true
                    errorMessage = null
                    scope.launch {
                        val addedContacts = availableContacts.filter { it.uid in selectedAddIds }
                        onSave(groupName, addedContacts, selectedRemoveIds, groupPhotoUri)
                            .onSuccess(onSaved)
                            .onFailure { errorMessage = it.localizedMessage ?: updateGroupFailed }
                        isSaving = false
                    }
                },
            ) {
                if (isSaving) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun LeaveGroupDialog(
    groupName: String,
    onDismiss: () -> Unit,
    onLeave: suspend () -> Result<Unit>,
    onLeft: () -> Unit,
) {
    var isLeaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val leaveFailed = stringResource(R.string.home_group_leave_failed)

    AlertDialog(
        onDismissRequest = { if (!isLeaving) onDismiss() },
        title = { Text(stringResource(R.string.leave_group_title)) },
        text = {
            Column {
                Text(stringResource(R.string.leave_group_prompt, groupName))
                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isLeaving,
                onClick = {
                    isLeaving = true
                    errorMessage = null
                    scope.launch {
                        onLeave()
                            .onSuccess { onLeft() }
                            .onFailure { errorMessage = it.localizedMessage ?: leaveFailed }
                        isLeaving = false
                    }
                },
            ) {
                Text(stringResource(if (isLeaving) R.string.leaving_group else R.string.leave_group))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLeaving) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ContactCheckboxRow(
    name: String,
    detail: String,
    photoUrl: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { onCheckedChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(photoUrl = photoUrl, displayName = name, modifier = Modifier.size(38.dp))
        Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            if (detail.isNotBlank()) {
                Text(detail, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        }
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun ChatListContent(
    state: ChatListUiState,
    onChatClick: (ChatItem) -> Unit,
    onChatLongPress: (ChatItem) -> Unit,
    modifier: Modifier = Modifier,
    onStartNewChat: () -> Unit = {},
) {
    when (state) {
        ChatListUiState.Loading -> Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }

        is ChatListUiState.Error -> Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = state.message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(16.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }

        is ChatListUiState.Content -> {
            if (state.chats.isEmpty()) {
                BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                    val compactEmptyState = maxHeight < 420.dp || LocalConfiguration.current.fontScale >= 1.15f
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (compactEmptyState) 12.dp else 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.size(if (compactEmptyState) 64.dp else 96.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = null,
                                modifier = Modifier.size(if (compactEmptyState) 32.dp else 48.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(if (compactEmptyState) 12.dp else 24.dp))
                    Text(
                        text = stringResource(R.string.empty_chats_title),
                        style = (if (compactEmptyState) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge).copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(if (compactEmptyState) 4.dp else 8.dp))
                    Text(
                        text = stringResource(R.string.empty_chats_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                    Spacer(modifier = Modifier.height(if (compactEmptyState) 12.dp else 24.dp))
                    Button(
                        onClick = onStartNewChat,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(
                            horizontal = if (compactEmptyState) 16.dp else 24.dp,
                            vertical = if (compactEmptyState) 8.dp else 12.dp,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.find_contacts), fontWeight = FontWeight.SemiBold)
                    }
                    }
                }
            } else {
                LazyColumn(
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.chats, key = ChatItem::chatId, contentType = { "chat" }) { chat ->
                        ChatCard(
                            chat = chat,
                            onClick = { onChatClick(chat) },
                            onLongPress = { onChatLongPress(chat) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatCard(chat: ChatItem, onClick: () -> Unit, onLongPress: () -> Unit) {
    val dateFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val formattedTime = remember(chat.timestamp) {
        val now = System.currentTimeMillis()
        val diff = now - chat.timestamp
        if (diff < 24 * 60 * 60 * 1000) {
            dateFormatter.format(Date(chat.timestamp))
        } else {
            SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(chat.timestamp))
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClickLabel = stringResource(if (chat.isGroup) R.string.leave_group else R.string.delete_conversation),
                onLongClick = onLongPress,
            ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChatAvatar(chat = chat, modifier = Modifier.size(54.dp))

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = chat.recipientName.ifBlank { chat.recipientEmail.ifBlank { stringResource(R.string.unknown_user) } },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = chat.lastMessage.ifBlank { stringResource(R.string.no_messages_yet) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (chat.isGroup) {
                    Text(
                        text = stringResource(R.string.group_members_count, chat.memberIds.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatAvatar(chat: ChatItem, modifier: Modifier = Modifier) {
    val photoUrl = if (chat.isGroup) chat.groupPhotoUrl else chat.recipientPhotoUrl
    ProfileAvatar(photoUrl = photoUrl, displayName = chat.recipientName, modifier = modifier)
}

@Composable
private fun ContactsContent(
    contactsState: ContactsUiState,
    contactRemovalState: ContactRemovalUiState,
    lookupState: ContactLookupUiState,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onAddContact: (User) -> Unit,
    onRemoveContact: (Contact) -> Unit,
    onOpenChat: (Contact) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var contactToRemove by remember { mutableStateOf<Contact?>(null) }

    LaunchedEffect(query) {
        val input = query.trim()
        val normalizedInput = input.removePrefix("@")
        if (normalizedInput.length < 2 || normalizedInput.contains('@')) {
            onClearSearch()
            return@LaunchedEffect
        }
        onClearSearch()
        delay(350L)
        onSearch(input)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.find_someone)) },
                    placeholder = { Text(stringResource(R.string.name_or_username)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                    trailingIcon = {
                        IconButton(
                            onClick = { onSearch(query) },
                            enabled = query.isNotBlank() && lookupState != ContactLookupUiState.Searching,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.search),
                            )
                        }
                    },
                )
            }
        }

        if (contactRemovalState is ContactRemovalUiState.Error) {
            Text(
                text = contactRemovalState.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        val savedContactIds = (contactsState as? ContactsUiState.Content)
            ?.contacts
            ?.map(Contact::uid)
            ?.toSet()
            .orEmpty()
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            LookupResult(
                state = lookupState,
                savedContactIds = savedContactIds,
                maxResultsHeight = this.maxHeight * 0.3f,
                onAddContact = onAddContact,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.your_contacts),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(vertical = 8.dp),
        )

        when (contactsState) {
            ContactsUiState.Loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            is ContactsUiState.Error -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(contactsState.message, color = MaterialTheme.colorScheme.error)
            }

            is ContactsUiState.Content -> {
                if (contactsState.contacts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.empty_contacts_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(contactsState.contacts, key = Contact::uid, contentType = { "contact" }) { contact ->
                            ContactCard(
                                contact = contact,
                                isRemoving = (contactRemovalState as? ContactRemovalUiState.Removing)?.uid == contact.uid,
                                onOpenChat = { onOpenChat(contact) },
                                onRemove = { contactToRemove = contact }
                            )
                        }
                    }
                }
            }
        }

        contactToRemove?.let { contact ->
            val isRemoving = (contactRemovalState as? ContactRemovalUiState.Removing)?.uid == contact.uid
            AlertDialog(
                onDismissRequest = { if (!isRemoving) contactToRemove = null },
                title = { Text(stringResource(R.string.remove_contact_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.remove_contact_prompt,
                            contact.displayName.ifBlank { stringResource(R.string.this_person) },
                        ),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onRemoveContact(contact)
                            contactToRemove = null
                        },
                        enabled = !isRemoving,
                    ) {
                        Text(stringResource(if (isRemoving) R.string.removing else R.string.remove))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { contactToRemove = null },
                        enabled = !isRemoving,
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }
    }
}

@Composable
private fun ContactCard(
    contact: Contact,
    isRemoving: Boolean,
    onOpenChat: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenChat),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileAvatar(
                photoUrl = contact.photoUrl,
                displayName = contact.displayName,
                modifier = Modifier.size(48.dp),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.displayName.ifBlank { stringResource(R.string.user) },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = contact.username.takeIf(String::isNotBlank)?.let { "@$it" } ?: contact.uid,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isRemoving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.remove_contact_description),
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LookupResult(
    state: ContactLookupUiState,
    savedContactIds: Set<String>,
    maxResultsHeight: Dp,
    onAddContact: (User) -> Unit,
) {
    when (state) {
        ContactLookupUiState.Idle -> Unit
        ContactLookupUiState.Searching -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.searching), modifier = Modifier.padding(start = 12.dp))
        }

        ContactLookupUiState.NotFound -> Text(
            stringResource(R.string.no_matches),
            modifier = Modifier.padding(vertical = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        is ContactLookupUiState.Error -> Text(
            state.message,
            modifier = Modifier.padding(vertical = 12.dp),
            color = MaterialTheme.colorScheme.error,
        )

        is ContactLookupUiState.Results -> LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxResultsHeight),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.users, key = { it.user.uid }, contentType = { "contact_result" }) { result ->
                val user = result.user
                val alreadyAdded = user.uid in savedContactIds
                ContactResultCard(
                    user = user,
                    detailText = result.usernameDistance?.takeIf { it > 0 }
                        ?.let { stringResource(R.string.closest_username, user.username) },
                    buttonLabel = stringResource(if (alreadyAdded) R.string.added else R.string.add_contact),
                    onClick = { onAddContact(user) },
                    enabled = !alreadyAdded,
                )
            }
        }

        is ContactLookupUiState.Added -> ContactResultCard(
            user = state.user,
            buttonLabel = stringResource(R.string.added),
            onClick = {},
            enabled = false,
        )
    }
}

@Composable
private fun ContactResultCard(
    user: User,
    detailText: String? = null,
    buttonLabel: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(
                photoUrl = user.photoUrl,
                displayName = user.displayName,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.displayName.ifBlank { stringResource(R.string.user) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detailText
                        ?: user.username.takeIf(String::isNotBlank)?.let { "@$it" } ?: user.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onClick,
                enabled = enabled,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(buttonLabel)
            }
        }
    }
}

@Composable
private fun SettingsContent(
    displayName: String,
    userEmail: String?,
    profileState: ProfileUiState,
    usernameUpdateState: UsernameUpdateUiState,
    nameUpdateState: NameUpdateUiState,
    profilePhotoUploadState: ProfilePhotoUploadUiState,
    onProfilePhotoSelected: (Uri) -> Unit,
    onUsernameUpdate: (String) -> Unit,
    onNameUpdate: (String) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = (profileState as? ProfileUiState.Content)?.profile
    val activeDisplayName = profile?.displayName.orEmpty().ifBlank { displayName }
    val currentUsername = profile?.username.orEmpty()

    var nameInput by rememberSaveable(activeDisplayName) { mutableStateOf(activeDisplayName) }
    var usernameInput by rememberSaveable(currentUsername) { mutableStateOf(currentUsername) }

    val lastChangedAt = profile?.usernameChangedAt ?: 0L
    val nextChangeAt = lastChangedAt + 7L * 24 * 60 * 60 * 1000
    val isCoolingDown = lastChangedAt > 0L && System.currentTimeMillis() < nextChangeAt

    val isSavingName = nameUpdateState == NameUpdateUiState.Saving
    val isSavingUsername = usernameUpdateState == UsernameUpdateUiState.Saving
    val isUploadingPhoto = profilePhotoUploadState == ProfilePhotoUploadUiState.Uploading

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(onProfilePhotoSelected)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        AppLanguageSelector(modifier = Modifier.align(Alignment.End))
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.profile_information),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(
                        photoUrl = profile?.photoUrl,
                        displayName = activeDisplayName,
                        modifier = Modifier.size(72.dp),
                    )
                    Spacer(modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeDisplayName.ifBlank { stringResource(R.string.user) },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = userEmail ?: stringResource(R.string.no_email),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { photoPicker.launch("image/*") },
                    enabled = !isUploadingPhoto,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isUploadingPhoto) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.choose_profile_picture))
                }
                when (profilePhotoUploadState) {
                    ProfilePhotoUploadUiState.Saved -> Text(
                        stringResource(R.string.profile_picture_updated),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    is ProfilePhotoUploadUiState.Error -> Text(
                        profilePhotoUploadState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    else -> Unit
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.account_settings),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(12.dp))

                // Display Name Section
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.display_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { onNameUpdate(nameInput.trim()) },
                    enabled = !isSavingName && nameInput.isNotBlank() && nameInput.trim() != activeDisplayName,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isSavingName) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.save_display_name))
                    }
                }

                when (nameUpdateState) {
                    is NameUpdateUiState.Error -> Text(
                        nameUpdateState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                    is NameUpdateUiState.Saved -> Text(
                        stringResource(R.string.name_saved_as, nameUpdateState.displayName),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                    else -> Unit
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))

                // Username Section
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { usernameInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.username)) },
                    prefix = { Text("@") },
                    supportingText = { Text(stringResource(R.string.username_requirements)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                if (isCoolingDown && usernameInput.trim().removePrefix("@").lowercase() != currentUsername.lowercase()) {
                    Text(
                        text = stringResource(
                            R.string.username_change_after,
                            SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(nextChangeAt)),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
                when (usernameUpdateState) {
                    is UsernameUpdateUiState.Error -> Text(
                        usernameUpdateState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    )

                    is UsernameUpdateUiState.Saved -> Text(
                        stringResource(R.string.username_saved_as, usernameUpdateState.username),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    )

                    else -> Unit
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { onUsernameUpdate(usernameInput.trim().removePrefix("@")) },
                    enabled = !isSavingUsername && usernameInput.isNotBlank() &&
                            (!isCoolingDown || usernameInput.trim().removePrefix("@").lowercase() == currentUsername.lowercase()),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isSavingUsername) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.save_username))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onLogout,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            ),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                contentDescription = null,
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(text = stringResource(R.string.log_out), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePagePreview() {
    EXChatTheme {
        HomePage(userId = "123", displayName = "John Doe", userEmail = "john@example.com")
    }
}