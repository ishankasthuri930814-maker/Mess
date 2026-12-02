package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.data.AppUser
import com.example.data.PrivateChatMessage
import com.example.data.PrivateChatThreadSummary
import com.example.data.StationChatMessage
import com.example.ui.theme.BadgeGoldBright
import com.example.ui.theme.DutyActiveGreen
import com.example.ui.theme.PoliceNavyDark
import com.example.ui.theme.PoliceNavyPrimary
import com.example.ui.theme.PoliceThemeColors
import com.example.ui.theme.isDark
import com.example.util.ChatAttachmentUtils
import com.example.util.ContactActionsHelper
import com.example.util.DateTimeUtils
import com.example.util.PhoneActionButtons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private sealed class OpenedPrivateMedia {
    data class ImageViewer(val file: File, val title: String) : OpenedPrivateMedia()
    data class PdfViewer(val file: File, val title: String, val expiresAtMs: Long) : OpenedPrivateMedia()
    data class GenericViewer(val file: File, val title: String, val mimeType: String, val expiresAtMs: Long) : OpenedPrivateMedia()
}

@Composable
fun StationMembersAndPrivateHub(
    viewModel: PoliceViewModel,
    onStartCall: (peer: AppUser, callType: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val summaries by viewModel.privateThreadSummaries.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(summaries, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) summaries
        else summaries.filter { item ->
            val u = item.peer
            u.displayName.lowercase().contains(q) ||
                u.badgeNumber.lowercase().contains(q) ||
                u.rank.lowercase().contains(q) ||
                u.phoneNumber.lowercase().contains(q)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Search Box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("නිලධාරියා, නිල අංකය හෝ දුරකථනය සොයන්න...", fontSize = 12.5.sp) },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = PoliceThemeColors.indigoAccent)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("private_chat_search_input")
        )

        // Helpful Hint Banner
        Surface(
            color = PoliceThemeColors.tealAccent.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = PoliceThemeColors.tealAccent,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "පෞද්ගලික Chat, Audio/Video ඇමතුම් සහ WhatsApp ඇමතුම් • 10MB ට අඩු ගොනු • දින 2කින් මැකේ",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PoliceThemeColors.tealAccent,
                    maxLines = 2
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (summaries.isEmpty()) {
                        "මෙම පොලිස් ස්ථානයේ වෙනත් අනුමත සාමාජිකයින් තවම නොමැත."
                    } else {
                        "සෙවුමට ගැළපෙන සාමාජිකයෙකු හමු නොවීය."
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("private_members_list"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.peer.uid }) { summary ->
                    PrivateMemberRowCard(
                        summary = summary,
                        onOpenPrivateChat = { viewModel.openPrivateChat(summary.peer) },
                        onAudioCall = { onStartCall(summary.peer, "AUDIO") },
                        onVideoCall = { onStartCall(summary.peer, "VIDEO") }
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivateMemberRowCard(
    summary: PrivateChatThreadSummary,
    onOpenPrivateChat: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit
) {
    val peer = summary.peer
    val dark = MaterialTheme.colorScheme.isDark
    val roleAccent = when (peer.role.uppercase()) {
        "OIC" -> PoliceThemeColors.amberAccent
        "ADMIN_BRANCH" -> PoliceThemeColors.tealAccent
        else -> PoliceThemeColors.indigoAccent
    }
    val roleLabel = when (peer.role.uppercase()) {
        "OIC" -> "OIC"
        "ADMIN_BRANCH" -> "පාලන අංශය"
        else -> StationChatMessage.formatShortRank(peer.rank).ifBlank { "නිලධාරී" }
    }
    val onDutyVisible = peer.isOnDuty && !peer.hideDutyStatus

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (summary.unreadCount > 0) 1.5.dp else 1.dp,
            color = if (summary.unreadCount > 0) PoliceThemeColors.whatsappGreen else roleAccent.copy(alpha = 0.25f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenPrivateChat() }
            .testTag("private_member_card_${peer.uid}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    photoBase64 = peer.profilePhotoBase64,
                    displayName = peer.displayName.ifBlank { peer.email },
                    size = 48.dp,
                    borderColor = roleAccent,
                    showOnlineDot = onDutyVisible,
                    onlineDotColor = DutyActiveGreen
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = peer.displayName.ifBlank { peer.email },
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = roleAccent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (peer.badgeNumber.isNotBlank()) "$roleLabel • ${peer.badgeNumber}" else roleLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = roleAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = if (summary.lastMessage.isNotBlank()) {
                            summary.lastMessage
                        } else {
                            "පෞද්ගලික සංවාදයක් ආරම්භ කිරීමට ඔබන්න"
                        },
                        fontSize = 12.sp,
                        color = if (summary.unreadCount > 0) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (summary.unreadCount > 0) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (summary.unreadCount > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Badge(containerColor = PoliceThemeColors.whatsappGreen) {
                        Text(
                            text = "නව",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Action Bar: Private Chat + Audio Call + Video Call + Dial + WhatsApp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onOpenPrivateChat,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = PoliceThemeColors.indigoAccent.copy(alpha = if (dark) 0.24f else 0.14f),
                            contentColor = PoliceThemeColors.indigoAccent
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("priv_open_chat_btn_${peer.uid}")
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Chat", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    FilledTonalIconButton(
                        onClick = onAudioCall,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = PoliceThemeColors.cyanAccent.copy(alpha = if (dark) 0.24f else 0.15f),
                            contentColor = PoliceThemeColors.cyanAccent
                        ),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("priv_audio_call_btn_${peer.uid}")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "Audio ඇමතුම", modifier = Modifier.size(19.dp))
                    }

                    FilledTonalIconButton(
                        onClick = onVideoCall,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = PoliceThemeColors.purpleAccent.copy(alpha = if (dark) 0.24f else 0.15f),
                            contentColor = PoliceThemeColors.purpleAccent
                        ),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("priv_video_call_btn_${peer.uid}")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = "Video ඇමතුම", modifier = Modifier.size(20.dp))
                    }
                }

                if (peer.phoneNumber.isNotBlank()) {
                    PhoneActionButtons(
                        phoneNumber = peer.phoneNumber,
                        compact = true,
                        testTagPrefix = "priv_phone_${peer.uid}"
                    )
                }
            }
        }
    }
}

