package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import com.example.R
import com.example.data.AppUser
import com.example.ui.theme.*
import com.example.util.ExportDownloadResult
import com.example.util.MasterExportHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun MasterAdminPasswordDialog(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    onUnlock: (password: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    if (!isOpen) return

    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MasterObsidian),
            border = BorderStroke(1.5.dp, MasterGoldBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(BadgeGoldBright.copy(alpha = 0.16f))
                        .border(1.5.dp, MasterGoldBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        tint = BadgeGoldBright,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Text(
                    text = "විධායක පාලක පිවිසුම",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "MASTER CONTROL VAULT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = BadgeGoldBright,
                    letterSpacing = 1.4.sp
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMsg = null
                    },
                    label = { Text("රහස් මුරපදය (Master Key)") },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password",
                                tint = BadgeGoldBright
                            )
                        }
                    },
                    singleLine = true,
                    isError = errorMsg != null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MasterGoldBorder,
                        unfocusedBorderColor = Color(0xFF475569),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = BadgeGoldBright,
                        unfocusedLabelColor = Color(0xFF94A3B8)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("master_password_input")
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFF475569)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("අවලංගු", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            onUnlock(
                                password,
                                { password = "" },
                                { err -> errorMsg = err }
                            )
                        },
                        enabled = password.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BadgeGoldBright,
                            contentColor = PoliceNavyDark
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("master_password_submit_btn")
                    ) {
                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("විවෘත කරන්න", fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MasterAdminPanelDialog(
    viewModel: PoliceViewModel
) {
    val isDialogOpen by viewModel.isMasterAdminDialogOpen.collectAsStateWithLifecycle()
    if (!isDialogOpen) return

    val context = LocalContext.current
    val hostActivity = remember(context) { (context as? ComponentActivity) ?: context.findActivity() as? ComponentActivity }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(hostActivity ?: context) { CredentialManager.create(hostActivity ?: context) }

    val fbUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isSyncingSession by viewModel.isMasterSyncingSession.collectAsStateWithLifecycle()
    val sessionError by viewModel.masterSessionError.collectAsStateWithLifecycle()
    val currentAppUser by viewModel.appUser.collectAsStateWithLifecycle()
    val isDarkThemeState by viewModel.isDarkMode.collectAsStateWithLifecycle()
    val isDarkEffective = isDarkThemeState ?: false

    val allUsers by viewModel.masterAllUsers.collectAsStateWithLifecycle()
    val allDuties by viewModel.masterAllDuties.collectAsStateWithLifecycle()
    val allMess by viewModel.masterAllMess.collectAsStateWithLifecycle()
    val allCharts by viewModel.masterAllRunningCharts.collectAsStateWithLifecycle()
    val allAssignments by viewModel.masterAllAssignments.collectAsStateWithLifecycle()
    val allNotices by viewModel.masterAllNotifications.collectAsStateWithLifecycle()
    val allBulletins by viewModel.masterAllBulletins.collectAsStateWithLifecycle()
    val allChats by viewModel.masterAllChats.collectAsStateWithLifecycle()
    val allAlerts by viewModel.masterAllAlerts.collectAsStateWithLifecycle()
    val allLocations by viewModel.masterAllLocations.collectAsStateWithLifecycle()
    val allVehicles by viewModel.masterAllStationVehicles.collectAsStateWithLifecycle()
    val allWarrantsWanted by viewModel.masterAllWarrantsWanted.collectAsStateWithLifecycle()
    val allFieldInspections by viewModel.masterAllFieldInspections.collectAsStateWithLifecycle()
    val allVehiclePhotos by viewModel.masterAllStationVehiclePhotos.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedStationFilter by remember { mutableStateOf("ALL") }
    var selectedRoleFilter by remember { mutableStateOf("ALL") }
    var editingUser by remember { mutableStateOf<AppUser?>(null) }
    var userToDelete by remember { mutableStateOf<AppUser?>(null) }
    var lastExportResult by remember { mutableStateOf<ExportDownloadResult?>(null) }
    var authSignInError by remember { mutableStateOf<String?>(null) }
    var authSignInLoading by remember { mutableStateOf(false) }
    var bypassAuthForOfflineVault by remember { mutableStateOf(false) }

    val distinctStations = remember(allUsers, allVehicles) {
        (allUsers.mapNotNull { it.oicStationCode?.trim()?.uppercase() } + allVehicles.keys.map { it.trim().uppercase() })
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val filteredUsers = remember(allUsers, searchQuery, selectedStationFilter, selectedRoleFilter) {
        allUsers.filter { u ->
            val matchStation = selectedStationFilter == "ALL" || u.oicStationCode.equals(selectedStationFilter, ignoreCase = true)
            val matchRole = selectedRoleFilter == "ALL" || u.role == selectedRoleFilter
            val matchQuery = searchQuery.isBlank() ||
                u.displayName.contains(searchQuery, ignoreCase = true) ||
                u.badgeNumber.contains(searchQuery, ignoreCase = true) ||
                u.phoneNumber.contains(searchQuery, ignoreCase = true) ||
                u.email.contains(searchQuery, ignoreCase = true) ||
                (u.oicStationCode ?: "").contains(searchQuery, ignoreCase = true) ||
                u.stationName.contains(searchQuery, ignoreCase = true)
            matchStation && matchRole && matchQuery
        }.sortedWith(compareBy({ it.role }, { it.displayName }))
    }

    val usersByUid = remember(allUsers) { allUsers.associateBy { it.uid } }

    BackHandler {
        viewModel.dismissMasterAdminDialog()
    }

    Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Imperial Obsidian & Gold Vault Banner Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_master_vault_banner),
                        contentDescription = "Master Control Header",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xBB070D19), Color(0xEA070D19))
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(BadgeGoldBright.copy(alpha = 0.22f))
                                .border(1.5.dp, MasterGoldBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = BadgeGoldBright, modifier = Modifier.size(24.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MASTER CONTROL VAULT",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = BadgeGoldBright,
                                letterSpacing = 1.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "OIC • පාලන අංශ • නිලධාරී සම්පූර්ණ පාලනය",
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { viewModel.lockMasterControl() },
                            modifier = Modifier.testTag("master_vault_top_lock_btn")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = "Lock Vault", tint = Color(0xFFFCA5A5))
                        }
                        IconButton(
                            onClick = { viewModel.dismissMasterAdminDialog() },
                            modifier = Modifier.testTag("master_vault_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close Vault", tint = Color.White)
                        }
                    }
                }

                // Require authentication for Master Vault access unless bypassing for offline inspection
                if (fbUser == null && !bypassAuthForOfflineVault) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MasterObsidian),
                            border = BorderStroke(1.5.dp, MasterGoldBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (authSignInLoading) {
                                    CircularProgressIndicator(
                                        color = BadgeGoldBright,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(42.dp)
                                    )
                                    Text(
                                        text = "සම්බන්ධ කරමින්...",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Master Admin (ishankasthuri930814@gmail.com) ගිණුම පරීක්ෂා කෙරේ.",
                                        fontSize = 12.sp,
                                        color = Color(0xFFCBD5E1),
                                        textAlign = TextAlign.Center
                                    )
                                } else {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = BadgeGoldBright, modifier = Modifier.size(48.dp))
                                    Text(
                                        text = "Cloud Master Vault සම්බන්ධ කරන්න",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "මුරපදය නිවැරදියි! Firebase Cloud දත්ත සියල්ල කියවීමට සහ පාලනය කිරීමට ඔබගේ Google ගිණුම (ishankasthuri930814@gmail.com) තෝරා සම්බන්ධ වන්න.",
                                        fontSize = 13.sp,
                                        color = Color(0xFFCBD5E1),
                                        textAlign = TextAlign.Center
                                    )
                                    if (authSignInError != null) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = authSignInError!!,
                                                color = Color(0xFFFCA5A5),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }

                                     Button(
                                        onClick = {
                                            authSignInLoading = true
                                            authSignInError = null
                                            launchGoogleSignIn(
                                                context = hostActivity ?: context,
                                                credentialManager = credentialManager,
                                                scope = scope,
                                                onAuthSuccess = {
                                                    authSignInLoading = false
                                                    viewModel.markSignedInFromMasterVault()
                                                    viewModel.syncMasterSessionAfterSignIn()
                                                },
                                                onAuthError = { err ->
                                                    authSignInLoading = false
                                                    authSignInError = err
                                                },
                                                onAuthCancelled = { authSignInLoading = false }
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = BadgeGoldBright, contentColor = PoliceNavyDark),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("master_vault_google_signin_btn")
                                    ) {
                                        Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(22.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text("Google සමඟ Master Vault සක්‍රීය කරන්න", fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            authSignInLoading = true
                                            authSignInError = null
                                            scope.launch {
                                                try {
                                                    Firebase.auth.signInWithEmailAndPassword("ishankasthuri930814@gmail.com", "Ishan1993").await()
                                                    viewModel.markSignedInFromMasterVault()
                                                    viewModel.syncMasterSessionAfterSignIn()
                                                } catch (e: Exception) {
                                                    try {
                                                        Firebase.auth.createUserWithEmailAndPassword("ishankasthuri930814@gmail.com", "Ishan1993").await()
                                                        viewModel.markSignedInFromMasterVault()
                                                        viewModel.syncMasterSessionAfterSignIn()
                                                    } catch (e2: Exception) {
                                                        authSignInError = "සෘජු පිවිසුම් දෝෂයකි: ${e2.localizedMessage ?: "Login failed"}"
                                                    }
                                                } finally {
                                                    authSignInLoading = false
                                                }
                                            }
                                        },
                                        border = BorderStroke(1.2.dp, MasterGoldBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BadgeGoldBright),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("master_vault_direct_login_btn")
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Master Key (Ishan1993) මගින් කෙළින්ම පිවිසෙන්න", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            bypassAuthForOfflineVault = true
                                        },
                                        border = BorderStroke(1.2.dp, Color(0xFF64748B)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFCBD5E1)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .testTag("master_vault_offline_bypass_btn")
                                    ) {
                                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("නොබැඳි මාදිලියෙන් Vault එක විවෘත කරන්න (Standby)", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                    return@Surface
                }

                if (isSyncingSession) {
                    LinearProgressIndicator(
                        color = MasterGoldBorder,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (sessionError != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = sessionError!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 11.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.syncMasterSessionAfterSignIn() }) {
                                Text("නැවත", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Download confirmation bar
                AnimatedVisibility(visible = lastExportResult != null) {
                    lastExportResult?.let { exportRes ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = DutyActiveGreen.copy(alpha = 0.14f)),
                            border = BorderStroke(1.dp, DutyActiveGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("master_download_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PoliceThemeColors.greenText)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("බාගත කිරීම සාර්ථකයි!", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PoliceThemeColors.greenText)
                                    Text(exportRes.locationLabel, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                TextButton(onClick = { MasterExportHelper.openFile(context, exportRes) }) {
                                    Text("විවෘත", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                                TextButton(onClick = { MasterExportHelper.shareFile(context, exportRes) }) {
                                    Text("බෙදන්න", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                // Global Live Metrics Strip
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val oicCount = allUsers.count { it.role == "OIC" }
                    val adminCount = allUsers.count { it.role == "ADMIN_BRANCH" }
                    val offCount = allUsers.count { it.role == "OFFICER" }
                    val onDutyCount = allUsers.count { it.isOnDuty }
                    val pendingCount = allUsers.count { it.status == "PENDING" }
                    val sosCount = allAlerts.count { it.status == "ACTIVE" }

                    item { MasterStatPill("OIC", oicCount.toString(), BadgeGoldRich) }
                    item { MasterStatPill("පාලන අංශ", adminCount.toString(), PoliceThemeColors.tealAccent) }
                    item { MasterStatPill("නිලධාරීන්", offCount.toString(), PoliceThemeColors.indigoAccent) }
                    item { MasterStatPill("On Duty", onDutyCount.toString(), PoliceThemeColors.greenText) }
                    item { MasterStatPill("Pending", pendingCount.toString(), PoliceThemeColors.orangeText) }
                    item { MasterStatPill("Active SOS", sosCount.toString(), MasterCrimson) }
                }

                // Search & Station Filter (used on Users tab)
                if (selectedTab == 0 || selectedTab == 1) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (selectedTab == 0) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("නම, නිල අංකය, දුරකථන, Station කේතය සොයන්න...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("master_search_input")
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (selectedTab == 0) {
                                item {
                                    FilterChip(
                                        selected = selectedRoleFilter == "ALL",
                                        onClick = { selectedRoleFilter = "ALL" },
                                        label = { Text("සියලු තනතුරු", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = selectedRoleFilter == "OIC",
                                        onClick = { selectedRoleFilter = if (selectedRoleFilter == "OIC") "ALL" else "OIC" },
                                        label = { Text("OIC", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = selectedRoleFilter == "ADMIN_BRANCH",
                                        onClick = { selectedRoleFilter = if (selectedRoleFilter == "ADMIN_BRANCH") "ALL" else "ADMIN_BRANCH" },
                                        label = { Text("පාලන අංශය", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = selectedRoleFilter == "OFFICER",
                                        onClick = { selectedRoleFilter = if (selectedRoleFilter == "OFFICER") "ALL" else "OFFICER" },
                                        label = { Text("නිලධාරීන්", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                            item {
                                FilterChip(
                                    selected = selectedStationFilter == "ALL",
                                    onClick = { selectedStationFilter = "ALL" },
                                    label = { Text("සියලු ස්ථාන", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                            items(distinctStations) { st ->
                                FilterChip(
                                    selected = selectedStationFilter == st,
                                    onClick = { selectedStationFilter = if (selectedStationFilter == st) "ALL" else st },
                                    label = { Text(st, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }
                }

                // 6-Tab Command Bar
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = PoliceThemeColors.goldText,
                    edgePadding = 10.dp
                ) {
                    val tabTitles = listOf(
                        "පරිශීලකයින් (${filteredUsers.size})",
                        "ස්ථාන සහ වාහන",
                        "සියලු දත්ත",
                        "පාලනය",
                        "බාගත කිරීම්",
                        "පෞද්ගලික",
                        "ඡායාරූප"
                    )
                    tabTitles.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            modifier = Modifier.testTag("master_tab_$idx"),
                            text = {
                                Text(
                                    text = title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "master_tab_anim"
                    ) { tab ->
                        when (tab) {
                            0 -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (filteredUsers.isEmpty()) {
                                        item { MasterEmptyStateCard("ගැළපෙන OIC / Admin / නිලධාරීන් හමු නොවීය.") }
                                    } else {
                                        items(filteredUsers, key = { it.uid }) { user ->
                                            MasterUserControlCard(
                                                user = user,
                                                onEdit = { editingUser = user },
                                                onQuickApproveOrSuspend = {
                                                    val nextStatus = if (user.status == "APPROVED") "REJECTED" else "APPROVED"
                                                    viewModel.masterUpdateUser(
                                                        targetUid = user.uid,
                                                        displayName = user.displayName,
                                                        role = user.role,
                                                        status = nextStatus,
                                                        oicStationCode = user.oicStationCode.orEmpty(),
                                                        stationName = user.stationName,
                                                        rank = user.rank,
                                                        badgeNumber = user.badgeNumber,
                                                        phoneNumber = user.phoneNumber,
                                                        address = user.address,
                                                        isOnDuty = user.isOnDuty,
                                                        hiddenFromStationLists = user.hiddenFromStationLists,
                                                        hiddenOnMap = user.hiddenOnMap,
                                                        pauseLocationLogging = user.pauseLocationLogging,
                                                        hideDutyStatus = user.hideDutyStatus
                                                    )
                                                },
                                                onDownloadDossierPdf = {
                                                    val uDuties = allDuties.map { it.data }.filter { it.officerId == user.uid }
                                                    val uMess = allMess.map { it.data }.filter { it.officerId == user.uid }
                                                    val uCharts = allCharts.map { it.data }.filter { it.officerId == user.uid }
                                                    val uAssign = allAssignments.filter { it.officerId == user.uid }
                                                    lastExportResult = MasterExportHelper.exportUserDossierPdf(
                                                        context = context,
                                                        user = user,
                                                        duties = uDuties,
                                                        mess = uMess,
                                                        charts = uCharts,
                                                        assignments = uAssign
                                                    )
                                                },
                                                onDelete = { userToDelete = user }
                                            )
                                        }
                                    }
                                }
                            }

                            1 -> MasterStationsVehiclesTab(
                                users = allUsers,
                                stationVehicles = allVehicles,
                                stationVehiclePhotos = allVehiclePhotos,
                                dutiesCountByStation = allDuties.groupBy { it.data.oicStationCode.uppercase() }.mapValues { it.value.size },
                                selectedStationFilter = selectedStationFilter,
                                onSaveStationVehicles = { code, list -> viewModel.masterSaveStationVehicles(code, list) },
                                onUploadVehiclePhoto = { st, veh, uri -> viewModel.masterUploadStationVehiclePhoto(st, veh, uri) }
                            )

                            2 -> MasterAllDataTab(
                                usersByUid = usersByUid,
                                duties = allDuties,
                                mess = allMess,
                                charts = allCharts,
                                assignments = allAssignments,
                                bulletins = allBulletins,
                                notices = allNotices,
                                chats = allChats,
                                alerts = allAlerts,
                                locations = allLocations,
                                onDeleteDoc = { col, id, lbl -> viewModel.masterDeleteDoc(col, id, lbl) },
                                onDeleteBulletin = { b -> viewModel.masterDeleteBulletin(b) },
                                onToggleWarrant = { id, status -> viewModel.masterToggleWarrantStatus(id, status) },
                                onResolveSos = { id -> viewModel.masterResolveSos(id) }
                            )

                            3 -> MasterCommandControlsTab(
                                users = allUsers,
                                pendingCount = allUsers.count { it.status == "PENDING" },
                                activeSosCount = allAlerts.count { it.status == "ACTIVE" },
                                onSendMasterNotice = { title, msg, targetType, st, uid, urgent, done ->
                                    viewModel.masterSendNotification(title, msg, targetType, st, uid, urgent) { ok ->
                                        if (ok) done()
                                    }
                                },
                                onApproveAllPending = { viewModel.masterApproveAllPending() },
                                onResolveAllSos = { viewModel.masterResolveAllSos() }
                            )

                            4 -> MasterDownloadsTab(
                                context = context,
                                users = allUsers,
                                stationVehicles = allVehicles,
                                duties = allDuties.map { it.data },
                                mess = allMess.map { it.data },
                                charts = allCharts.map { it.data },
                                assignments = allAssignments,
                                notices = allNotices,
                                bulletins = allBulletins,
                                chats = allChats,
                                alerts = allAlerts,
                                locations = allLocations,
                                onExported = { lastExportResult = it }
                            )

                            5 -> MasterPersonalStealthTab(
                                currentUser = currentAppUser,
                                isDarkTheme = isDarkEffective,
                                onToggleDarkMode = { viewModel.setDarkMode(it) },
                                onUpdateStealthFlags = { hideList, hideMap, pauseGps, hideDuty ->
                                    currentAppUser?.let { me ->
                                        viewModel.masterUpdateUser(
                                            targetUid = me.uid,
                                            displayName = me.displayName,
                                            role = me.role,
                                            status = me.status,
                                            oicStationCode = me.oicStationCode.orEmpty(),
                                            stationName = me.stationName,
                                            rank = me.rank,
                                            badgeNumber = me.badgeNumber,
                                            phoneNumber = me.phoneNumber,
                                            address = me.address,
                                            isOnDuty = me.isOnDuty,
                                            hiddenFromStationLists = hideList,
                                            hiddenOnMap = hideMap,
                                            pauseLocationLogging = pauseGps,
                                            hideDutyStatus = hideDuty
                                        )
                                    }
                                },
                                onLockAndExit = { viewModel.lockMasterControl() }
                            )

                            6 -> MasterPhotosGalleryTab(
                                users = allUsers,
                                warrantsWanted = allWarrantsWanted,
                                fieldInspections = allFieldInspections,
                                stationVehiclePhotos = allVehiclePhotos,
                                duties = allDuties.map { it.data },
                                messRecords = allMess.map { it.data },
                                selectedStationFilter = selectedStationFilter
                            )
                        }
                    }
                }
            }
        }

    editingUser?.let { target ->
        MasterEditUserDialog(
            user = target,
            onDismiss = { editingUser = null },
            onSave = { updated ->
                viewModel.masterUpdateUser(
                    targetUid = target.uid,
                    displayName = updated.displayName,
                    role = updated.role,
                    status = updated.status,
                    oicStationCode = updated.oicStationCode.orEmpty(),
                    stationName = updated.stationName,
                    rank = updated.rank,
                    badgeNumber = updated.badgeNumber,
                    phoneNumber = updated.phoneNumber,
                    address = updated.address,
                    isOnDuty = updated.isOnDuty,
                    hiddenFromStationLists = updated.hiddenFromStationLists,
                    hiddenOnMap = updated.hiddenOnMap,
                    pauseLocationLogging = updated.pauseLocationLogging,
                    hideDutyStatus = updated.hideDutyStatus
                ) { ok ->
                    if (ok) editingUser = null
                }
            }
        )
    }

    userToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { userToDelete = null },
            title = { Text("පරිශීලක ගිණුම මකා දැමීම", fontWeight = FontWeight.Bold) },
            text = {
                Text("${target.displayName} (${target.role}) පද්ධතියෙන් ස්ථිරව ඉවත් කිරීමට අවශ්‍ය බව සහතිකද?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.masterDeleteUser(target.uid, target.displayName)
                        userToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White)
                ) {
                    Text("ස්ථිරව මකන්න")
                }
            },
            dismissButton = {
                TextButton(onClick = { userToDelete = null }) {
                    Text("අවලංගු")
                }
            }
        )
    }
}

@Composable
private fun MasterStatPill(label: String, count: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(count, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = accent, maxLines = 1, softWrap = false)
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MasterUserControlCard(
    user: AppUser,
    onEdit: () -> Unit,
    onQuickApproveOrSuspend: () -> Unit,
    onDownloadDossierPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val roleColor = when (user.role) {
        "OIC" -> BadgeGoldRich
        "ADMIN_BRANCH" -> PoliceThemeColors.tealAccent
        else -> PoliceThemeColors.indigoAccent
    }
    val statusColor = when (user.status) {
        "APPROVED" -> PoliceThemeColors.greenText
        "PENDING" -> PoliceThemeColors.orangeText
        else -> MasterCrimson
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, roleColor.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UserAvatar(
                    photoBase64 = user.profilePhotoBase64,
                    displayName = user.displayName.ifBlank { user.role },
                    size = 46.dp,
                    borderColor = if (user.isOnDuty) DutyActiveGreen else roleColor
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.displayName.ifBlank { "නම සඳහන් නැත" },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${user.rank.ifBlank { user.role }} • No: ${user.badgeNumber.ifBlank { "-" }} • ${user.oicStationCode ?: "-"}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${user.stationName.ifBlank { "-" }} | ${user.phoneNumber.ifBlank { user.email }}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = roleColor.copy(alpha = 0.16f)) {
                    Text(user.role, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = roleColor, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
                Surface(shape = RoundedCornerShape(8.dp), color = statusColor.copy(alpha = 0.16f)) {
                    Text(user.status, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = statusColor, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
                if (user.isOnDuty) {
                    Surface(shape = RoundedCornerShape(8.dp), color = DutyActiveGreen.copy(alpha = 0.16f)) {
                        Text("ON DUTY", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.greenText, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("සංස්කරණය", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onQuickApproveOrSuspend,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Text(
                        text = if (user.status == "APPROVED") "අවහිර කරන්න" else "අනුමත කරන්න",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = onDownloadDossierPdf,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete User", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MasterEditUserDialog(
    user: AppUser,
    onDismiss: () -> Unit,
    onSave: (AppUser) -> Unit
) {
    var displayName by remember { mutableStateOf(user.displayName) }
    var role by remember { mutableStateOf(user.role) }
    var status by remember { mutableStateOf(user.status) }
    var stationCode by remember { mutableStateOf(user.oicStationCode.orEmpty()) }
    var stationName by remember { mutableStateOf(user.stationName) }
    var rank by remember { mutableStateOf(user.rank) }
    var badge by remember { mutableStateOf(user.badgeNumber) }
    var phone by remember { mutableStateOf(user.phoneNumber) }
    var address by remember { mutableStateOf(user.address) }
    var isOnDuty by remember { mutableStateOf(user.isOnDuty) }
    var hideLists by remember { mutableStateOf(user.hiddenFromStationLists) }
    var hideMap by remember { mutableStateOf(user.hiddenOnMap) }
    var pauseGps by remember { mutableStateOf(user.pauseLocationLogging) }
    var hideDuty by remember { mutableStateOf(user.hideDutyStatus) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("පරිශීලක සම්පූර්ණ පාලනය (Edit User)", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("නම (Name)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("තනතුරු කාණ්ඩය (Role)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("OIC", "ADMIN_BRANCH", "OFFICER").forEach { r ->
                        FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r, fontSize = 11.sp, maxLines = 1, softWrap = false) })
                    }
                }

                Text("ගිණුම් තත්ත්වය (Status)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("APPROVED", "PENDING", "REJECTED", "REMOVED").forEach { s ->
                        FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s, fontSize = 11.sp, maxLines = 1, softWrap = false) })
                    }
                }

                OutlinedTextField(value = stationCode, onValueChange = { stationCode = it.uppercase() }, label = { Text("Station Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = stationName, onValueChange = { stationName = it }, label = { Text("පොලිස් ස්ථානය") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = rank, onValueChange = { rank = it }, label = { Text("නිලය (Rank)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("නිල අංකය (Badge)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("දුරකථන අංකය") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("ලිපිනය") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                StealthToggleRow("දැනට රාජකාරියේ (ON DUTY)", isOnDuty) { isOnDuty = it }
                StealthToggleRow("ස්ථාන ලැයිස්තු වලින් සඟවන්න", hideLists) { hideLists = it }
                StealthToggleRow("සිතියමෙන් සඟවන්න", hideMap) { hideMap = it }
                StealthToggleRow("GPS සටහන් නවත්වන්න", pauseGps) { pauseGps = it }
                StealthToggleRow("රාජකාරි තත්ත්වය සඟවන්න", hideDuty) { hideDuty = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        user.copy(
                            displayName = displayName.trim(),
                            role = role,
                            status = status,
                            oicStationCode = stationCode.trim().uppercase().ifBlank { null },
                            stationName = stationName.trim(),
                            rank = rank.trim(),
                            badgeNumber = badge.trim(),
                            phoneNumber = phone.trim(),
                            address = address.trim(),
                            isOnDuty = isOnDuty,
                            hiddenFromStationLists = hideLists,
                            hiddenOnMap = hideMap,
                            pauseLocationLogging = pauseGps,
                            hideDutyStatus = hideDuty
                        )
                    )
                }
            ) {
                Text("සුරකින්න (Save)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("අවලංගු")
            }
        }
    )
}
