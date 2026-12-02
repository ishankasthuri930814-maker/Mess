package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StationCallParticipant
import com.example.data.StationCallSession
import com.example.ui.theme.BadgeGoldBright
import com.example.ui.theme.DutyActiveGreen
import com.example.util.ChatAttachmentUtils
import kotlinx.coroutines.delay

@Composable
fun StationCallDialog(viewModel: PoliceViewModel) {
    val activeCall by viewModel.activeCallSession.collectAsStateWithLifecycle()
    val ringingCall by viewModel.incomingRingingCall.collectAsStateWithLifecycle()

    if (activeCall == null && ringingCall == null) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val appUser by viewModel.appUser.collectAsStateWithLifecycle()
    val stationUsers by viewModel.stationAllUsers.collectAsStateWithLifecycle()
    val participants by viewModel.activeCallParticipants.collectAsStateWithLifecycle()
    val videoFrames by viewModel.activeCallVideoFrames.collectAsStateWithLifecycle()
    val isMuted by viewModel.isCallMuted.collectAsStateWithLifecycle()
    val isSpeakerOn by viewModel.isCallSpeakerOn.collectAsStateWithLifecycle()
    val isCameraOn by viewModel.isCallCameraOn.collectAsStateWithLifecycle()
    val useFrontCamera by viewModel.callUseFrontCamera.collectAsStateWithLifecycle()
    val audioLevel by viewModel.callAudioLevel.collectAsStateWithLifecycle()
    val sampleRateHz by viewModel.callSampleRateHz.collectAsStateWithLifecycle()
    val speakingUids by viewModel.callSpeakingUids.collectAsStateWithLifecycle()

    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val callPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val micOk = perms[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) {
            pendingAction?.invoke()
        }
        pendingAction = null
    }

    fun runWithCallPermissions(requireCamera: Boolean, action: () -> Unit) {
        val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = !requireCamera || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk) {
            action()
        } else {
            pendingAction = action
            val req = if (requireCamera) {
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            } else {
                arrayOf(Manifest.permission.RECORD_AUDIO)
            }
            callPermLauncher.launch(req)
        }
    }

    Dialog(
        onDismissRequest = { /* Explicit Decline or End controls termination */ },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val currentActive = activeCall
        val currentRinging = ringingCall

        if (currentActive == null && currentRinging != null) {
            BackHandler {
                viewModel.declineCall(currentRinging.callId)
            }
            IncomingCallScreen(
                call = currentRinging,
                onAnswerAudio = {
                    runWithCallPermissions(requireCamera = false) {
                        viewModel.answerCall(currentRinging.callId, asVideo = false)
                    }
                },
                onAnswerVideo = {
                    runWithCallPermissions(requireCamera = true) {
                        viewModel.answerCall(currentRinging.callId, asVideo = true)
                    }
                },
                onDecline = { viewModel.declineCall(currentRinging.callId) }
            )
        } else if (currentActive != null) {
            BackHandler {
                viewModel.endOrLeaveCall()
            }

            DisposableEffect(currentActive.callId) {
                onDispose {
                    viewModel.unbindCallCamera()
                }
            }

            LaunchedEffect(currentActive.callId, isCameraOn, useFrontCamera) {
                if (isCameraOn) {
                    val camOk = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (camOk) {
                        viewModel.bindCallCameraIfReady(lifecycleOwner)
                    }
                } else {
                    viewModel.unbindCallCamera()
                }
            }

            ActiveCallScreen(
                call = currentActive,
                myUid = appUser?.uid.orEmpty(),
                myName = appUser?.displayName.orEmpty(),
                myRole = appUser?.role.orEmpty(),
                myPhotoBase64 = appUser?.profilePhotoBase64.orEmpty(),
                participants = participants,
                stationUsersMap = remember(stationUsers) { stationUsers.associateBy { it.uid } },
                videoFrames = videoFrames,
                isMuted = isMuted,
                isSpeakerOn = isSpeakerOn,
                isCameraOn = isCameraOn,
                audioLevel = audioLevel,
                sampleRateHz = sampleRateHz,
                speakingUids = speakingUids,
                onToggleMute = { viewModel.toggleCallMute() },
                onToggleSpeaker = { viewModel.toggleCallSpeaker() },
                onToggleCamera = {
                    if (!isCameraOn) {
                        runWithCallPermissions(requireCamera = true) {
                            viewModel.toggleCallCamera(lifecycleOwner)
                        }
                    } else {
                        viewModel.toggleCallCamera(lifecycleOwner)
                    }
                },
                onFlipCamera = { viewModel.flipCallCamera(lifecycleOwner) },
                onToggleLowData = { viewModel.toggleCallLowDataMode() },
                onEndCall = { viewModel.endOrLeaveCall() }
            )
        }
    }
}