@Composable
fun PrivateChatConversationView(
    viewModel: PoliceViewModel,
    peer: AppUser,
    onStartPrivateCall: (peer: AppUser, callType: String) -> Unit,
    onCloseChatDialog: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val appUser by viewModel.appUser.collectAsStateWithLifecycle()
    val messages by viewModel.activePrivateMessages.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.chatUploadProgress.collectAsStateWithLifecycle()
    val myUid = appUser?.uid.orEmpty()

    var inputText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var downloadingMessageId by remember { mutableStateOf<String?>(null) }
    var openedMedia by remember { mutableStateOf<OpenedPrivateMedia?>(null) }
    var cachedFilesVersion by remember { mutableIntStateOf(0) }
    var autoAttemptedImageIds by remember { mutableStateOf(setOf<String>()) }

    val listState = rememberLazyListState()
    val voiceRecorder = remember(context) { VoiceRecorderController(context) }
    val audioPlayer = remember(coroutineScope) { ChatAudioPlayerController(coroutineScope) }
    val playbackState by audioPlayer.state.collectAsStateWithLifecycle()
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableLongStateOf(0L) }

    BackHandler {
        if (isRecordingVoice) {
            voiceRecorder.cancelRecording()
            isRecordingVoice = false
        }
        audioPlayer.release()
        viewModel.closePrivateChat()
    }

    DisposableEffect(peer.uid) {
        onDispose {
            voiceRecorder.cancelRecording()
            audioPlayer.release()
        }
    }

    LaunchedEffect(messages.size, peer.uid) {
        val threadId = if (myUid.isNotBlank()) PrivateChatMessage.buildThreadId(myUid, peer.uid) else ""
        if (threadId.isNotBlank()) {
            val latestTs = messages.maxOfOrNull { it.effectiveTimestampMs() } ?: System.currentTimeMillis()
            viewModel.markPrivateThreadRead(threadId, latestTs)
        }
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            recordingSeconds = 0L
            while (isRecordingVoice) {
                delay(1000L)
                recordingSeconds++
            }
        }
    }

    fun startVoiceCapture() {
        sendError = null
        val startRes = voiceRecorder.startRecording()
        if (startRes.isSuccess) {
            isRecordingVoice = true
        } else {
            sendError = "හඬ පටිගත කිරීම ආරම්භ කළ නොහැක."
        }
    }

    val recordAudioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceCapture()
        else sendError = "හඬ පණිවිඩ යැවීමට Microphone අවසරය ලබාදිය යුතුය."
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isSending = true
            sendError = null
            val caption = inputText.trim()
            viewModel.sendPrivateAttachmentUri(
                peer = peer,
                uri = uri,
                captionText = caption,
                onSuccess = {
                    if (caption.isNotEmpty()) inputText = ""
                    isSending = false
                    sendError = null
                },
                onError = { err ->
                    isSending = false
                    sendError = err
                }
            )
        }
    }

    val pickFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isSending = true
            sendError = null
            val caption = inputText.trim()
            viewModel.sendPrivateAttachmentUri(
                peer = peer,
                uri = uri,
                captionText = caption,
                onSuccess = {
                    if (caption.isNotEmpty()) inputText = ""
                    isSending = false
                    sendError = null
                },
                onError = { err ->
                    isSending = false
                    sendError = err
                }
            )
        }
    }

    fun sendCurrentMessage() {
        val trimmed = inputText.trim()
        if (trimmed.isBlank() || isSending) return
        isSending = true
        sendError = null
        viewModel.sendPrivateTextMessage(
            peer = peer,
            messageText = trimmed,
            onSuccess = {
                inputText = ""
                sendError = null
                isSending = false
            },
            onError = { err ->
                sendError = err
                isSending = false
            }
        )
    }

    fun finishAndSendVoice() {
        if (!isRecordingVoice) return
        isRecordingVoice = false
        val recorded = voiceRecorder.finishRecording()
        if (recorded == null) {
            sendError = "හඬ පණිවිඩය ඉතා කෙටි විය. නැවත උත්සාහ කරන්න."
            return
        }
        val (file, durationMs) = recorded
        isSending = true
        sendError = null
        viewModel.sendPrivateVoiceNote(
            peer = peer,
            voiceFile = file,
            durationMs = durationMs,
            onSuccess = {
                isSending = false
                sendError = null
            },
            onError = { err ->
                isSending = false
                sendError = err
            }
        )
    }

    fun openAttachmentInApp(msg: PrivateChatMessage) {
        if (downloadingMessageId == msg.id) return
        sendError = null
        coroutineScope.launch {
            downloadingMessageId = msg.id
            val res = viewModel.resolvePrivateAttachmentFile(msg)
            downloadingMessageId = null
            if (res.isSuccess) {
                cachedFilesVersion++
                val file = res.getOrThrow()
                val title = msg.attachmentName.ifBlank { file.name }
                when (msg.messageType.uppercase()) {
                    "AUDIO" -> {
                        audioPlayer.togglePlayPause(msg.uniqueKey(), file) { err ->
                            sendError = err
                        }
                    }
                    "IMAGE" -> {
                        openedMedia = OpenedPrivateMedia.ImageViewer(file = file, title = title)
                    }
                    "PDF" -> {
                        openedMedia = OpenedPrivateMedia.PdfViewer(file = file, title = title, expiresAtMs = msg.expiresAtMs)
                    }
                    else -> {
                        if (msg.attachmentMimeType.startsWith("audio/", ignoreCase = true)) {
                            audioPlayer.togglePlayPause(msg.uniqueKey(), file) { err ->
                                sendError = err
                            }
                        } else {
                            openedMedia = OpenedPrivateMedia.GenericViewer(
                                file = file,
                                title = title,
                                mimeType = msg.attachmentMimeType,
                                expiresAtMs = msg.expiresAtMs
                            )
                        }
                    }
                }
            } else {
                sendError = res.exceptionOrNull()?.localizedMessage ?: "ගොනුව විවෘත කිරීම අසාර්ථක විය."
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Private Chat Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(PoliceNavyDark, Color(0xFF172554))
                    )
                )
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    audioPlayer.release()
                    viewModel.closePrivateChat()
                },
                modifier = Modifier.testTag("private_chat_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Chat List",
                    tint = Color.White
                )
            }

            UserAvatar(
                photoBase64 = peer.profilePhotoBase64,
                displayName = peer.displayName.ifBlank { peer.email },
                size = 38.dp,
                borderColor = BadgeGoldBright,
                showOnlineDot = peer.isOnDuty && !peer.hideDutyStatus,
                onlineDotColor = DutyActiveGreen
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.displayName.ifBlank { peer.email },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = listOfNotNull(
                    StationChatMessage.formatShortRank(peer.rank).takeIf { it.isNotBlank() } ?: peer.role,
                    peer.badgeNumber.takeIf { it.isNotBlank() }?.let { "No: $it" }
                ).joinToString(" • ")
                Text(
                    text = sub,
                    fontSize = 11.sp,
                    color = BadgeGoldBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Private Audio Call
            IconButton(
                onClick = { onStartPrivateCall(peer, "AUDIO") },
                modifier = Modifier.testTag("private_header_audio_call_btn")
            ) {
                Icon(Icons.Default.Call, contentDescription = "Audio ඇමතුම", tint = Color(0xFF38BDF8))
            }

            // Private Video Call
            IconButton(
                onClick = { onStartPrivateCall(peer, "VIDEO") },
                modifier = Modifier.testTag("private_header_video_call_btn")
            ) {
                Icon(Icons.Default.Videocam, contentDescription = "Video ඇමතුම", tint = Color(0xFFA78BFA))
            }

            // WhatsApp Call if phone exists
            if (peer.phoneNumber.isNotBlank()) {
                IconButton(
                    onClick = { ContactActionsHelper.openWhatsAppCallOrChat(context, peer.phoneNumber) },
                    modifier = Modifier.testTag("private_header_whatsapp_btn")
                ) {
                    Icon(Icons.Default.Forum, contentDescription = "WhatsApp ඇමතුම", tint = Color(0xFF25D366))
                }
            }

            IconButton(onClick = onCloseChatDialog) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
        }

        // 48h + 10MB Retention Banner
        Surface(
            color = PoliceThemeColors.tealAccent.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AutoDelete,
                    contentDescription = null,
                    tint = PoliceThemeColors.tealAccent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "පෞද්ගලික සංවාදය • 10 MB ට අඩු ඕනෑම ගොනුවක් යැවිය හැක • දින 2 කින් ස්වයංක්‍රීයව ඉවත් වේ",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }

        // Messages List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    UserAvatar(
                        photoBase64 = peer.profilePhotoBase64,
                        displayName = peer.displayName.ifBlank { peer.email },
                        size = 64.dp,
                        borderColor = PoliceThemeColors.tealAccent
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "${peer.displayName.ifBlank { "සාමාජිකයා" }} සමඟ පෞද්ගලික සංවාදය ආරම්භ කරන්න.\nහඬ, PDF, ඡායාරූප හෝ 10 MB ට අඩු ඕනෑම ගොනුවක් යැවිය හැක.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("private_chat_messages_list"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.uniqueKey() }) { msg ->
                        val isMine = msg.senderUid == myUid
                        val cachedFile = remember(msg.id, cachedFilesVersion) {
                            viewModel.getCachedChatAttachmentFile(msg.toStationChatMessageForCache())
                        }
                        LaunchedEffect(msg.id, cachedFile == null) {
                            if (msg.messageType.equals("IMAGE", ignoreCase = true) &&
                                msg.hasAttachment() &&
                                cachedFile == null &&
                                msg.id.isNotBlank() &&
                                msg.id !in autoAttemptedImageIds
                            ) {
                                autoAttemptedImageIds = autoAttemptedImageIds + msg.id
                                val res = viewModel.resolvePrivateAttachmentFile(msg)
                                if (res.isSuccess) {
                                    cachedFilesVersion++
                                }
                            }
                        }
                        val avatarPhoto = if (isMine) {
                            appUser?.profilePhotoBase64.orEmpty()
                        } else {
                            msg.senderPhotoBase64.ifBlank { peer.profilePhotoBase64 }
                        }
                        PrivateChatMessageBubble(
                            message = msg,
                            senderPhotoBase64 = avatarPhoto,
                            isMine = isMine,
                            cachedFile = cachedFile,
                            isDownloading = downloadingMessageId == msg.id,
                            playbackState = playbackState,
                            onSeekAudio = { targetMs -> audioPlayer.seekTo(msg.uniqueKey(), targetMs) },
                            onOpenAttachment = { openAttachmentInApp(msg) }
                        )
                    }
                }
            }
        }

        // Upload Progress
        if (uploadProgress != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    val pct = ((uploadProgress ?: 0f) * 100).toInt().coerceIn(0, 100)
                    Text(
                        text = "Cloud වෙත උඩුගත වෙමින් පවතී... $pct%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = PoliceThemeColors.navyText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (uploadProgress ?: 0f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (!sendError.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = sendError!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { sendError = null }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp
        ) {
            if (isRecordingVoice) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFDC2626).copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            voiceRecorder.cancelRecording()
                            isRecordingVoice = false
                        }
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Cancel Voice", tint = Color(0xFFDC2626))
                    }
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDC2626))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "පටිගත වෙමින්... ${ChatAttachmentUtils.formatDuration(recordingSeconds * 1000L)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFDC2626),
                        modifier = Modifier.weight(1f)
                    )
                    FilledIconButton(
                        onClick = { finishAndSendVoice() },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color(0xFF10B981),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Voice Note")
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            if (!isSending) {
                                pickImageLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        enabled = !isSending,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = PoliceThemeColors.cyanAccent.copy(alpha = 0.18f),
                            contentColor = PoliceThemeColors.cyanAccent
                        ),
                        modifier = Modifier.size(42.dp).testTag("private_chat_image_btn")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = "Send Image", modifier = Modifier.size(21.dp))
                    }

                    FilledTonalIconButton(
                        onClick = {
                            if (!isSending) {
                                pickFileLauncher.launch(arrayOf("*/*"))
                            }
                        },
                        enabled = !isSending,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = PoliceThemeColors.amberAccent.copy(alpha = 0.18f),
                            contentColor = PoliceThemeColors.amberAccent
                        ),
                        modifier = Modifier.size(42.dp).testTag("private_chat_attach_btn")
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = "Attach File", modifier = Modifier.size(21.dp))
                    }

                    val micTint = PoliceThemeColors.coralAccent
                    FilledTonalIconButton(
                        onClick = {
                            if (!isSending) {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) startVoiceCapture()
                                else recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = !isSending,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = micTint.copy(alpha = 0.18f),
                            contentColor = micTint
                        ),
                        modifier = Modifier.size(42.dp).testTag("private_chat_mic_btn")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Record Voice", modifier = Modifier.size(21.dp))
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = {
                            if (it.length <= 1000) {
                                inputText = it
                                sendError = null
                            }
                        },
                        placeholder = { Text("පෞද්ගලික පණිවිඩය...", fontSize = 12.5.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendCurrentMessage() }),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("private_chat_input")
                    )

                    FilledIconButton(
                        onClick = { sendCurrentMessage() },
                        enabled = inputText.isNotBlank() && !isSending,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = PoliceThemeColors.indigoAccent,
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.size(46.dp).testTag("private_chat_send_btn")
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                        }
                    }
                }
            }
        }
    }

    when (val media = openedMedia) {
        is OpenedPrivateMedia.ImageViewer -> {
            PhotoViewerDialog(
                photoPath = media.file.absolutePath,
                title = media.title,
                onDismiss = { openedMedia = null }
            )
        }
        is OpenedPrivateMedia.PdfViewer -> {
            InAppPdfViewerDialog(
                file = media.file,
                title = media.title,
                expiresAtMs = media.expiresAtMs,
                onDismiss = { openedMedia = null }
            )
        }
        is OpenedPrivateMedia.GenericViewer -> {
            InAppFileViewerDialog(
                file = media.file,
                title = media.title,
                mimeType = media.mimeType,
                expiresAtMs = media.expiresAtMs,
                onDismiss = { openedMedia = null }
            )
        }
        null -> Unit
    }
}

