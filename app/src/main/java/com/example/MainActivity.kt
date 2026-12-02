package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import com.example.ui.ExportReportDialog
import com.example.ui.FieldAiInspectorDialog
import com.example.ui.OfficerFieldToolkitDialog
import com.example.ui.WarrantsNoticesDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppDatabase
import com.example.data.DutyRecord
import com.example.data.MessRecord
import com.example.data.PoliceRepository
import com.example.ui.DashboardScreen
import com.example.ui.DirectoryScreen
import com.example.ui.DutyEntryDialog
import com.example.ui.DutyScreen
import com.example.ui.MealEntryDialog
import com.example.ui.MessScreen
import com.example.ui.AuthPortal
import com.example.ui.AuthPortalScreen
import com.example.ui.OICLoginScreen
import com.example.ui.OfficerLoginScreen
import com.example.ui.OICRegistrationScreen
import com.example.ui.OfficerRegistrationScreen
import com.example.ui.OICDashboardScreen
import com.example.ui.PendingApprovalScreen
import com.example.ui.PhotoViewerDialog
import com.example.ui.PoliceViewModel
import com.example.ui.PoliceViewModelFactory
import com.example.ui.ProfileScreen
import com.example.ui.RegistrationScreen
import com.example.ui.RunningChartScreen
import com.example.ui.TeamDutyScreen
import androidx.compose.material.icons.filled.Close
import androidx.credentials.CredentialManager
import com.example.ui.EmergencySosBanner
import com.example.ui.IncomingEmergencyPopupDialog
import com.example.ui.MapNavigationTarget
import com.example.ui.NotificationBellButton
import com.example.ui.NotificationsInboxDialog
import com.example.ui.OfficerMapDialog
import com.example.ui.SendEmergencySosDialog
import com.example.ui.attemptAutoSignIn
import com.example.ui.theme.BadgeGold
import com.example.ui.theme.DutyActiveGreen
import com.example.ui.theme.DutyOffOrange
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PoliceNavyDark
import com.example.ui.theme.PoliceNavyPrimary
import com.example.ui.theme.PoliceThemeColors
import com.example.ui.QuickCallLauncherDialog
import com.example.util.configureAppCheck
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

import com.example.location.BackgroundLocationService
import com.example.notifications.PoliceNotificationSyncService
import com.example.streaming.LiveMonitorService
import com.example.ui.AdminBranchLoginScreen
import com.example.ui.AdminBranchRegistrationScreen
import com.example.ui.AdminBranchDashboardScreen
import com.example.ui.ChatTopBarButton
import com.example.ui.LatestInAppNoticeBanner
import com.example.ui.StationCallDialog
import com.example.ui.StationChatDialog
import com.example.ui.UserAvatar
import androidx.compose.material.icons.filled.Call
import com.example.ui.SendNotificationDialog
import com.example.data.DutyAssignment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton

enum class Screen(val title: String, val icon: ImageVector, val label: String) {
    DASHBOARD("මුල්", Icons.Default.Dashboard, "Home"),
    DUTY("රාජකාරි", Icons.AutoMirrored.Filled.MenuBook, "Duty"),
    TEAM_DUTY("කණ්ඩායම්", Icons.Default.QrCode2, "Team"),
    RUNNING_CHART("ගමන්", Icons.Default.DirectionsCar, "Running Chart"),
    DIRECTORY("නාමාවලිය", Icons.Default.Phone, "Directory"),
    MESS("මෙස්", Icons.Default.Restaurant, "Mess"),
    PROFILE("නිලධාරියා", Icons.Default.Badge, "Profile")
}

data class ActivePhotoView(
    val path: String,
    val title: String,
    val compKb: Int,
    val origKb: Int
)

class MainActivity : ComponentActivity() {

    private val viewModel: PoliceViewModel by viewModels {
        val database = AppDatabase.getInstance(applicationContext)
        val firestoreId = getString(R.string.firestore_database_id)
        val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance(firestoreId)
        val repository = PoliceRepository(database.policeDao(), firestore)
        PoliceViewModelFactory(repository, application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        handleEmergencyIntent(intent)
        setContent {
            val isDarkModeOverride by viewModel.isDarkMode.collectAsStateWithLifecycle()
            val systemInDark = isSystemInDarkTheme()
            val isDarkTheme = isDarkModeOverride ?: systemInDark

            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            MyApplicationTheme(darkTheme = isDarkTheme) {
                MainPoliceApp(viewModel = viewModel, isDarkTheme = isDarkTheme)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            configureAppCheck(this, intent)
        }
        handleEmergencyIntent(intent)
    }

    private fun handleEmergencyIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.hasExtra("open_sos_lat") && intent.hasExtra("open_sos_lng")) {
            val lat = intent.getDoubleExtra("open_sos_lat", 0.0)
            val lng = intent.getDoubleExtra("open_sos_lng", 0.0)
            val alertId = intent.getStringExtra("open_sos_alert_id") ?: ""
            val title = intent.getStringExtra("open_sos_title") ?: "🚨 හදිසි SOS ස්ථානය"
            val msg = intent.getStringExtra("open_sos_msg") ?: ""
            val phone = intent.getStringExtra("open_sos_phone") ?: ""
            if (lat != 0.0 || lng != 0.0) {
                viewModel.openEmergencyRouteFromNotification(
                    alertId = alertId,
                    lat = lat,
                    lng = lng,
                    title = title,
                    message = msg,
                    phone = phone
                )
            }
            intent.removeExtra("open_sos_lat")
            intent.removeExtra("open_sos_lng")
        }
        if (intent.hasExtra("open_live_monitor_session_id")) {
            viewModel.activatePendingLiveMonitorFromForeground(this)
            intent.removeExtra("open_live_monitor_session_id")
        }
        if (intent.getBooleanExtra("open_chat_hub", false) || intent.hasExtra("open_chat_thread_id")) {
            val threadId = intent.getStringExtra("open_chat_thread_id")
            viewModel.openChatFromNotification(threadId)
            intent.removeExtra("open_chat_hub")
            intent.removeExtra("open_chat_thread_id")
        }
        intent.getStringExtra("open_call_id")?.takeIf { it.isNotBlank() }?.let { callId ->
            viewModel.openCallFromNotification(callId)
            intent.removeExtra("open_call_id")
        }
        if (intent.getBooleanExtra("open_bulletin_board", false)) {
            viewModel.openBulletinBoardFromNotification()
            intent.removeExtra("open_bulletin_board")
        }
        if (intent.getBooleanExtra("open_notifications_inbox", false)) {
            viewModel.openNotificationsInboxFromNotification()
            intent.removeExtra("open_notifications_inbox")
        }
    }
}

