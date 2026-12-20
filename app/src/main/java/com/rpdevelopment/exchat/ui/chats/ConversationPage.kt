package com.rpdevelopment.exchat.ui.chats

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.net.Uri
import android.util.Log
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.rpdevelopment.exchat.R
import com.rpdevelopment.exchat.data.model.ChatItem
import com.rpdevelopment.exchat.data.model.Message
import com.rpdevelopment.exchat.ui.components.ProfileAvatar
import com.rpdevelopment.exchat.ui.home.MessagesUiState
import com.rpdevelopment.exchat.ui.theme.EXChatTheme
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ConversationPage(
    currentUserId: String,
    currentUserName: String,
    chat: ChatItem,
    messagesState: MessagesUiState,
    typingLabel: String?,
    onTyping: (Boolean) -> Unit,
    onSendMessage: suspend (String, Message?) -> Result<Unit>,
    onSendVoiceMessage: suspend (Uri, Long, Message?) -> Result<Unit>,
    onSendImageMessage: suspend (Uri, String, Message?) -> Result<Unit>,
    onToggleReaction: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val emojiPickerDescription = stringResource(R.string.toggle_emoji_picker)
    var draft by remember { mutableStateOf(TextFieldValue()) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val messages = (messagesState as? MessagesUiState.Content)?.messages.orEmpty()
    var hasPositionedAtLatest by remember(chat.chatId, chat.recipientUid) { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableStateOf(0L) }
    var recordedDurationMs by remember { mutableStateOf(0L) }
    var recordedFile by remember { mutableStateOf<File?>(null) }
    var voiceSending by remember { mutableStateOf(false) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var replyingTo by remember(chat.chatId, chat.recipientUid) { mutableStateOf<Message?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingStartedAt by remember { mutableStateOf(0L) }

    fun stopRecording() {
        val activeRecorder = recorder ?: return
        val file = recordedFile
        val elapsed = SystemClock.elapsedRealtime() - recordingStartedAt
        var stoppedSuccessfully = false
        try {
            if (elapsed < 500L) {
                try {
                    Thread.sleep((500L - elapsed).coerceAtLeast(10L))
                } catch (_: InterruptedException) {
                }
            }
            activeRecorder.stop()
            stoppedSuccessfully = true
            recordedDurationMs = (SystemClock.elapsedRealtime() - recordingStartedAt).coerceAtLeast(1L)
        } catch (error: RuntimeException) {
            Log.e("ConversationPage", "Could not stop voice recording", error)
            sendError = context.getString(R.string.voice_recording_failed)
        } finally {
            try {
                activeRecorder.release()
            } catch (_: Exception) {
            }
            recorder = null
            isRecording = false
        }
        if (!stoppedSuccessfully || file == null || file.length() == 0L) {
            file?.delete()
            recordedFile = null
        }
    }

    fun startRecording() {
        val file = File(context.cacheDir, "voice-${System.currentTimeMillis()}.m4a")
        val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        try {
            newRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            newRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            newRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            newRecorder.setAudioEncodingBitRate(96_000)
            newRecorder.setAudioSamplingRate(44_100)
            newRecorder.setMaxDuration(MAX_VOICE_RECORDING_MS)
            newRecorder.setOutputFile(file.absolutePath)
            newRecorder.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) stopRecording()
            }
            newRecorder.prepare()
            newRecorder.start()
            recordedFile = file
            recordingStartedAt = SystemClock.elapsedRealtime()
            recordingElapsedMs = 0L
            sendError = null
            recorder = newRecorder
            isRecording = true
        } catch (error: Exception) {
            Log.e("ConversationPage", "Could not start voice recording", error)
            newRecorder.release()
            file.delete()
            sendError = context.getString(R.string.voice_recording_failed)
        }
    }

    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRecording()
        else sendError = context.getString(R.string.microphone_permission_required)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            sendError = null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            recorder?.runCatching { stop() }
            recorder?.release()
            recordedFile?.delete()
            onTyping(false)
        }
    }
    LaunchedEffect(draft.text, chat.chatId, chat.recipientUid) {
        if (draft.text.isBlank()) {
            onTyping(false)
            return@LaunchedEffect
        }
        delay(400L)
        onTyping(true)
        delay(1_800L)
        onTyping(false)
    }
    LaunchedEffect(isRecording) {
        while (isRecording) {
            recordingElapsedMs = SystemClock.elapsedRealtime() - recordingStartedAt
            delay(250)
        }
    }
    val todayLabel = stringResource(R.string.conversation_today)
    val yesterdayLabel = stringResource(R.string.conversation_yesterday)
    val conversationItems = remember(messages, todayLabel, yesterdayLabel) {
        val chronologicalMessages = messages.sortedWith(
            compareBy<Message> { it.timestamp }.thenBy { it.messageId },
        )
        val rows = mutableListOf<ConversationListItem>()
        chronologicalMessages.forEachIndexed { index, message ->
            val olderMessage = chronologicalMessages.getOrNull(index - 1)
            val newerMessage = chronologicalMessages.getOrNull(index + 1)
            val dayKey = conversationDayKey(message.timestamp)
            if (olderMessage == null || conversationDayKey(olderMessage.timestamp) != dayKey) {
                rows += ConversationListItem.DateDivider(
                    dayKey = dayKey,
                    label = formatConversationDate(message.timestamp, todayLabel, yesterdayLabel),
                )
            }
            rows += ConversationListItem.MessageRow(
                message = message,
                showTimestamp = newerMessage?.let { !isSameMessageGroup(message, it) } ?: true,
                sameSenderAsOlder = olderMessage?.let { isSameMessageGroup(message, it) } ?: false,
                sameSenderAsNewer = newerMessage?.let { isSameMessageGroup(message, it) } ?: false,
            )
        }
        rows
    }
    val messageTimeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val sendDraft = {
        val messageText = draft.text.trim()
        if (messageText.isNotEmpty() && !sending) {
            sending = true
            sendError = null
            scope.launch {
                val result = onSendMessage(messageText, replyingTo)
                result.onSuccess {
                    draft = TextFieldValue()
                    replyingTo = null
                }
                result.onFailure { error ->
                    sendError = error.localizedMessage ?: context.getString(R.string.message_send_failed)
                }
                sending = false
            }
        }
    }
    val sendSelectedImage = {
        val imageUri = selectedImageUri
        if (imageUri != null && !sending) {
            sending = true
            sendError = null
            scope.launch {
                val result = onSendImageMessage(imageUri, draft.text.trim(), replyingTo)
                result.onSuccess {
                    selectedImageUri = null
                    draft = TextFieldValue()
                    replyingTo = null
                }.onFailure { error ->
                    sendError = error.localizedMessage ?: context.getString(R.string.message_send_failed)
                }
                sending = false
            }
        }
    }
    val sendVoiceRecording = {
        val file = recordedFile
        if (file != null && !voiceSending) {
            voiceSending = true
            sendError = null
            scope.launch {
                val result = onSendVoiceMessage(Uri.fromFile(file), recordedDurationMs, replyingTo)
                result.onSuccess {
                    file.delete()
                    recordedFile = null
                    recordedDurationMs = 0L
                    replyingTo = null
                }.onFailure { error ->
                    sendError = error.localizedMessage ?: context.getString(R.string.message_send_failed)
                }
                voiceSending = false
            }
        }
    }

    LaunchedEffect(chat.chatId, chat.recipientUid, messages.size) {
        if (messages.isNotEmpty()) {
            if (!hasPositionedAtLatest) {
                listState.scrollToItem(conversationItems.lastIndex)
                hasPositionedAtLatest = true
            } else {
                val layoutInfo = listState.layoutInfo
                val lastVisibleItemIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                val nearBottomIndex = (layoutInfo.totalItemsCount - 3).coerceAtLeast(0)
                if (lastVisibleItemIndex >= nearBottomIndex) {
                    listState.animateScrollToItem(conversationItems.lastIndex)
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        when (messagesState) {
            MessagesUiState.Loading -> Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            is MessagesUiState.Error -> Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = messagesState.message,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }

            is MessagesUiState.Content -> LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                state = listState,
                reverseLayout = false,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                if (messages.isEmpty()) {
                    item(contentType = "empty_message") {
                        Text(
                            text = stringResource(R.string.first_message_hint),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    items(
                        items = conversationItems,
                        key = { item -> item.key },
                        contentType = { item -> item.contentType },
                    ) { item ->
                        when (item) {
                            is ConversationListItem.MessageRow -> MessageBubble(
                                message = item.message,
                                isMine = item.message.senderId == currentUserId,
                                timeFormatter = messageTimeFormatter,
                                showTimestamp = item.showTimestamp,
                                sameSenderAsOlder = item.sameSenderAsOlder,
                                sameSenderAsNewer = item.sameSenderAsNewer,
                                currentUserId = currentUserId,
                                senderName = if (item.message.senderId == currentUserId) currentUserName
                                    else chat.memberNames[item.message.senderId].orEmpty().ifBlank { chat.recipientName },
                                senderPhotoUrl = chat.memberPhotoUrls[item.message.senderId].orEmpty(),
                                replySenderName = when {
                                    item.message.replyToSenderId == currentUserId -> stringResource(R.string.you)
                                    chat.memberNames[item.message.replyToSenderId].isNullOrBlank() -> chat.recipientName
                                    else -> chat.memberNames[item.message.replyToSenderId].orEmpty()
                                },
                                isGroup = chat.isGroup,
                                isSeen = if (chat.isGroup) {
                                    item.message.readBy.keys.count { it in chat.memberIds && it != item.message.senderId } >=
                                        (chat.memberIds.size - 1).coerceAtLeast(1)
                                } else {
                                    item.message.readBy.containsKey(chat.recipientUid)
                                },
                                onReply = { replyingTo = item.message },
                                onToggleReaction = { emoji -> onToggleReaction(item.message.messageId, emoji) },
                            )
                            is ConversationListItem.DateDivider -> ConversationDateDivider(item.label)
                        }
                    }
                }
            }
        }

        if (!typingLabel.isNullOrBlank()) {
            Text(
                text = typingLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }

        AnimatedVisibility(
            visible = sendError != null,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically(),
        ) {
            sendError?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }

        if (showEmojiPicker) {
            EmojiPicker(
                onEmojiSelected = { emoji ->
                    val start = draft.selection.start
                    val end = draft.selection.end
                    draft = draft.copy(
                        text = draft.text.replaceRange(start, end, emoji),
                        selection = TextRange(start + emoji.length),
                    )
                },
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
        ) {
            Column {
                replyingTo?.let { reply ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                modifier = Modifier.width(3.dp).heightIn(min = 34.dp),
                                shape = RoundedCornerShape(2.dp),
                                color = MaterialTheme.colorScheme.primary,
                            ) {}
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.replying_to,
                                        if (reply.senderId == currentUserId) currentUserName
                                        else chat.memberNames[reply.senderId].orEmpty().ifBlank { chat.recipientName },
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = reply.text.ifBlank {
                                        when (reply.type) {
                                            "image" -> "📷 ${stringResource(R.string.photo_message_description)}"
                                            "voice" -> "🎤 ${stringResource(R.string.voice_message)}"
                                            else -> ""
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { replyingTo = null }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                            }
                        }
                    }
                }
                selectedImageUri?.let { imageUri ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = null,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Text(
                            text = stringResource(R.string.selected_photo),
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(
                            onClick = { selectedImageUri = null },
                            enabled = !sending,
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.remove_selected_photo),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                when {
                    isRecording -> {
                        Text(
                            text = stringResource(R.string.voice_recording, formatVoiceDuration(recordingElapsedMs)),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        IconButton(onClick = { stopRecording() }) {
                            Text("■", fontSize = 20.sp, modifier = Modifier.semantics { contentDescription = context.getString(R.string.stop_recording) })
                        }
                    }
                    recordedFile != null -> {
                        Text(
                            text = stringResource(R.string.voice_message_ready, formatVoiceDuration(recordedDurationMs)),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        IconButton(
                            onClick = {
                                recordedFile?.delete()
                                recordedFile = null
                                recordedDurationMs = 0L
                            },
                            enabled = !voiceSending,
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.discard_voice_message))
                        }
                        Button(
                            enabled = !voiceSending,
                            onClick = { sendVoiceRecording() },
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            shape = RoundedCornerShape(20.dp),
                        ) {
                            if (voiceSending) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text(stringResource(R.string.send))
                        }
                    }
                    else -> {
                        IconButton(
                            onClick = { showEmojiPicker = !showEmojiPicker },
                            modifier = Modifier.semantics { contentDescription = emojiPickerDescription },
                        ) {
                            Text("😊", fontSize = 22.sp)
                        }
                        IconButton(
                            onClick = { photoPicker.launch("image/*") },
                            enabled = !sending,
                        ) {
                            Text(
                                text = "📷",
                                fontSize = 22.sp,
                                modifier = Modifier.semantics {
                                    contentDescription = context.getString(R.string.attach_photo)
                                },
                            )
                        }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.message_placeholder)) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions { sendDraft() },
                            maxLines = 4,
                            shape = RoundedCornerShape(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (draft.text.isBlank() && selectedImageUri == null) {
                            IconButton(
                                onClick = {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                        startRecording()
                                    } else {
                                        microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = context.getString(R.string.record_voice_message)
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_microphone),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            Button(
                                enabled = !sending,
                                onClick = {
                                    if (selectedImageUri != null) sendSelectedImage() else sendDraft()
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                shape = RoundedCornerShape(20.dp),
                            ) {
                                if (sending) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Text(stringResource(R.string.send))
                            }
                        }
                    }
                }
            }
        }
    }
}
}

private sealed class ConversationListItem {
    abstract val key: String
    abstract val contentType: String

    data class MessageRow(
        val message: Message,
        val showTimestamp: Boolean,
        val sameSenderAsOlder: Boolean,
        val sameSenderAsNewer: Boolean,
    ) : ConversationListItem() {
        override val key: String = "message-${message.messageId}"
        override val contentType: String = "message"
    }

    data class DateDivider(val dayKey: Int, val label: String) : ConversationListItem() {
        override val key: String = "day-$dayKey"
        override val contentType: String = "date_divider"
    }
}

private fun conversationDayKey(timestamp: Long): Int {
    val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
    return calendar.get(Calendar.YEAR) * 1_000 + calendar.get(Calendar.DAY_OF_YEAR)
}

private const val MESSAGE_GROUP_MAX_GAP_MS = 5 * 60 * 1_000L

private fun isSameMessageGroup(first: Message, second: Message): Boolean =
    first.senderId == second.senderId &&
        conversationDayKey(first.timestamp) == conversationDayKey(second.timestamp) &&
        kotlin.math.abs(first.timestamp - second.timestamp) <= MESSAGE_GROUP_MAX_GAP_MS

private fun formatConversationDate(timestamp: Long, todayLabel: String, yesterdayLabel: String): String {
    val messageDay = conversationDayKey(timestamp)
    val today = Calendar.getInstance()
    if (messageDay == conversationDayKey(today.timeInMillis)) return todayLabel
    today.add(Calendar.DAY_OF_YEAR, -1)
    if (messageDay == conversationDayKey(today.timeInMillis)) return yesterdayLabel
    return SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
}

@Composable
private fun ConversationDateDivider(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val MESSAGE_REACTION_EMOJIS = listOf("❤️", "👍", "😂", "😮", "😢", "🔥")

private val CHAT_EMOJIS = listOf(
    "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🙂",
    "😉", "😊", "😍", "🥰", "😎", "🤔", "😢", "😭",
    "😡", "👍", "👎", "👏", "🙌", "🙏", "❤️", "💕",
    "🔥", "🎉", "✅", "💯", "😴", "🤗", "😘", "🥳",
)

@Composable
private fun EmojiPicker(onEmojiSelected: (String) -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CHAT_EMOJIS.forEach { emoji ->
                IconButton(
                    onClick = { onEmojiSelected(emoji) },
                    modifier = Modifier.size(40.dp),
                ) {
                    Text(emoji, fontSize = 22.sp)
                }
            }
        }
    }

}

private const val MAX_VOICE_RECORDING_MS = 120_000
private fun formatVoiceDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1_000L).coerceAtLeast(0L)
    return String.format(Locale.getDefault(), "%d:%02d", totalSeconds / 60L, totalSeconds % 60L)
}

@Composable
private fun VoiceMessagePlayer(audioUrl: String, durationMs: Long) {
    if (LocalInspectionMode.current) {
        VoiceMessagePlayerPreview(durationMs)
        return
    }
    val context = LocalContext.current
    val player = remember(audioUrl) { ExoPlayer.Builder(context.applicationContext).build() }
    var isPrepared by remember(audioUrl) { mutableStateOf(false) }
    var isPreparing by remember(audioUrl) { mutableStateOf(false) }
    var isPlaying by remember(audioUrl) { mutableStateOf(false) }
    var hasPlaybackError by remember(audioUrl) { mutableStateOf(false) }
    var playbackPositionMs by remember(audioUrl) { mutableStateOf(0L) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isPreparing = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    isPrepared = true
                } else if (playbackState == Player.STATE_ENDED) {
                    player.seekTo(0)
                    playbackPositionMs = 0L
                    isPlaying = false
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("ConversationPage", "Voice playback failed", error)
                isPrepared = false
                isPreparing = false
                isPlaying = false
                hasPlaybackError = true
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            playbackPositionMs = player.currentPosition
            delay(80L)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (!isPreparing && audioUrl.isNotBlank()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    )
                    .clickable(
                        enabled = !isPreparing && audioUrl.isNotBlank(),
                        onClick = {
                            try {
                                when {
                                    isPlaying -> {
                                        player.pause()
                                    }
                                    isPrepared && player.playbackState == Player.STATE_READY -> {
                                        player.play()
                                    }
                                    else -> {
                                        hasPlaybackError = false
                                        isPrepared = false
                                        isPreparing = true
                                        player.setMediaItem(MediaItem.fromUri(Uri.parse(audioUrl)))
                                        player.prepare()
                                        player.play()
                                    }
                                }
                            } catch (error: Exception) {
                                Log.e("ConversationPage", "Could not start voice playback", error)
                                isPrepared = false
                                isPreparing = false
                                hasPlaybackError = true
                            }
                        },
                    )
                    .semantics {
                        contentDescription = if (isPlaying) context.getString(R.string.pause_voice_message)
                        else context.getString(R.string.play_voice_message)
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isPreparing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    if (isPlaying) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(3.dp).heightIn(min = 12.dp).background(MaterialTheme.colorScheme.onPrimary, RoundedCornerShape(2.dp)))
                            Box(Modifier.width(3.dp).heightIn(min = 12.dp).background(MaterialTheme.colorScheme.onPrimary, RoundedCornerShape(2.dp)))
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier
                                .size(22.dp)
                                .padding(start = 2.dp),
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val playerDuration = player.duration
                val totalDuration = when {
                    durationMs > 0 -> durationMs
                    isPrepared && playerDuration != C.TIME_UNSET -> playerDuration
                    else -> 0L
                }
                val progress = if (totalDuration > 0) {
                    (playbackPositionMs.toFloat() / totalDuration).coerceIn(0f, 1f)
                } else {
                    0f
                }
                VoiceWaveform(progress = progress, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = formatVoiceDuration(playbackPositionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (isPreparing) stringResource(R.string.voice_loading)
                        else formatVoiceDuration(totalDuration),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (hasPlaybackError) {
            Text(
                text = stringResource(R.string.voice_playback_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun VoiceMessagePlayerPreview(durationMs: Long) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier
                    .size(22.dp)
                    .padding(start = 2.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            VoiceWaveform(progress = 0.38f, modifier = Modifier.fillMaxWidth())
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("0:06", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatVoiceDuration(durationMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun VoiceWaveform(progress: Float, modifier: Modifier = Modifier) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val barHeights = remember {
        listOf(
            0.28f, 0.52f, 0.38f, 0.72f, 0.48f, 0.9f, 0.56f, 0.34f, 0.66f, 0.82f,
            0.44f, 0.6f, 0.96f, 0.5f, 0.3f, 0.72f, 0.88f, 0.42f, 0.62f, 0.34f,
            0.78f, 0.98f, 0.52f, 0.38f, 0.68f, 0.86f, 0.46f, 0.72f, 0.32f, 0.58f,
            0.9f, 0.5f, 0.3f, 0.66f, 0.42f, 0.78f,
        )
    }
    Canvas(modifier = modifier.heightIn(min = 26.dp, max = 26.dp)) {
        val gap = 2.dp.toPx()
        val barWidth = ((size.width - gap * (barHeights.size - 1)) / barHeights.size).coerceAtLeast(1.dp.toPx())
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        barHeights.forEachIndexed { index, heightRatio ->
            val barHeight = size.height * heightRatio
            drawRoundRect(
                color = if ((index + 0.5f) / barHeights.size <= progress) activeColor else inactiveColor,
                topLeft = Offset(index * (barWidth + gap), (size.height - barHeight) / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun MessageBubble(
    message: Message,
    isMine: Boolean,
    timeFormatter: SimpleDateFormat,
    showTimestamp: Boolean,
    sameSenderAsOlder: Boolean,
    sameSenderAsNewer: Boolean,
    currentUserId: String,
    senderName: String,
    senderPhotoUrl: String,
    replySenderName: String,
    isGroup: Boolean,
    isSeen: Boolean,
    onReply: () -> Unit,
    onToggleReaction: (String) -> Unit,
) {
    var showFullPhoto by remember(message.messageId) { mutableStateOf(false) }
    var showMessageActions by remember(message.messageId) { mutableStateOf(false) }
    val actionDescription = stringResource(R.string.message_actions)
    val bubbleShape = RoundedCornerShape(
        topStart = if (sameSenderAsOlder) 8.dp else 20.dp,
        topEnd = if (sameSenderAsOlder) 8.dp else 20.dp,
        bottomStart = if (sameSenderAsNewer) 8.dp else if (isMine) 20.dp else 5.dp,
        bottomEnd = if (sameSenderAsNewer) 8.dp else if (isMine) 5.dp else 20.dp,
    )
    val groupSpacing = if (sameSenderAsOlder || sameSenderAsNewer) 1.dp else 6.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = groupSpacing),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (isGroup && !isMine && !sameSenderAsOlder) {
            ProfileAvatar(
                photoUrl = senderPhotoUrl,
                displayName = senderName,
                modifier = Modifier.padding(end = 8.dp).size(30.dp),
            )
        }
        Box {
            Surface(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClickLabel = actionDescription,
                        onLongClick = { showMessageActions = true },
                    ),
                shape = bubbleShape,
                color = if (isMine) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                shadowElevation = 1.dp,
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                    if (isGroup && !isMine) {
                        Text(
                            text = senderName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    if (message.replyToMessageId.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    modifier = Modifier.width(3.dp).heightIn(min = 30.dp),
                                    shape = RoundedCornerShape(2.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                ) {}
                                Column {
                                    Text(
                                        text = replySenderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = message.replyToText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    when (message.type) {
                        "voice" -> VoiceMessagePlayer(
                            audioUrl = message.audioUrl,
                            durationMs = message.durationMs,
                        )
                        "image" -> {
                            if (message.imageUrl.isBlank()) {
                                Text(
                                    text = stringResource(R.string.photo_unavailable),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            } else {
                                AsyncImage(
                                    model = message.imageUrl,
                                    contentDescription = stringResource(R.string.photo_message_description),
                                    modifier = Modifier
                                        .widthIn(max = 280.dp)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { showFullPhoto = true },
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            if (message.text.isNotBlank()) {
                                Text(
                                    text = message.text,
                                    modifier = Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                        else -> Text(text = message.text, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (message.reactions.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.Start),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            message.reactions.values.groupingBy { it }.eachCount().forEach { (emoji, count) ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (message.reactions[currentUserId] == emoji) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                                    },
                                    modifier = Modifier.clickable { onToggleReaction(emoji) },
                                ) {
                                    Text(
                                        text = "$emoji  $count",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                    if (showTimestamp) {
                        Spacer(modifier = Modifier.size(3.dp))
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = timeFormatter.format(Date(message.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (isMine && isSeen) {
                                Text(
                                    text = stringResource(R.string.seen),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 5.dp),
                                )
                            }
                        }
                    }
                    if (showFullPhoto && message.type == "image" && message.imageUrl.isNotBlank()) {
                        Dialog(onDismissRequest = { showFullPhoto = false }) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                Box {
                                    AsyncImage(
                                        model = message.imageUrl,
                                        contentDescription = stringResource(R.string.photo_message_description),
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 600.dp),
                                        contentScale = ContentScale.Fit,
                                    )
                                    IconButton(
                                        onClick = { showFullPhoto = false },
                                        modifier = Modifier.align(Alignment.TopEnd),
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = stringResource(R.string.close_photo),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            DropdownMenu(
                expanded = showMessageActions,
                onDismissRequest = { showMessageActions = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.reply)) },
                    onClick = {
                        showMessageActions = false
                        onReply()
                    },
                )
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MESSAGE_REACTION_EMOJIS.forEach { emoji ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (message.reactions[currentUserId] == emoji) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            modifier = Modifier.clickable {
                                showMessageActions = false
                                onToggleReaction(emoji)
                            },
                        ) {
                            Text(emoji, modifier = Modifier.padding(6.dp), fontSize = 18.sp)
                        }
                    }
                }
            }
        }
        if (isGroup && isMine && !sameSenderAsOlder) {
            ProfileAvatar(
                photoUrl = senderPhotoUrl,
                displayName = senderName,
                modifier = Modifier.padding(start = 8.dp).size(30.dp),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun ConversationPagePreview() {
    val now = System.currentTimeMillis()
    val chat = ChatItem(
        chatId = "preview-room",
        recipientUid = "alex",
        recipientName = "Alex Rivera",
    )
    EXChatTheme {
        ConversationPage(
            currentUserId = "me",
            currentUserName = "Taylor",
            chat = chat,
            messagesState = MessagesUiState.Content(
                listOf(
                    Message(
                        messageId = "incoming-1",
                        senderId = "alex",
                        receiverId = "me",
                        text = "Hey! Are we still meeting for coffee later?",
                        timestamp = now - 180_000,
                    ),
                    Message(
                        messageId = "outgoing-1",
                        senderId = "me",
                        receiverId = "alex",
                        text = "Yep, see you at 4!",
                        timestamp = now - 120_000,
                        replyToMessageId = "incoming-1",
                        replyToSenderId = "alex",
                        replyToText = "Hey! Are we still meeting for coffee later?",
                        readBy = mapOf("alex" to now - 110_000),
                    ),
                    Message(
                        messageId = "incoming-voice",
                        senderId = "alex",
                        receiverId = "me",
                        type = "voice",
                        audioUrl = "https://res.cloudinary.com/demo/video/upload/sample.m4a",
                        durationMs = 18_000,
                        timestamp = now - 60_000,
                        reactions = mapOf("me" to "❤️"),
                    ),
                ),
            ),
            typingLabel = null,
            onTyping = {},
            onSendMessage = { _, _ -> Result.success(Unit) },
            onSendVoiceMessage = { _, _, _ -> Result.success(Unit) },
            onSendImageMessage = { _, _, _ -> Result.success(Unit) },
            onToggleReaction = { _, _ -> },
        )
    }
}
