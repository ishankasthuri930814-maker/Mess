package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.data.StationBulletin
import com.example.data.WarrantWantedRecord
import com.example.ui.theme.BadgeGoldBright
import com.example.ui.theme.DutyActiveGreen
import com.example.ui.theme.DutyOffOrange
import com.example.ui.theme.PoliceNavyDark
import com.example.ui.theme.PoliceNavyPrimary
import com.example.ui.theme.PoliceThemeColors
import com.example.util.ChatAttachmentUtils
import com.example.util.DateTimeUtils
import kotlinx.coroutines.launch
import java.io.File

private sealed class OpenedBulletinMedia {
    data class ImageViewer(val file: File, val title: String) : OpenedBulletinMedia()
    data class PdfViewer(val file: File, val title: String) : OpenedBulletinMedia()
    data class GenericViewer(val file: File, val title: String, val mimeType: String) : OpenedBulletinMedia()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarrantsNoticesDialog(
    viewModel: PoliceViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val bulletins by viewModel.stationBulletins.collectAsStateWithLifecycle()
    val activeAiWarrants by viewModel.activeWarrantsWanted.collectAsStateWithLifecycle()
    val warrantAiSaving by viewModel.warrantAiSaving.collectAsStateWithLifecycle()
    val bulletinError by viewModel.stationBulletinError.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.bulletinUploadProgress.collectAsStateWithLifecycle()
    val appUser by viewModel.appUser.collectAsStateWithLifecycle()
    val stationAllUsers by viewModel.stationAllUsers.collectAsStateWithLifecycle()

    val stationUserPhotoMap = remember(stationAllUsers) {
        stationAllUsers.associate { it.uid to it.profilePhotoBase64 }
    }
    val myUid = appUser?.uid.orEmpty()
    val isOic = appUser?.role == "OIC"

    var selectedCategory by remember { mutableStateOf("AI_WANTED") }
    var searchQuery by remember { mutableStateOf("") }
    var isComposerOpen by remember { mutableStateOf(false) }
    var isAiWarrantComposerOpen by remember { mutableStateOf(false) }
    var isFieldInspectorOpen by remember { mutableStateOf(false) }
    var aiPhotoPreview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var bulletinToDelete by remember { mutableStateOf<StationBulletin?>(null) }
    var downloadingBulletinId by remember { mutableStateOf<String?>(null) }
    var actionErrorMsg by remember { mutableStateOf<String?>(null) }
    var openedMedia by remember { mutableStateOf<OpenedBulletinMedia?>(null) }
    var cacheTick by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        viewModel.setBulletinDialogOpen(true)
        onDispose {
            viewModel.setBulletinDialogOpen(false)
        }
    }

    LaunchedEffect(bulletins) {
        viewModel.markBulletinsAsRead()
    }

    val filteredBulletins = remember(bulletins, selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        bulletins.filter { b ->
            val catMatch = selectedCategory == "ALL" || b.category == selectedCategory
            val qMatch = q.isBlank() ||
                b.title.lowercase().contains(q) ||
                b.referenceNumber.lowercase().contains(q) ||
                b.description.lowercase().contains(q) ||
                b.senderName.lowercase().contains(q)
            catMatch && qMatch
        }
    }

    val filteredAiWarrants = remember(activeAiWarrants, searchQuery) {
        val q = searchQuery.trim().lowercase()
        activeAiWarrants.filter { w ->
            q.isBlank() ||
                w.title.lowercase().contains(q) ||
                w.targetName.lowercase().contains(q) ||
                w.idNumber.lowercase().contains(q) ||
                w.vehicleNumber.lowercase().contains(q) ||
                w.aiExtractedSummary.lowercase().contains(q)
        }
    }