@Composable
private fun PrivateChatMessageBubble(
    message: PrivateChatMessage,
    senderPhotoBase64: String,
    isMine: Boolean,
    cachedFile: File?,
    isDownloading: Boolean,
    playbackState: AudioPlaybackState,
    onSeekAudio: (Long) -> Unit,
    onOpenAttachment: () -> Unit
) {
    val bubbleContainer = if (isMine) PoliceNavyPrimary else MaterialTheme.colorScheme.surface
    val textColor = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
    val timeMs = message.effectiveTimestampMs()
    val msgType = message.messageType.uppercase()
    val msgKey = message.uniqueKey()
    val isThisAudioActive = playbackState.activeMessageId == msgKey
    val isThisAudioPlaying = isThisAudioActive && playbackState.isPlaying

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMine) {
            UserAvatar(
                photoBase64 = senderPhotoBase64,
                displayName = message.senderName.ifBlank { "සාමාජිකයා" },
                size = 30.dp,
                borderColor = PoliceThemeColors.tealAccent
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            color = bubbleContainer,
            border = if (isMine) null else BorderStroke(1.dp, PoliceThemeColors.tealAccent.copy(alpha = 0.28f)),
            shadowElevation = 1.dp,
            modifier = Modifier.widthIn(max = 285.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (message.hasAttachment()) {
                    when {
                        msgType == "AUDIO" || message.attachmentMimeType.startsWith("audio/", ignoreCase = true) -> {
                            val totalMs = if (isThisAudioActive && playbackState.durationMs > 0L) {
                                playbackState.durationMs
                            } else {
                                message.attachmentDurationMs.coerceAtLeast(1000L)
                            }
                            val currMs = if (isThisAudioActive) playbackState.positionMs else 0L
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isMine) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isDownloading) { onOpenAttachment() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (isMine) BadgeGoldBright else MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isDownloading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                color = if (isMine) PoliceNavyDark else Color.White,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (isThisAudioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = if (isThisAudioPlaying) "Pause" else "Play",
                                                tint = if (isMine) PoliceNavyDark else Color.White
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Slider(
                                            value = if (totalMs > 0L) (currMs.toFloat() / totalMs).coerceIn(0f, 1f) else 0f,
                                            onValueChange = { frac -> if (isThisAudioActive) onSeekAudio((frac * totalMs).toLong()) },
                                            modifier = Modifier.height(22.dp)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = if (isThisAudioActive) {
                                                    "${ChatAttachmentUtils.formatDuration(currMs)} / ${ChatAttachmentUtils.formatDuration(totalMs)}"
                                                } else {
                                                    "🎤 ${ChatAttachmentUtils.formatDuration(message.attachmentDurationMs)}"
                                                },
                                                fontSize = 10.sp,
                                                color = textColor.copy(alpha = 0.85f),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = ChatAttachmentUtils.formatFileSize(message.attachmentSizeBytes),
                                                fontSize = 10.sp,
                                                color = textColor.copy(alpha = 0.7f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        msgType == "IMAGE" -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isMine) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isDownloading) { onOpenAttachment() }
                            ) {
                                Column {
                                    if (cachedFile != null && cachedFile.exists()) {
                                        Image(
                                            painter = rememberAsyncImagePainter(
                                                ImageRequest.Builder(LocalContext.current)
                                                    .data(cachedFile)
                                                    .crossfade(true)
                                                    .build()
                                            ),
                                            contentDescription = message.attachmentName,
                                            contentScale = ContentScale.FillWidth,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 120.dp, max = 220.dp)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isDownloading) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Photo,
                                                contentDescription = null,
                                                tint = if (isMine) BadgeGoldBright else PoliceThemeColors.navyText,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = message.attachmentName.ifBlank { "ඡායාරූපය" },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = textColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${ChatAttachmentUtils.formatFileSize(message.attachmentSizeBytes)} • බලන්න",
                                                fontSize = 10.sp,
                                                color = textColor.copy(alpha = 0.78f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            val isPdf = msgType == "PDF"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isMine) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isDownloading) { onOpenAttachment() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isPdf) Color(0xFFDC2626) else PoliceNavyDark),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isDownloading) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                                        } else {
                                            Icon(
                                                imageVector = if (isPdf) Icons.Default.PictureAsPdf else Icons.Default.InsertDriveFile,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = message.attachmentName.ifBlank { "ගොනුව" },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${ChatAttachmentUtils.formatFileSize(message.attachmentSizeBytes)} • ${if (cachedFile != null) "විවෘත කරන්න" else "බාගන්න"}",
                                            fontSize = 10.sp,
                                            color = if (isMine) BadgeGoldBright else PoliceThemeColors.navyText,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.Visibility,
                                        contentDescription = "Open File",
                                        tint = textColor.copy(alpha = 0.8f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                if (message.message.isNotBlank() &&
                    !(msgType == "AUDIO" && message.message.startsWith("🎤"))
                ) {
                    Text(
                        text = message.message,
                        fontSize = 13.5.sp,
                        color = textColor,
                        lineHeight = 18.sp
                    )
                }

                if (timeMs > 0L) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = DateTimeUtils.formatTime(timeMs),
                        fontSize = 10.sp,
                        color = if (isMine) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}
