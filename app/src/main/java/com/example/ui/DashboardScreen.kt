package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.ui.platform.LocalContext
import com.example.data.DutyAssignment
import com.example.location.BackgroundLocationService
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DutyRecord
import com.example.data.MessRecord
import com.example.data.OfficerProfile
import com.example.ui.theme.BadgeGold
import com.example.ui.theme.BadgeGoldLight
import com.example.ui.theme.DutyActiveGreen
import com.example.ui.theme.DutyOffOrange
import com.example.ui.theme.PoliceNavyPrimary
import com.example.ui.theme.PoliceThemeColors
import com.example.ui.theme.isDark
import com.example.util.DateTimeUtils

@Composable
fun DashboardScreen(
    viewModel: PoliceViewModel,
    onNavigateToDuty: () -> Unit,
    onNavigateToRunningChart: () -> Unit,
    onNavigateToDirectory: () -> Unit,
    onNavigateToMess: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onOpenDutyDialog: (type: String) -> Unit,
    onOpenMealDialog: (mealType: String) -> Unit,
    onViewPhoto: (path: String, title: String, compKb: Int, origKb: Int) -> Unit,
    onOpenMap: () -> Unit = {},
    onOpenSos: () -> Unit = {},
    onOpenBulletins: () -> Unit = {},
    onOpenFieldToolkit: () -> Unit = {},
    onOpenAiInspector: () -> Unit = {}
) {
    val appUser by viewModel.appUser.collectAsStateWithLifecycle()
    val profile by viewModel.officerProfile.collectAsStateWithLifecycle()
    val latestDuty by viewModel.latestDutyRecord.collectAsStateWithLifecycle()
    val latestShift by viewModel.latestShiftRecord.collectAsStateWithLifecycle()
    val todayMeals by viewModel.selectedDayMeals.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val recentDuties by viewModel.filteredDutyRecords.collectAsStateWithLifecycle()

    val myTodayAssignedDuty by viewModel.myTodayAssignedDuty.collectAsStateWithLifecycle()
    val myDutyAssignments by viewModel.myDutyAssignments.collectAsStateWithLifecycle()
    var isUpcomingScheduleDialogOpen by remember { mutableStateOf(false) }

    val todayDutyHours by viewModel.todayDutyHoursFormatted.collectAsStateWithLifecycle()
    val monthlyDutyHours by viewModel.monthlyDutyHoursFormatted.collectAsStateWithLifecycle()
    val liveShiftTimer by viewModel.liveShiftTimerFormatted.collectAsStateWithLifecycle()
    val unreadBulletinCount by viewModel.unreadBulletinCount.collectAsStateWithLifecycle()
    val stationActiveReserveHolder by viewModel.stationActiveReserveHolder.collectAsStateWithLifecycle()
    val isCurrentOfficerReserveHolder = stationActiveReserveHolder?.officerUid == appUser?.uid

    var isStealthPasswordOpen by remember { mutableStateOf(false) }
    var isStealthOptionsOpen by remember { mutableStateOf(false) }
    var stealthTapCount by remember { mutableIntStateOf(0) }
    var lastStealthTapMs by remember { mutableLongStateOf(0L) }

    fun registerSecretHeaderTap() {
        val now = System.currentTimeMillis()
        stealthTapCount = if (now - lastStealthTapMs <= 4000L) stealthTapCount + 1 else 1
        lastStealthTapMs = now
        if (stealthTapCount >= 7) {
            stealthTapCount = 0
            isStealthPasswordOpen = true
        }
    }

    val context = LocalContext.current
    val isOnDuty = appUser?.isOnDuty ?: (latestShift?.type == "ON_DUTY")
    val quickPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateOwnProfilePhoto(photoUri = uri, context = context)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Spacer(modifier = Modifier.height(8.dp)) }

        // 1. Officer Header Banner / Card
        item {
            OfficerHeaderCard(
                profile = profile,
                photoBase64 = appUser?.profilePhotoBase64,
                isOnDuty = isOnDuty,
                onPickPhoto = {
                    quickPhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onEditProfile = onNavigateToProfile,
                onSecretShieldTap = { registerSecretHeaderTap() }
            )
        }

        // Quick Police Services Grid
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    QuickActionShortcut(
                        title = "රාජකාරි",
                        subtitle = "Duty Logs",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        color = PoliceThemeColors.indigoAccent,
                        onClick = onNavigateToDuty,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionShortcut(
                        title = "ගමන් සටහන්",
                        subtitle = "Running Chart",
                        icon = Icons.Default.DirectionsCar,
                        color = PoliceThemeColors.tealAccent,
                        onClick = onNavigateToRunningChart,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionShortcut(
                        title = "මෙස් ආහාර",
                        subtitle = "Mess Meals",
                        icon = Icons.Default.Restaurant,
                        color = PoliceThemeColors.amberAccent,
                        onClick = onNavigateToMess,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionShortcut(
                        title = "සබඳතා",
                        subtitle = "Station & Dir",
                        icon = Icons.Default.Phone,
                        color = PoliceThemeColors.coralAccent,
                        onClick = onNavigateToDirectory,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Emergency GPS SOS & Live Map Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenSos,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_sos_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Emergency SOS",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "හදිසි SOS",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onOpenMap,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, PoliceThemeColors.navyText),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = PoliceThemeColors.navyText
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_live_map_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Live GPS Map",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "සජීවී සිතියම",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }

        // Warrants & Notices Board + Officer Field Toolkit Quick Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    onClick = onOpenBulletins,
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.2.dp, Color(0xFFDC2626).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_bulletins_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadBulletinCount > 0) {
                                    Badge(containerColor = Color(0xFFDC2626)) {
                                        Text(unreadBulletinCount.toString(), color = Color.White, fontSize = 9.sp)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Gavel,
                                contentDescription = "Warrants and Notices",
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "වරෙන්තු / දැන්වීම්",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "PDF / ඡායාරූප පුවරුව",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                Card(
                    onClick = onOpenFieldToolkit,
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.2.dp, PoliceThemeColors.tealAccent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_field_toolkit_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Handyman,
                            contentDescription = "Field Toolkit",
                            tint = PoliceThemeColors.tealAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "ක්ෂේත්‍ර මෙවලම්",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "නීති • පිරික්සුම් • 24h",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // AI Real-Time ID / Person / Vehicle Field Inspection Quick Action
        item {
            Card(
                onClick = onOpenAiInspector,
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                border = BorderStroke(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_ai_inspector_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF38BDF8).copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "AI Field Inspection",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI ක්ෂේත්‍ර පරීක්ෂාව (ID / පුද්ගල / වාහන)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Real-time AI විශ්ලේෂණය සහ 75%+ Wanted හඳුනාගැනීම",
                            fontSize = 10.5.sp,
                            color = Color(0xFFBAE6FD),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF0284C7)
                    ) {
                        Text(
                            text = "AI Scan",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Background GPS Continuity Status (Visible while ON DUTY)
        if (isOnDuty && appUser?.pauseLocationLogging != true && appUser?.hiddenOnMap != true) {
            item {
                val hasFg = BackgroundLocationService.hasForegroundLocationPermission(context)
                val hasBg = BackgroundLocationService.hasBackgroundLocationPermission(context)
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val ignoringBatteryOpt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && pm != null) {
                    pm.isIgnoringBatteryOptimizations(context.packageName)
                } else {
                    true
                }
                val isFullyOptimal = hasFg && hasBg && ignoringBatteryOpt

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_bg_gps_status_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isFullyOptimal) {
                            DutyActiveGreen.copy(alpha = 0.10f)
                        } else {
                            DutyOffOrange.copy(alpha = 0.12f)
                        }
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isFullyOptimal) DutyActiveGreen.copy(alpha = 0.45f) else DutyOffOrange.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isFullyOptimal) Icons.Default.GpsFixed else Icons.Default.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (isFullyOptimal) PoliceThemeColors.greenText else PoliceThemeColors.orangeText,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    !hasFg -> "GPS අවසරය අවශ්‍යයි"
                                    !hasBg -> "පසුබිම් GPS: 'Allow all the time' තෝරන්න"
                                    !ignoringBatteryOpt -> "පසුබිම් GPS සහ සජීවී නිරීක්ෂණය සඳහා Battery -> Unrestricted දමන්න"
                                    else -> "පසුබිම් GPS සහ නිරීක්ෂණය සක්‍රීයයි • App පසුබිමේ තිබුණද ක්‍රියාත්මක වේ"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (!hasFg || !hasBg || !ignoringBatteryOpt) {
                            TextButton(
                                onClick = {
                                    try {
                                        if (!hasFg || !hasBg) {
                                            val appSettings = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)
                                            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                            context.startActivity(appSettings)
                                        } else {
                                            val batterySettings = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                                .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                            context.startActivity(batterySettings)
                                        }
                                    } catch (_: Exception) {
                                        val fallback = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                        context.startActivity(fallback)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("dashboard_bg_gps_fix_btn")
                            ) {
                                Text(
                                    text = "සකසන්න",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1b. Admin Branch Assigned Duty Banner (If Assigned)
        if (myTodayAssignedDuty != null) {
            item {
                val assigned = myTodayAssignedDuty!!
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("assigned_duty_hero_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    border = BorderStroke(1.5.dp, BadgeGold)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(BadgeGold.copy(alpha = 0.2f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = PoliceThemeColors.navyText, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "පාලන අංශයේ අද දින රාජකාරි පැවරීම",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = PoliceThemeColors.navyText
                                    )
                                    Text(
                                        text = "Admin Branch Duty Assignment",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DutyActiveGreen.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "පවරා ඇත",
                                    color = PoliceThemeColors.greenText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = assigned.dutyNature,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "මුරය / වේලාව: ${assigned.shift}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (assigned.remarks.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "සටහන්: ${assigned.remarks}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { onOpenDutyDialog("ON_DUTY") },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DutyActiveGreen,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "රාජකාරිය වාර්තා කරන්න",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = { isUpcomingScheduleDialogOpen = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "ඉදිරි දින (${myDutyAssignments.size})",
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else if (myDutyAssignments.isNotEmpty()) {
            item {
                OutlinedButton(
                    onClick = { isUpcomingScheduleDialogOpen = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PoliceThemeColors.goldText.copy(alpha = 0.8f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = PoliceThemeColors.goldText, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "පාලන අංශයේ ඉදිරි දින රාජකාරි කාලසටහන (${myDutyAssignments.size}) බලන්න",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = PoliceThemeColors.navyText,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // 2. Active Duty Status Card (Real-time Duty state)
        item {
            DutyStatusHeroCard(
                latestDuty = latestDuty,
                isOnDuty = isOnDuty,
                isCurrentOfficerReserveHolder = isCurrentOfficerReserveHolder,
                todayDutyHours = todayDutyHours,
                monthlyDutyHours = monthlyDutyHours,
                liveShiftTimer = liveShiftTimer,
                onReportOnDuty = { onOpenDutyDialog("ON_DUTY") },
                onReportExtraDuty = { onOpenDutyDialog("EXTRA_DUTY") },
                onReportOffDuty = { onOpenDutyDialog("OFF_DUTY") },
                onViewPhoto = onViewPhoto
            )
        }

        // 3. Today's Mess Meal Tracker (Breakfast, Lunch, Dinner quick toggle)
        item {
            TodayMessQuickCard(
                todayMeals = todayMeals,
                onToggleMeal = { type, taken -> viewModel.toggleMealTaken(type, taken) },
                onOpenMealDialog = onOpenMealDialog,
                onNavigateToMess = onNavigateToMess
            )
        }

        // 4. Storage & Compression Efficiency Card
        item {
            StorageEfficiencyCard(storageStats = storageStats)
        }

        // 5. Recent Duty Records Snippet
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "මෑත රාජකාරි සටහන් (Recent Logs)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "සියල්ල බලන්න",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clickable { onNavigateToDuty() }
                )
            }
        }

        if (recentDuties.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_duty_crest),
                            contentDescription = "රාජකාරි සටහන් නොමැත",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(136.dp)
                                .height(100.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "තවම රාජකාරි සටහන් නොමැත",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { onOpenDutyDialog("ON_DUTY") },
                            modifier = Modifier.testTag("dashboard_first_duty_button")
                        ) {
                            Text("රාජකාරියක් වාර්තා කරන්න")
                        }
                    }
                }
            }
        } else {
            val previewList = recentDuties.take(3)
            items(previewList.size) { index ->
                val duty = previewList[index]
                DutyItemCard(
                    record = duty,
                    onViewPhoto = onViewPhoto,
                    onDelete = { viewModel.deleteDutyRecord(duty) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (isUpcomingScheduleDialogOpen) {
        OfficerUpcomingDutiesDialog(
            assignments = myDutyAssignments,
            onDismiss = { isUpcomingScheduleDialogOpen = false }
        )
    }

    if (isStealthPasswordOpen) {
        OfficerStealthPasswordDialog(
            viewModel = viewModel,
            onUnlocked = {
                isStealthPasswordOpen = false
                isStealthOptionsOpen = true
            },
            onDismiss = { isStealthPasswordOpen = false }
        )
    }

    if (isStealthOptionsOpen) {
        OfficerStealthOptionsDialog(
            viewModel = viewModel,
            currentUser = appUser,
            onDismiss = { isStealthOptionsOpen = false }
        )
    }
}

@Composable
private fun OfficerUpcomingDutiesDialog(
    assignments: List<DutyAssignment>,
    onDismiss: () -> Unit
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = PoliceThemeColors.navyText, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ඉදිරි දින රාජකාරි කාලසටහන",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = PoliceThemeColors.navyText
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(20.dp))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (assignments.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "පාලන අංශය මගින් පවරා ඇති ඉදිරි රාජකාරි නොමැත.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(assignments) { assign ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                                border = BorderStroke(1.dp, BadgeGold.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "දිනය: ${assign.dateKey}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = PoliceThemeColors.navyText
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = DutyActiveGreen.copy(alpha = 0.15f)
                                        ) {
                                            Text(
                                                text = assign.shift,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = PoliceThemeColors.greenText,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = assign.dutyNature,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (assign.remarks.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "සටහන්: ${assign.remarks}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("වසන්න (Close)")
                }
            }
        }
    }
}

@Composable
fun OfficerHeaderCard(
    profile: OfficerProfile?,
    photoBase64: String? = null,
    isOnDuty: Boolean = false,
    onPickPhoto: () -> Unit = {},
    onEditProfile: () -> Unit,
    onSecretShieldTap: () -> Unit = {}
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("officer_header_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            PoliceThemeColors.indigoAccent.copy(alpha = 0.12f),
                            PoliceThemeColors.tealAccent.copy(alpha = 0.08f),
                            BadgeGold.copy(alpha = 0.09f)
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val shieldInteraction = remember { MutableInteractionSource() }
                // Profile Avatar (tap to update photo) + Discreet 7-tap Stealth Trigger on card title
                UserAvatar(
                    photoBase64 = photoBase64,
                    displayName = profile?.name?.ifBlank { "Officer" } ?: "Officer",
                    size = 56.dp,
                    borderColor = if (isOnDuty) DutyActiveGreen else BadgeGold,
                    showEditBadge = true,
                    onClick = onPickPhoto,
                    modifier = Modifier.testTag("dashboard_profile_photo_btn")
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = shieldInteraction,
                            indication = null
                        ) { onSecretShieldTap() }
                        .testTag("dashboard_secret_shield")
                ) {
                    val name = profile?.name?.ifBlank { null } ?: "නිලධාරී නම ඇතුළත් කරන්න"
                    val rank = profile?.rank?.ifBlank { null } ?: "Police Officer"
                    val badge = profile?.badgeNumber?.ifBlank { null } ?: "ලියාපදිංචි අංකය"
                    val station = profile?.station?.ifBlank { null } ?: "පොලිස් ස්ථානය"

                    Text(
                        text = name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$rank • No: $badge",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = station,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onEditProfile,
                    modifier = Modifier.testTag("edit_profile_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit Profile",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun DutyStatusHeroCard(
    latestDuty: DutyRecord?,
    isOnDuty: Boolean,
    isCurrentOfficerReserveHolder: Boolean = false,
    todayDutyHours: String = "",
    monthlyDutyHours: String = "",
    liveShiftTimer: String = "",
    onReportOnDuty: () -> Unit,
    onReportExtraDuty: () -> Unit,
    onReportOffDuty: () -> Unit,
    onViewPhoto: (path: String, title: String, compKb: Int, origKb: Int) -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "duty_hero_pulse")
    val pulseDotScale by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = if (isOnDuty) 1.35f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_dot_scale"
    )
    val isDark = MaterialTheme.colorScheme.isDark
    val heroScrim = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xD40F192D), Color(0xEB0F192D)))
    } else {
        Brush.verticalGradient(listOf(Color(0xE8FFFFFF), Color(0xF2F8FAFC)))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("duty_status_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isOnDuty) DutyActiveGreen.copy(alpha = 0.12f)
            else MaterialTheme.colorScheme.surface
        ),
        border = CardDefaults.outlinedCardBorder().copy(
            brush = Brush.horizontalGradient(
                colors = if (isOnDuty) listOf(DutyActiveGreen, DutyActiveGreen.copy(alpha = 0.45f))
                else listOf(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.outlineVariant)
            )
        )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_patrol_banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(if (isDark) 0.30f else 0.18f)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(heroScrim)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Status Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .background(
                            color = if (isOnDuty) DutyActiveGreen else DutyOffOrange,
                            shape = RoundedCornerShape(30.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .scale(pulseDotScale)
                            .background(Color.White, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isOnDuty) "රාජකාරියේ නිරතව සිටී (ON DUTY)" else "රාජකාරියෙන් බැහැරයි (OFF DUTY)",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (latestDuty != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = DateTimeUtils.formatTime(latestDuty.timestamp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Duty Hours Summary Indicator (Real-Time)
            if (todayDutyHours.isNotBlank() || liveShiftTimer.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isOnDuty && liveShiftTimer.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🔴 සජීවී මුර කාලය (Live Shift):",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PoliceThemeColors.greenText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = DutyActiveGreen.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = liveShiftTimer,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = PoliceThemeColors.greenText,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "⏱️ අද කාලය: $todayDutyHours",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = PoliceThemeColors.greenText,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (monthlyDutyHours.isNotBlank()) {
                                Text(
                                    text = "🗓️ මස: $monthlyDutyHours",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isOnDuty && latestDuty != null) {
                // On duty details
                Text(
                    text = latestDuty.dutyNature.ifBlank { "රාජකාරි වාර්තාව" },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "IB පිටුව: ${latestDuty.ibPage}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (latestDuty.ibParagraph.isNotBlank()) {
                        Text(
                            text = "ඡේදය: ${latestDuty.ibParagraph}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (latestDuty.vehicleNumber.isNotBlank()) {
                        Text(
                            text = "🚓 වාහනය: ${latestDuty.vehicleNumber}",
                            fontSize = 13.sp,
                            color = PoliceThemeColors.goldText,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (liveShiftTimer.isNotBlank()) {
                        Text(
                            text = "ගතවූ කාලය: $liveShiftTimer",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PoliceThemeColors.greenText,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (!latestDuty.photoPath.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                onViewPhoto(
                                    latestDuty.photoPath,
                                    "තොරතුරු පොතේ පිටුව: ${latestDuty.ibPage}",
                                    latestDuty.compressedSizeKb,
                                    latestDuty.originalSizeKb
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Photo,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "පොතේ පිටුවේ ඡායාරූපය (${latestDuty.compressedSizeKb} KB - Auto Compressed)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (!latestDuty.scenePhotoPath.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(BadgeGold.copy(alpha = 0.12f))
                            .clickable {
                                onViewPhoto(
                                    latestDuty.scenePhotoPath,
                                    "සිද්ධිය / ස්ථානය: ${latestDuty.dutyNature}",
                                    latestDuty.compressedSizeKb,
                                    latestDuty.originalSizeKb
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = PoliceThemeColors.goldText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "සිද්ධියේ / ස්ථානයේ ඡායාරූපය (Scene Photo)",
                            fontSize = 12.sp,
                            color = PoliceThemeColors.goldText,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (isCurrentOfficerReserveHolder) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = BadgeGold.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, PoliceThemeColors.goldText.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "🔒 ඔබ දැනට උපසේවා (Station Reserve) රාජකාරියේ සිටී — වෙනත් නිලධාරියෙකු උපසේවා භාර ගන්නා තෙක් Off Duty විය නොහැක.",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PoliceThemeColors.goldText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Action 1: Add Extra Duty / Incident during shift (Unlimited!)
                Button(
                    onClick = onReportExtraDuty,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2563EB),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("hero_add_extra_duty_btn")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "+ අමතර රාජකාරියක් / සිද්ධියක් එක් කරන්න (Extra Duty)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Action 2: Go Off Duty button
                Button(
                    onClick = onReportOffDuty,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DutyOffOrange,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("hero_go_off_duty_btn")
                ) {
                    Text(
                        text = "රාජකාරියෙන් බැහැරවීම සටහන් කරන්න (Go Off Duty)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // Off duty details
                Text(
                    text = "නව රාජකාරියක් ආරම්භ කිරීමට සූදානම්ද?",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "තොරතුරු පොතේ පිටුව සහ ඡේදය සටහන් කර ඡායාරූපය ලබාගන්න.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onReportOnDuty,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DutyActiveGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("hero_report_duty_btn")
                ) {
                    Icon(imageVector = Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "රාජකාරිය වාර්තා කරන්න (Report On Duty)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onReportExtraDuty,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .testTag("hero_report_extra_duty_btn")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "+ අමතර රාජකාරියක් / සිද්ධියක් සටහන් කරන්න",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
            }
        }
    }
}

@Composable
fun TodayMessQuickCard(
    todayMeals: List<MessRecord>,
    onToggleMeal: (mealType: String, isTaken: Boolean) -> Unit,
    onOpenMealDialog: (mealType: String) -> Unit,
    onNavigateToMess: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_mess_quick_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(BadgeGold.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restaurant,
                            contentDescription = null,
                            tint = PoliceThemeColors.goldText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "අද මෙස් ආහාර (Today's Mess)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = DateTimeUtils.formatDisplayDate(System.currentTimeMillis()),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "විස්තර",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onNavigateToMess() }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3 Meal Options: Breakfast, Lunch, Dinner
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickMealPill(
                    label = "උදේ",
                    english = "Breakfast",
                    mealType = "BREAKFAST",
                    records = todayMeals,
                    onToggle = { onToggleMeal("BREAKFAST", it) },
                    onOpenDialog = { onOpenMealDialog("BREAKFAST") },
                    modifier = Modifier.weight(1f)
                )

                QuickMealPill(
                    label = "දිවා",
                    english = "Lunch",
                    mealType = "LUNCH",
                    records = todayMeals,
                    onToggle = { onToggleMeal("LUNCH", it) },
                    onOpenDialog = { onOpenMealDialog("LUNCH") },
                    modifier = Modifier.weight(1f)
                )

                QuickMealPill(
                    label = "රාත්‍රී",
                    english = "Dinner",
                    mealType = "DINNER",
                    records = todayMeals,
                    onToggle = { onToggleMeal("DINNER", it) },
                    onOpenDialog = { onOpenMealDialog("DINNER") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun QuickMealPill(
    label: String,
    english: String,
    mealType: String,
    records: List<MessRecord>,
    onToggle: (Boolean) -> Unit,
    onOpenDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val record = records.firstOrNull { it.mealType == mealType }
    val isTaken = record?.isTaken == true
    val hasPhoto = !record?.photoPath.isNullOrBlank()

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onToggle(!isTaken) },
        color = if (isTaken) DutyActiveGreen.copy(alpha = 0.12f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = if (isTaken) CardDefaults.outlinedCardBorder().copy(brush = Brush.horizontalGradient(listOf(DutyActiveGreen, DutyActiveGreen)))
        else null
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(
                            color = if (isTaken) DutyActiveGreen else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isTaken) {
                        Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    } else {
                        Icon(imageVector = Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    }
                }

                if (hasPhoto) {
                    Icon(
                        imageVector = Icons.Default.Photo,
                        contentDescription = "Photo attached",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (isTaken) PoliceThemeColors.greenText else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (isTaken) "ලබා ගත්තා" else "නොගත්තා",
                fontSize = 11.sp,
                color = if (isTaken) PoliceThemeColors.greenText else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "සටහන / ඡායාරූපය",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onOpenDialog() }
            )
        }
    }
}

@Composable
fun StorageEfficiencyCard(storageStats: StorageStats) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("storage_efficiency_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Compress,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ඡායාරූප සම්පීඩනය (Auto Compress)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                val savedText = if (storageStats.totalSavedKb > 1024) {
                    "%.1f MB ඉතිරි කර ඇත".format(storageStats.totalSavedKb / 1024f)
                } else {
                    "${storageStats.totalSavedKb} KB ඉතිරි කර ඇත"
                }
                Text(
                    text = "ඡායාරූප ${storageStats.totalPhotos} ක් සටහන්ව ඇත • $savedText (Device Storage Saved)",
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun QuickActionShortcut(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(color.copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = color, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