    fun openAttachment(bulletin: StationBulletin, shareAfterDownload: Boolean = false) {
        actionErrorMsg = null
        val cached = viewModel.getCachedBulletinAttachmentFile(bulletin)
        if (cached != null) {
            if (shareAfterDownload) {
                shareFileWithSystemChooser(
                    context = context,
                    file = cached,
                    mimeType = bulletin.attachmentMimeType,
                    title = bulletin.title
                )
            } else {
                when (bulletin.attachmentType.uppercase()) {
                    "IMAGE" -> openedMedia = OpenedBulletinMedia.ImageViewer(cached, bulletin.title)
                    "PDF" -> openedMedia = OpenedBulletinMedia.PdfViewer(cached, bulletin.attachmentName.ifBlank { bulletin.title })
                    else -> openedMedia = OpenedBulletinMedia.GenericViewer(
                        file = cached,
                        title = bulletin.attachmentName.ifBlank { bulletin.title },
                        mimeType = bulletin.attachmentMimeType
                    )
                }
            }
            return
        }
        downloadingBulletinId = bulletin.id
        coroutineScope.launch {
            val res = viewModel.resolveBulletinAttachmentFile(bulletin)
            downloadingBulletinId = null
            if (res.isSuccess) {
                cacheTick++
                val file = res.getOrThrow()
                if (shareAfterDownload) {
                    shareFileWithSystemChooser(
                        context = context,
                        file = file,
                        mimeType = bulletin.attachmentMimeType,
                        title = bulletin.title
                    )
                } else {
                    when (bulletin.attachmentType.uppercase()) {
                        "IMAGE" -> openedMedia = OpenedBulletinMedia.ImageViewer(file, bulletin.title)
                        "PDF" -> openedMedia = OpenedBulletinMedia.PdfViewer(file, bulletin.attachmentName.ifBlank { bulletin.title })
                        else -> openedMedia = OpenedBulletinMedia.GenericViewer(
                            file = file,
                            title = bulletin.attachmentName.ifBlank { bulletin.title },
                            mimeType = bulletin.attachmentMimeType
                        )
                    }
                }
            } else {
                actionErrorMsg = res.exceptionOrNull()?.localizedMessage ?: "ගොනුව බාගත කිරීමට නොහැකි විය."
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PoliceNavyDark)
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDC2626).copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Gavel,
                            contentDescription = null,
                            tint = BadgeGoldBright,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "වරෙන්තු සහ වැදගත් දැන්වීම්",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "සියලු නිලධාරීන්ට Real-Time පෙනෙන ස්ථානීය පුවරුව",
                            color = BadgeGoldBright,
                            fontSize = 10.5.sp
                        )
                    }
                    IconButton(
                        onClick = { isFieldInspectorOpen = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_field_inspector_from_warrants_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DocumentScanner,
                            contentDescription = "AI ක්ෂේත්‍ර පරීක්ෂාව",
                            tint = BadgeGoldBright
                        )
                    }
                    Button(
                        onClick = {
                            if (selectedCategory == "AI_WANTED") {
                                isAiWarrantComposerOpen = true
                            } else {
                                isComposerOpen = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BadgeGoldBright,
                            contentColor = PoliceNavyDark
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("open_bulletin_composer_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("එක් කරන්න", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_bulletin_dialog_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    // Search + Filter Chips
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("වරෙන්තු අංකය, නම හෝ දැන්වීම සොයන්න...", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bulletin_search_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val warrantCount = bulletins.count { it.category == StationBulletin.CATEGORY_WARRANT }
                            val noticeCount = bulletins.count { it.category == StationBulletin.CATEGORY_IMPORTANT_NOTICE }
                            val wantedCount = bulletins.count { it.category == StationBulletin.CATEGORY_MISSING_WANTED }
                            val trafficCount = bulletins.count { it.category == StationBulletin.CATEGORY_TRAFFIC_ORDER }

                            val chips = listOf(
                                "AI_WANTED" to "🤖 AI Wanted/වරෙන්තු (${activeAiWarrants.size})",
                                "ALL" to "පුවරුව (${bulletins.size})",
                                StationBulletin.CATEGORY_WARRANT to "වරෙන්තු ($warrantCount)",
                                StationBulletin.CATEGORY_IMPORTANT_NOTICE to "දැන්වීම් ($noticeCount)",
                                StationBulletin.CATEGORY_MISSING_WANTED to "සොයන ($wantedCount)",
                                StationBulletin.CATEGORY_TRAFFIC_ORDER to "රථවාහන ($trafficCount)"
                            )
                            chips.forEach { (key, label) ->
                                FilterChip(
                                    selected = selectedCategory == key,
                                    onClick = { selectedCategory = key },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (key == StationBulletin.CATEGORY_WARRANT || key == "AI_WANTED") Color(0xFFDC2626) else PoliceNavyPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    val errToShow = actionErrorMsg ?: bulletinError
                    if (!errToShow.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(errToShow, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                                IconButton(onClick = { actionErrorMsg = null }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }

                    if (selectedCategory == "AI_WANTED") {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFDC2626).copy(alpha = 0.08f)),
                                    border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.45f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "AI වරෙන්තු / WANTED ගබඩාව (දින 30ක් සුරැකේ)",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.5.sp,
                                            color = Color(0xFFB91C1C)
                                        )
                                        Text(
                                            text = "OIC, Admin හෝ නිලධාරියෙකු මෙහි වරෙන්තු නමක්/ඡායාරූපයක් එක් කළ විට එය AI මගින් විශ්ලේෂණය වී මාසයක් ගබඩා වන අතර අනෙක් අයට Phone Notification යවයි.",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { isAiWarrantComposerOpen = true },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("add_ai_warrant_btn")
                                            ) {
                                                Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("AI වරෙන්තු එක් කරන්න", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = { isFieldInspectorOpen = true },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("open_ai_check_from_list_btn")
                                            ) {
                                                Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("සැක ID/වාහන සසඳන්න", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            if (filteredAiWarrants.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "සක්‍රීය AI වරෙන්තු හෝ WANTED දත්ත නොමැත.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            } else {
                                items(filteredAiWarrants, key = { it.id.ifBlank { it.createdAtMs.toString() } }) { rec ->
                                    AiWarrantWantedCard(
                                        record = rec,
                                        canManage = isOic || rec.createdByUid == myUid,
                                        onViewPhoto = {
                                            if (rec.photoBase64.isNotBlank()) {
                                                aiPhotoPreview = "b64:${rec.photoBase64}" to (rec.targetName.ifBlank { rec.title })
                                            }
                                        },
                                        onToggleStatus = { viewModel.toggleWarrantWantedStatus(rec) },
                                        onDelete = { viewModel.deleteWarrantWantedRecord(rec) }
                                    )
                                }
                            }
                        }
                    } else if (filteredBulletins.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.Gavel,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(56.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "වරෙන්තු හෝ වැදගත් දැන්වීම් තවම නොමැත",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "ඕනෑම නිලධාරියෙකුට වරෙන්තු ඡායාරූප, PDF හෝ වැදගත් දැන්වීම් මෙහි ප්‍රකාශයට පත් කළ හැක.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = { isComposerOpen = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = PoliceNavyPrimary)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("පළමු දැන්වීම / වරෙන්තුව එක් කරන්න")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredBulletins, key = { it.id.ifBlank { "${it.createdAtMs}_${it.title}" } }) { item ->
                                val cachedFile = remember(item.id, cacheTick) {
                                    viewModel.getCachedBulletinAttachmentFile(item)
                                }
                                val senderPhoto = item.senderPhotoBase64.ifBlank {
                                    stationUserPhotoMap[item.senderUid].orEmpty()
                                }
                                StationBulletinCard(
                                    bulletin = item,
                                    senderPhotoBase64 = senderPhoto,
                                    canDelete = isOic || item.senderUid == myUid,
                                    cachedFile = cachedFile,
                                    isDownloading = downloadingBulletinId == item.id,
                                    onOpenAttachment = { openAttachment(item, shareAfterDownload = false) },
                                    onShareAttachment = { openAttachment(item, shareAfterDownload = true) },
                                    onToggleWarrantStatus = { viewModel.toggleBulletinWarrantStatus(item) },
                                    onRequestDelete = { bulletinToDelete = item }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isComposerOpen) {
        PublishBulletinDialog(
            uploadProgress = uploadProgress,
            onDismiss = { isComposerOpen = false },
            onPublish = { category, title, refNo, desc, isUrgent, uri, onErr ->
                viewModel.publishStationBulletin(
                    category = category,
                    title = title,
                    referenceNumber = refNo,
                    description = desc,
                    isUrgent = isUrgent,
                    attachmentUri = uri,
                    onSuccess = { isComposerOpen = false },
                    onError = onErr
                )
            }
        )
    }

    bulletinToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { bulletinToDelete = null },
            title = { Text("දැන්වීම / වරෙන්තුව ඉවත් කරන්නද?", fontWeight = FontWeight.Bold) },
            text = { Text("\"${target.title}\" ස්ථානීය පුවරුවෙන් ඉවත් වනු ඇත.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteStationBulletin(target)
                        bulletinToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("ඉවත් කරන්න")
                }
            },
            dismissButton = {
                TextButton(onClick = { bulletinToDelete = null }) {
                    Text("අවලංගු")
                }
            }
        )
    }

    if (isAiWarrantComposerOpen) {
        AddAiWarrantWantedDialog(
            isSaving = warrantAiSaving,
            onDismiss = { isAiWarrantComposerOpen = false },
            onSubmit = { category, title, targetName, idNum, plateNum, desc, uri, onErr ->
                viewModel.addWarrantWantedWithAi(
                    category = category,
                    title = title,
                    targetName = targetName,
                    idNumber = idNum,
                    vehicleNumber = plateNum,
                    description = desc,
                    photoUri = uri,
                    onSuccess = {
                        isAiWarrantComposerOpen = false
                        selectedCategory = "AI_WANTED"
                    },
                    onError = onErr
                )
            }
        )
    }

    if (isFieldInspectorOpen) {
        FieldAiInspectorDialog(
            viewModel = viewModel,
            onOpenWarrantsBoard = { selectedCategory = "AI_WANTED" },
            onDismiss = { isFieldInspectorOpen = false }
        )
    }

    aiPhotoPreview?.let { (path, title) ->
        PhotoViewerDialog(
            photoPath = path,
            title = title,
            onDismiss = { aiPhotoPreview = null }
        )
    }

    when (val media = openedMedia) {
        is OpenedBulletinMedia.ImageViewer -> {
            PhotoViewerDialog(
                photoPath = media.file.absolutePath,
                title = media.title,
                onDismiss = { openedMedia = null }
            )
        }
        is OpenedBulletinMedia.PdfViewer -> {
            InAppPdfViewerDialog(
                file = media.file,
                title = media.title,
                expiresAtMs = Long.MAX_VALUE,
                onDismiss = { openedMedia = null }
            )
        }
        is OpenedBulletinMedia.GenericViewer -> {
            InAppFileViewerDialog(
                file = media.file,
                title = media.title,
                mimeType = media.mimeType,
                expiresAtMs = Long.MAX_VALUE,
                onDismiss = { openedMedia = null }
            )
        }
        null -> Unit
    }
}

@Composable
private fun StationBulletinCard(
    bulletin: StationBulletin,
    senderPhotoBase64: String,
    canDelete: Boolean,
    cachedFile: File?,
    isDownloading: Boolean,
    onOpenAttachment: () -> Unit,
    onShareAttachment: () -> Unit,
    onToggleWarrantStatus: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val categoryColor = when (bulletin.category) {
        StationBulletin.CATEGORY_WARRANT -> Color(0xFFDC2626)
        StationBulletin.CATEGORY_MISSING_WANTED -> Color(0xFFD97706)
        StationBulletin.CATEGORY_TRAFFIC_ORDER -> Color(0xFF0284C7)
        else -> PoliceNavyPrimary
    }
    val borderStroke = when {
        bulletin.isWarrant() && !bulletin.isExecuted() -> BorderStroke(1.5.dp, Color(0xFFDC2626).copy(alpha = 0.55f))
        bulletin.isUrgent() -> BorderStroke(1.5.dp, DutyOffOrange.copy(alpha = 0.6f))
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Badges Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = categoryColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = bulletin.formatCategorySinhala(),
                            color = categoryColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (bulletin.isUrgent()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFDC2626)
                        ) {
                            Text(
                                text = "🚨 හදිසි",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (bulletin.isWarrant()) {
                        val executed = bulletin.isExecuted()
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (executed) DutyActiveGreen.copy(alpha = 0.16f) else Color(0xFFFEF2F2)
                        ) {
                            Text(
                                text = if (executed) "✓ ක්‍රියාත්මක කළා" else "● සක්‍රීය වරෙන්තුව",
                                color = if (executed) PoliceThemeColors.greenText else Color(0xFFB91C1C),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (canDelete) {
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete bulletin",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Title & Ref
            Text(
                text = bulletin.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (bulletin.referenceNumber.isNotBlank()) {
                Text(
                    text = "අංකය (Ref/Case): ${bulletin.referenceNumber}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PoliceThemeColors.navyText
                )
            }

            if (bulletin.description.isNotBlank()) {
                Text(
                    text = bulletin.description,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
            }

            // Attachment Preview / Download Card
            if (bulletin.hasAttachment()) {
                val attType = bulletin.attachmentType.uppercase()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAttachment() }
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (attType == "IMAGE" && cachedFile != null) {
                            Image(
                                painter = rememberAsyncImagePainter(model = cachedFile),
                                contentDescription = bulletin.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when (attType) {
                                            "PDF" -> Color(0xFFDC2626).copy(alpha = 0.14f)
                                            "IMAGE" -> Color(0xFF0284C7).copy(alpha = 0.14f)
                                            else -> PoliceNavyPrimary.copy(alpha = 0.14f)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (attType) {
                                        "PDF" -> Icons.Default.PictureAsPdf
                                        "IMAGE" -> Icons.Default.Image
                                        else -> Icons.Default.AttachFile
                                    },
                                    contentDescription = null,
                                    tint = when (attType) {
                                        "PDF" -> Color(0xFFDC2626)
                                        "IMAGE" -> Color(0xFF0284C7)
                                        else -> PoliceThemeColors.navyText
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bulletin.attachmentName.ifBlank {
                                        if (attType == "PDF") "වරෙන්තු / දැන්වීම් PDF" else "ඇමිණු ගොනුව"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ChatAttachmentUtils.formatFileSize(bulletin.attachmentSizeBytes)} • ${
                                        if (cachedFile != null) "විවෘත කිරීමට ඔබන්න" else "බාගෙන බැලීමට ඔබන්න"
                                    }",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isDownloading) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            } else {
                                IconButton(onClick = onShareAttachment, modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = "Share attachment",
                                        tint = PoliceThemeColors.navyText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = "View attachment",
                                    tint = PoliceThemeColors.navyText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Sender & Timestamp + Warrant Execute Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    UserAvatar(
                        photoBase64 = senderPhotoBase64,
                        displayName = bulletin.senderName,
                        size = 28.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = bulletin.formatSenderHeader(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val ts = bulletin.effectiveTimestampMs()
                        Text(
                            text = "${DateTimeUtils.formatDate(ts)} • ${DateTimeUtils.formatTime(ts)}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (bulletin.isWarrant()) {
                    OutlinedButton(
                        onClick = onToggleWarrantStatus,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        border = BorderStroke(
                            1.dp,
                            if (bulletin.isExecuted()) MaterialTheme.colorScheme.outline else DutyActiveGreen
                        )
                    ) {
                        Icon(
                            imageVector = if (bulletin.isExecuted()) Icons.Default.Refresh else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (bulletin.isExecuted()) MaterialTheme.colorScheme.onSurfaceVariant else PoliceThemeColors.greenText,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (bulletin.isExecuted()) "සක්‍රීය කරන්න" else "ක්‍රියාත්මක කළා",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (bulletin.isExecuted()) MaterialTheme.colorScheme.onSurfaceVariant else PoliceThemeColors.greenText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PublishBulletinDialog(
    uploadProgress: Float?,
    onDismiss: () -> Unit,
    onPublish: (
        category: String,
        title: String,
        referenceNumber: String,
        description: String,
        isUrgent: Boolean,
        attachmentUri: Uri?,
        onError: (String) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    var category by remember { mutableStateOf(StationBulletin.CATEGORY_WARRANT) }
    var title by remember { mutableStateOf("") }
    var referenceNumber by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isUrgent by remember { mutableStateOf(true) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "ඇමුණුම"
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedFileName = resolveDisplayName(uri)
            formError = null
        }
    }

    val pickDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedFileName = resolveDisplayName(uri)
            formError = null
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val camUri = pendingCameraUri
        if (success && camUri != null) {
            selectedUri = camUri
            selectedFileName = "වරෙන්තු_ඡායාරූපය.jpg"
            formError = null
        }
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "bulletin_cam_tmp").apply { mkdirs() }
        val file = File(dir, "warrant_cam_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            formError = "ඡායාරූප ගැනීමට Camera අවසරය අවශ්‍ය වේ."
        }
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(20.dp)),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "නව වරෙන්තුවක් / දැන්වීමක් යවන්න",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = PoliceThemeColors.navyText
                    )
                    IconButton(onClick = { if (!isSubmitting) onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Category Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        StationBulletin.CATEGORY_WARRANT to "වරෙන්තු",
                        StationBulletin.CATEGORY_IMPORTANT_NOTICE to "වැදගත් දැන්වීමක්",
                        StationBulletin.CATEGORY_MISSING_WANTED to "සොයන / අතුරුදහන්",
                        StationBulletin.CATEGORY_TRAFFIC_ORDER to "රථවාහන / නියෝග"
                    ).forEach { (key, lbl) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        formError = null
                    },
                    label = { Text("මාතෘකාව / සැකකරුගේ නම *") },
                    placeholder = { Text("උදා: විවෘත වරෙන්තු - කමල් පෙරේරා / විශේෂ රාජකාරි නියෝගය") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulletin_title_input")
                )

                OutlinedTextField(
                    value = referenceNumber,
                    onValueChange = { referenceNumber = it },
                    label = { Text("වරෙන්තු / නඩු / ලිපි අංකය") },
                    placeholder = { Text("උදා: B/1245/2026 හෝ MCR-45") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulletin_ref_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("විස්තර / හැඳුනුම් ලක්ෂණ / උපදෙස්") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulletin_desc_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "🚨 හදිසි ප්‍රමුඛතාවය (Urgent Alert)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = isUrgent,
                        onCheckedChange = { isUrgent = it }
                    )
                }

                Text(
                    text = "ඡායාරූප හෝ PDF / ලේඛන අමුණන්න (උපරිම 10 MB):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                launchCamera()
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("කැමරාව", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }

                    OutlinedButton(
                        onClick = {
                            pickImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Photo, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("ඡායාරූප", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }

                    OutlinedButton(
                        onClick = {
                            pickDocLauncher.launch(arrayOf("application/pdf", "image/*", "*/*"))
                        },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("PDF / ගොනු", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }

                if (selectedUri != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PoliceNavyPrimary.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, tint = PoliceThemeColors.navyText, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = selectedFileName ?: "තෝරාගත් ගොනුව",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    selectedUri = null
                                    selectedFileName = null
                                },
                                enabled = !isSubmitting,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove attachment", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (uploadProgress != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { uploadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "උඩුගත වෙමින් පවතී... ${(uploadProgress * 100).toInt()}%",
                            fontSize = 11.sp,
                            color = PoliceThemeColors.navyText
                        )
                    }
                }

                if (!formError.isNullOrBlank()) {
                    Text(
                        text = formError!!,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        if (title.isBlank()) {
                            formError = "කරුණාකර මාතෘකාව ඇතුළත් කරන්න."
                            return@Button
                        }
                        isSubmitting = true
                        formError = null
                        onPublish(
                            category,
                            title,
                            referenceNumber,
                            description,
                            isUrgent,
                            selectedUri
                        ) { err ->
                            isSubmitting = false
                            formError = err
                        }
                    },
                    enabled = !isSubmitting && title.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PoliceNavyPrimary),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("publish_bulletin_submit_btn")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("යවමින් පවතී...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("සියලු දෙනාටම Real-Time යවන්න", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun AiWarrantWantedCard(
    record: WarrantWantedRecord,
    canManage: Boolean,
    onViewPhoto: () -> Unit,
    onToggleStatus: () -> Unit,
    onDelete: () -> Unit
) {
    val isExecuted = record.status == "EXECUTED"
    val catLabel = when (record.category) {
        WarrantWantedRecord.CATEGORY_WANTED_VEHICLE -> "WANTED වාහනය"
        WarrantWantedRecord.CATEGORY_WANTED_PERSON -> "WANTED පුද්ගලයා"
        else -> "වරෙන්තුව (WARRANT)"
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (!isExecuted) 1.5.dp else 1.dp,
            color = if (!isExecuted) Color(0xFFDC2626).copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (record.photoBase64.isNotBlank()) {
                    Base64ThumbnailImage(
                        base64 = record.photoBase64,
                        contentDescription = record.targetName.ifBlank { record.title },
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onViewPhoto() }
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isExecuted) DutyActiveGreen else Color(0xFFDC2626)
                        ) {
                            Text(
                                text = if (isExecuted) "ක්‍රියාත්මකයි ✓" else catLabel,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = BadgeGoldBright.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "දින ${record.remainingDays()} ඉතිරි",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = PoliceThemeColors.navyText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = record.targetName.ifBlank { record.title },
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val ids = listOfNotNull(
                        record.idNumber.takeIf { it.isNotBlank() }?.let { "NIC/ID: $it" },
                        record.vehicleNumber.takeIf { it.isNotBlank() }?.let { "වාහන: $it" }
                    ).joinToString(" • ")
                    if (ids.isNotBlank()) {
                        Text(ids, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB91C1C))
                    }
                }
            }
            if (record.aiExtractedSummary.isNotBlank()) {
                Text(
                    text = "🤖 AI සාරාංශය: ${record.aiExtractedSummary}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (record.aiVisualTraits.isNotBlank()) {
                Text(
                    text = "ලක්ෂණ: ${record.aiVisualTraits}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${record.createdByName} • ${DateTimeUtils.formatFullDateTime(record.effectiveCreatedAtMs())}",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (canManage) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onToggleStatus) {
                            Text(if (isExecuted) "නැවත සක්‍රීය" else "අත්අඩංගුවට ගත්තා", fontSize = 11.sp)
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAiWarrantWantedDialog(
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        category: String,
        title: String,
        targetName: String,
        idNumber: String,
        vehicleNumber: String,
        description: String,
        photoUri: Uri?,
        onError: (String) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    var category by remember { mutableStateOf(WarrantWantedRecord.CATEGORY_WANTED_PERSON) }
    var targetName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var idNumber by remember { mutableStateOf("") }
    var vehicleNumber by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    fun createPhotoUri(): Uri {
        val dir = File(context.cacheDir, "warrant_ai_tmp").apply { mkdirs() }
        val file = File.createTempFile("warrant_", ".jpg", dir)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) selectedUri = uri }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok -> if (ok && tempCameraUri != null) selectedUri = tempCameraUri }

    val camPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val u = createPhotoUri()
            tempCameraUri = u
            cameraLauncher.launch(u)
        }
    }

    Dialog(onDismissRequest = { if (!isSaving) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "AI වරෙන්තු / WANTED එක් කරන්න",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFB91C1C)
                )
                Text(
                    text = "ඡායාරූපය හා විස්තර AI මගින් විශ්ලේෂණය කර දින 30ක් සඳහා ගබඩා වේ & අනෙක් නිලධාරීන්ට real-time Phone Notification යවයි.",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        WarrantWantedRecord.CATEGORY_WANTED_PERSON to "සොයන පුද්ගල",
                        WarrantWantedRecord.CATEGORY_WANTED_VEHICLE to "සොයන වාහන",
                        WarrantWantedRecord.CATEGORY_WARRANT to "වරෙන්තුව"
                    ).forEach { (key, lbl) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(lbl, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                val u = createPhotoUri(); tempCameraUri = u; cameraLauncher.launch(u)
                            } else {
                                camPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("කැමරාව", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !isSaving,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ගැලරිය", fontSize = 12.sp)
                    }
                }

                selectedUri?.let { uri ->
                    Image(
                        painter = rememberAsyncImagePainter(uri),
                        contentDescription = "Selected photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                OutlinedTextField(
                    value = targetName,
                    onValueChange = { targetName = it },
                    label = { Text("පුද්ගලයාගේ නම / වරෙන්තු නම") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ai_warrant_name_input")
                )
                OutlinedTextField(
                    value = idNumber,
                    onValueChange = { idNumber = it.uppercase() },
                    label = { Text("ජා.හැ. අංකය (NIC / Passport - තිබේ නම්)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ai_warrant_nic_input")
                )
                OutlinedTextField(
                    value = vehicleNumber,
                    onValueChange = { vehicleNumber = it.uppercase() },
                    label = { Text("වාහන අංකය (Vehicle Plate - තිබේ නම්)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ai_warrant_plate_input")
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("වරෙන්තු අංකය / මාතෘකාව") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("විස්තර / වරද / රූප ලක්ෂණ") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!formError.isNullOrBlank()) {
                    Text(formError!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss, enabled = !isSaving) {
                        Text("අවලංගු")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            formError = null
                            onSubmit(category, title, targetName, idNumber, vehicleNumber, description, selectedUri) {
                                formError = it
                            }
                        },
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("ai_warrant_submit_btn")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AI විශ්ලේෂණය වෙමින්...")
                        } else {
                            Text("AI විශ්ලේෂණය කර සුරකින්න")
                        }
                    }
                }
            }
        }
    }
}
