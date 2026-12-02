package com.example.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.data.AppNotification
import com.example.data.AppUser
import com.example.ui.theme.PoliceNavyPrimary
import com.example.ui.theme.PoliceThemeColors
import com.example.util.ChatAttachmentUtils
import com.example.util.DateTimeUtils
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun NotificationBellButton(
    unreadCount: Int,
    tint: Color,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag("notifications_bell_button")
    ) {
        BadgedBox(
            badge = {
                if (unreadCount > 0) {
                    Badge(containerColor = MaterialTheme.colorScheme.error) {
                        Text(
                            text = if (unreadCount > 99) "99+" else "$unreadCount",
                            fontSize = 10.sp,
                            color = Color.White
                        )
                    }
                }
            }
        ) {
            Icon(
                imageVector = if (unreadCount > 0) Icons.Default.Notifications else Icons.Default.NotificationsNone,
                contentDescription = "Notifications",
                tint = tint
            )
        }
    }
}

@Composable
fun LatestInAppNoticeBanner(
    notifications: List<AppNotification>,
    unreadCount: Int,
    onOpenInbox: () -> Unit,
    onSendNotice: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val latest = notifications.firstOrNull() ?: return
    val isUrgent = latest.priority == "URGENT"
    val timeMs = latest.createdAt?.toDate()?.time ?: latest.createdAtMs

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("in_app_notice_banner"),
        onClick = onOpenInbox,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isUrgent) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (latest.senderPhotoBase64.isNotBlank()) {
                UserAvatar(
                    photoBase64 = latest.senderPhotoBase64,
                    displayName = latest.senderName.ifBlank { latest.senderRole },
                    size = 38.dp,
                    borderColor = if (isUrgent) MaterialTheme.colorScheme.error else PoliceNavyPrimary
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isUrgent) MaterialTheme.colorScheme.error else PoliceNavyPrimary,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isUrgent) Icons.Default.PriorityHigh else Icons.Default.Campaign,
                            contentDescription = "Notice",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isUrgent) "හදිසි දැනුම්දීම" else "පොලිස් දැනුම්දීම",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isUrgent) MaterialTheme.colorScheme.error else PoliceThemeColors.navyText,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (unreadCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.error
                        ) {
                            Text(
                                text = "නව $unreadCount",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (timeMs > 0L) {
                        Text(
                            text = DateTimeUtils.formatTime(timeMs),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Text(
                    text = latest.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val bannerAttachSuffix = when {
                    latest.hasAttachment() && latest.attachmentType == "PDF" -> " [PDF: ${latest.attachmentName.ifBlank { "Document" }}]"
                    latest.hasAttachment() -> " [ඡායාරූපයක්]"
                    else -> ""
                }
                Text(
                    text = "${latest.message}$bannerAttachSuffix",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 15.sp
                )
            }
            if (onSendNotice != null) {
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(
                    onClick = onSendNotice,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "යවන්න",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationsInboxDialog(
    viewModel: PoliceViewModel,
    isOic: Boolean,
    onOpenSendDialog: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val appUser by viewModel.appUser.collectAsStateWithLifecycle()
    val myUid = appUser?.uid ?: ""
    val coroutineScope = rememberCoroutineScope()

    var attachVersion by remember { mutableIntStateOf(0) }
    var autoAttemptedIds by remember { mutableStateOf(setOf<String>()) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var openedImagePair by remember { mutableStateOf<Pair<File, String>?>(null) }
    var openedPdfTriple by remember { mutableStateOf<Triple<File, String, Long>?>(null) }
    var openErrorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.markNotificationsAsRead()
    }

    fun openAttachment(notif: AppNotification) {
        if (downloadingId == notif.id) return
        openErrorMsg = null
        coroutineScope.launch {
            downloadingId = notif.id
            val res = viewModel.resolveNotificationAttachmentFile(notif)
            downloadingId = null
            if (res.isSuccess) {
                attachVersion++
                val file = res.getOrThrow()
                val title = notif.attachmentName.ifBlank { notif.title }
                if (notif.attachmentType.equals("PDF", ignoreCase = true) ||
                    notif.attachmentMimeType.equals("application/pdf", ignoreCase = true) ||
                    file.name.endsWith(".pdf", ignoreCase = true)
                ) {
                    openedPdfTriple = Triple(file, title, notif.expiresAtMs)
                } else {
                    openedImagePair = file to title
                }
            } else {
                openErrorMsg = res.exceptionOrNull()?.localizedMessage ?: "ගොනුව විවෘත කළ නොහැක."
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = PoliceThemeColors.navyText
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "දැනුම්දීම් (Notifications)",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "සියලු දැනුම්දීම් දින 2 කින් ස්වයංක්‍රීයව ඉවත් වේ",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isOic) {
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenSendDialog()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_send_notification_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PoliceNavyPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ලිඛිත / ඡායාරූප / PDF දැනුම්දීමක් යවන්න", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (!openErrorMsg.isNullOrBlank()) {
                    Text(
                        text = openErrorMsg!!,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                if (notifications.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "තවමත් දැනුම්දීම් කිසිවක් නොමැත.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(notifications, key = { it.id.ifBlank { it.createdAtMs.toString() } }) { notif ->
                            val cachedFile = remember(notif.id, attachVersion) {
                                viewModel.getCachedNotificationAttachmentFile(notif)
                            }
                            LaunchedEffect(notif.id, cachedFile == null) {
                                if (notif.hasAttachment() &&
                                    notif.attachmentType.equals("IMAGE", ignoreCase = true) &&
                                    cachedFile == null &&
                                    notif.id.isNotBlank() &&
                                    notif.id !in autoAttemptedIds
                                ) {
                                    autoAttemptedIds = autoAttemptedIds + notif.id
                                    val res = viewModel.resolveNotificationAttachmentFile(notif)
                                    if (res.isSuccess) attachVersion++
                                }
                            }
                            NotificationItemCard(
                                notification = notif,
                                cachedAttachmentFile = cachedFile,
                                isDownloadingAttachment = downloadingId == notif.id,
                                canDelete = notif.senderUid == myUid && notif.id.isNotBlank(),
                                onOpenAttachment = { openAttachment(notif) },
                                onDelete = { viewModel.deleteNotification(notif.id) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("වසන්න (Close)")
            }
        }
    )

    openedImagePair?.let { (file, title) ->
        PhotoViewerDialog(
            photoPath = file.absolutePath,
            title = title,
            onDismiss = { openedImagePair = null }
        )
    }

    openedPdfTriple?.let { (file, title, exp) ->
        InAppPdfViewerDialog(
            file = file,
            title = title,
            expiresAtMs = exp,
            onDismiss = { openedPdfTriple = null }
        )
    }
}

@Composable
private fun NotificationItemCard(
    notification: AppNotification,
    cachedAttachmentFile: File?,
    isDownloadingAttachment: Boolean,
    canDelete: Boolean,
    onOpenAttachment: () -> Unit,
    onDelete: () -> Unit
) {
    val isUrgent = notification.priority == "URGENT"
    val timeMs = notification.createdAt?.toDate()?.time ?: notification.createdAtMs
    val scopeLabel = when (notification.targetType) {
        "ALL" -> "සියලුම පරිශීලකයන්ට"
        "STATION" -> "ස්ථානය (${notification.targetStationCode})"
        else -> "පෞද්ගලික පණිවිඩය"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isUrgent) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isUrgent) {
                        Surface(
                            color = MaterialTheme.colorScheme.error,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PriorityHigh,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "හදිසි",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Surface(
                        color = PoliceThemeColors.navyText.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = scopeLabel,
                            color = PoliceThemeColors.navyText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete notification",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = notification.title,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = notification.message,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )

            if (notification.hasAttachment()) {
                Spacer(modifier = Modifier.height(8.dp))
                val isPdf = notification.attachmentType.equals("PDF", ignoreCase = true) ||
                    notification.attachmentMimeType.equals("application/pdf", ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isDownloadingAttachment) { onOpenAttachment() }
                ) {
                    Column {
                        if (!isPdf && cachedAttachmentFile != null && cachedAttachmentFile.exists()) {
                            Image(
                                painter = rememberAsyncImagePainter(
                                    ImageRequest.Builder(LocalContext.current)
                                        .data(cachedAttachmentFile)
                                        .crossfade(true)
                                        .build()
                                ),
                                contentDescription = notification.attachmentName,
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 110.dp, max = 210.dp)
                                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isDownloadingAttachment) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = if (isPdf) Icons.Default.PictureAsPdf else Icons.Default.Photo,
                                    contentDescription = null,
                                    tint = if (isPdf) Color(0xFFDC2626) else PoliceThemeColors.navyText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = notification.attachmentName.ifBlank { if (isPdf) "PDF ලේඛනය" else "ඡායාරූපය" },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ChatAttachmentUtils.formatFileSize(notification.attachmentSizeBytes)} • විවෘත කිරීමට ඔබන්න",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    UserAvatar(
                        photoBase64 = notification.senderPhotoBase64,
                        displayName = notification.senderName.ifBlank { notification.senderRole },
                        size = 28.dp
                    )
                    Text(
                        text = "යැවූයේ: ${notification.senderName.ifBlank { notification.senderRole }}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (timeMs > 0L) {
                    Text(
                        text = DateTimeUtils.formatFullDateTime(timeMs),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun queryUriDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    } catch (_: Exception) {
        null
    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SendNotificationDialog(
    viewModel: PoliceViewModel,
    subordinates: List<AppUser>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val appUser by viewModel.appUser.collectAsStateWithLifecycle()
    val canSendAll = appUser?.role in listOf("OIC", "ADMIN_BRANCH", "MASTER_ADMIN")

    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var targetType by remember { mutableStateOf("STATION") } // "STATION", "USER", "ALL"
    var selectedOfficer by remember { mutableStateOf<AppUser?>(subordinates.firstOrNull()) }
    var officerDropdownExpanded by remember { mutableStateOf(false) }
    var isUrgent by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }

    var selectedAttachmentUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAttachmentLabel by remember { mutableStateOf("") }
    var selectedAttachmentIsPdf by remember { mutableStateOf(false) }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedAttachmentUri = uri
            selectedAttachmentIsPdf = false
            selectedAttachmentLabel = queryUriDisplayName(context, uri)
        }
    }

    val pickPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedAttachmentUri = uri
            selectedAttachmentIsPdf = true
            selectedAttachmentLabel = queryUriDisplayName(context, uri)
        }
    }

    val canSend = title.isNotBlank() &&
        (message.isNotBlank() || selectedAttachmentUri != null) &&
        !isSending &&
        (targetType != "USER" || selectedOfficer != null)

    AlertDialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Campaign, contentDescription = null, tint = PoliceThemeColors.navyText)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "දැනුම්දීමක් යවන්න",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PoliceThemeColors.navyText.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoDelete,
                            contentDescription = null,
                            tint = PoliceThemeColors.navyText,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ලිඛිත පණිවිඩ, ඡායාරූප හා PDF යැවිය හැක • දින 2 කින් ස්වයංක්‍රීයව ඉවත් වේ",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "ලැබිය යුතු පිරිස තෝරන්න:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = targetType == "STATION",
                        onClick = { targetType = "STATION" },
                        label = { Text("ස්ථානයට", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = targetType == "USER",
                        onClick = { targetType = "USER" },
                        enabled = subordinates.isNotEmpty(),
                        label = { Text("සාමාජිකයෙකුට", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                    )
                    if (canSendAll) {
                        FilterChip(
                            selected = targetType == "ALL",
                            onClick = { targetType = "ALL" },
                            label = { Text("සියලු දෙනාට", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                if (targetType == "USER") {
                    ExposedDropdownMenuBox(
                        expanded = officerDropdownExpanded,
                        onExpandedChange = { officerDropdownExpanded = !officerDropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedOfficer?.let { "${it.displayName} (${it.badgeNumber.ifBlank { it.email }})" }
                                ?: "නිලධාරියෙකු තෝරන්න",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("නිලධාරියා") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = officerDropdownExpanded)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                        )
                        ExposedDropdownMenu(
                            expanded = officerDropdownExpanded,
                            onDismissRequest = { officerDropdownExpanded = false }
                        ) {
                            subordinates.forEach { officer ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${officer.displayName} (${officer.rank.ifBlank { "Officer" }})")
                                    },
                                    onClick = {
                                        selectedOfficer = officer
                                        officerDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = !isUrgent,
                        onClick = { isUrgent = false },
                        label = { Text("සාමාන්‍ය (Normal)", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = isUrgent,
                        onClick = { isUrgent = true },
                        label = { Text("හදිසි (Urgent)", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 120) title = it },
                    label = { Text("මාතෘකාව (Title)") },
                    placeholder = { Text("උදා: හදිසි රැස්වීමක් / රාජකාරි උපදෙස්") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notification_title_input")
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { if (it.length <= 1000) message = it },
                    label = { Text("ලිඛිත පණිවිඩය (Written Notice)") },
                    placeholder = { Text("දැනුම් දීමට අවශ්‍ය විස්තර මෙහි ලියන්න...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notification_message_input")
                )

                // Photo & PDF attachment selectors
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            pickPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isSending,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notification_pick_photo_btn")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ඡායාරූපයක්", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }

                    OutlinedButton(
                        onClick = {
                            pickPdfLauncher.launch(arrayOf("application/pdf"))
                        },
                        enabled = !isSending,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notification_pick_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFDC2626))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PDF ගොනුවක්", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }

                if (selectedAttachmentUri != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (selectedAttachmentIsPdf) Icons.Default.PictureAsPdf else Icons.Default.Photo,
                                contentDescription = null,
                                tint = if (selectedAttachmentIsPdf) Color(0xFFDC2626) else PoliceThemeColors.navyText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = selectedAttachmentLabel.ifBlank { "ඇමුණුම" },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    selectedAttachmentUri = null
                                    selectedAttachmentLabel = ""
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove attachment", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    isSending = true
                    val safeMsg = message.trim().ifBlank {
                        if (selectedAttachmentIsPdf) "PDF ලේඛනය: ${selectedAttachmentLabel.ifBlank { title.trim() }}"
                        else "ඡායාරූප දැනුම්දීම: ${selectedAttachmentLabel.ifBlank { title.trim() }}"
                    }
                    viewModel.sendNotification(
                        title = title,
                        message = safeMsg,
                        targetType = targetType,
                        targetUid = selectedOfficer?.uid ?: "",
                        priority = if (isUrgent) "URGENT" else "NORMAL",
                        attachmentUri = selectedAttachmentUri,
                        onSuccess = {
                            isSending = false
                            onDismiss()
                        },
                        onError = {
                            isSending = false
                        }
                    )
                },
                enabled = canSend,
                modifier = Modifier.testTag("send_notification_confirm_btn")
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("යවන්න (Send)")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSending
            ) {
                Text("අවලංගු කරන්න")
            }
        }
    )
}