@Composable
private fun IncomingCallScreen(
    call: StationCallSession,
    onAnswerAudio: () -> Unit,
    onAnswerVideo: () -> Unit,
    onDecline: () -> Unit
) {
    val isVideo = call.callType == "VIDEO"
    val isGroup = call.callScope == "GROUP"
    val pulse = rememberInfiniteTransition(label = "incoming_call_pulse")
    val ringAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse),
        label = "ring_alpha"
    )

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("incoming_call_screen"),
        color = Color(0xFF071022)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0B1630), Color(0xFF1E1B4B), Color(0xFF071022))
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Call Type Pill
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = (if (isVideo) Color(0xFF7C3AED) else Color(0xFF0284C7)).copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, (if (isVideo) Color(0xFFA78BFA) else Color(0xFF38BDF8)).copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = buildString {
                                append(if (isGroup) "කණ්ඩායම් " else "පෞද්ගලික ")
                                append(if (isVideo) "Video ඇමතුමක්" else "Audio ඇමතුමක්")
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                // Caller Avatar + Name
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .alpha(ringAlpha)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        UserAvatar(
                            photoBase64 = call.initiatorPhotoBase64,
                            displayName = call.initiatorName.ifBlank { "Police" },
                            size = 114.dp,
                            borderColor = BadgeGoldBright
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = call.initiatorName.ifBlank { "පොලිස් නිලධාරී" },
                        color = Color.White,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "${call.oicStationCode} • ${call.initiatorRole}",
                        color = BadgeGoldBright,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "පැමිණෙන ඇමතුම (Ringing...)",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp
                    )
                }

                // Answer / Decline Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconButton(
                            onClick = onDecline,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color(0xFFDC2626),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("call_decline_btn")
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = "Decline", modifier = Modifier.size(32.dp))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("ප්‍රතික්ෂේප", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    if (isVideo) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilledIconButton(
                                onClick = onAnswerAudio,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = Color(0xFF0284C7),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .size(58.dp)
                                    .testTag("call_answer_audio_only_btn")
                            ) {
                                Icon(Icons.Default.Call, contentDescription = "Answer Audio", modifier = Modifier.size(26.dp))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Audio පමණි", color = Color(0xFF93C5FD), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconButton(
                            onClick = if (isVideo) onAnswerVideo else onAnswerAudio,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color(0xFF10B981),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("call_answer_btn")
                        ) {
                            Icon(
                                imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                                contentDescription = "Answer",
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("පිළිගන්න", color = Color(0xFF86EFAC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveCallScreen(
    call: StationCallSession,
    myUid: String,
    myName: String,
    myRole: String,
    myPhotoBase64: String,
    participants: List<StationCallParticipant>,
    stationUsersMap: Map<String, com.example.data.AppUser>,
    videoFrames: Map<String, android.graphics.Bitmap>,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    isCameraOn: Boolean,
    audioLevel: Float,
    sampleRateHz: Int,
    speakingUids: Set<String>,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleLowData: () -> Unit,
    onEndCall: () -> Unit
) {
    var elapsedMs by remember(call.callId) { mutableLongStateOf(0L) }
    LaunchedEffect(call.callId) {
        val base = if (call.createdAtMs > 0L) call.createdAtMs else System.currentTimeMillis()
        while (true) {
            elapsedMs = (System.currentTimeMillis() - base).coerceAtLeast(0L)
            delay(1000L)
        }
    }

    val visibleTiles = remember(participants, myUid, myName, myRole, myPhotoBase64, isMuted, isCameraOn, stationUsersMap) {
        val joinedOrRinging = participants.filter { it.state != "DECLINED" && it.state != "LEFT" }
        val baseList = joinedOrRinging.ifEmpty {
            listOf(
                StationCallParticipant(
                    id = myUid,
                    uid = myUid,
                    displayName = myName.ifBlank { "ඔබ" },
                    role = myRole,
                    photoBase64 = myPhotoBase64,
                    state = "JOINED",
                    isMuted = isMuted,
                    isCameraOn = isCameraOn
                )
            )
        }
        val withSelf = if (baseList.none { it.uid == myUid } && myUid.isNotBlank()) {
            baseList + StationCallParticipant(
                id = myUid,
                uid = myUid,
                displayName = myName.ifBlank { "ඔබ" },
                role = myRole,
                photoBase64 = myPhotoBase64,
                state = "JOINED",
                isMuted = isMuted,
                isCameraOn = isCameraOn
            )
        } else {
            baseList
        }
        withSelf.map { p ->
            if (p.photoBase64.isBlank()) {
                val fallbackPhoto = stationUsersMap[p.uid]?.profilePhotoBase64.orEmpty()
                p.copy(photoBase64 = fallbackPhoto)
            } else p
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("active_call_screen"),
        color = Color(0xFF070E1C)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(14.dp)
        ) {
            // Top Call Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (call.callScope == "GROUP") "සමූහ ඇමතුම (Group Call)" else "පෞද්ගලික ඇමතුම",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${ChatAttachmentUtils.formatDuration(elapsedMs)} • සාමාජිකයින් ${visibleTiles.size}",
                        color = BadgeGoldBright,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Sample Rate Hz Pill + Low Data Mode Toggle
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0F2B46)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${sampleRateHz / 1000} kHz HD",
                                color = Color(0xFF86EFAC),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    FilterChip(
                        selected = call.lowDataMode,
                        onClick = onToggleLowData,
                        label = {
                            Text(
                                text = if (call.lowDataMode) "Low Data" else "HD Video",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DataSaverOn,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFF59E0B).copy(alpha = 0.25f),
                            selectedLabelColor = Color(0xFFFDE68A),
                            selectedLeadingIconColor = Color(0xFFFBBF24),
                            containerColor = Color(0xFF1E293B),
                            labelColor = Color(0xFFCBD5E1),
                            iconColor = Color(0xFF94A3B8)
                        ),
                        modifier = Modifier.testTag("call_low_data_chip")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Participants Stage Grid
            val gridColumns = if (visibleTiles.size <= 1) 1 else 2
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visibleTiles, key = { it.uid }) { participant ->
                    val isMe = participant.uid == myUid
                    val isSpeaking = (participant.uid in speakingUids) || (isMe && !isMuted && audioLevel > 0.14f)
                    val frameBmp = if (!isMe && participant.isCameraOn) videoFrames[participant.uid] else null

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF111C33)),
                        border = BorderStroke(
                            width = if (isSpeaking) 2.5.dp else 1.dp,
                            color = if (isSpeaking) Color(0xFF22C55E) else Color(0xFF253555)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (gridColumns == 1) 0.88f else 0.78f)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (frameBmp != null) {
                                Image(
                                    bitmap = frameBmp.asImageBitmap(),
                                    contentDescription = "${participant.displayName} video",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    UserAvatar(
                                        photoBase64 = participant.photoBase64,
                                        displayName = participant.displayName.ifBlank { "නිලධාරී" },
                                        size = if (gridColumns == 1) 96.dp else 68.dp,
                                        borderColor = if (isSpeaking) DutyActiveGreen else BadgeGoldBright
                                    )
                                    if (isMe && isCameraOn) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF10B981).copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "ඔබගේ කැමරාව සක්‍රියයි",
                                                color = Color(0xFF86EFAC),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    } else if (participant.state == "RINGING") {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Ringing...",
                                            color = Color(0xFFFBBF24),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            // Bottom Overlay Pill with Name & Mute status
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.56f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isMe) "${participant.displayName.ifBlank { "ඔබ" }} (ඔබ)" else participant.displayName,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if ((isMe && isMuted) || participant.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = if ((isMe && isMuted) || participant.isMuted) Color(0xFFF87171) else Color(0xFF4ADE80),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Control Deck
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF111B2E),
                border = BorderStroke(1.dp, Color(0xFF233252)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlButton(
                        icon = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = if (isMuted) "Unmute" else "Mute",
                        active = !isMuted,
                        activeColor = Color(0xFF1E3A5F),
                        inactiveColor = Color(0xFFDC2626),
                        onClick = onToggleMute,
                        testTag = "call_mute_btn"
                    )

                    CallControlButton(
                        icon = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.Hearing,
                        label = if (isSpeakerOn) "Speaker" else "Ear",
                        active = isSpeakerOn,
                        activeColor = Color(0xFF0284C7),
                        inactiveColor = Color(0xFF1E293B),
                        onClick = onToggleSpeaker,
                        testTag = "call_speaker_btn"
                    )

                    CallControlButton(
                        icon = if (isCameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        label = if (isCameraOn) "Cam On" else "Cam Off",
                        active = isCameraOn,
                        activeColor = Color(0xFF7C3AED),
                        inactiveColor = Color(0xFF1E293B),
                        onClick = onToggleCamera,
                        testTag = "call_camera_btn"
                    )

                    if (isCameraOn) {
                        CallControlButton(
                            icon = Icons.Default.Cameraswitch,
                            label = "Flip",
                            active = true,
                            activeColor = Color(0xFF1E293B),
                            inactiveColor = Color(0xFF1E293B),
                            onClick = onFlipCamera,
                            testTag = "call_flip_cam_btn"
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconButton(
                            onClick = onEndCall,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color(0xFFDC2626),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("call_end_btn")
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = "End Call", modifier = Modifier.size(25.dp))
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("අවසන්", color = Color(0xFFFCA5A5), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(
            onClick = onClick,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (active) activeColor else inactiveColor,
                contentColor = Color.White
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag(testTag)
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = Color(0xFFE2E8F0),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun QuickCallLauncherDialog(
    viewModel: PoliceViewModel,
    onDismiss: () -> Unit
) {
    val appUser by viewModel.appUser.collectAsStateWithLifecycle()
    val stationUsers by viewModel.stationAllUsers.collectAsStateWithLifecycle()
    val myUid = appUser?.uid.orEmpty()
    val peers = remember(stationUsers, myUid) {
        stationUsers
            .filter { it.uid.isNotBlank() && it.uid != myUid && it.status == "APPROVED" && !it.hiddenFromStationLists }
            .sortedBy { it.displayName }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Call, contentDescription = null, tint = Color(0xFF16A34A))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ස්ථානීය ඇමතුම් (Audio / Video)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ඔබ පුරනය වී සිටින ඕනෑම අවස්ථාවක ස්ථානීය කණ්ඩායම් හෝ පෞද්ගලික හඬ/වීඩියෝ ඇමතුම් ලබා ගත හැක.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onDismiss()
                            viewModel.startGroupCall("AUDIO")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("quick_group_audio_call_btn")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("කණ්ඩායම් හඬ", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            viewModel.startGroupCall("VIDEO")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("quick_group_video_call_btn")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("කණ්ඩායම් වීඩියෝ", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                if (peers.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "පෞද්ගලික ඇමතුමක් තෝරන්න (${peers.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listItems(peers, key = { it.uid }) { peer ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        photoBase64 = peer.profilePhotoBase64,
                                        displayName = peer.displayName,
                                        size = 36.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peer.displayName.ifBlank { peer.badgeNumber },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${peer.rank.ifBlank { peer.role }} • ${if (peer.isOnDuty) "ON DUTY" else "LOGGED IN"}",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            onDismiss()
                                            viewModel.startPrivateCall(peer, "AUDIO")
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = "Audio Call", tint = Color(0xFF0F766E))
                                    }
                                    IconButton(
                                        onClick = {
                                            onDismiss()
                                            viewModel.startPrivateCall(peer, "VIDEO")
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = Color(0xFF7C3AED))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("වසන්න")
            }
        }
    )
}