@Composable
fun MainPoliceApp(viewModel: PoliceViewModel, isDarkTheme: Boolean) {
    val isMasterPasswordPromptOpen by viewModel.isMasterPasswordPromptOpen.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        MainPoliceContent(viewModel = viewModel, isDarkTheme = isDarkTheme)

        com.example.ui.MasterAdminPasswordDialog(
            isOpen = isMasterPasswordPromptOpen,
            onDismiss = { viewModel.dismissMasterPasswordPrompt() },
            onUnlock = { pass, onOk, onErr ->
                viewModel.unlockMasterControl(pass, onSuccess = onOk, onError = onErr)
            }
        )

        com.example.ui.MasterAdminPanelDialog(viewModel = viewModel)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainPoliceContent(viewModel: PoliceViewModel, isDarkTheme: Boolean) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val appUser by viewModel.appUser.collectAsStateWithLifecycle()
    val isProfileLoaded by viewModel.isProfileLoaded.collectAsStateWithLifecycle()
    val isRegistered by viewModel.isRegistered.collectAsStateWithLifecycle()
    val isOICLoggedIn by viewModel.isOICLoggedIn.collectAsStateWithLifecycle()
    val authPortal by viewModel.authPortal.collectAsStateWithLifecycle()
    val rootContext = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(appUser?.uid, appUser?.status, appUser?.oicStationCode, appUser?.role) {
        val u = appUser
        if (u != null && u.status == "APPROVED") {
            PoliceNotificationSyncService.startIfApproved(rootContext, u)
        } else {
            PoliceNotificationSyncService.stop(rootContext)
        }
    }

    DisposableEffect(lifecycleOwner, appUser?.uid, appUser?.isOnDuty, appUser?.status) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    viewModel.setAppInForeground(true)
                    PoliceNotificationSyncService.startIfApproved(rootContext, appUser)
                }
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.setAppInForeground(true)
                    viewModel.syncLocationTrackingOnLifecycle()
                    viewModel.syncMediaPermissions(rootContext)
                    PoliceNotificationSyncService.startIfApproved(rootContext, appUser)
                    LiveMonitorService.ensureStandbyIfOnDuty(rootContext, appUser)
                    viewModel.activatePendingLiveMonitorFromForeground(rootContext)
                }
                Lifecycle.Event.ON_STOP -> {
                    viewModel.setAppInForeground(false)
                    val u = appUser
                    if (u != null && u.status == "APPROVED") {
                        PoliceNotificationSyncService.startIfApproved(rootContext, u)
                    }
                    if (u != null &&
                        u.role != "OIC" &&
                        u.status == "APPROVED"
                    ) {
                        LiveMonitorService.ensureStandbyIfOnDuty(rootContext, u)
                        if (u.isOnDuty &&
                            !u.pauseLocationLogging &&
                            !u.hiddenOnMap &&
                            BackgroundLocationService.hasForegroundLocationPermission(rootContext)
                        ) {
                            BackgroundLocationService.startIfAllowed(rootContext, u)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.setAppInForeground(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // 1. Not signed in with Google -> Try silent auto sign-in first unless user logged out
    if (currentUser == null) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val credentialManager = remember(context) { CredentialManager.create(context) }
        var isCheckingAutoSignIn by remember { mutableStateOf(viewModel.shouldAttemptAutoSignIn()) }

        LaunchedEffect(currentUser) {
            if (viewModel.shouldAttemptAutoSignIn()) {
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = {
                        viewModel.markSignedIn()
                        isCheckingAutoSignIn = false
                    },
                    onUnauthenticated = {
                        isCheckingAutoSignIn = false
                    }
                )
            } else {
                isCheckingAutoSignIn = false
            }
        }

        if (isCheckingAutoSignIn) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            return
        }

        when (authPortal) {
            AuthPortal.CHOOSER -> {
                AuthPortalScreen(
                    isDarkTheme = isDarkTheme,
                    onSelectDarkMode = { viewModel.setDarkMode(it) },
                    onSelectOIC = { viewModel.setAuthPortal(AuthPortal.OIC) },
                    onSelectAdminBranch = { viewModel.setAuthPortal(AuthPortal.ADMIN_BRANCH) },
                    onSelectOfficer = { viewModel.setAuthPortal(AuthPortal.OFFICER) },
                    onSecretMasterTap = { viewModel.openMasterPasswordPrompt() }
                )
            }
            AuthPortal.OIC -> {
                BackHandler { viewModel.setAuthPortal(AuthPortal.CHOOSER) }
                OICLoginScreen(
                    isDarkTheme = isDarkTheme,
                    onToggleDarkMode = { viewModel.setDarkMode(!isDarkTheme) },
                    onBack = { viewModel.setAuthPortal(AuthPortal.CHOOSER) },
                    onLoginSuccess = { viewModel.markSignedIn() },
                    onSecretMasterTap = { viewModel.openMasterPasswordPrompt() }
                )
            }
            AuthPortal.ADMIN_BRANCH -> {
                BackHandler { viewModel.setAuthPortal(AuthPortal.CHOOSER) }
                AdminBranchLoginScreen(
                    isDarkTheme = isDarkTheme,
                    onToggleDarkMode = { viewModel.setDarkMode(!isDarkTheme) },
                    onBack = { viewModel.setAuthPortal(AuthPortal.CHOOSER) },
                    onLoginSuccess = { viewModel.markSignedIn() },
                    onSecretMasterTap = { viewModel.openMasterPasswordPrompt() }
                )
            }
            AuthPortal.OFFICER -> {
                BackHandler { viewModel.setAuthPortal(AuthPortal.CHOOSER) }
                OfficerLoginScreen(
                    isDarkTheme = isDarkTheme,
                    onToggleDarkMode = { viewModel.setDarkMode(!isDarkTheme) },
                    onBack = { viewModel.setAuthPortal(AuthPortal.CHOOSER) },
                    onLoginSuccess = { viewModel.markSignedIn() },
                    onSecretMasterTap = { viewModel.openMasterPasswordPrompt() }
                )
            }
        }
        return
    }

    // 2. Signed in: wait for initial profile check, then show registration if needed
    if (appUser == null) {
        if (!isProfileLoaded) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (authPortal == AuthPortal.OIC) {
            BackHandler { viewModel.logout() }
            OICRegistrationScreen(viewModel = viewModel)
        } else if (authPortal == AuthPortal.ADMIN_BRANCH) {
            BackHandler { viewModel.logout() }
            AdminBranchRegistrationScreen(viewModel = viewModel)
        } else {
            BackHandler { viewModel.logout() }
            OfficerRegistrationScreen(viewModel = viewModel)
        }
        return
    }

    // 3. User is an OIC -> Dedicated OIC Dashboard Screen
    if (appUser?.role == "OIC") {
        OICDashboardScreen(
            viewModel = viewModel,
            isDarkTheme = isDarkTheme,
            onToggleDarkMode = { viewModel.setDarkMode(!isDarkTheme) },
            onSecretMasterTap = { viewModel.openMasterPasswordPrompt() }
        )
        StationCallDialog(viewModel = viewModel)
        return
    }

    // 3b. User is ADMIN_BRANCH -> Dedicated Admin Branch Portal
    if (appUser?.role == "ADMIN_BRANCH") {
        if (appUser?.status == "PENDING") {
            PendingApprovalScreen(viewModel = viewModel)
        } else if (appUser?.status == "REMOVED") {
            RemovedFromStationScreen(viewModel = viewModel)
        } else if (appUser?.status == "REJECTED") {
            Scaffold { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "පාලන අංශ ඉල්ලීම ප්‍රතික්ෂේප විය",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "ඔබ ඇතුළත් කළ OIC කේතය හෝ විස්තර ප්‍රතික්ෂේප වී ඇත. කරුණාකර OIC ගෙන් විමසා නැවත උත්සාහ කරන්න.",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(onClick = { viewModel.logout() }) {
                            Text("නැවත උත්සාහ කරන්න (Re-try / Sign Out)")
                        }
                    }
                }
            }
        } else {
            AdminBranchDashboardScreen(
                viewModel = viewModel,
                isDarkTheme = isDarkTheme,
                onToggleDarkMode = { viewModel.setDarkMode(!isDarkTheme) },
                onSecretMasterTap = { viewModel.openMasterPasswordPrompt() }
            )
            StationCallDialog(viewModel = viewModel)
        }
        return
    }

    // 4. User is an Officer awaiting OIC approval
    if (appUser?.role == "OFFICER" && appUser?.status == "PENDING") {
        PendingApprovalScreen(viewModel = viewModel)
        return
    }

    // 4b. User was removed from station by OIC
    if (appUser?.status == "REMOVED") {
        RemovedFromStationScreen(viewModel = viewModel)
        return
    }

    // 5. User is an Officer but rejected
    if (appUser?.role == "OFFICER" && appUser?.status == "REJECTED") {
        Scaffold { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "ලියාපදිංචිය ප්‍රතික්ෂේප විය",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "ඔබ ඇතුළත් කළ OIC කේතය හෝ විස්තර ප්‍රතික්ෂේප වී ඇත. කරුණාකර නිවැරදි OIC කේතය සහිතව නැවත උත්සාහ කරන්න.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(onClick = { viewModel.logout() }) {
                        Text("නැවත උත්සාහ කරන්න (Re-try / Sign Out)")
                    }
                }
            }
        }
        return
    }

    // 5b. Approved Officer must complete mandatory full profile (name, badge, rank, phone, address)
    val userSnapshot = appUser
    val isOfficerProfileIncomplete = userSnapshot?.role == "OFFICER" &&
        userSnapshot.status == "APPROVED" &&
        (userSnapshot.displayName.isBlank() ||
            userSnapshot.badgeNumber.isBlank() ||
            userSnapshot.rank.isBlank() ||
            userSnapshot.phoneNumber.filter { it.isDigit() }.length < 9 ||
            userSnapshot.address.isBlank())
    if (isOfficerProfileIncomplete) {
        BackHandler { viewModel.logout() }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "නිලධාරී තොරතුරු සම්පූර්ණ කරන්න",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = PoliceNavyPrimary
                    )
                )
            }
        ) { gatePadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(gatePadding)
            ) {
                ProfileScreen(
                    viewModel = viewModel,
                    isMandatoryCompletionMode = true
                )
            }
        }
        return
    }

    // 6. User is an Approved Police Officer: continues to regular officer interface below

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentScreen by remember { mutableStateOf(Screen.DASHBOARD) }

    // Dialog states
    var isDutyDialogOpen by remember { mutableStateOf(false) }
    var dutyDialogInitialType by remember { mutableStateOf("ON_DUTY") }
    var editingDutyRecord by remember { mutableStateOf<DutyRecord?>(null) }

    var isMealDialogOpen by remember { mutableStateOf(false) }
    var mealDialogType by remember { mutableStateOf("LUNCH") }
    var mealDialogExisting by remember { mutableStateOf<MessRecord?>(null) }

    var isExportReportDialogOpen by remember { mutableStateOf(false) }
    var isNotificationsDialogOpen by remember { mutableStateOf(false) }
    var isSendNotificationDialogOpen by remember { mutableStateOf(false) }
    var isQuickCallDialogOpen by remember { mutableStateOf(false) }
    var isChatDialogOpen by remember { mutableStateOf(false) }
    var isBulletinDialogOpen by remember { mutableStateOf(false) }
    var isFieldToolkitOpen by remember { mutableStateOf(false) }
    var isFieldAiInspectorOpen by remember { mutableStateOf(false) }
    var isSendSosDialogOpen by remember { mutableStateOf(false) }
    var isMoreMenuExpanded by remember { mutableStateOf(false) }
    var showBgLocationDisclosureDialog by remember { mutableStateOf(false) }
    var hasPromptedBgDisclosure by remember { mutableStateOf(false) }

    var activePhotoView by remember { mutableStateOf<ActivePhotoView?>(null) }

    val officerProfile by viewModel.officerProfile.collectAsStateWithLifecycle()
    val latestDuty by viewModel.latestDutyRecord.collectAsStateWithLifecycle()
    val latestShift by viewModel.latestShiftRecord.collectAsStateWithLifecycle()
    val myTodayAssignedDuty by viewModel.myTodayAssignedDuty.collectAsStateWithLifecycle()
    val unreadNotifCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadChatCount by viewModel.totalUnreadChatCount.collectAsStateWithLifecycle()
    val pendingOpenChatHub by viewModel.pendingOpenChatHub.collectAsStateWithLifecycle()
    val pendingOpenBulletinBoard by viewModel.pendingOpenBulletinBoard.collectAsStateWithLifecycle()
    val pendingOpenNotificationsInbox by viewModel.pendingOpenNotificationsInbox.collectAsStateWithLifecycle()
    val stationVehicles by viewModel.stationVehicles.collectAsStateWithLifecycle()
    val stationVehiclePhotos by viewModel.stationVehiclePhotos.collectAsStateWithLifecycle()
    val unreadBulletinCount by viewModel.unreadBulletinCount.collectAsStateWithLifecycle()
    val nearbyEmergencyAlerts by viewModel.nearbyEmergencyAlerts.collectAsStateWithLifecycle()
    val myCurrentLocation by viewModel.myCurrentLocation.collectAsStateWithLifecycle()
    val activeEmergencyPopup by viewModel.activeEmergencyPopup.collectAsStateWithLifecycle()
    val isRouteMapDialogOpen by viewModel.isRouteMapDialogOpen.collectAsStateWithLifecycle()
    val stationActiveSingleSlotHolders by viewModel.stationActiveSingleSlotHolders.collectAsStateWithLifecycle()
    val incomingMonitorSession by viewModel.incomingMonitorSession.collectAsStateWithLifecycle()
    val activeStreamingSessionId by LiveMonitorService.activeStreamingSessionId.collectAsStateWithLifecycle()
    val isOnDuty = appUser?.isOnDuty ?: (latestShift?.type == "ON_DUTY")

    LaunchedEffect(isNotificationsDialogOpen) {
        viewModel.setNotificationsDialogOpen(isNotificationsDialogOpen)
    }

    LaunchedEffect(pendingOpenNotificationsInbox) {
        if (pendingOpenNotificationsInbox) {
            isNotificationsDialogOpen = true
            viewModel.consumePendingNotificationsInbox()
        }
    }

    LaunchedEffect(pendingOpenChatHub) {
        if (pendingOpenChatHub) {
            isChatDialogOpen = true
            viewModel.consumePendingChatHub()
        }
    }

    LaunchedEffect(pendingOpenBulletinBoard) {
        if (pendingOpenBulletinBoard) {
            isBulletinDialogOpen = true
            viewModel.consumePendingBulletinBoard()
        }
    }

    LaunchedEffect(incomingMonitorSession?.sessionId, incomingMonitorSession?.status, appUser?.status) {
        val sess = incomingMonitorSession
        if (sess != null &&
            appUser?.status == "APPROVED" &&
            (sess.status == "REQUESTED" || sess.status == "NEEDS_FOREGROUND") &&
            activeStreamingSessionId != sess.sessionId
        ) {
            viewModel.activatePendingLiveMonitorFromForeground(context)
        }
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { bgGranted ->
        if (bgGranted && isOnDuty) {
            BackgroundLocationService.startIfAllowed(context, appUser)
        }
    }

    val startupPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        viewModel.syncMediaPermissions(context)
        if (appUser?.status == "APPROVED") {
            LiveMonitorService.ensureStandbyIfOnDuty(context, appUser)
            viewModel.activatePendingLiveMonitorFromForeground(context)
        }
        val locGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            BackgroundLocationService.hasForegroundLocationPermission(context)
        if (locGranted) {
            viewModel.refreshCurrentLocation()
            if (isOnDuty &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                !BackgroundLocationService.hasBackgroundLocationPermission(context) &&
                !hasPromptedBgDisclosure
            ) {
                hasPromptedBgDisclosure = true
                showBgLocationDisclosureDialog = true
            } else if (isOnDuty) {
                BackgroundLocationService.startIfAllowed(context, appUser)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.syncMediaPermissions(context)

        val missingPermissions = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!hasFine && !hasCoarse) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            } else {
                viewModel.refreshCurrentLocation()
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
        }

        if (missingPermissions.isNotEmpty()) {
            startupPermissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    LaunchedEffect(isOnDuty, appUser?.status, appUser?.role) {
        viewModel.syncMediaPermissions(context)
        if (appUser?.status == "APPROVED" && appUser?.role != "OIC") {
            LiveMonitorService.ensureStandbyIfOnDuty(context, appUser)
        } else {
            LiveMonitorService.stopCompletely(context)
        }
        if (isOnDuty && BackgroundLocationService.hasForegroundLocationPermission(context)) {
            BackgroundLocationService.startIfAllowed(context, appUser)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                !BackgroundLocationService.hasBackgroundLocationPermission(context) &&
                !hasPromptedBgDisclosure
            ) {
                hasPromptedBgDisclosure = true
                showBgLocationDisclosureDialog = true
            }
        }
    }

    // Back handler: return to Dashboard if on another screen
    BackHandler(enabled = currentScreen != Screen.DASHBOARD) {
        currentScreen = Screen.DASHBOARD
    }

    // Collect Toast/Snackbar feedback
    LaunchedEffect(Unit) {
        viewModel.userMessage.collectLatest { message ->
            coroutineScope.launch {
                snackbarHostState.showSnackbar(message)
            }
        }
    }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        var officerShieldTaps by remember { mutableIntStateOf(0) }
                        var officerLastTapMs by remember { mutableLongStateOf(0L) }
                        val shieldInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(BadgeGold)
                                .clickable(
                                    interactionSource = shieldInteraction,
                                    indication = null
                                ) {
                                    val now = System.currentTimeMillis()
                                    officerShieldTaps = if (now - officerLastTapMs <= 4000L) officerShieldTaps + 1 else 1
                                    officerLastTapMs = now
                                    if (officerShieldTaps >= 7) {
                                        officerShieldTaps = 0
                                        viewModel.openMasterPasswordPrompt()
                                    }
                                }
                                .testTag("officer_top_secret_shield"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = PoliceNavyDark,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "All In One Police",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (officerProfile?.badgeNumber?.isNotBlank() == true) {
                                    "${officerProfile?.rank ?: "Officer"} • No: ${officerProfile?.badgeNumber}"
                                } else {
                                    "ශ්‍රී ලංකා පොලීසිය"
                                },
                                fontSize = 11.sp,
                                color = BadgeGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Duty status badge
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isOnDuty) DutyActiveGreen else DutyOffOrange,
                            modifier = Modifier.clickable {
                                currentScreen = Screen.DUTY
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(Color.White, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isOnDuty) "ON DUTY" else "OFF DUTY",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Emergency SOS shortcut in top bar
                        IconButton(
                            onClick = { isSendSosDialogOpen = true },
                            modifier = Modifier.testTag("officer_sos_top_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Emergency SOS",
                                tint = Color(0xFFFCA5A5)
                            )
                        }

                        // Live Map shortcut in top bar
                        IconButton(
                            onClick = { viewModel.openRouteMapDialog() },
                            modifier = Modifier.testTag("officer_map_top_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Map,
                                contentDescription = "Live Map",
                                tint = BadgeGold
                            )
                        }

                        // Station Audio/Video Call shortcut in top bar
                        IconButton(
                            onClick = { isQuickCallDialogOpen = true },
                            modifier = Modifier.testTag("officer_quick_call_top_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "Station Call",
                                tint = BadgeGold
                            )
                        }

                        // Chat Room shortcut in top bar
                        ChatTopBarButton(
                            unreadCount = unreadChatCount,
                            tint = BadgeGold,
                            onClick = { isChatDialogOpen = true }
                        )

                        // Notifications Bell in top bar
                        NotificationBellButton(
                            unreadCount = unreadNotifCount,
                            tint = BadgeGold,
                            onClick = { isNotificationsDialogOpen = true }
                        )

                        // Officer profile shortcut icon in top bar
                        IconButton(
                            onClick = { currentScreen = Screen.PROFILE }
                        ) {
                            val photoB64 = appUser?.profilePhotoBase64
                            if (!photoB64.isNullOrBlank()) {
                                UserAvatar(
                                    photoBase64 = photoB64,
                                    displayName = appUser?.displayName ?: "Me",
                                    size = 30.dp,
                                    borderColor = if (currentScreen == Screen.PROFILE) BadgeGold else Color.White
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Officer Profile",
                                    tint = if (currentScreen == Screen.PROFILE) BadgeGold else Color.White
                                )
                            }
                        }

                        // Overflow Menu (PDF Export & Dark Mode) so TopBar stays clean
                        Box {
                            IconButton(
                                onClick = { isMoreMenuExpanded = true },
                                modifier = Modifier.testTag("officer_more_menu_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More Options",
                                    tint = Color.White
                                )
                            }
                            DropdownMenu(
                                expanded = isMoreMenuExpanded,
                                onDismissRequest = { isMoreMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (unreadBulletinCount > 0) "වරෙන්තු / දැන්වීම් ($unreadBulletinCount)"
                                            else "වරෙන්තු සහ දැන්වීම්"
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Gavel,
                                            contentDescription = null,
                                            tint = Color(0xFFDC2626)
                                        )
                                    },
                                    onClick = {
                                        isMoreMenuExpanded = false
                                        isBulletinDialogOpen = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("AI ක්ෂේත්‍ර පරීක්ෂාව (ID / වාහන)") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Security,
                                            contentDescription = null,
                                            tint = Color(0xFF0284C7)
                                        )
                                    },
                                    onClick = {
                                        isMoreMenuExpanded = false
                                        isFieldAiInspectorOpen = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("ක්ෂේත්‍ර මෙවලම් (නීති / 24h)") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Handyman,
                                            contentDescription = null,
                                            tint = PoliceThemeColors.tealAccent
                                        )
                                    },
                                    onClick = {
                                        isMoreMenuExpanded = false
                                        isFieldToolkitOpen = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("වාර්තා PDF (Export)") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.PictureAsPdf,
                                            contentDescription = null,
                                            tint = PoliceThemeColors.navyText
                                        )
                                    },
                                    onClick = {
                                        isMoreMenuExpanded = false
                                        isExportReportDialogOpen = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(if (isDarkTheme) "දිවා තේමාව (Light Mode)" else "රාත්‍රී තේමාව (Dark Mode)")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                            contentDescription = null,
                                            tint = PoliceThemeColors.navyText
                                        )
                                    },
                                    onClick = {
                                        isMoreMenuExpanded = false
                                        viewModel.setDarkMode(!isDarkTheme)
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PoliceNavyPrimary,
                    titleContentColor = Color.White
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                modifier = Modifier.testTag("bottom_nav_bar")
            ) {
                val navItems = listOf(
                    Screen.DASHBOARD,
                    Screen.DUTY,
                    Screen.TEAM_DUTY,
                    Screen.RUNNING_CHART,
                    Screen.DIRECTORY,
                    Screen.MESS
                )
                navItems.forEach { screen ->
                    val selected = currentScreen == screen
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentScreen = screen },
                        icon = {
                            Icon(imageVector = screen.icon, contentDescription = screen.title)
                        },
                        label = {
                            Text(
                                text = screen.title,
                                fontSize = 9.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PoliceThemeColors.navyText,
                            selectedTextColor = PoliceThemeColors.navyText,
                            indicatorColor = BadgeGold.copy(alpha = 0.25f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.testTag("nav_item_${screen.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val activeMonitor = incomingMonitorSession
            if (activeMonitor != null && activeMonitor.status != "ENDED") {
                val streamModeText = when {
                    activeMonitor.status == "NEEDS_FOREGROUND" -> "සජීවී සම්බන්ධතාවය සූදානම් වෙමින් පවතී..."
                    activeMonitor.requestedCamera && activeMonitor.requestedAudio -> "කැමරාව සහ ශ්‍රව්‍ය විකාශනය වේ"
                    activeMonitor.requestedCamera -> "කැමරාව විකාශනය වේ"
                    activeMonitor.requestedAudio -> "ශ්‍රව්‍ය විකාශනය වේ"
                    else -> "නිරීක්ෂණය සක්‍රීයයි"
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("officer_live_monitor_active_banner"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF991B1B)),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = "Live Monitoring Active",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "🔴 OIC සජීවී නිරීක්ෂණය ක්‍රියාත්මකයි",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = streamModeText,
                                color = Color(0xFFFEE2E2),
                                fontSize = 11.sp
                            )
                        }
                        Button(
                            onClick = { viewModel.stopOutgoingLiveMonitorByOfficer(context) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF991B1B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("officer_stop_live_monitor_btn")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "නවත්වන්න",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (nearbyEmergencyAlerts.isNotEmpty()) {
                EmergencySosBanner(
                    alerts = nearbyEmergencyAlerts,
                    myLocation = myCurrentLocation,
                    myUid = appUser?.uid ?: "",
                    isOic = false,
                    onClickAlertLocation = { alert ->
                        viewModel.navigateToLocationOnMap(
                            target = MapNavigationTarget(
                                alertId = alert.id,
                                title = "🚨 SOS: ${alert.senderName.ifBlank { alert.senderRole }}",
                                subtitle = alert.message,
                                lat = alert.lat,
                                lng = alert.lng,
                                phone = alert.senderPhone
                            ),
                            openDialog = true
                        )
                    },
                    onResolveAlert = { viewModel.resolveEmergencyAlert(it) },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            LatestInAppNoticeBanner(
                notifications = notifications,
                unreadCount = unreadNotifCount,
                onOpenInbox = { isNotificationsDialogOpen = true },
                onSendNotice = { isSendNotificationDialogOpen = true },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "officer_nav_anim"
                ) { screen ->
                    when (screen) {
                        Screen.DASHBOARD -> DashboardScreen(
                            viewModel = viewModel,
                            onNavigateToDuty = { currentScreen = Screen.DUTY },
                            onNavigateToRunningChart = { currentScreen = Screen.RUNNING_CHART },
                            onNavigateToDirectory = { currentScreen = Screen.DIRECTORY },
                            onNavigateToMess = { currentScreen = Screen.MESS },
                            onNavigateToProfile = { currentScreen = Screen.PROFILE },
                            onOpenDutyDialog = { type ->
                                dutyDialogInitialType = type
                                isDutyDialogOpen = true
                            },
                            onOpenMealDialog = { type ->
                                mealDialogType = type
                                mealDialogExisting = null
                                isMealDialogOpen = true
                            },
                            onViewPhoto = { path, title, compKb, origKb ->
                                activePhotoView = ActivePhotoView(path, title, compKb, origKb)
                            },
                            onOpenMap = { viewModel.openRouteMapDialog() },
                            onOpenSos = { isSendSosDialogOpen = true },
                            onOpenBulletins = { isBulletinDialogOpen = true },
                            onOpenFieldToolkit = { isFieldToolkitOpen = true },
                            onOpenAiInspector = { isFieldAiInspectorOpen = true }
                        )

                        Screen.DUTY -> DutyScreen(
                            viewModel = viewModel,
                            onOpenDutyDialog = { type ->
                                editingDutyRecord = null
                                dutyDialogInitialType = type
                                isDutyDialogOpen = true
                            },
                            onEditDutyRecord = { record ->
                                editingDutyRecord = record
                                dutyDialogInitialType = record.type
                                isDutyDialogOpen = true
                            },
                            onViewPhoto = { path, title, compKb, origKb ->
                                activePhotoView = ActivePhotoView(path, title, compKb, origKb)
                            }
                        )

                        Screen.TEAM_DUTY -> TeamDutyScreen(
                            viewModel = viewModel,
                            onViewPhoto = { path, title, compKb, origKb ->
                                activePhotoView = ActivePhotoView(path, title, compKb, origKb)
                            }
                        )

                        Screen.RUNNING_CHART -> RunningChartScreen(
                            viewModel = viewModel
                        )

                        Screen.DIRECTORY -> DirectoryScreen(
                            viewModel = viewModel
                        )

                        Screen.MESS -> MessScreen(
                            viewModel = viewModel,
                            onOpenMealDialog = { type, existing ->
                                mealDialogType = type
                                mealDialogExisting = existing
                                isMealDialogOpen = true
                            },
                            onViewPhoto = { path, title, compKb, origKb ->
                                activePhotoView = ActivePhotoView(path, title, compKb, origKb)
                            }
                        )

                        Screen.PROFILE -> ProfileScreen(
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
    }

    // --- Dialogs ---

    if (isDutyDialogOpen) {
        DutyEntryDialog(
            initialType = dutyDialogInitialType,
            editingRecord = editingDutyRecord,
            assignedDuty = myTodayAssignedDuty,
            currentUserUid = appUser?.uid ?: "",
            activeSingleSlotHolders = stationActiveSingleSlotHolders,
            stationVehicles = stationVehicles,
            stationVehiclePhotos = stationVehiclePhotos,
            onVerifyAdminPasscode = { enteredPin -> viewModel.verifyAdminDailyPasscode(enteredPin) },
            onDismiss = {
                isDutyDialogOpen = false
                editingDutyRecord = null
            },
            onSubmit = { type, timestamp, page, paragraph, nature, remarks, vehicleNumber, photoUri, scenePhotoUri, durationMinutes, isHandoverConfirmed, onError ->
                val currentEdit = editingDutyRecord
                if (currentEdit != null) {
                    viewModel.updateDutyRecord(
                        context = context,
                        recordId = currentEdit.id,
                        type = type,
                        timestamp = timestamp,
                        ibPage = page,
                        ibParagraph = paragraph,
                        dutyNature = nature,
                        remarks = remarks,
                        photoUri = photoUri,
                        scenePhotoUri = scenePhotoUri,
                        dutyDurationMinutes = durationMinutes,
                        vehicleNumber = vehicleNumber,
                        onSuccess = {
                            isDutyDialogOpen = false
                            editingDutyRecord = null
                        },
                        onError = onError
                    )
                } else {
                    viewModel.submitDutyReport(
                        context = context,
                        type = type,
                        timestamp = timestamp,
                        ibPage = page,
                        ibParagraph = paragraph,
                        dutyNature = nature,
                        remarks = remarks,
                        photoUri = photoUri,
                        scenePhotoUri = scenePhotoUri,
                        dutyDurationMinutes = durationMinutes,
                        vehicleNumber = vehicleNumber,
                        isHandoverConfirmed = isHandoverConfirmed,
                        onSuccess = {
                            isDutyDialogOpen = false
                            editingDutyRecord = null
                        },
                        onError = onError
                    )
                }
            }
        )
    }

    if (isMealDialogOpen) {
        MealEntryDialog(
            initialMealType = mealDialogType,
            existingRecord = mealDialogExisting,
            onDismiss = { isMealDialogOpen = false },
            onSave = { type, isTaken, notes, price, photoUri, onError ->
                viewModel.saveMealDetails(
                    context = context,
                    mealType = type,
                    isTaken = isTaken,
                    notes = notes,
                    price = price,
                    photoUri = photoUri,
                    onSuccess = {
                        isMealDialogOpen = false
                    },
                    onError = onError
                )
            }
        )
    }

    if (isExportReportDialogOpen) {
        ExportReportDialog(
            viewModel = viewModel,
            onDismiss = { isExportReportDialogOpen = false }
        )
    }

    if (isNotificationsDialogOpen) {
        NotificationsInboxDialog(
            viewModel = viewModel,
            isOic = true,
            onOpenSendDialog = { isSendNotificationDialogOpen = true },
            onDismiss = { isNotificationsDialogOpen = false }
        )
    }

    if (isSendNotificationDialogOpen) {
        val stationUsers by viewModel.stationAllUsers.collectAsStateWithLifecycle()
        val myUid = appUser?.uid.orEmpty()
        SendNotificationDialog(
            viewModel = viewModel,
            subordinates = stationUsers.filter { it.uid.isNotBlank() && it.uid != myUid && it.status == "APPROVED" },
            onDismiss = { isSendNotificationDialogOpen = false }
        )
    }

    if (isQuickCallDialogOpen) {
        QuickCallLauncherDialog(
            viewModel = viewModel,
            onDismiss = { isQuickCallDialogOpen = false }
        )
    }

    if (isSendSosDialogOpen) {
        SendEmergencySosDialog(
            viewModel = viewModel,
            onDismiss = { isSendSosDialogOpen = false }
        )
    }

    if (isRouteMapDialogOpen) {
        OfficerMapDialog(
            viewModel = viewModel,
            onOpenEmergencySender = { isSendSosDialogOpen = true },
            onDismiss = { viewModel.closeRouteMapDialog() }
        )
    }

    activeEmergencyPopup?.let { alert ->
        IncomingEmergencyPopupDialog(
            alert = alert,
            myLocation = myCurrentLocation,
            onShowRouteOnMap = {
                viewModel.dismissEmergencyPopup()
                viewModel.navigateToLocationOnMap(
                    target = MapNavigationTarget(
                        alertId = alert.id,
                        title = "🚨 SOS: ${alert.senderName.ifBlank { alert.senderRole }}",
                        subtitle = alert.message,
                        lat = alert.lat,
                        lng = alert.lng,
                        phone = alert.senderPhone
                    ),
                    openDialog = true
                )
            },
            onDismiss = { viewModel.dismissEmergencyPopup() }
        )
    }

    activePhotoView?.let { photo ->
        PhotoViewerDialog(
            photoPath = photo.path,
            title = photo.title,
            compressedSizeKb = photo.compKb,
            originalSizeKb = photo.origKb,
            onDismiss = { activePhotoView = null }
        )
    }

    if (isChatDialogOpen) {
        StationChatDialog(
            viewModel = viewModel,
            onDismiss = { isChatDialogOpen = false }
        )
    }

    if (isBulletinDialogOpen) {
        WarrantsNoticesDialog(
            viewModel = viewModel,
            onDismiss = { isBulletinDialogOpen = false }
        )
    }

    if (isFieldToolkitOpen) {
        OfficerFieldToolkitDialog(
            onDismiss = { isFieldToolkitOpen = false }
        )
    }

    if (isFieldAiInspectorOpen) {
        FieldAiInspectorDialog(
            viewModel = viewModel,
            onOpenWarrantsBoard = {
                isFieldAiInspectorOpen = false
                isBulletinDialogOpen = true
            },
            onDismiss = { isFieldAiInspectorOpen = false }
        )
    }

    StationCallDialog(viewModel = viewModel)

    if (showBgLocationDisclosureDialog && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        AlertDialog(
            onDismissRequest = { showBgLocationDisclosureDialog = false },
            title = {
                Text(
                    text = "පසුබිම් GPS සිතියම් පටිගත කිරීම",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Text(
                    text = "ඔබ ON DUTY වී සිටියදී යෙදුම වසා දැමුවද හෝ තිරය නිවා දැමුවද ඔබගේ මුරසංචාර ගමන් මග සහ රැඳී සිටින ස්ථාන සිතියමේ අඛණ්ඩව සටහන් කිරීමට 'Allow all the time (සෑම විටම අවසර දෙන්න)' තෝරන්න.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBgLocationDisclosureDialog = false
                        backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    }
                ) {
                    Text("අවසර දෙන්න (Continue)")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showBgLocationDisclosureDialog = false
                        if (isOnDuty) BackgroundLocationService.startIfAllowed(context, appUser)
                    }
                ) {
                    Text("පසුව")
                }
            }
        )
    }
}

@Composable
private fun RemovedFromStationScreen(viewModel: PoliceViewModel) {
    var newStationCode by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    Scaffold { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "ස්ථාන ලැයිස්තුවෙන් ඉවත් කර ඇත",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "ස්ථානාධිපති (OIC) විසින් ඔබව එම පොලිස් ස්ථාන ලැයිස්තුවෙන් ඉවත් කර ඇත. වෙනත් ස්ථානයකට එක්වීමට නව OIC Station Code අංකය ඇතුළත් කරන්න.",
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(18.dp))
                OutlinedTextField(
                    value = newStationCode,
                    onValueChange = {
                        newStationCode = it.uppercase()
                        errorMsg = null
                    },
                    label = { Text("නව OIC කේතය (New Station Code)") },
                    placeholder = { Text("e.g. OIC-CMB-1234") },
                    singleLine = true,
                    isError = errorMsg != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("removed_rejoin_code_input")
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        isSubmitting = true
                        viewModel.rejoinStationAfterRemoval(
                            newStationCode = newStationCode,
                            onSuccess = { isSubmitting = false },
                            onError = { err ->
                                isSubmitting = false
                                errorMsg = err
                            }
                        )
                    },
                    enabled = newStationCode.isNotBlank() && !isSubmitting,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("removed_rejoin_submit_btn")
                ) {
                    Text("නව ස්ථානයට ඉල්ලීම යවන්න", textAlign = TextAlign.Center)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { viewModel.logout() },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("ඉවත් වන්න (Sign Out)", textAlign = TextAlign.Center)
                }
            }
        }
    }
}
