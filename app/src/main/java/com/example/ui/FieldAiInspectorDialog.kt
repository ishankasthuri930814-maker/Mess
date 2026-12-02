package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.data.DatabaseMatchItem
import com.example.data.FieldAnalysisUiResult
import com.example.data.FieldInspectionRecord
import com.example.data.WarrantMatchCandidateResult
import com.example.data.WarrantWantedRecord
import com.example.ui.theme.BadgeGoldBright
import com.example.ui.theme.DutyActiveGreen
import com.example.ui.theme.PoliceNavyDark
import com.example.ui.theme.PoliceNavyPrimary
import com.example.ui.theme.PoliceThemeColors
import com.example.util.DateTimeUtils
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldAiInspectorDialog(
    viewModel: PoliceViewModel,
    initialMode: String = "ID_OR_PERSON", // "ID_OR_PERSON" or "VEHICLE"
    onOpenWarrantsBoard: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isLoading by viewModel.fieldAnalysisLoading.collectAsStateWithLifecycle()
    val analysisResult by viewModel.latestFieldAnalysisResult.collectAsStateWithLifecycle()
    val analysisError by viewModel.fieldAnalysisError.collectAsStateWithLifecycle()
    val activeWarrants by viewModel.activeWarrantsWanted.collectAsStateWithLifecycle()
    val inspectionHistory by viewModel.fieldInspections.collectAsStateWithLifecycle()

    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }
    var capturedPreviewUri by remember { mutableStateOf<Uri?>(null) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var viewerPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }
    val listState = rememberLazyListState()

    fun createInspectionTempUri(): Uri {
        val dir = File(context.cacheDir, "ai_inspection_tmp").apply { mkdirs() }
        val file = File.createTempFile("inspect_", ".jpg", dir)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            capturedPreviewUri = uri
            viewModel.runFieldPhotoInspectionAndMatch(photoUri = uri, modeHint = selectedMode)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = tempCameraUri
        if (success && uri != null) {
            capturedPreviewUri = uri
            viewModel.runFieldPhotoInspectionAndMatch(photoUri = uri, modeHint = selectedMode)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createInspectionTempUri()
            tempCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    fun launchCameraCapture() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            val uri = createInspectionTempUri()
            tempCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(analysisResult, analysisError) {
        if (analysisResult != null || !analysisError.isNullOrBlank()) {
            listState.animateScrollToItem(1)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearFieldAnalysisState()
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
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(BadgeGoldBright.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DocumentScanner,
                            contentDescription = "AI Inspection",
                            tint = BadgeGoldBright,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "සජීවී AI පරීක්ෂාව (ID / පුද්ගල / වාහන)",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "සජීවී විශ්ලේෂණය & දත්ත පද්ධති සැසඳුම (${activeWarrants.size} සක්‍රීය වරෙන්තු)",
                            color = BadgeGoldBright,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_ai_inspector_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "වසන්න", tint = Color.White)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Compact Mode Selection + Capture Controls Card
                    item(key = "controls_card") {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "පරීක්ෂා කළ යුතු අංශය තෝරන්න:",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PoliceThemeColors.navyText
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedMode == "ID_OR_PERSON",
                                        onClick = { selectedMode = "ID_OR_PERSON" },
                                        leadingIcon = {
                                            Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = {
                                            Text(
                                                "ID / පුද්ගල",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ai_mode_id_person_chip")
                                    )
                                    FilterChip(
                                        selected = selectedMode == "VEHICLE",
                                        onClick = { selectedMode = "VEHICLE" },
                                        leadingIcon = {
                                            Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = {
                                            Text(
                                                "වාහන පරීක්ෂාව",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ai_mode_vehicle_chip")
                                    )
                                }

                                Text(
                                    text = if (selectedMode == "VEHICLE") {
                                        "වාහනයේ ඡායාරූපයක් ගන්න: වාහන අංකය, වර්ගය/මාදිලිය, වර්ණය AI මගින් හඳුනාගෙන ස්ථාන වාහන/වරෙන්තු/Running Chart සමඟ සසඳයි."
                                    } else {
                                        "හැඳුනුම්පතක් හෝ පුද්ගල ඡායාරූපයක් ගන්න: ID අංකය, නම, ලිපිනය සහ ලක්ෂණ සජීවීව ලබාගෙන දත්ත පද්ධතිය හා WANTED ලැයිස්තුව සමඟ සසඳයි."
                                    },
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { launchCameraCapture() },
                                        enabled = !isLoading,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = PoliceNavyPrimary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("ai_inspector_camera_btn")
                                    ) {
                                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("කැමරාව", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            galleryLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        enabled = !isLoading,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("ai_inspector_gallery_btn")
                                    ) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("ගැලරියෙන්", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }

                                TextButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenWarrantsBoard()
                                    },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("වරෙන්තු / WANTED ලැයිස්තුව (${activeWarrants.size}) බලන්න", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 2. Captured Photo Preview + Loading Indicator
                    if (capturedPreviewUri != null || isLoading) {
                        item(key = "preview_card") {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    capturedPreviewUri?.let { uri ->
                                        Image(
                                            painter = rememberAsyncImagePainter(uri),
                                            contentDescription = "Captured inspection photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(190.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                    }
                                    if (isLoading) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
                                            Column {
                                                Text(
                                                    text = "AI පද්ධතිය සජීවීව විශ්ලේෂණය කරමින් පවතී...",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = PoliceThemeColors.navyText
                                                )
                                                Text(
                                                    text = "ID/නම/ලිපිනය හෝ වාහන අංකය/මාදිලිය හඳුනාගෙන දත්ත පද්ධතිය සමඟ සසඳයි.",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Error Card with Retry Action
                    if (!analysisError.isNullOrBlank()) {
                        item(key = "error_card") {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        Text(
                                            text = analysisError.orEmpty(),
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            fontSize = 12.5.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    capturedPreviewUri?.let { uri ->
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.runFieldPhotoInspectionAndMatch(photoUri = uri, modeHint = selectedMode)
                                            },
                                            modifier = Modifier.align(Alignment.End)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("නැවත විශ්ලේෂණය කරන්න", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Real-Time Analysis Result Card
                    analysisResult?.let { res ->
                        item(key = "result_card") {
                            AiAnalysisResultCard(
                                result = res,
                                onViewWarrantPhoto = { warrant ->
                                    if (warrant.photoBase64.isNotBlank()) {
                                        viewerPhoto = "b64:${warrant.photoBase64}" to warrant.targetName.ifBlank { warrant.title }
                                    }
                                },
                                onViewDbPhoto = { title, b64 ->
                                    if (b64.isNotBlank()) {
                                        viewerPhoto = "b64:$b64" to title
                                    }
                                }
                            )
                        }
                    }

                    // 4. Past Field Inspections Feed
                    item(key = "history_header") {
                        Text(
                            text = "මෑතකදී සිදු කළ AI පරීක්ෂණ (${inspectionHistory.size})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = PoliceThemeColors.navyText,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    if (inspectionHistory.isEmpty()) {
                        item(key = "history_empty") {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Text(
                                    text = "තවමත් ක්ෂේත්‍ර AI පරීක්ෂණ වාර්තා නොමැත.",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(inspectionHistory, key = { it.id.ifBlank { it.createdAtMs.toString() } }) { rec ->
                            FieldInspectionHistoryCard(
                                record = rec,
                                onOpenPhoto = {
                                    if (rec.capturedPhotoBase64.isNotBlank()) {
                                        viewerPhoto = "b64:${rec.capturedPhotoBase64}" to (rec.extractedName.ifBlank { rec.extractedVehicleNumber }.ifBlank { "පරීක්ෂණ ඡායාරූපය" })
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    viewerPhoto?.let { (path, title) ->
        PhotoViewerDialog(
            photoPath = path,
            title = title,
            compressedSizeKb = 0,
            originalSizeKb = 0,
            onDismiss = { viewerPhoto = null }
        )
    }
}

@Composable
private fun AiAnalysisResultCard(
    result: FieldAnalysisUiResult,
    onViewWarrantPhoto: (WarrantWantedRecord) -> Unit,
    onViewDbPhoto: (String, String) -> Unit
) {
    val isWanted = result.isWanted || result.bestMatchPercentage > 75 || result.databaseMatches.any { it.isAlert }
    val bannerColor = if (isWanted) Color(0xFFB91C1C) else DutyActiveGreen
    val isVehicleSubject = result.subjectType.equals("VEHICLE", ignoreCase = true) ||
        result.extractedVehicleNumber.isNotBlank() ||
        result.vehicleCategory.isNotBlank() ||
        result.vehicleMakeModel.isNotBlank()

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isWanted) Color(0xFFDC2626).copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(2.dp, bannerColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_inspection_result_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Verdict Banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bannerColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isWanted) Icons.Default.Warning else Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isWanted) {
                                "🚨 WANTED! (අවශ්‍ය පුද්ගල/වාහනයක්)"
                            } else {
                                "✅ සජීවී AI විශ්ලේෂණ ප්‍රතිඵලය"
                            },
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "${result.bestMatchPercentage}%",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Structured ID Card / Person Extracted Fields (Number, Name, Address, Extra Info)
            if (result.extractedName.isNotBlank() ||
                result.extractedIdNumber.isNotBlank() ||
                result.extractedAddress.isNotBlank() ||
                result.extractedAdditionalIdInfo.isNotBlank()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PoliceThemeColors.navyText.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, PoliceThemeColors.navyText.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "හැඳුනුම්පත / පුද්ගල තොරතුරු (ID Details)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = PoliceThemeColors.navyText
                        )
                        if (result.extractedIdNumber.isNotBlank()) {
                            ExtractedDetailRow(
                                icon = Icons.Default.Pin,
                                label = "හැඳුනුම්පත් අංකය (ID No)",
                                value = result.extractedIdNumber,
                                emphasize = true
                            )
                        }
                        if (result.extractedName.isNotBlank()) {
                            ExtractedDetailRow(
                                icon = Icons.Default.Person,
                                label = "නම (Full Name)",
                                value = result.extractedName,
                                emphasize = true
                            )
                        }
                        if (result.extractedAddress.isNotBlank()) {
                            ExtractedDetailRow(
                                icon = Icons.Default.Home,
                                label = "ලිපිනය (Address)",
                                value = result.extractedAddress
                            )
                        }
                        if (result.extractedAdditionalIdInfo.isNotBlank()) {
                            ExtractedDetailRow(
                                icon = Icons.Default.Info,
                                label = "වෙනත් ID තොරතුරු",
                                value = result.extractedAdditionalIdInfo
                            )
                        }
                    }
                }
            }

            // Structured Vehicle Extracted Fields (Plate Number, Category, Make/Model, Color)
            if (isVehicleSubject) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PoliceNavyPrimary.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, PoliceNavyPrimary.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "වාහන හඳුනාගැනීමේ තොරතුරු (Vehicle AI Analysis)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = PoliceThemeColors.navyText
                        )
                        ExtractedDetailRow(
                            icon = Icons.Default.ConfirmationNumber,
                            label = "වාහන අංකය (Number Plate)",
                            value = result.extractedVehicleNumber.ifBlank { "අංක තහඩුව ඡායාරූපයේ පැහැදිලිව නොපෙනේ" },
                            emphasize = result.extractedVehicleNumber.isNotBlank()
                        )
                        val whatVehicle = listOfNotNull(
                            result.vehicleCategory.takeIf { it.isNotBlank() },
                            result.vehicleMakeModel.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        if (whatVehicle.isNotBlank()) {
                            ExtractedDetailRow(
                                icon = Icons.Default.DirectionsCar,
                                label = "වාහනය කුමක්ද (Vehicle Type / Model)",
                                value = whatVehicle,
                                emphasize = true
                            )
                        }
                        if (result.vehicleColor.isNotBlank()) {
                            ExtractedDetailRow(
                                icon = Icons.Default.Palette,
                                label = "වර්ණය (Color)",
                                value = result.vehicleColor
                            )
                        }
                        if (result.vehicleDetails.isNotBlank()) {
                            ExtractedDetailRow(
                                icon = Icons.Default.Description,
                                label = "බාහිර ලක්ෂණ",
                                value = result.vehicleDetails
                            )
                        }
                    }
                }
            }

            if (result.realTimeDetailsSummary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "සජීවී AI විස්තර සාරාංශය:",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = PoliceThemeColors.navyText
                        )
                        Text(
                            text = result.realTimeDetailsSummary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            if (result.visualDescription.isNotBlank()) {
                Text(
                    text = "දෘශ්‍ය ලක්ෂණ: ${result.visualDescription}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (result.riskIndicators.isNotBlank()) {
                Text(
                    text = "⚠️ අවදානම් සටහන්: ${result.riskIndicators}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFB45309)
                )
            }

            // Full Database Comparison (Station Vehicles, Bulletins, Officers, Duty Logs, Running Charts)
            HorizontalDivider()
            Text(
                text = "දත්ත පද්ධතිය සමඟ සැසඳීම (Database Comparison):",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = PoliceThemeColors.navyText
            )
            if (result.databaseMatches.isEmpty()) {
                Text(
                    text = "• ස්ථාන වාහන, නිවේදන, නිලධාරී හා රාජකාරි දත්ත පද්ධතියේ ගැළපෙන සටහන් හමු නොවීය.",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                result.databaseMatches.forEach { dbHit ->
                    DatabaseMatchRow(
                        item = dbHit,
                        onViewPhoto = { onViewDbPhoto(dbHit.title, dbHit.photoBase64) }
                    )
                }
            }

            // Ranked Warrant Matches (>75% Highlighted as WANTED)
            if (result.matches.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "පද්ධතියේ දින 30 වරෙන්තු / WANTED දත්ත සමඟ ගැළපීම:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = PoliceThemeColors.navyText
                )
                result.matches.forEach { cand ->
                    CandidateMatchRow(candidate = cand, onViewPhoto = { onViewWarrantPhoto(cand.warrant) })
                }
            }
        }
    }
}

@Composable
private fun ExtractedDetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PoliceThemeColors.navyText,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = value,
                fontSize = if (emphasize) 13.5.sp else 12.5.sp,
                fontWeight = if (emphasize) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (emphasize) PoliceThemeColors.navyText else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DatabaseMatchRow(
    item: DatabaseMatchItem,
    onViewPhoto: () -> Unit
) {
    val accent = when {
        item.isAlert -> Color(0xFFDC2626)
        item.sourceType == "STATION_VEHICLE" -> DutyActiveGreen
        else -> PoliceNavyPrimary
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (item.photoBase64.isNotBlank()) {
                Base64ThumbnailImage(
                    base64 = item.photoBase64,
                    contentDescription = item.title,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onViewPhoto() }
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = RoundedCornerShape(5.dp), color = accent) {
                        Text(
                            text = item.badgeLabel,
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = item.title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = item.subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CandidateMatchRow(
    candidate: WarrantMatchCandidateResult,
    onViewPhoto: () -> Unit
) {
    val flaggedWanted = candidate.isWanted || candidate.matchPercentage > 75
    val scoreColor = when {
        flaggedWanted -> Color(0xFFDC2626)
        candidate.matchPercentage >= 45 -> Color(0xFFD97706)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (flaggedWanted) Color(0xFFDC2626).copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = if (flaggedWanted) BorderStroke(1.2.dp, Color(0xFFDC2626)) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (candidate.warrant.photoBase64.isNotBlank()) {
                Base64ThumbnailImage(
                    base64 = candidate.warrant.photoBase64,
                    contentDescription = candidate.warrant.title,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onViewPhoto() }
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = candidate.warrant.targetName.ifBlank { candidate.warrant.title },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (flaggedWanted) {
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFDC2626)) {
                            Text(
                                text = "WANTED",
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                val identifiers = listOfNotNull(
                    candidate.warrant.idNumber.takeIf { it.isNotBlank() }?.let { "NIC: $it" },
                    candidate.warrant.vehicleNumber.takeIf { it.isNotBlank() }?.let { "වාහන: $it" }
                ).joinToString(" • ")
                if (identifiers.isNotBlank()) {
                    Text(identifiers, fontSize = 11.sp, color = PoliceThemeColors.navyText, fontWeight = FontWeight.SemiBold)
                }
                if (candidate.reason.isNotBlank()) {
                    Text(candidate.reason, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                text = "${candidate.matchPercentage}%",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = scoreColor
            )
        }
    }
}

@Composable
private fun FieldInspectionHistoryCard(
    record: FieldInspectionRecord,
    onOpenPhoto: () -> Unit
) {
    val isWanted = record.isWantedMatch || record.bestMatchPercentage > 75
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isWanted) 1.5.dp else 1.dp,
            color = if (isWanted) Color(0xFFDC2626) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (record.capturedPhotoBase64.isNotBlank()) {
                Base64ThumbnailImage(
                    base64 = record.capturedPhotoBase64,
                    contentDescription = "Inspection photo",
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenPhoto() }
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = record.extractedName.ifBlank {
                            record.extractedVehicleNumber.ifBlank {
                                record.vehicleTypeModel.ifBlank {
                                    record.extractedIdNumber.ifBlank { "ක්ෂේත්‍ර පරීක්ෂාව" }
                                }
                            }
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isWanted) Color(0xFFDC2626) else PoliceThemeColors.navyText.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = if (isWanted) "WANTED ${record.bestMatchPercentage}%" else "${record.bestMatchPercentage}%",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isWanted) Color.White else PoliceThemeColors.navyText,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (record.extractedAddress.isNotBlank()) {
                    Text(
                        text = "ලිපිනය: ${record.extractedAddress}",
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = PoliceThemeColors.navyText
                    )
                }
                if (record.aiDetailsSummary.isNotBlank()) {
                    Text(
                        text = record.aiDetailsSummary,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${record.officerName} • ${DateTimeUtils.formatFullDateTime(record.createdAtMs)}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun Base64ThumbnailImage(
    base64: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val bmp = remember(base64) {
        try {
            val clean = base64.removePrefix("b64:").substringAfter("base64,", base64.removePrefix("b64:"))
            if (clean.isBlank()) null else {
                val bytes = Base64.decode(clean, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        } catch (_: Exception) {
            null
        }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
