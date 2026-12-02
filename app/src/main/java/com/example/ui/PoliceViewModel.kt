package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.DutyAssignment
import com.example.data.DutyRecord
import com.example.data.MessRecord
import com.example.data.OfficerProfile
import com.example.data.OfficialSearchedOfficer
import com.example.data.PoliceContact
import com.example.data.PoliceRepository
import com.example.data.EmergencyAlert
import com.example.data.LocationHistoryPoint
import com.example.data.RunningChartRecord
import com.example.data.StationChatMessage
import com.example.data.TeamDutyMember
import com.example.data.TeamDutySession
import com.example.location.BackgroundLocationService
import android.util.Log
import com.example.util.ChatSoundHelper
import com.example.util.DateTimeUtils
import com.example.util.DutySlotRules
import com.example.util.GeoRouteUtils
import com.example.util.ImageCompressor
import com.example.util.ReserveHolderInfo
import com.example.util.StationContactUtils
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.example.data.AppNotification
import com.example.data.AppUser
import com.example.notifications.NotificationHelper
import com.example.notifications.NotificationWatermarkStore
import com.example.notifications.PoliceNotificationSyncService
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.messaging.FirebaseMessaging
import com.example.util.ChatAttachmentUtils
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.CallVideoFrame
import com.example.data.LiveMonitorSession
import com.example.data.PrivateChatMessage
import com.example.data.PrivateChatThread
import com.example.data.PrivateChatThreadSummary
import com.example.data.StationBulletin
import com.example.data.StationCallParticipant
import com.example.data.StationCallSession
import com.example.streaming.CallMediaEngine
import com.example.streaming.LiveMonitorService
import com.example.util.DutyHoursCalculator
import com.example.util.DutyHoursSnapshot
import com.example.util.LiveMediaCodecUtils
import com.example.util.ProfilePhotoUtils
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import android.graphics.ImageDecoder
import android.os.Build
import com.example.data.FieldAnalysisUiResult
import com.example.data.FieldInspectionRecord
import com.example.data.SavedDutyLocation
import com.example.data.StationVehiclePhoto
import com.example.data.WarrantMatchCandidateResult
import com.example.data.WarrantWantedRecord
import com.example.util.PoliceAiAnalyzer
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max

enum class OicMonitorMode {
    BOTH,
    CAMERA_ONLY,
    AUDIO_ONLY
}

enum class AuthPortal {
    CHOOSER,
    OIC,
    OFFICER,
    ADMIN_BRANCH
}

enum class DutyFilter {
    ALL,
    ON_DUTY,
    EXTRA_DUTY,
    OFF_DUTY
}

data class StorageStats(
    val totalOriginalKb: Int = 0,
    val totalCompressedKb: Int = 0,
    val totalSavedKb: Int = 0,
    val totalPhotos: Int = 0
)

data class MonthlyMessSummary(
    val breakfastCount: Int = 0,
    val lunchCount: Int = 0,
    val dinnerCount: Int = 0,
    val totalMeals: Int = 0,
    val breakfastCost: Double = 0.0,
    val lunchCost: Double = 0.0,
    val dinnerCost: Double = 0.0,
    val monthlyTotalCost: Double = 0.0,
    val todayTotalCost: Double = 0.0,
    val allTimeTotalCost: Double = 0.0,
    val allTimeTotalMeals: Int = 0
)

data class MonthlyVehicleSummary(
    val vehicleNumber: String = "",
    val monthName: String = "",
    val previousMonthRemainingFuel: Double = 0.0,
    val totalFuelAdded: Double = 0.0,
    val totalFuelConsumed: Double = 0.0,
    val totalKmDriven: Double = 0.0,
    val currentRemainingFuel: Double = 0.0
)

data class DailyDutySummary(
    val dateKey: String, // "YYYY-MM-DD"
    val formattedDate: String, // "2026-11-09 • සඳුදා (Mon)"
    val onDutyRecord: DutyRecord?,
    val offDutyRecord: DutyRecord?,
    val extraDutyRecords: List<DutyRecord>,
    val allRecords: List<DutyRecord>,
    val totalDutyMinutes: Long,
    val totalHoursFormatted: String,
    val isOngoing: Boolean,
    val totalPhotosCount: Int
)

data class DailyMessSummary(
    val dateKey: String, // "YYYY-MM-DD"
    val formattedDate: String, // "2026-11-09 • සඳුදා (Mon)"
    val breakfast: MessRecord?,
    val lunch: MessRecord?,
    val dinner: MessRecord?,
    val allRecords: List<MessRecord>,
    val takenCount: Int,
    val totalPhotosCount: Int,
    val isCurrentDay: Boolean
)

data class MapNavigationTarget(
    val alertId: String = "",
    val title: String,
    val subtitle: String = "",
    val lat: Double,
    val lng: Double,
    val phone: String = ""
)

data class ActiveRouteState(
    val target: MapNavigationTarget,
    val originLat: Double,
    val originLng: Double,
    val routePoints: List<Pair<Double, Double>> = emptyList(),
    val distanceMeters: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val isFallbackDirect: Boolean = false,
    val isLoading: Boolean = false
)

class PoliceViewModel(private val repository: PoliceRepository, application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("police_prefs", Context.MODE_PRIVATE)

    // --- Dark Mode State ---
    private val _isDarkMode = MutableStateFlow<Boolean?>(
        if (prefs.contains("is_dark_mode")) prefs.getBoolean("is_dark_mode", false) else null
    )
    val isDarkMode: StateFlow<Boolean?> = _isDarkMode.asStateFlow()

    // --- User Registration State ---
    private val _isRegistered = MutableStateFlow(prefs.getBoolean("is_registered", false))
    val isRegistered: StateFlow<Boolean> = _isRegistered.asStateFlow()

    private val _isOICLoggedIn = MutableStateFlow(prefs.getBoolean("is_oic_logged_in", false))
    val isOICLoggedIn: StateFlow<Boolean> = _isOICLoggedIn.asStateFlow()

    // Portal chooser: CHOOSER, OIC, OFFICER
    private val _authPortal = MutableStateFlow(AuthPortal.CHOOSER)
    val authPortal: StateFlow<AuthPortal> = _authPortal.asStateFlow()

    fun setAuthPortal(portal: AuthPortal) {
        _authPortal.value = portal
    }

    private val auth = Firebase.auth
    private val STOP_TIMEOUT_MILLIS = 5000L

    private fun cacheAppUser(user: AppUser) {
        prefs.edit()
            .putString("cached_uid", user.uid)
            .putString("cached_display_name", user.displayName)
            .putString("cached_email", user.email)
            .putString("cached_role", user.role)
            .putString("cached_status", user.status)
            .putString("cached_oic_email", user.oicEmail)
            .putString("cached_oic_station_code", (user.oicStationCode ?: "").trim().uppercase())
            .putString("cached_station_name", user.stationName)
            .putString("cached_badge_number", user.badgeNumber)
            .putString("cached_rank", user.rank)
            .putString("cached_phone_number", user.phoneNumber)
            .putString("cached_address", user.address)
            .putBoolean("cached_is_on_duty", user.isOnDuty)
            .putBoolean("cached_hidden_from_lists", user.hiddenFromStationLists)
            .putBoolean("cached_hidden_on_map", user.hiddenOnMap)
            .putBoolean("cached_pause_location_logging", user.pauseLocationLogging)
            .putBoolean("cached_hide_duty_status", user.hideDutyStatus)
            .putBoolean("cached_has_camera_permission", user.hasCameraPermission)
            .putBoolean("cached_has_mic_permission", user.hasMicPermission)
            .putString("cached_admin_secret_seed", user.adminSecretSeed)
            .putString("cached_profile_photo_base64", user.profilePhotoBase64.take(150_000))
            .putBoolean("explicit_logout", false)
            .commit()
    }

    private fun loadCachedAppUser(uid: String): AppUser? {
        if (uid.isBlank()) return null
        val cachedUid = prefs.getString("cached_uid", null) ?: return null
        if (cachedUid != uid) return null
        val stationCode = prefs.getString("cached_oic_station_code", "")?.takeIf { it.isNotBlank() }
        return AppUser(
            uid = cachedUid,
            displayName = prefs.getString("cached_display_name", "") ?: "",
            email = prefs.getString("cached_email", "") ?: "",
            role = prefs.getString("cached_role", "OFFICER") ?: "OFFICER",
            status = prefs.getString("cached_status", "PENDING") ?: "PENDING",
            oicEmail = prefs.getString("cached_oic_email", "") ?: "",
            oicStationCode = stationCode,
            stationName = prefs.getString("cached_station_name", "") ?: "",
            badgeNumber = prefs.getString("cached_badge_number", "") ?: "",
            rank = prefs.getString("cached_rank", "") ?: "",
            phoneNumber = prefs.getString("cached_phone_number", "") ?: "",
            address = prefs.getString("cached_address", "") ?: "",
            isOnDuty = prefs.getBoolean("cached_is_on_duty", false),
            hiddenFromStationLists = prefs.getBoolean("cached_hidden_from_lists", false),
            hiddenOnMap = prefs.getBoolean("cached_hidden_on_map", false),
            pauseLocationLogging = prefs.getBoolean("cached_pause_location_logging", false),
            hideDutyStatus = prefs.getBoolean("cached_hide_duty_status", false),
            hasCameraPermission = prefs.getBoolean("cached_has_camera_permission", false),
            hasMicPermission = prefs.getBoolean("cached_has_mic_permission", false),
            adminSecretSeed = prefs.getString("cached_admin_secret_seed", "") ?: "",
            profilePhotoBase64 = prefs.getString("cached_profile_photo_base64", "") ?: ""
        )
    }

    private fun teamDutyPrefKey(uid: String) = "active_team_duty_id_$uid"
    private fun lastReadNotifPrefKey(uid: String) = "last_read_notif_ms_$uid"
    private fun lastReadChatPrefKey(uid: String) = "last_read_chat_ms_$uid"
    private fun lastReadPrivatePrefKey(uid: String, threadId: String) = "last_read_priv_${uid}_$threadId"
    private fun lastReadBulletinPrefKey(uid: String) = "last_read_bulletin_ms_$uid"
    private fun adminUnlockedPrefKey(uid: String) = "admin_unlocked_date_$uid"

    private fun clearCachedAppUser() {
        val prevUid = prefs.getString("cached_uid", null) ?: auth.currentUser?.uid
        val editor = prefs.edit()
            .remove("cached_uid")
            .remove("cached_display_name")
            .remove("cached_email")
            .remove("cached_role")
            .remove("cached_status")
            .remove("cached_oic_email")
            .remove("cached_oic_station_code")
            .remove("cached_station_name")
            .remove("cached_badge_number")
            .remove("cached_rank")
            .remove("cached_phone_number")
            .remove("cached_address")
            .remove("cached_is_on_duty")
            .remove("cached_hidden_from_lists")
            .remove("cached_hidden_on_map")
            .remove("cached_pause_location_logging")
            .remove("cached_hide_duty_status")
            .remove("cached_has_camera_permission")
            .remove("cached_has_mic_permission")
            .remove("cached_admin_secret_seed")
            .remove("cached_profile_photo_base64")
            .remove("active_team_duty_id")
            .remove("admin_unlocked_date")
            .remove("is_registered")
            .remove("is_oic_logged_in")
        if (!prevUid.isNullOrBlank()) {
            editor.remove(adminUnlockedPrefKey(prevUid))
        }
        editor.commit()
    }

    fun shouldAttemptAutoSignIn(): Boolean = !prefs.getBoolean("explicit_logout", false)

    fun markSignedIn() {
        prefs.edit().putBoolean("explicit_logout", false).apply()
    }

    private val _currentUser = MutableStateFlow(auth.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val initialCachedUser = auth.currentUser?.uid?.let { loadCachedAppUser(it) }
    private val _appUser = MutableStateFlow<AppUser?>(initialCachedUser)
    val appUser: StateFlow<AppUser?> = _appUser.asStateFlow()

    private val activeOfficerUid: StateFlow<String> = combine(_currentUser, _appUser) { fbUser, app ->
        when {
            fbUser == null -> ""
            app != null && app.uid == fbUser.uid -> app.uid
            else -> fbUser.uid
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, auth.currentUser?.uid.orEmpty())

    private val _isProfileLoaded = MutableStateFlow(auth.currentUser == null || initialCachedUser != null)
    val isProfileLoaded: StateFlow<Boolean> = _isProfileLoaded.asStateFlow()

    private var fetchUserJob: Job? = null
    private var locationJob: Job? = null
    private var activeTrackingKey: String? = null
    private var activeLocationCallback: LocationCallback? = null
    private var activePlatformLocationListener: android.location.LocationListener? = null
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(application)

    // --- Subordinates (for OIC & Admin Branch) ---
    @OptIn(ExperimentalCoroutinesApi::class)
    val subordinates: StateFlow<List<AppUser>> = _appUser.flatMapLatest { user ->
        val stationCode = user?.oicStationCode
        if ((user?.role == "OIC" || user?.role == "ADMIN_BRANCH") && !stationCode.isNullOrBlank()) {
            repository.observeSubordinates(stationCode).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing subordinates", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<AppUser>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationDutyRecords: StateFlow<List<DutyRecord>> = _appUser.flatMapLatest { user ->
        val stationCode = user?.oicStationCode
        if (user?.status == "APPROVED" && !stationCode.isNullOrBlank()) {
            repository.observeStationDutyRecords(stationCode).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing station duty records", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<DutyRecord>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationAllUsers: StateFlow<List<AppUser>> = _appUser.flatMapLatest { user ->
        val stationCode = user?.oicStationCode
        if (user?.status == "APPROVED" && !stationCode.isNullOrBlank()) {
            repository.observeStationUsers(stationCode)
        } else {
            flow { emit(emptyList<AppUser>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val stationContacts: StateFlow<List<AppUser>> = combine(
        _appUser,
        stationAllUsers
    ) { current, stationUsers ->
        StationContactUtils.filterAndSortStationContacts(current, stationUsers)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val stationActiveSingleSlotHolders: StateFlow<Map<String, ReserveHolderInfo>> = combine(
        stationAllUsers,
        stationDutyRecords
    ) { users, records ->
        DutySlotRules.resolveActiveSingleSlotHolders(users, records)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val stationActiveReserveHolder: StateFlow<ReserveHolderInfo?> = stationActiveSingleSlotHolders
        .map { it[DutySlotRules.SLOT_RESERVE] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationAdminSeed: StateFlow<String> = _appUser.flatMapLatest { user ->
        val stationCode = user?.oicStationCode
        if (!stationCode.isNullOrBlank()) {
            repository.observeStationAdminSeed(stationCode)
        } else {
            flow { emit("") }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationDutyAssignments: StateFlow<List<DutyAssignment>> = _appUser.flatMapLatest { user ->
        val stationCode = user?.oicStationCode
        if ((user?.role == "OIC" || user?.role == "ADMIN_BRANCH") && !stationCode.isNullOrBlank()) {
            repository.observeStationDutyAssignments(stationCode).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing station duty assignments", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<DutyAssignment>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationMessRecords: StateFlow<List<MessRecord>> = _appUser.flatMapLatest { user ->
        val stationCode = user?.oicStationCode
        if ((user?.role == "OIC" || user?.role == "ADMIN_BRANCH") && !stationCode.isNullOrBlank()) {
            repository.observeStationMessRecords(stationCode).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing station mess records", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<MessRecord>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val myDutyAssignments: StateFlow<List<DutyAssignment>> = activeOfficerUid.flatMapLatest { uid ->
        if (uid.isNotBlank()) {
            repository.observeOfficerDutyAssignments(uid, DateTimeUtils.getTodayKey()).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing officer duty assignments", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<DutyAssignment>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val myTodayAssignedDuty: StateFlow<DutyAssignment?> = myDutyAssignments.map { list ->
        val today = DateTimeUtils.getTodayKey()
        list.firstOrNull { it.dateKey == today }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val _isAdminPasscodeUnlockedToday = MutableStateFlow(
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }?.let { uid ->
            prefs.getString(adminUnlockedPrefKey(uid), "") == DateTimeUtils.getTodayKey()
        } ?: false
    )
    val isAdminPasscodeUnlockedToday: StateFlow<Boolean> = _isAdminPasscodeUnlockedToday.asStateFlow()

    private val _selectedOfficer = MutableStateFlow<AppUser?>(null)
    val selectedOfficer: StateFlow<AppUser?> = _selectedOfficer.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedOfficerActivity = _selectedOfficer.flatMapLatest { officer ->
        if (officer != null && officer.uid.isNotBlank()) {
            repository.observeDutyRecordsForOfficer(officer.uid).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing officer activity", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<DutyRecord>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedOfficerMessRecords: StateFlow<List<MessRecord>> = _selectedOfficer.flatMapLatest { officer ->
        if (officer != null && officer.uid.isNotBlank()) {
            repository.observeMessRecordsForOfficer(officer.uid).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing officer mess records", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<MessRecord>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedOfficerRunningCharts: StateFlow<List<RunningChartRecord>> = _selectedOfficer.flatMapLatest { officer ->
        if (officer != null && officer.uid.isNotBlank()) {
            repository.observeRunningChartRecordsForOfficer(officer.uid).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing officer running charts", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<RunningChartRecord>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun selectOfficer(officer: AppUser?) {
        _selectedOfficer.value = officer
    }

    // --- Live OIC Camera & Audio Monitoring ---
    private var lastSyncedMediaPermKey: String? = null
    private val _isOicLivePlayerOpen = MutableStateFlow(false)
    val isOicLivePlayerOpen: StateFlow<Boolean> = _isOicLivePlayerOpen.asStateFlow()

    private val _oicLiveMonitorSessionId = MutableStateFlow<String?>(null)
    private val _oicLiveMonitorTarget = MutableStateFlow<AppUser?>(null)
    val oicLiveMonitorTarget: StateFlow<AppUser?> = _oicLiveMonitorTarget.asStateFlow()

    private val _oicMonitorMode = MutableStateFlow(OicMonitorMode.BOTH)
    val oicMonitorMode: StateFlow<OicMonitorMode> = _oicMonitorMode.asStateFlow()

    private val _oicLiveError = MutableStateFlow<String?>(null)
    val oicLiveError: StateFlow<String?> = _oicLiveError.asStateFlow()

    private val _oicLiveAudioLevel = MutableStateFlow(0f)
    val oicLiveAudioLevel: StateFlow<Float> = _oicLiveAudioLevel.asStateFlow()

    private val _oicLiveLastFrameAtMs = MutableStateFlow(0L)
    val oicLiveLastFrameAtMs: StateFlow<Long> = _oicLiveLastFrameAtMs.asStateFlow()

    private val _isOicMonitorMuted = MutableStateFlow(false)
    val isOicMonitorMuted: StateFlow<Boolean> = _isOicMonitorMuted.asStateFlow()

    private val _oicLiveAudioSampleRateHz = MutableStateFlow(LiveMediaCodecUtils.HIGH_VOICE_SAMPLE_RATE)
    val oicLiveAudioSampleRateHz: StateFlow<Int> = _oicLiveAudioSampleRateHz.asStateFlow()

    private var oicAudioPlaybackJob: Job? = null
    private var lastPlayedAudioSeq: Long = 0L

    @OptIn(ExperimentalCoroutinesApi::class)
    val incomingMonitorSession: StateFlow<LiveMonitorSession?> = _appUser.flatMapLatest { user ->
        if (user != null && user.uid.isNotBlank() && user.status == "APPROVED" && user.role != "OIC") {
            repository.observeIncomingMonitorRequestForOfficer(user.uid)
        } else {
            flow { emit(null) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val oicLiveMonitorSession: StateFlow<LiveMonitorSession?> = _oicLiveMonitorSessionId.flatMapLatest { sid ->
        if (sid.isNullOrBlank()) flow { emit(null) }
        else repository.observeLiveMonitorSession(sid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val oicLiveMonitorFrame: StateFlow<Bitmap?> = _oicLiveMonitorSessionId.flatMapLatest { sid ->
        if (sid.isNullOrBlank()) {
            _oicLiveLastFrameAtMs.value = 0L
            flow { emit(null) }
        } else {
            repository.observeLatestVideoFrame(sid).map { slot ->
                if (slot == null || slot.jpegBase64.isBlank()) {
                    null
                } else {
                    withContext(Dispatchers.Default) {
                        try {
                            val bytes = Base64.decode(slot.jpegBase64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also {
                                _oicLiveLastFrameAtMs.value = System.currentTimeMillis()
                            }
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    fun syncMediaPermissions(context: Context = getApplication()) {
        val user = _appUser.value ?: return
        if (user.uid.isBlank() || user.role == "OIC") return
        val hasCam = LiveMonitorService.hasCameraPermission(context)
        val hasMic = LiveMonitorService.hasMicPermission(context)
        val key = "${user.uid}:$hasCam:$hasMic"
        if (user.hasCameraPermission == hasCam && user.hasMicPermission == hasMic) {
            lastSyncedMediaPermKey = key
            return
        }
        if (key == lastSyncedMediaPermKey) return
        lastSyncedMediaPermKey = key
        val updated = user.copy(hasCameraPermission = hasCam, hasMicPermission = hasMic)
        _appUser.value = updated
        cacheAppUser(updated)
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateMediaPermissions(user.uid, hasCam, hasMic)
        }
    }

    fun activatePendingLiveMonitorFromForeground(context: Context = getApplication()) {
        val user = _appUser.value ?: return
        LiveMonitorService.ensureStandbyIfOnDuty(context, user)
        val session = incomingMonitorSession.value ?: return
        if (user.role == "OIC" || user.status != "APPROVED" || session.status == "ENDED") return
        if (LiveMonitorService.activeStreamingSessionId.value != session.sessionId) {
            LiveMonitorService.start(context, session)
        }
    }

    fun stopOutgoingLiveMonitorByOfficer(context: Context = getApplication()) {
        val sid = incomingMonitorSession.value?.sessionId ?: LiveMonitorService.activeStreamingSessionId.value
        LiveMonitorService.stopActiveSessionByOfficer(context, sid)
        if (!sid.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.endAndCleanupLiveMonitorSession(sid)
            }
        }
    }

    fun openOicLivePlayer(
        targetOfficer: AppUser? = null,
        mode: OicMonitorMode = OicMonitorMode.BOTH
    ) {
        val oic = _appUser.value ?: return
        if (oic.role != "OIC") return
        _oicLiveError.value = null
        _isOicLivePlayerOpen.value = true
        _oicMonitorMode.value = mode
        if (targetOfficer != null) {
            startOicLiveMonitor(targetOfficer, mode)
        }
    }

    fun startOicLiveMonitor(
        targetOfficer: AppUser,
        requestedMode: OicMonitorMode = _oicMonitorMode.value
    ) {
        val oic = _appUser.value ?: return
        if (oic.role != "OIC") return
        if (targetOfficer.hiddenFromStationLists) return

        _isOicLivePlayerOpen.value = true
        _oicLiveError.value = null

        val prevSid = _oicLiveMonitorSessionId.value
        val prevTargetUid = _oicLiveMonitorTarget.value?.uid
        oicAudioPlaybackJob?.cancel()
        oicAudioPlaybackJob = null
        _oicLiveAudioLevel.value = 0f
        _oicLiveLastFrameAtMs.value = 0L
        _oicLiveMonitorSessionId.value = null
        _oicLiveMonitorTarget.value = targetOfficer

        if (targetOfficer.status != "APPROVED" || targetOfficer.hideDutyStatus) {
            if (!prevSid.isNullOrBlank()) {
                viewModelScope.launch(Dispatchers.IO) {
                    repository.endAndCleanupLiveMonitorSession(prevSid)
                }
            }
            val msg = "අනුමත නිලධාරියා පුරනය වී සිටින විට සජීවී කැමරා / ශ්‍රව්‍ය නිරීක්ෂණය කළ හැක."
            _oicLiveError.value = msg
            viewModelScope.launch { _userMessage.emit(msg) }
            return
        }

        val cap = LiveMediaCodecUtils.resolveMonitorCapability(
            isOnDuty = targetOfficer.isOnDuty,
            hasCameraPermission = targetOfficer.hasCameraPermission,
            hasMicPermission = targetOfficer.hasMicPermission,
            requireOnDuty = false
        )
        if (!cap.canStreamAny) {
            if (!prevSid.isNullOrBlank()) {
                viewModelScope.launch(Dispatchers.IO) {
                    repository.endAndCleanupLiveMonitorSession(prevSid)
                }
            }
            val msg = "මෙම නිලධාරියා App එකට කැමරා හෝ මයික්‍රොෆෝන අවසර ලබාදී නොමැත."
            _oicLiveError.value = msg
            viewModelScope.launch { _userMessage.emit(msg) }
            return
        }

        // Resolve requested camera/audio flags respecting officer's granted permissions
        val wantCam: Boolean
        val wantMic: Boolean
        val resolvedMode: OicMonitorMode
        when (requestedMode) {
            OicMonitorMode.CAMERA_ONLY -> {
                if (!cap.canStreamVideo) {
                    wantCam = false
                    wantMic = true
                    resolvedMode = OicMonitorMode.AUDIO_ONLY
                    _oicLiveError.value = "කැමරා අවසර නොමැති බැවින් සජීවී ශ්‍රව්‍ය පමණක් විවෘත කරන ලදී."
                } else {
                    wantCam = true
                    wantMic = false
                    resolvedMode = OicMonitorMode.CAMERA_ONLY
                }
            }
            OicMonitorMode.AUDIO_ONLY -> {
                if (!cap.canStreamAudio) {
                    wantCam = true
                    wantMic = false
                    resolvedMode = OicMonitorMode.CAMERA_ONLY
                    _oicLiveError.value = "මයික්‍රොෆෝන අවසර නොමැති බැවින් කැමරාව පමණක් විවෘත කරන ලදී."
                } else {
                    wantCam = false
                    wantMic = true
                    resolvedMode = OicMonitorMode.AUDIO_ONLY
                }
            }
            OicMonitorMode.BOTH -> {
                wantCam = cap.canStreamVideo
                wantMic = cap.canStreamAudio
                resolvedMode = when {
                    wantCam && wantMic -> OicMonitorMode.BOTH
                    wantCam -> OicMonitorMode.CAMERA_ONLY
                    else -> OicMonitorMode.AUDIO_ONLY
                }
            }
        }
        _oicMonitorMode.value = resolvedMode

        viewModelScope.launch {
            if (!prevSid.isNullOrBlank()) {
                if (prevTargetUid == targetOfficer.uid) {
                    withContext(Dispatchers.IO) {
                        repository.endAndCleanupLiveMonitorSession(prevSid)
                    }
                    delay(350L)
                } else {
                    viewModelScope.launch(Dispatchers.IO) {
                        repository.endAndCleanupLiveMonitorSession(prevSid)
                    }
                }
            }
            _isOicMonitorMuted.value = false
            val result = repository.startLiveMonitorSession(
                oicUser = oic,
                officerUser = targetOfficer,
                requestedCamera = wantCam,
                requestedAudio = wantMic
            )
            if (result.isSuccess) {
                val session = result.getOrThrow()
                _oicLiveMonitorSessionId.value = session.sessionId
                if (wantMic) {
                    startOicAudioPlaybackJob(session.sessionId)
                }
            } else {
                val errMsg = "සජීවී නිරීක්ෂණය ආරම්භ කිරීම අසාර්ථක විය: ${result.exceptionOrNull()?.localizedMessage ?: ""}"
                _oicLiveError.value = errMsg
                _userMessage.emit(errMsg)
            }
        }
    }

    fun setOicMonitorMode(mode: OicMonitorMode) {
        _oicMonitorMode.value = mode
        val currentTarget = _oicLiveMonitorTarget.value
        val activeSid = _oicLiveMonitorSessionId.value
        if (currentTarget != null && !activeSid.isNullOrBlank()) {
            startOicLiveMonitor(currentTarget, mode)
        }
    }

    private fun startOicAudioPlaybackJob(sessionId: String) {
        oicAudioPlaybackJob?.cancel()
        lastPlayedAudioSeq = 0L
        oicAudioPlaybackJob = viewModelScope.launch(Dispatchers.IO) {
            var track: AudioTrack? = null
            var trackSampleRate = 0

            fun ensureTrack(sampleRateHz: Int): AudioTrack? {
                val safeRate = LiveMediaCodecUtils.clampAudioSampleRate(sampleRateHz)
                if (track != null && trackSampleRate == safeRate && track?.state == AudioTrack.STATE_INITIALIZED) {
                    return track
                }
                try {
                    track?.pause()
                    track?.flush()
                    track?.release()
                } catch (_: Exception) {
                }
                val minBuf = AudioTrack.getMinBufferSize(
                    safeRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(safeRate / 2)
                return try {
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(safeRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .setBufferSizeInBytes(minBuf * 4)
                        .build()
                        .also {
                            it.play()
                            track = it
                            trackSampleRate = safeRate
                            _oicLiveAudioSampleRateHz.value = safeRate
                        }
                } catch (e: Exception) {
                    Log.w("PoliceViewModel", "Failed building OIC AudioTrack at $safeRate Hz", e)
                    track = null
                    trackSampleRate = 0
                    null
                }
            }

            try {
                repository.observeAudioChunks(sessionId).collect { chunks ->
                    for (chunk in chunks) {
                        if (chunk.seq <= lastPlayedAudioSeq) continue
                        lastPlayedAudioSeq = chunk.seq
                        if (!_isOicMonitorMuted.value && chunk.adpcmBase64.isNotBlank() && chunk.sampleCount > 0) {
                            try {
                                val targetRate = LiveMediaCodecUtils.clampAudioSampleRate(chunk.sampleRate)
                                val activeTrack = ensureTrack(targetRate) ?: continue
                                val bytes = Base64.decode(chunk.adpcmBase64, Base64.DEFAULT)
                                val decoded = LiveMediaCodecUtils.decodeImaAdpcm(bytes, chunk.sampleCount)
                                if (decoded.isNotEmpty()) {
                                    val pcm = LiveMediaCodecUtils.smoothPcmChunkBoundaries(decoded)
                                    var peak = 0
                                    val step = (pcm.size / 64).coerceAtLeast(1)
                                    var i = 0
                                    while (i < pcm.size) {
                                        val sampleAbs = abs(pcm[i].toInt())
                                        if (sampleAbs > peak) peak = sampleAbs
                                        i += step
                                    }
                                    _oicLiveAudioLevel.value = (peak / 12000f).coerceIn(0.05f, 1f)
                                    activeTrack.write(pcm, 0, pcm.size)
                                }
                            } catch (_: Exception) {
                            }
                        } else if (_isOicMonitorMuted.value) {
                            _oicLiveAudioLevel.value = 0f
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PoliceViewModel", "OIC AudioTrack playback ended", e)
            } finally {
                _oicLiveAudioLevel.value = 0f
                try {
                    track?.pause()
                    track?.flush()
                } catch (_: Exception) {
                }
                try {
                    track?.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun switchOicMonitorCamera() {
        val session = oicLiveMonitorSession.value ?: return
        if (!session.requestedCamera) return
        val nextLens = if (session.lensFacing == "FRONT") "BACK" else "FRONT"
        viewModelScope.launch {
            repository.updateLiveMonitorControl(session.sessionId, lensFacing = nextLens)
        }
    }

    fun toggleOicLiveLowDataMode() {
        val session = oicLiveMonitorSession.value ?: return
        val nextLowData = !session.lowDataMode
        viewModelScope.launch {
            repository.updateLiveMonitorControl(session.sessionId, lowDataMode = nextLowData)
            _userMessage.emit(
                if (nextLowData) "අඩු ඩේටා වීඩියෝ ප්‍රකාරය (Low Data Mode) සක්‍රිය කරන ලදී"
                else "සාමාන්‍ය HD වීඩියෝ ප්‍රකාරය සක්‍රිය කරන ලදී"
            )
        }
    }

    fun toggleOicMonitorMute() {
        val next = !_isOicMonitorMuted.value
        _isOicMonitorMuted.value = next
        if (next) _oicLiveAudioLevel.value = 0f
    }

    /**
     * Stops streaming the active officer while keeping the dedicated OIC Player open
     * so the OIC can immediately pick another officer.
     */
    fun disconnectCurrentOicMonitor() {
        val sid = _oicLiveMonitorSessionId.value
        oicAudioPlaybackJob?.cancel()
        oicAudioPlaybackJob = null
        _oicLiveAudioLevel.value = 0f
        _oicLiveLastFrameAtMs.value = 0L
        _oicLiveMonitorSessionId.value = null
        _oicLiveError.value = null
        if (!sid.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.endAndCleanupLiveMonitorSession(sid)
            }
        }
    }

    fun stopOicLiveMonitor() {
        disconnectCurrentOicMonitor()
        _isOicLivePlayerOpen.value = false
        _oicLiveMonitorTarget.value = null
    }

    // --- Live Map, Location History Trails & Emergency SOS ---
    private val _myCurrentLocation = MutableStateFlow<Pair<Double, Double>?>(null)
    val myCurrentLocation: StateFlow<Pair<Double, Double>?> = _myCurrentLocation.asStateFlow()

    private val _myLocationAccuracyMeters = MutableStateFlow<Float?>(null)
    val myLocationAccuracyMeters: StateFlow<Float?> = _myLocationAccuracyMeters.asStateFlow()

    private val _liveLocalTrail = MutableStateFlow<List<LocationHistoryPoint>>(emptyList())

    private val _selectedMapDate = MutableStateFlow(DateTimeUtils.getTodayKey())
    val selectedMapDate: StateFlow<String> = _selectedMapDate.asStateFlow()

    private val _mapMultiDayShiftMode = MutableStateFlow(true)
    val mapMultiDayShiftMode: StateFlow<Boolean> = _mapMultiDayShiftMode.asStateFlow()

    fun setMapMultiDayShiftMode(enabled: Boolean) {
        _mapMultiDayShiftMode.value = enabled
    }

    fun selectMapDate(dateKey: String) {
        if (dateKey.isNotBlank()) {
            _selectedMapDate.value = dateKey
            _mapMultiDayShiftMode.value = false
        }
    }

    private fun mergeTrailWithLiveLocal(
        remote: List<LocationHistoryPoint>,
        local: List<LocationHistoryPoint>,
        dateKey: String,
        isMultiDayShift: Boolean
    ): List<LocationHistoryPoint> {
        if ((!isMultiDayShift && dateKey != DateTimeUtils.getTodayKey()) || local.isEmpty()) return remote
        val filteredLocal = if (isMultiDayShift) local else local.filter { it.dateKey == dateKey }
        val merged = (remote + filteredLocal)
            .distinctBy { "${it.officerId}_${it.timestamp / 2000L}_${(it.lat * 100_000).toLong()}_${(it.lng * 100_000).toLong()}" }
            .sortedBy { it.timestamp }
        return merged
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val remoteStationLocationHistory = combine(
        _appUser,
        _selectedMapDate,
        _mapMultiDayShiftMode
    ) { user, dateKey, isMultiDay ->
        Triple(user, dateKey, isMultiDay)
    }.flatMapLatest { (user, dateKey, isMultiDay) ->
        val stationCode = user?.oicStationCode
        if (user?.role == "OIC" && !stationCode.isNullOrBlank()) {
            val baseFlow = if (isMultiDay) {
                val fourteenDaysAgoMs = System.currentTimeMillis() - 14L * 24L * 60L * 60L * 1000L
                combine(
                    repository.observeStationLocationHistoryMultiDay(stationCode, fourteenDaysAgoMs),
                    stationDutyRecords
                ) { pts, duties ->
                    val dutiesByOfficer = duties.groupBy { it.officerId }
                    val nowMs = System.currentTimeMillis()
                    val windowStartByOfficer = dutiesByOfficer.mapValues { (_, recs) ->
                        GeoRouteUtils.resolveShiftWindowStartMs(recs, nowMs = nowMs)
                    }
                    pts.filter { pt ->
                        val minTs = windowStartByOfficer[pt.officerId] ?: (nowMs - 24L * 60L * 60L * 1000L)
                        pt.timestamp >= minTs
                    }
                }
            } else {
                repository.observeStationLocationHistory(stationCode, dateKey)
            }
            combine(baseFlow, subordinates) { pts, subs ->
                val hiddenIds = subs.filter { it.hiddenOnMap || it.hiddenFromStationLists }.map { it.uid }.toSet()
                if (hiddenIds.isEmpty()) pts else pts.filter { it.officerId !in hiddenIds }
            }.catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing station location history", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<LocationHistoryPoint>()) }
        }
    }

    val stationLocationHistory: StateFlow<List<LocationHistoryPoint>> = combine(
        remoteStationLocationHistory,
        _liveLocalTrail,
        _selectedMapDate,
        _mapMultiDayShiftMode
    ) { remote, local, dateKey, isMultiDay ->
        val user = _appUser.value
        val safeLocal = if (user?.role == "OIC" && (user.hiddenOnMap || user.pauseLocationLogging)) emptyList() else local
        mergeTrailWithLiveLocal(remote, safeLocal, dateKey, isMultiDay)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val remoteMyLocationHistory = combine(
        _appUser,
        _selectedMapDate,
        _mapMultiDayShiftMode
    ) { user, dateKey, isMultiDay ->
        Triple(user, dateKey, isMultiDay)
    }.flatMapLatest { (user, dateKey, isMultiDay) ->
        if (user != null && user.uid.isNotBlank()) {
            if (isMultiDay) {
                combine(
                    repository.observeOfficerLocationHistoryMultiDay(
                        user.uid,
                        System.currentTimeMillis() - 14L * 24L * 60L * 60L * 1000L
                    ),
                    repository.getAllDutyRecords(user.uid)
                ) { pts, myDuties ->
                    val shiftStart = GeoRouteUtils.resolveShiftWindowStartMs(myDuties)
                    pts.filter { it.timestamp >= shiftStart }
                }.catch { e ->
                    if (e is CancellationException && e.cause == null) throw e
                    Log.w("PoliceViewModel", "Error observing multi-day location history", e)
                    emit(emptyList())
                }
            } else {
                repository.observeOfficerLocationHistory(user.uid, dateKey).catch { e ->
                    if (e is CancellationException && e.cause == null) throw e
                    Log.w("PoliceViewModel", "Error observing own location history", e)
                    emit(emptyList())
                }
            }
        } else {
            flow { emit(emptyList<LocationHistoryPoint>()) }
        }
    }

    val myLocationHistory: StateFlow<List<LocationHistoryPoint>> = combine(
        remoteMyLocationHistory,
        _liveLocalTrail,
        _selectedMapDate,
        _mapMultiDayShiftMode
    ) { remote, local, dateKey, isMultiDay ->
        mergeTrailWithLiveLocal(remote, local, dateKey, isMultiDay)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val allActiveEmergencyAlerts: StateFlow<List<EmergencyAlert>> =
        _appUser.flatMapLatest { user ->
            if (user != null && user.uid.isNotBlank()) {
                repository.observeActiveEmergencyAlerts().catch { e ->
                    if (e is CancellationException && e.cause == null) throw e
                    emit(emptyList())
                }
            } else {
                flow { emit(emptyList<EmergencyAlert>()) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val nearbyEmergencyAlerts: StateFlow<List<EmergencyAlert>> = combine(
        allActiveEmergencyAlerts,
        _appUser,
        _myCurrentLocation
    ) { alerts, user, myLoc ->
        if (user == null || user.uid.isBlank() || user.status != "APPROVED") {
            emptyList()
        } else {
            val nowMs = System.currentTimeMillis()
            val myStation = user.oicStationCode?.trim()?.uppercase().orEmpty()
            alerts.filter { alert ->
                val ageMs = nowMs - (alert.createdAt?.toDate()?.time ?: alert.createdAtMs)
                if (ageMs > 24 * 60 * 60 * 1000L) return@filter false
                if (alert.senderUid == user.uid) return@filter true
                if (user.role == "OIC" && myStation.isNotBlank() && alert.oicStationCode == myStation) {
                    return@filter true
                }
                if (myLoc != null && (alert.lat != 0.0 || alert.lng != 0.0)) {
                    val distKm = GeoRouteUtils.distanceKm(myLoc.first, myLoc.second, alert.lat, alert.lng)
                    distKm <= alert.radiusKm || (myStation.isNotBlank() && alert.oicStationCode == myStation && alert.radiusKm >= 25.0)
                } else {
                    myStation.isNotBlank() && alert.oicStationCode == myStation
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val _activeEmergencyPopup = MutableStateFlow<EmergencyAlert?>(null)
    val activeEmergencyPopup: StateFlow<EmergencyAlert?> = _activeEmergencyPopup.asStateFlow()

    fun dismissEmergencyPopup() {
        _activeEmergencyPopup.value = null
    }

    private val _activeRouteState = MutableStateFlow<ActiveRouteState?>(null)
    val activeRouteState: StateFlow<ActiveRouteState?> = _activeRouteState.asStateFlow()

    private val _isRouteMapDialogOpen = MutableStateFlow(false)
    val isRouteMapDialogOpen: StateFlow<Boolean> = _isRouteMapDialogOpen.asStateFlow()

    fun openRouteMapDialog() {
        _isRouteMapDialogOpen.value = true
        refreshCurrentLocation(showFeedback = false)
    }

    fun closeRouteMapDialog() {
        _isRouteMapDialogOpen.value = false
    }

    fun clearMapRoute() {
        _activeRouteState.value = null
    }

    private var baselineEmergencyUid: String? = null
    private val alertedEmergencyIds = mutableSetOf<String>()
    private var lastBreadcrumbLat: Double = 0.0
    private var lastBreadcrumbLng: Double = 0.0
    private var lastBreadcrumbTimeMs: Long = 0L
    private var lastBreadcrumbHeartbeatMs: Long = 0L
    private var lastBreadcrumbDutyType: String = ""
    private var lastLocalTrailLat: Double = 0.0
    private var lastLocalTrailLng: Double = 0.0
    private var lastLocalTrailTimeMs: Long = 0L
    private var lastLocationFixTimeMs: Long = 0L
    private var pendingJumpLat: Double = 0.0
    private var pendingJumpLng: Double = 0.0
    private var pendingJumpTimeMs: Long = 0L
    private var lastChatPruneMs: Long = 0L

    // --- Team Duty QR Sessions (Strictly scoped per UID & verified against membership) ---
    private val _activeTeamDutyId = MutableStateFlow(
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }?.let { prefs.getString(teamDutyPrefKey(it), "") } ?: ""
    )
    val activeTeamDutyId: StateFlow<String> = _activeTeamDutyId.asStateFlow()
    private val handledEndedTeamSessionIds = mutableSetOf<String>()
    private var hydratedUid: String? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeTeamDutySession: StateFlow<TeamDutySession?> = combine(
        _activeTeamDutyId,
        activeOfficerUid
    ) { sid, uid -> Pair(sid, uid) }
        .flatMapLatest { (sid, uid) ->
            if (sid.isNotBlank() && uid.isNotBlank()) {
                combine(
                    repository.observeTeamDutySession(sid),
                    repository.observeMyTeamMembership(sid, uid)
                ) { session, myMember ->
                    when {
                        session == null -> null
                        session.status == "ENDED" -> session
                        session.leaderUid == uid -> session
                        myMember != null && myMember.status == "ACTIVE" -> session
                        else -> null
                    }
                }.catch { e ->
                    if (e is CancellationException && e.cause == null) throw e
                    Log.w("PoliceViewModel", "Error observing team duty session", e)
                    emit(null)
                }
            } else {
                flow { emit(null) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeTeamDutyMembers: StateFlow<List<TeamDutyMember>> = activeTeamDutySession.flatMapLatest { session ->
        if (session != null && session.status == "ACTIVE") {
            repository.observeTeamDutyMembers(session.sessionId).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing team duty members", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<TeamDutyMember>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeTeamTeammateUsers: StateFlow<List<AppUser>> = combine(
        activeTeamDutySession,
        activeTeamDutyMembers
    ) { session, members ->
        if (session != null && session.status == "ACTIVE") {
            members.filter { it.status == "ACTIVE" }.map { it.uid }.distinct()
        } else {
            emptyList()
        }
    }.flatMapLatest { uids ->
        if (uids.isEmpty()) {
            flow { emit(emptyList<AppUser>()) }
        } else {
            repository.observeTeamTeammatesUsers(uids).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                emit(emptyList())
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    // --- Real-time Notifications & FCM Sync ---
    private var lastFcmSyncKey: String? = null
    private var lastSubscribedStationTopic: String? = null
    private var baselineNotifUid: String? = null
    private val alertedNotificationIds = mutableSetOf<String>()

    private val _lastReadNotifMs = MutableStateFlow(
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }?.let { prefs.getLong(lastReadNotifPrefKey(it), 0L) } ?: 0L
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val notifications: StateFlow<List<AppNotification>> = _appUser.flatMapLatest { user ->
        if (user != null && user.uid.isNotBlank() && user.status == "APPROVED") {
            repository.observeNotifications(user.uid, user.oicStationCode).catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceViewModel", "Error observing notifications", e)
                emit(emptyList())
            }
        } else {
            flow { emit(emptyList<AppNotification>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val unreadNotificationCount: StateFlow<Int> = combine(
        notifications,
        _lastReadNotifMs,
        _appUser
    ) { list, lastReadMs, user ->
        val myUid = user?.uid ?: ""
        val baseline = max(lastReadMs, 0L)
        list.count { notif ->
            val time = notif.createdAt?.toDate()?.time ?: notif.createdAtMs
            notif.senderUid != myUid && time > baseline
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    fun markNotificationsAsRead() {
        val now = System.currentTimeMillis()
        _lastReadNotifMs.value = now
        val uid = activeOfficerUid.value
        if (uid.isNotBlank()) {
            prefs.edit().putLong(lastReadNotifPrefKey(uid), now).apply()
        }
    }

    private val _isNotificationsDialogOpen = MutableStateFlow(false)
    private val _pendingOpenNotificationsInbox = MutableStateFlow(false)
    val pendingOpenNotificationsInbox: StateFlow<Boolean> = _pendingOpenNotificationsInbox.asStateFlow()

    fun setNotificationsDialogOpen(open: Boolean) {
        _isNotificationsDialogOpen.value = open
        NotificationWatermarkStore.isNotificationsDialogOpen = open
        if (open) {
            markNotificationsAsRead()
        }
    }

    fun openNotificationsInboxFromNotification() {
        _pendingOpenNotificationsInbox.value = true
    }

    fun consumePendingNotificationsInbox() {
        _pendingOpenNotificationsInbox.value = false
    }

    // --- Foreground & Map UI Visibility Tracking ---
    private val _isAppInForeground = MutableStateFlow(true)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    private val _isMapUiVisible = MutableStateFlow(false)
    val isMapUiVisible: StateFlow<Boolean> = _isMapUiVisible.asStateFlow()

    private val _pendingOpenChatHub = MutableStateFlow(false)
    val pendingOpenChatHub: StateFlow<Boolean> = _pendingOpenChatHub.asStateFlow()

    private val _pendingOpenPrivateThreadId = MutableStateFlow<String?>(null)
    val pendingOpenPrivateThreadId: StateFlow<String?> = _pendingOpenPrivateThreadId.asStateFlow()

    fun setAppInForeground(inForeground: Boolean) {
        _isAppInForeground.value = inForeground
        NotificationWatermarkStore.isAppInForeground = inForeground
    }

    fun setMapUiVisible(visible: Boolean) {
        if (_isMapUiVisible.value == visible) return
        _isMapUiVisible.value = visible
        val user = _appUser.value ?: return
        if (user.status == "APPROVED") {
            if (visible && hasLocationPermission()) {
                startRealtimeLocationUpdates()
                refreshCurrentLocation(showFeedback = false)
            } else if (!visible && user.role == "OFFICER" && user.isOnDuty && BackgroundLocationService.isRunning.value) {
                stopRealtimeLocationUpdates()
            }
        }
    }

    fun openChatFromNotification(threadId: String? = null) {
        _pendingOpenChatHub.value = true
        if (!threadId.isNullOrBlank()) {
            _pendingOpenPrivateThreadId.value = threadId
            val user = _appUser.value
            val myUid = user?.uid ?: ""
            if (myUid.isNotBlank()) {
                val peerUid = threadId.split("__").firstOrNull { it.isNotBlank() && it != myUid }
                if (!peerUid.isNullOrBlank()) {
                    val peer = stationAllUsers.value.firstOrNull { it.uid == peerUid }
                    if (peer != null) {
                        openPrivateChat(peer)
                    }
                }
            }
        }
    }

    fun consumePendingChatHub() {
        _pendingOpenChatHub.value = false
        val pendingThread = _pendingOpenPrivateThreadId.value
        val myUid = _appUser.value?.uid ?: ""
        if (!pendingThread.isNullOrBlank() && myUid.isNotBlank() && _activePrivatePeer.value == null) {
            val peerUid = pendingThread.split("__").firstOrNull { it.isNotBlank() && it != myUid }
            val peer = if (!peerUid.isNullOrBlank()) stationAllUsers.value.firstOrNull { it.uid == peerUid } else null
            if (peer != null) {
                openPrivateChat(peer)
                _pendingOpenPrivateThreadId.value = null
            }
        }
    }

    fun updateOwnProfilePhoto(
        photoUri: Uri?,
        context: Context = getApplication(),
        onComplete: (Boolean) -> Unit = {}
    ) {
        val current = _appUser.value
        val uid = auth.currentUser?.uid ?: current?.uid
        if (uid.isNullOrBlank()) {
            onComplete(false)
            return
        }
        viewModelScope.launch {
            val encoded = if (photoUri != null) {
                withContext(Dispatchers.IO) {
                    ProfilePhotoUtils.decodeUriToCompressedBase64(context, photoUri)
                } ?: run {
                    _userMessage.emit("තෝරාගත් ඡායාරූපය සැකසීමට නොහැකි විය.")
                    onComplete(false)
                    return@launch
                }
            } else {
                ""
            }
            val result = repository.updateProfilePhoto(uid, encoded)
            if (result.isSuccess) {
                if (current != null) {
                    val updated = current.copy(profilePhotoBase64 = encoded)
                    _appUser.value = updated
                    cacheAppUser(updated)
                }
                _userMessage.emit(
                    if (encoded.isNotBlank()) "පැතිකඩ ඡායාරූපය සාර්ථකව යාවත්කාලීන විය!"
                    else "පැතිකඩ ඡායාරූපය ඉවත් කරන ලදී."
                )
                onComplete(true)
            } else {
                _userMessage.emit("පැතිකඩ ඡායාරූපය යාවත්කාලීන කිරීම අසාර්ථක විය.")
                onComplete(false)
            }
        }
    }

    // --- Real-time Station Chat Room & Private 1-to-1 Chats ---
    private var baselineChatUid: String? = null
    private val playedChatMessageIds = mutableSetOf<String>()
    private var baselinePrivateUid: String? = null
    private val notifiedPrivateThreadWatermarks = mutableMapOf<String, Long>()
    private val _isChatDialogOpen = MutableStateFlow(false)
    private val _readChatMessageKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _lastReadChatMs = MutableStateFlow(
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }?.let { prefs.getLong(lastReadChatPrefKey(it), 0L) } ?: 0L
    )
    private val _privateReadRefreshTick = MutableStateFlow(0L)

    private val _stationChatError = MutableStateFlow<String?>(null)
    val stationChatError: StateFlow<String?> = _stationChatError.asStateFlow()

    private val _chatUploadProgress = MutableStateFlow<Float?>(null)
    val chatUploadProgress: StateFlow<Float?> = _chatUploadProgress.asStateFlow()

    private val _activePrivatePeer = MutableStateFlow<AppUser?>(null)
    val activePrivatePeer: StateFlow<AppUser?> = _activePrivatePeer.asStateFlow()

    val activePrivateThreadId: StateFlow<String?> = combine(_appUser, _activePrivatePeer) { me, peer ->
        if (me != null && peer != null && me.uid.isNotBlank() && peer.uid.isNotBlank()) {
            PrivateChatMessage.buildThreadId(me.uid, peer.uid)
        } else {
            null
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationChatMessages: StateFlow<List<StationChatMessage>> = _appUser.flatMapLatest { user ->
        val stationCode = user?.oicStationCode
        if (user != null && user.uid.isNotBlank() && user.status == "APPROVED" && !stationCode.isNullOrBlank()) {
            repository.observeStationChatMessages(stationCode)
                .onEach { _stationChatError.value = null }
                .catch { e ->
                    val firestoreErr = generateSequence<Throwable>(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (e is CancellationException && firestoreErr == null) throw e
                    Log.w("PoliceViewModel", "Error observing station chat", e)
                    _stationChatError.value = if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        "සංවාද පණිවිඩ කියවීමට අවසර නොමැත (Permission Denied)."
                    } else {
                        "සංවාද පණිවිඩ ලබාගැනීමේ දෝෂයකි: ${firestoreErr?.localizedMessage ?: e.localizedMessage ?: "නැවත උත්සාහ කරන්න"}"
                    }
                    emit(emptyList())
                }
        } else {
            _stationChatError.value = null
            flow { emit(emptyList<StationChatMessage>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val privateThreads: StateFlow<List<PrivateChatThread>> = _appUser.flatMapLatest { user ->
        if (user != null && user.uid.isNotBlank() && user.status == "APPROVED") {
            repository.observePrivateThreads(user.uid)
        } else {
            flow { emit(emptyList<PrivateChatThread>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activePrivateMessages: StateFlow<List<PrivateChatMessage>> = combine(
        _appUser,
        activePrivateThreadId
    ) { user, threadId -> Pair(user, threadId) }
        .flatMapLatest { (user, threadId) ->
            if (user != null && user.uid.isNotBlank() && !threadId.isNullOrBlank()) {
                repository.observePrivateMessages(threadId, user.uid)
            } else {
                flow { emit(emptyList<PrivateChatMessage>()) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val privateThreadSummaries: StateFlow<List<PrivateChatThreadSummary>> = combine(
        _appUser,
        stationAllUsers,
        privateThreads,
        _privateReadRefreshTick
    ) { me, users, threads, _ ->
        val myUid = me?.uid ?: ""
        if (myUid.isBlank()) return@combine emptyList()
        val threadById = threads.associateBy { it.threadId.ifBlank { it.id } }
        users.filter { it.uid.isNotBlank() && it.uid != myUid && !it.hiddenFromStationLists }
            .map { peer ->
                val tid = PrivateChatMessage.buildThreadId(myUid, peer.uid)
                val thread = threadById[tid]
                val lastRead = prefs.getLong(lastReadPrivatePrefKey(myUid, tid), 0L)
                val unread = if (thread != null &&
                    thread.lastSenderUid != myUid &&
                    thread.lastMessageAtMs > lastRead
                ) 1 else 0
                PrivateChatThreadSummary(
                    peer = peer,
                    threadId = tid,
                    lastMessage = thread?.lastMessage.orEmpty(),
                    lastMessageAtMs = thread?.lastMessageAtMs ?: 0L,
                    unreadCount = unread
                )
            }
            .sortedWith(
                compareByDescending<PrivateChatThreadSummary> { it.unreadCount }
                    .thenByDescending { it.lastMessageAtMs }
                    .thenBy { it.peer.displayName.lowercase() }
            )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val unreadChatCount: StateFlow<Int> = combine(
        stationChatMessages,
        _lastReadChatMs,
        _appUser,
        _isChatDialogOpen,
        _readChatMessageKeys
    ) { messages, lastReadMs, user, isOpen, readKeys ->
        if (isOpen && _activePrivatePeer.value == null) return@combine 0
        val myUid = user?.uid ?: ""
        val baseline = max(lastReadMs, 0L)
        messages.count { msg ->
            val time = msg.effectiveTimestampMs()
            msg.senderUid != myUid && msg.uniqueKey() !in readKeys && time > baseline
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val totalUnreadPrivateCount: StateFlow<Int> = privateThreadSummaries.map { list ->
        list.sumOf { it.unreadCount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val totalUnreadChatCount: StateFlow<Int> = combine(
        unreadChatCount,
        totalUnreadPrivateCount
    ) { groupCount, privCount ->
        groupCount + privCount
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    fun setChatDialogOpen(open: Boolean) {
        _isChatDialogOpen.value = open
        NotificationWatermarkStore.isChatDialogOpen = open
        if (_activePrivatePeer.value == null) {
            NotificationWatermarkStore.activePrivatePeerUid = null
            markChatAsRead()
        } else if (!open) {
            _activePrivatePeer.value = null
            NotificationWatermarkStore.activePrivatePeerUid = null
        }
        if (open) {
            triggerExpiredChatCleanup(force = false)
        }
    }

    fun openPrivateChat(peer: AppUser) {
        _activePrivatePeer.value = peer
        NotificationWatermarkStore.activePrivatePeerUid = peer.uid
        val me = _appUser.value ?: return
        val tid = PrivateChatMessage.buildThreadId(me.uid, peer.uid)
        markPrivateThreadRead(tid)
    }

    fun closePrivateChat() {
        _activePrivatePeer.value = null
        NotificationWatermarkStore.activePrivatePeerUid = null
        markChatAsRead()
    }

    fun markPrivateThreadRead(threadId: String, latestMsgTs: Long = System.currentTimeMillis()) {
        val myUid = _appUser.value?.uid ?: activeOfficerUid.value
        if (myUid.isBlank() || threadId.isBlank()) return
        val watermark = maxOf(System.currentTimeMillis(), latestMsgTs)
        prefs.edit().putLong(lastReadPrivatePrefKey(myUid, threadId), watermark).apply()
        _privateReadRefreshTick.value = System.currentTimeMillis()
    }

    fun markChatAsRead() {
        val currentMsgs = stationChatMessages.value
        val maxMsgTs = currentMsgs.maxOfOrNull { it.effectiveTimestampMs() } ?: 0L
        val readWatermark = maxOf(System.currentTimeMillis(), maxMsgTs)
        _lastReadChatMs.value = readWatermark
        if (currentMsgs.isNotEmpty()) {
            _readChatMessageKeys.value = _readChatMessageKeys.value + currentMsgs.map { it.uniqueKey() }
        }
        val uid = activeOfficerUid.value.ifBlank { auth.currentUser?.uid ?: "" }
        if (uid.isNotBlank()) {
            prefs.edit().putLong(lastReadChatPrefKey(uid), readWatermark).commit()
        }
    }

    fun triggerExpiredChatCleanup(force: Boolean = false) {
        val user = _appUser.value ?: return
        val station = user.oicStationCode?.trim().orEmpty()
        if (station.isBlank() || user.status != "APPROVED") return
        val now = System.currentTimeMillis()
        if (!force && (now - lastChatPruneMs) < 10 * 60_000L) return
        lastChatPruneMs = now
        viewModelScope.launch(Dispatchers.IO) {
            repository.pruneExpiredStationChatData(getApplication(), station)
            repository.pruneExpiredPrivateChats(getApplication(), user.uid)
        }
    }

    fun getCachedChatAttachmentFile(message: StationChatMessage): File? {
        return repository.getCachedChatAttachmentFile(getApplication(), message)
    }

    suspend fun resolveChatAttachmentFile(message: StationChatMessage): Result<File> {
        return repository.downloadChatAttachmentToCache(getApplication(), message)
    }

    suspend fun resolvePrivateAttachmentFile(message: PrivateChatMessage): Result<File> {
        return repository.downloadPrivateAttachmentToCache(getApplication(), message)
    }

    // --- Real-Time Warrants & Important Notices Board (වරෙන්තු සහ වැදගත් දැන්වීම්) ---
    private var baselineBulletinUid: String? = null
    private val notifiedBulletinIds = mutableSetOf<String>()
    private val _isBulletinDialogOpen = MutableStateFlow(false)
    private val _pendingOpenBulletinBoard = MutableStateFlow(false)
    val pendingOpenBulletinBoard: StateFlow<Boolean> = _pendingOpenBulletinBoard.asStateFlow()
    private val _lastReadBulletinMs = MutableStateFlow(
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }?.let { prefs.getLong(lastReadBulletinPrefKey(it), 0L) } ?: 0L
    )
    private val _bulletinUploadProgress = MutableStateFlow<Float?>(null)
    val bulletinUploadProgress: StateFlow<Float?> = _bulletinUploadProgress.asStateFlow()
    private val _stationBulletinError = MutableStateFlow<String?>(null)
    val stationBulletinError: StateFlow<String?> = _stationBulletinError.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationBulletins: StateFlow<List<StationBulletin>> = _appUser.flatMapLatest { user ->
        val stationCode = user?.oicStationCode
        if (user != null && user.uid.isNotBlank() && user.status == "APPROVED" && !stationCode.isNullOrBlank()) {
            repository.observeStationBulletins(stationCode)
                .onEach { _stationBulletinError.value = null }
                .catch { e ->
                    val firestoreErr = generateSequence<Throwable>(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (e is CancellationException && firestoreErr == null) throw e
                    Log.w("PoliceViewModel", "Error observing station bulletins", e)
                    _stationBulletinError.value = if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        "වරෙන්තු / දැන්වීම් කියවීමට අවසර නොමැත (Permission Denied)."
                    } else {
                        "වරෙන්තු / දැන්වීම් ලබාගැනීමේ දෝෂයකි."
                    }
                    emit(emptyList())
                }
        } else {
            _stationBulletinError.value = null
            flow { emit(emptyList<StationBulletin>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val unreadBulletinCount: StateFlow<Int> = combine(
        stationBulletins,
        _lastReadBulletinMs,
        _appUser,
        _isBulletinDialogOpen
    ) { list, lastRead, user, isOpen ->
        if (isOpen) return@combine 0
        val myUid = user?.uid.orEmpty()
        list.count { item ->
            item.senderUid != myUid && item.effectiveTimestampMs() > lastRead
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    fun openBulletinBoardFromNotification() {
        _pendingOpenBulletinBoard.value = true
    }

    fun consumePendingBulletinBoard() {
        _pendingOpenBulletinBoard.value = false
    }

    fun setBulletinDialogOpen(open: Boolean) {
        _isBulletinDialogOpen.value = open
        NotificationWatermarkStore.isBulletinDialogOpen = open
        if (open) {
            markBulletinsAsRead()
        }
    }

    fun markBulletinsAsRead() {
        val list = stationBulletins.value
        val maxTs = list.maxOfOrNull { it.effectiveTimestampMs() } ?: 0L
        val watermark = maxOf(System.currentTimeMillis(), maxTs)
        _lastReadBulletinMs.value = watermark
        val uid = activeOfficerUid.value.ifBlank { auth.currentUser?.uid ?: "" }
        if (uid.isNotBlank()) {
            prefs.edit().putLong(lastReadBulletinPrefKey(uid), watermark).apply()
        }
    }

    fun publishStationBulletin(
        category: String,
        title: String,
        referenceNumber: String,
        description: String,
        isUrgent: Boolean,
        attachmentUri: Uri? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null || user.uid.isBlank()) {
            onError("ප්‍රකාශයට පත් කිරීමට කරුණාකර ගිණුමට පුරනය වන්න.")
            return
        }
        val stationCode = user.oicStationCode?.trim().orEmpty()
        if (stationCode.isBlank()) {
            onError("ඔබගේ පොලිස් ස්ථාන කේතය හමු නොවීය.")
            return
        }
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            onError("කරුණාකර වරෙන්තු / දැන්වීම් මාතෘකාව ඇතුළත් කරන්න.")
            return
        }

        viewModelScope.launch {
            try {
                var prepared: PreparedAttachment? = null
                if (attachmentUri != null) {
                    _bulletinUploadProgress.value = 0.04f
                    prepared = prepareAttachmentBytes(attachmentUri)
                }
                val bulletin = StationBulletin(
                    oicStationCode = stationCode,
                    category = category,
                    title = cleanTitle,
                    referenceNumber = referenceNumber.trim(),
                    description = description.trim(),
                    priority = if (isUrgent) "URGENT" else "NORMAL",
                    warrantStatus = if (category == StationBulletin.CATEGORY_WARRANT) "ACTIVE" else "INFO",
                    attachmentType = prepared?.inferredType ?: "NONE",
                    attachmentName = prepared?.fileName ?: "",
                    attachmentMimeType = prepared?.mimeType ?: "",
                    attachmentSizeBytes = prepared?.bytes?.size?.toLong() ?: 0L,
                    senderUid = user.uid,
                    senderName = user.displayName.ifBlank { user.email },
                    senderRole = user.role,
                    senderRank = user.rank,
                    senderBadge = user.badgeNumber,
                    senderPhotoBase64 = user.profilePhotoBase64
                )
                val res = repository.publishStationBulletin(
                    bulletin = bulletin,
                    fileBytes = prepared?.bytes,
                    onProgress = { _bulletinUploadProgress.value = it }
                )
                _bulletinUploadProgress.value = null
                if (res.isSuccess) {
                    _stationBulletinError.value = null
                    markBulletinsAsRead()
                    onSuccess()
                } else {
                    onError(resolveChatSendError(res.exceptionOrNull()))
                }
            } catch (e: CancellationException) {
                _bulletinUploadProgress.value = null
                throw e
            } catch (e: Exception) {
                _bulletinUploadProgress.value = null
                onError(resolveChatSendError(e))
            }
        }
    }

    fun toggleBulletinWarrantStatus(bulletin: StationBulletin) {
        if (bulletin.id.isBlank() || bulletin.category != StationBulletin.CATEGORY_WARRANT) return
        val nextStatus = if (bulletin.warrantStatus == "EXECUTED") "ACTIVE" else "EXECUTED"
        viewModelScope.launch {
            val res = repository.updateBulletinWarrantStatus(bulletin.id, nextStatus)
            if (res.isSuccess) {
                val msg = if (nextStatus == "EXECUTED") {
                    "වරෙන්තුව ක්‍රියාත්මක කළ ලෙස සටහන් විය!"
                } else {
                    "වරෙන්තුව නැවත ක්‍රියාත්මක (Active) තත්ත්වයට පත් විය."
                }
                _userMessage.emit(msg)
            } else {
                _userMessage.emit(resolveChatSendError(res.exceptionOrNull()))
            }
        }
    }

    fun deleteStationBulletin(bulletin: StationBulletin) {
        if (bulletin.id.isBlank()) return
        viewModelScope.launch {
            val res = repository.deleteStationBulletin(bulletin)
            if (res.isSuccess) {
                _userMessage.emit("දැන්වීම / වරෙන්තුව ඉවත් කරන ලදී.")
            } else {
                _userMessage.emit(resolveChatSendError(res.exceptionOrNull()))
            }
        }
    }

    fun getCachedBulletinAttachmentFile(bulletin: StationBulletin): File? {
        return repository.getCachedBulletinAttachmentFile(getApplication(), bulletin)
    }

    suspend fun resolveBulletinAttachmentFile(bulletin: StationBulletin): Result<File> {
        return repository.downloadBulletinAttachmentToCache(getApplication(), bulletin)
    }

    fun sendStationChatMessage(
        messageText: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null || user.uid.isBlank()) {
            onError("පණිවිඩ යැවීමට කරුණාකර ගිණුමට පුරනය වන්න.")
            return
        }
        val stationCode = user.oicStationCode?.trim().orEmpty()
        if (stationCode.isBlank()) {
            onError("ඔබගේ පොලිස් ස්ථාන කේතය (Station Code) හමු නොවීය.")
            return
        }
        val cleanMessage = messageText.trim()
        if (cleanMessage.isBlank()) {
            onError("කරුණාකර පණිවිඩයක් ඇතුළත් කරන්න.")
            return
        }
        viewModelScope.launch {
            val chatMsg = StationChatMessage(
                oicStationCode = stationCode,
                senderUid = user.uid,
                senderName = user.displayName.ifBlank { user.email },
                senderRole = user.role,
                senderRank = user.rank,
                senderBadge = user.badgeNumber,
                senderPhotoBase64 = user.profilePhotoBase64,
                message = cleanMessage,
                messageType = "TEXT"
            )
            val result = repository.sendStationChatMessage(chatMsg)
            if (result.isSuccess) {
                _stationChatError.value = null
                markChatAsRead()
                onSuccess()
            } else {
                val errMsg = resolveChatSendError(result.exceptionOrNull())
                _userMessage.emit(errMsg)
                onError(errMsg)
            }
        }
    }

    fun sendStationChatVoiceNote(
        voiceFile: File,
        durationMs: Long,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null || user.uid.isBlank()) {
            onError("පණිවිඩ යැවීමට කරුණාකර ගිණුමට පුරනය වන්න.")
            return
        }
        val stationCode = user.oicStationCode?.trim().orEmpty()
        if (stationCode.isBlank()) {
            onError("ඔබගේ පොලිස් ස්ථාන කේතය හමු නොවීය.")
            return
        }
        viewModelScope.launch {
            try {
                _chatUploadProgress.value = 0.05f
                val bytes = withContext(Dispatchers.IO) { voiceFile.readBytes() }
                if (!ChatAttachmentUtils.isWithinSizeLimit(bytes.size.toLong())) {
                    _chatUploadProgress.value = null
                    onError("හඬ පණිවිඩය 10 MB ට වඩා අඩු විය යුතුය.")
                    return@launch
                }
                val chatMsg = StationChatMessage(
                    oicStationCode = stationCode,
                    senderUid = user.uid,
                    senderName = user.displayName.ifBlank { user.email },
                    senderRole = user.role,
                    senderRank = user.rank,
                    senderBadge = user.badgeNumber,
                    senderPhotoBase64 = user.profilePhotoBase64,
                    message = "🎤 හඬ පණිවිඩය (${ChatAttachmentUtils.formatDuration(durationMs)})",
                    messageType = "AUDIO",
                    attachmentName = voiceFile.name.ifBlank { "voice_${System.currentTimeMillis()}.m4a" },
                    attachmentMimeType = "audio/mp4",
                    attachmentSizeBytes = bytes.size.toLong(),
                    attachmentDurationMs = durationMs
                )
                val result = repository.sendStationChatWithAttachment(
                    chatMessage = chatMsg,
                    fileBytes = bytes,
                    onProgress = { _chatUploadProgress.value = it }
                )
                _chatUploadProgress.value = null
                voiceFile.delete()
                if (result.isSuccess) {
                    _stationChatError.value = null
                    markChatAsRead()
                    onSuccess()
                } else {
                    onError(resolveChatSendError(result.exceptionOrNull()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _chatUploadProgress.value = null
                onError(resolveChatSendError(e))
            }
        }
    }

    fun sendStationChatAttachmentUri(
        uri: Uri,
        captionText: String = "",
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null || user.uid.isBlank()) {
            onError("පණිවිඩ යැවීමට කරුණාකර ගිණුමට පුරනය වන්න.")
            return
        }
        val stationCode = user.oicStationCode?.trim().orEmpty()
        if (stationCode.isBlank()) {
            onError("ඔබගේ පොලිස් ස්ථාන කේතය හමු නොවීය.")
            return
        }

        viewModelScope.launch {
            try {
                _chatUploadProgress.value = 0.03f
                val prepared = prepareAttachmentBytes(uri)
                val chatMsg = StationChatMessage(
                    oicStationCode = stationCode,
                    senderUid = user.uid,
                    senderName = user.displayName.ifBlank { user.email },
                    senderRole = user.role,
                    senderRank = user.rank,
                    senderBadge = user.badgeNumber,
                    senderPhotoBase64 = user.profilePhotoBase64,
                    message = captionText.trim(),
                    messageType = prepared.inferredType,
                    attachmentName = prepared.fileName,
                    attachmentMimeType = prepared.mimeType,
                    attachmentSizeBytes = prepared.bytes.size.toLong()
                )
                val result = repository.sendStationChatWithAttachment(
                    chatMessage = chatMsg,
                    fileBytes = prepared.bytes,
                    onProgress = { _chatUploadProgress.value = it }
                )
                _chatUploadProgress.value = null
                if (result.isSuccess) {
                    _stationChatError.value = null
                    markChatAsRead()
                    onSuccess()
                } else {
                    onError(resolveChatSendError(result.exceptionOrNull()))
                }
            } catch (e: CancellationException) {
                _chatUploadProgress.value = null
                throw e
            } catch (e: Exception) {
                _chatUploadProgress.value = null
                onError(resolveChatSendError(e))
            }
        }
    }

    fun sendPrivateTextMessage(
        peer: AppUser,
        messageText: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null || user.uid.isBlank() || peer.uid.isBlank()) {
            onError("පණිවිඩ යැවීමට ගිණුමට පුරනය වී සිටිය යුතුය.")
            return
        }
        val stationCode = user.oicStationCode?.trim().orEmpty()
        val cleanText = messageText.trim()
        if (cleanText.isBlank()) {
            onError("කරුණාකර පණිවිඩයක් ඇතුළත් කරන්න.")
            return
        }
        viewModelScope.launch {
            val threadId = PrivateChatMessage.buildThreadId(user.uid, peer.uid)
            val msg = PrivateChatMessage(
                threadId = threadId,
                participants = listOf(user.uid, peer.uid).sorted(),
                oicStationCode = stationCode,
                senderUid = user.uid,
                senderName = user.displayName.ifBlank { user.email },
                senderRole = user.role,
                senderRank = user.rank,
                senderBadge = user.badgeNumber,
                senderPhotoBase64 = user.profilePhotoBase64,
                recipientUid = peer.uid,
                message = cleanText,
                messageType = "TEXT"
            )
            val result = repository.sendPrivateTextMessage(msg)
            if (result.isSuccess) {
                markPrivateThreadRead(threadId)
                onSuccess()
            } else {
                val errMsg = resolveChatSendError(result.exceptionOrNull())
                _userMessage.emit(errMsg)
                onError(errMsg)
            }
        }
    }

    fun sendPrivateVoiceNote(
        peer: AppUser,
        voiceFile: File,
        durationMs: Long,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null || user.uid.isBlank() || peer.uid.isBlank()) {
            onError("පණිවිඩ යැවීමට ගිණුමට පුරනය වී සිටිය යුතුය.")
            return
        }
        val stationCode = user.oicStationCode?.trim().orEmpty()
        viewModelScope.launch {
            try {
                _chatUploadProgress.value = 0.05f
                val bytes = withContext(Dispatchers.IO) { voiceFile.readBytes() }
                if (!ChatAttachmentUtils.isWithinSizeLimit(bytes.size.toLong())) {
                    _chatUploadProgress.value = null
                    onError("හඬ පණිවිඩය 10 MB ට වඩා අඩු විය යුතුය.")
                    return@launch
                }
                val threadId = PrivateChatMessage.buildThreadId(user.uid, peer.uid)
                val msg = PrivateChatMessage(
                    threadId = threadId,
                    participants = listOf(user.uid, peer.uid).sorted(),
                    oicStationCode = stationCode,
                    senderUid = user.uid,
                    senderName = user.displayName.ifBlank { user.email },
                    senderRole = user.role,
                    senderRank = user.rank,
                    senderBadge = user.badgeNumber,
                    senderPhotoBase64 = user.profilePhotoBase64,
                    recipientUid = peer.uid,
                    message = "🎤 හඬ පණිවිඩය (${ChatAttachmentUtils.formatDuration(durationMs)})",
                    messageType = "AUDIO",
                    attachmentName = voiceFile.name.ifBlank { "voice_${System.currentTimeMillis()}.m4a" },
                    attachmentMimeType = "audio/mp4",
                    attachmentSizeBytes = bytes.size.toLong(),
                    attachmentDurationMs = durationMs
                )
                val res = repository.sendPrivateWithAttachment(
                    msg = msg,
                    fileBytes = bytes,
                    onProgress = { _chatUploadProgress.value = it }
                )
                _chatUploadProgress.value = null
                voiceFile.delete()
                if (res.isSuccess) {
                    markPrivateThreadRead(threadId)
                    onSuccess()
                } else {
                    onError(resolveChatSendError(res.exceptionOrNull()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _chatUploadProgress.value = null
                onError(resolveChatSendError(e))
            }
        }
    }

    fun sendPrivateAttachmentUri(
        peer: AppUser,
        uri: Uri,
        captionText: String = "",
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null || user.uid.isBlank() || peer.uid.isBlank()) {
            onError("පණිවිඩ යැවීමට ගිණුමට පුරනය වී සිටිය යුතුය.")
            return
        }
        val stationCode = user.oicStationCode?.trim().orEmpty()
        viewModelScope.launch {
            try {
                _chatUploadProgress.value = 0.03f
                val prepared = prepareAttachmentBytes(uri)
                val threadId = PrivateChatMessage.buildThreadId(user.uid, peer.uid)
                val msg = PrivateChatMessage(
                    threadId = threadId,
                    participants = listOf(user.uid, peer.uid).sorted(),
                    oicStationCode = stationCode,
                    senderUid = user.uid,
                    senderName = user.displayName.ifBlank { user.email },
                    senderRole = user.role,
                    senderRank = user.rank,
                    senderBadge = user.badgeNumber,
                    senderPhotoBase64 = user.profilePhotoBase64,
                    recipientUid = peer.uid,
                    message = captionText.trim(),
                    messageType = prepared.inferredType,
                    attachmentName = prepared.fileName,
                    attachmentMimeType = prepared.mimeType,
                    attachmentSizeBytes = prepared.bytes.size.toLong()
                )
                val res = repository.sendPrivateWithAttachment(
                    msg = msg,
                    fileBytes = prepared.bytes,
                    onProgress = { _chatUploadProgress.value = it }
                )
                _chatUploadProgress.value = null
                if (res.isSuccess) {
                    markPrivateThreadRead(threadId)
                    onSuccess()
                } else {
                    onError(resolveChatSendError(res.exceptionOrNull()))
                }
            } catch (e: CancellationException) {
                _chatUploadProgress.value = null
                throw e
            } catch (e: Exception) {
                _chatUploadProgress.value = null
                onError(resolveChatSendError(e))
            }
        }
    }

    private data class PreparedAttachment(
        val bytes: ByteArray,
        val fileName: String,
        val mimeType: String,
        val inferredType: String
    )

    private suspend fun prepareAttachmentBytes(uri: Uri): PreparedAttachment {
        val appCtx = getApplication<Application>()
        val resolver = appCtx.contentResolver
        val rawMime = resolver.getType(uri).orEmpty()
        var fileName = ""
        var reportedSize = -1L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) fileName = cursor.getString(nameIdx).orEmpty()
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
            }
        }
        if (fileName.isBlank()) {
            fileName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
                ?: "file_${System.currentTimeMillis()}"
        }
        val inferredType = ChatAttachmentUtils.inferMessageType(rawMime, fileName)
        if (reportedSize > ChatAttachmentUtils.MAX_ATTACHMENT_BYTES && inferredType != "IMAGE") {
            throw IllegalArgumentException("ගොනුව 10 MB ට වඩා අඩු විය යුතුය (${ChatAttachmentUtils.formatFileSize(reportedSize)}).")
        }
        val rawBytes = withContext(Dispatchers.IO) {
            if (inferredType == "IMAGE" && (reportedSize > 3_500_000L || reportedSize <= 0L)) {
                val inputBytes = resolver.openInputStream(uri)?.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > 25L * 1024L * 1024L) {
                            throw IllegalArgumentException("ඡායාරූපය ඉතා විශාලයි (> 25 MB).")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: throw IllegalStateException("ඡායාරූපය කියවිය නොහැක.")
                if (inputBytes.size <= 3_500_000) {
                    inputBytes
                } else {
                    ImageCompressor.compressImageToTargetMaxBytes(
                        context = appCtx,
                        uri = uri,
                        maxBytes = ChatAttachmentUtils.MAX_ATTACHMENT_BYTES.toInt()
                    ) ?: inputBytes
                }
            } else {
                resolver.openInputStream(uri)?.use { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > ChatAttachmentUtils.MAX_ATTACHMENT_BYTES) {
                            throw IllegalArgumentException("ගොනුව 10 MB ට වඩා අඩු විය යුතුය.")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: throw IllegalStateException("තෝරාගත් ගොනුව කියවීමට නොහැක.")
            }
        }
        if (!ChatAttachmentUtils.isWithinSizeLimit(rawBytes.size.toLong())) {
            throw IllegalArgumentException("ගොනුව 10 MB ට වඩා අඩු විය යුතුය (${ChatAttachmentUtils.formatFileSize(rawBytes.size.toLong())}).")
        }
        val finalMime = rawMime.ifBlank {
            when (inferredType) {
                "PDF" -> "application/pdf"
                "IMAGE" -> "image/jpeg"
                "AUDIO" -> "audio/mp4"
                else -> "application/octet-stream"
            }
        }
        return PreparedAttachment(
            bytes = rawBytes,
            fileName = fileName,
            mimeType = finalMime,
            inferredType = inferredType
        )
    }

    // --- Station Group & Private Voice / Video Calls ---
    private val callMediaEngine = CallMediaEngine(application, viewModelScope)
    private val _activeCallId = MutableStateFlow<String?>(null)
    private val _declinedCallIds = MutableStateFlow<Set<String>>(emptySet())
    private val notifiedCallIds = mutableSetOf<String>()
    private val _isCallMuted = MutableStateFlow(false)
    val isCallMuted: StateFlow<Boolean> = _isCallMuted.asStateFlow()
    private val _isCallSpeakerOn = MutableStateFlow(true)
    val isCallSpeakerOn: StateFlow<Boolean> = _isCallSpeakerOn.asStateFlow()
    private val _isCallCameraOn = MutableStateFlow(false)
    val isCallCameraOn: StateFlow<Boolean> = _isCallCameraOn.asStateFlow()
    private val _callUseFrontCamera = MutableStateFlow(true)
    val callUseFrontCamera: StateFlow<Boolean> = _callUseFrontCamera.asStateFlow()

    val callAudioLevel: StateFlow<Float> = callMediaEngine.audioLevel
    val callSampleRateHz: StateFlow<Int> = callMediaEngine.activeSampleRateHz
    val callSpeakingUids: StateFlow<Set<String>> = callMediaEngine.speakingUids

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationCalls: StateFlow<List<StationCallSession>> = _appUser.flatMapLatest { user ->
        val stationCode = user?.oicStationCode
        if (user != null && user.uid.isNotBlank() && user.status == "APPROVED" && !stationCode.isNullOrBlank()) {
            repository.observeStationCalls(stationCode)
        } else {
            flow { emit(emptyList<StationCallSession>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeCallSession: StateFlow<StationCallSession?> = combine(
        _activeCallId,
        stationCalls
    ) { activeId, calls ->
        if (activeId.isNullOrBlank()) null
        else calls.firstOrNull { it.callId == activeId || it.id == activeId }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val incomingRingingCall: StateFlow<StationCallSession?> = combine(
        _appUser,
        _activeCallId,
        stationCalls,
        _declinedCallIds
    ) { user, activeId, calls, declined ->
        if (user == null || user.uid.isBlank() || !activeId.isNullOrBlank()) return@combine null
        calls.firstOrNull { call ->
            val cleanId = call.callId.ifBlank { call.id }
            val involved = call.callScope == "GROUP" || user.uid in call.participantUids || call.targetUid == user.uid
            call.status in listOf("RINGING", "ACTIVE") &&
                involved &&
                call.initiatorUid != user.uid &&
                user.uid !in call.activeMemberUids &&
                cleanId !in declined
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeCallParticipants: StateFlow<List<StationCallParticipant>> = activeCallSession.flatMapLatest { call ->
        if (call != null && call.callId.isNotBlank() && call.oicStationCode.isNotBlank()) {
            repository.observeCallParticipants(call.callId, call.oicStationCode)
        } else {
            flow { emit(emptyList<StationCallParticipant>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeCallVideoFrames: StateFlow<Map<String, Bitmap>> = combine(
        activeCallSession,
        _appUser
    ) { call, user -> Pair(call, user?.uid.orEmpty()) }
        .flatMapLatest { (call, myUid) ->
            if (call != null && call.callId.isNotBlank() && call.oicStationCode.isNotBlank()) {
                repository.observeCallVideoSlots(call.callId, call.oicStationCode).map { frames ->
                    withContext(Dispatchers.Default) {
                        val map: MutableMap<String, Bitmap> = LinkedHashMap()
                        for (frame in frames) {
                            if (frame.uid == myUid || frame.jpegBase64.isBlank()) continue
                            try {
                                val bytes = Base64.decode(frame.jpegBase64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bmp ->
                                    map[frame.uid] = bmp
                                }
                            } catch (_: Exception) {
                            }
                        }
                        map as Map<String, Bitmap>
                    }
                }
            } else {
                flow<Map<String, Bitmap>> { emit(emptyMap()) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    fun startGroupCall(callType: String) {
        val me = _appUser.value ?: return
        val members = stationAllUsers.value.filter { it.uid.isNotBlank() && !it.hiddenFromStationLists }
        viewModelScope.launch {
            val res = repository.startStationCall(
                initiator = me,
                stationUsers = members,
                callScope = "GROUP",
                callType = callType
            )
            if (res.isSuccess) {
                val session = res.getOrThrow()
                enterActiveCallSession(session, isVideo = callType == "VIDEO")
            } else {
                _userMessage.emit("කණ්ඩායම් ඇමතුම ආරම්භ කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun startPrivateCall(targetUser: AppUser, callType: String) {
        val me = _appUser.value ?: return
        if (targetUser.uid.isBlank() || targetUser.uid == me.uid) return
        viewModelScope.launch {
            val res = repository.startStationCall(
                initiator = me,
                stationUsers = listOf(me, targetUser),
                callScope = "PRIVATE",
                callType = callType,
                targetUser = targetUser
            )
            if (res.isSuccess) {
                val session = res.getOrThrow()
                enterActiveCallSession(session, isVideo = callType == "VIDEO")
            } else {
                _userMessage.emit("පෞද්ගලික ඇමතුම ආරම්භ කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun answerCall(callId: String, asVideo: Boolean? = null) {
        val me = _appUser.value ?: return
        val targetCall = stationCalls.value.firstOrNull { it.callId == callId || it.id == callId }
            ?: incomingRingingCall.value
            ?: return
        val useVideo = asVideo ?: (targetCall.callType == "VIDEO")
        NotificationHelper.cancelCallNotification(getApplication(), targetCall.callId)
        viewModelScope.launch {
            repository.joinOrUpdateCallParticipant(
                callId = targetCall.callId,
                user = me,
                state = "JOINED",
                isMuted = false,
                isCameraOn = useVideo && callMediaEngine.hasCameraPermission()
            )
            enterActiveCallSession(targetCall, isVideo = useVideo)
        }
    }

    fun declineCall(callId: String) {
        val me = _appUser.value ?: return
        if (callId.isBlank()) return
        _declinedCallIds.value = _declinedCallIds.value + callId
        NotificationHelper.cancelCallNotification(getApplication(), callId)
        viewModelScope.launch {
            repository.joinOrUpdateCallParticipant(
                callId = callId,
                user = me,
                state = "DECLINED",
                isMuted = true,
                isCameraOn = false
            )
        }
    }

    fun openCallFromNotification(callId: String) {
        if (callId.isBlank()) return
        _declinedCallIds.value = _declinedCallIds.value - callId
    }

    private fun enterActiveCallSession(session: StationCallSession, isVideo: Boolean) {
        val me = _appUser.value ?: return
        _activeCallId.value = session.callId
        _isCallMuted.value = false
        _isCallSpeakerOn.value = isVideo
        _isCallCameraOn.value = isVideo && callMediaEngine.hasCameraPermission()
        _callUseFrontCamera.value = true

        callMediaEngine.startAudioEngine(
            callId = session.callId,
            myUid = me.uid,
            speakerOn = isVideo,
            isMutedProvider = { _isCallMuted.value },
            onUploadChunk = { slotIdx, seq, b64, hz, count ->
                repository.uploadCallAudioChunk(
                    callId = session.callId,
                    uid = me.uid,
                    oicStationCode = session.oicStationCode,
                    slotIndex = slotIdx,
                    seq = seq,
                    adpcmBase64 = b64,
                    sampleRate = hz,
                    sampleCount = count
                )
            },
            remoteChunksFlow = repository.observeCallAudioSlots(session.callId, session.oicStationCode)
        )
    }

    fun bindCallCameraIfReady(lifecycleOwner: LifecycleOwner) {
        val call = activeCallSession.value ?: return
        val me = _appUser.value ?: return
        if (!_isCallCameraOn.value || !callMediaEngine.hasCameraPermission()) {
            callMediaEngine.unbindCamera()
            return
        }
        callMediaEngine.bindCamera(
            lifecycleOwner = lifecycleOwner,
            useFrontCamera = _callUseFrontCamera.value,
            callId = call.callId,
            isLowDataProvider = { activeCallSession.value?.lowDataMode == true },
            isCameraOnProvider = { _isCallCameraOn.value && _activeCallId.value == call.callId },
            onUploadFrame = { b64, w, h, seq ->
                repository.uploadCallVideoFrame(
                    callId = call.callId,
                    uid = me.uid,
                    oicStationCode = call.oicStationCode,
                    seq = seq,
                    jpegBase64 = b64,
                    width = w,
                    height = h
                )
            }
        )
    }

    fun unbindCallCamera() {
        callMediaEngine.unbindCamera()
    }

    fun toggleCallMute() {
        val next = !_isCallMuted.value
        _isCallMuted.value = next
        syncOwnCallParticipantState()
    }

    fun toggleCallSpeaker() {
        val next = !_isCallSpeakerOn.value
        _isCallSpeakerOn.value = next
        callMediaEngine.applySpeakerphone(next)
    }

    fun toggleCallCamera(lifecycleOwner: LifecycleOwner? = null) {
        val next = !_isCallCameraOn.value
        if (next && !callMediaEngine.hasCameraPermission()) return
        _isCallCameraOn.value = next
        if (next && lifecycleOwner != null) {
            bindCallCameraIfReady(lifecycleOwner)
        } else {
            callMediaEngine.unbindCamera()
        }
        syncOwnCallParticipantState()
    }

    fun flipCallCamera(lifecycleOwner: LifecycleOwner) {
        _callUseFrontCamera.value = !_callUseFrontCamera.value
        if (_isCallCameraOn.value) {
            bindCallCameraIfReady(lifecycleOwner)
        }
    }

    fun toggleCallLowDataMode() {
        val call = activeCallSession.value ?: return
        val next = !call.lowDataMode
        viewModelScope.launch {
            repository.setStationCallLowDataMode(call.callId, next)
            _userMessage.emit(
                if (next) "ඇමතුම් අඩු ඩේටා ප්‍රකාරය (Low Data) සක්‍රියයි"
                else "ඇමතුම් සාමාන්‍ය HD වීඩියෝ ප්‍රකාරය සක්‍රියයි"
            )
        }
    }

    private fun syncOwnCallParticipantState() {
        val call = activeCallSession.value ?: return
        val me = _appUser.value ?: return
        viewModelScope.launch {
            repository.joinOrUpdateCallParticipant(
                callId = call.callId,
                user = me,
                state = "JOINED",
                isMuted = _isCallMuted.value,
                isCameraOn = _isCallCameraOn.value
            )
        }
    }

    fun endOrLeaveCall() {
        val call = activeCallSession.value
        val callId = _activeCallId.value ?: call?.callId
        val me = _appUser.value
        callMediaEngine.stopAll()
        _activeCallId.value = null
        _isCallCameraOn.value = false
        _isCallMuted.value = false
        if (callId.isNullOrBlank() || me == null) return
        NotificationHelper.cancelCallNotification(getApplication(), callId)
        viewModelScope.launch {
            val activeCount = call?.activeMemberUids?.size ?: 0
            if (call?.callScope == "PRIVATE" || (call?.initiatorUid == me.uid && activeCount <= 1)) {
                repository.endStationCall(callId, call.oicStationCode)
            } else {
                repository.joinOrUpdateCallParticipant(
                    callId = callId,
                    user = me,
                    state = "LEFT",
                    isMuted = true,
                    isCameraOn = false
                )
            }
        }
    }

    private fun resolveChatSendError(ex: Throwable?): String {
        val firestoreErr = generateSequence(ex) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return when (firestoreErr?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "පණිවිඩ යැවීමට අවසර නොමැත (Firestore Permission Denied)."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "අන්තර්ජාල සම්බන්ධතාවය නොමැත. කරුණාකර පසුව උත්සාහ කරන්න."
            else -> ex?.localizedMessage ?: "පණිවිඩය යැවීම අසාර්ථක විය."
        }
    }

    fun sendNotification(
        title: String,
        message: String,
        targetType: String,
        targetUid: String = "",
        priority: String = "NORMAL",
        attachmentUri: Uri? = null,
        onSuccess: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null) {
            onError()
            return
        }
        viewModelScope.launch {
            try {
                val prepared = if (attachmentUri != null) {
                    prepareAttachmentBytes(attachmentUri)
                } else {
                    null
                }
                val attachType = when (prepared?.inferredType) {
                    "IMAGE" -> "IMAGE"
                    "PDF" -> "PDF"
                    null -> "NONE"
                    else -> "IMAGE"
                }
                val stationCode = user.oicStationCode ?: ""
                val result = repository.sendNotification(
                    title = title,
                    message = message,
                    senderName = user.displayName.ifBlank { user.email },
                    senderRole = user.role,
                    targetType = targetType,
                    targetStationCode = if (targetType == "STATION" || targetType == "USER") stationCode else "",
                    targetUid = if (targetType == "USER") targetUid else "",
                    priority = priority,
                    senderPhotoBase64 = user.profilePhotoBase64,
                    attachmentBytes = prepared?.bytes,
                    attachmentType = attachType,
                    attachmentName = prepared?.fileName.orEmpty(),
                    attachmentMimeType = prepared?.mimeType.orEmpty()
                )
                if (result.isSuccess) {
                    _userMessage.emit("දැනුම්දීම සාර්ථකව යවන ලදී!")
                    onSuccess()
                } else {
                    val errMsg = result.exceptionOrNull()?.localizedMessage ?: "දැනුම්දීම යැවීම අසාර්ථක විය."
                    _userMessage.emit(errMsg)
                    onError()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errMsg = e.localizedMessage ?: "දැනුම්දීම යැවීම අසාර්ථක විය."
                _userMessage.emit(errMsg)
                onError()
            }
        }
    }

    fun getCachedNotificationAttachmentFile(notif: AppNotification): File? {
        return repository.getCachedNotificationAttachmentFile(getApplication(), notif)
    }

    suspend fun resolveNotificationAttachmentFile(notif: AppNotification): Result<File> {
        return repository.downloadNotificationAttachmentToCache(getApplication(), notif)
    }

    fun deleteNotification(notificationId: String) {
        viewModelScope.launch {
            repository.deleteNotification(notificationId)
        }
    }

    private fun syncFcmTokenAndTopics(user: AppUser) {
        val syncKey = "${user.uid}:${user.role}:${user.oicStationCode ?: ""}"
        if (syncKey == lastFcmSyncKey) return
        lastFcmSyncKey = syncKey

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val messaging = FirebaseMessaging.getInstance()
                val token = try {
                    messaging.token.await()
                } catch (_: Exception) {
                    prefs.getString("pending_fcm_token", null)
                }
                if (!token.isNullOrBlank() && token != user.fcmToken) {
                    repository.saveFcmToken(user.uid, token)
                    prefs.edit().remove("pending_fcm_token").apply()
                }

                messaging.subscribeToTopic("all_users")
                val roleTopic = when (user.role) {
                    "OIC" -> "role_oic"
                    "ADMIN_BRANCH" -> "role_admin_branch"
                    else -> "role_officer"
                }
                messaging.subscribeToTopic(roleTopic)

                val rawStation = user.oicStationCode?.trim()?.uppercase().orEmpty()
                val newStationTopic = if (rawStation.isNotBlank()) {
                    "station_" + rawStation.replace("[^A-Za-z0-9_.~%-]".toRegex(), "_")
                } else {
                    null
                }
                if (lastSubscribedStationTopic != null && lastSubscribedStationTopic != newStationTopic) {
                    messaging.unsubscribeFromTopic(lastSubscribedStationTopic!!)
                }
                if (newStationTopic != null) {
                    messaging.subscribeToTopic(newStationTopic)
                }
                lastSubscribedStationTopic = newStationTopic
            } catch (e: Exception) {
                Log.w("PoliceViewModel", "FCM sync/topic subscription skipped", e)
            }
        }
    }

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val fbUser = firebaseAuth.currentUser
        _currentUser.value = fbUser
        if (fbUser != null) {
            prefs.edit().putBoolean("explicit_logout", false).apply()
            NotificationWatermarkStore.activeUid = fbUser.uid
            NotificationWatermarkStore.ensureInitializedForUser(getApplication(), fbUser.uid)
            _activeTeamDutyId.value = prefs.getString(teamDutyPrefKey(fbUser.uid), "") ?: ""
            _lastReadNotifMs.value = prefs.getLong(lastReadNotifPrefKey(fbUser.uid), 0L)
            _lastReadChatMs.value = prefs.getLong(lastReadChatPrefKey(fbUser.uid), 0L)
            _lastReadBulletinMs.value = prefs.getLong(lastReadBulletinPrefKey(fbUser.uid), 0L)
            _isAdminPasscodeUnlockedToday.value =
                prefs.getString(adminUnlockedPrefKey(fbUser.uid), "") == DateTimeUtils.getTodayKey()
            fetchAppUser(fbUser.uid)
        } else {
            fetchUserJob?.cancel()
            fetchUserJob = null
            locationJob?.cancel()
            locationJob = null
            oicAudioPlaybackJob?.cancel()
            oicAudioPlaybackJob = null
            _isOicLivePlayerOpen.value = false
            _oicLiveMonitorSessionId.value = null
            _oicLiveMonitorTarget.value = null
            _oicLiveError.value = null
            _oicLiveAudioLevel.value = 0f
            _oicLiveLastFrameAtMs.value = 0L
            lastSyncedMediaPermKey = null
            activeTrackingKey = null
            BackgroundLocationService.stop(getApplication())
            LiveMonitorService.stopCompletely(getApplication())
            PoliceNotificationSyncService.stop(getApplication())
            NotificationWatermarkStore.activeUid = ""
            NotificationWatermarkStore.isChatDialogOpen = false
            NotificationWatermarkStore.activePrivatePeerUid = null
            NotificationWatermarkStore.isBulletinDialogOpen = false
            NotificationWatermarkStore.isNotificationsDialogOpen = false
            hydratedUid = null
            _activeTeamDutyId.value = ""
            _lastReadNotifMs.value = 0L
            _lastReadChatMs.value = 0L
            _lastReadBulletinMs.value = 0L
            _readChatMessageKeys.value = emptySet()
            _isChatDialogOpen.value = false
            _isBulletinDialogOpen.value = false
            _isNotificationsDialogOpen.value = false
            _pendingOpenBulletinBoard.value = false
            _pendingOpenNotificationsInbox.value = false
            _activePrivatePeer.value = null
            _activeCallId.value = null
            _declinedCallIds.value = emptySet()
            callMediaEngine.stopAll()
            baselineChatUid = null
            baselinePrivateUid = null
            baselineBulletinUid = null
            notifiedPrivateThreadWatermarks.clear()
            notifiedCallIds.clear()
            notifiedBulletinIds.clear()
            playedChatMessageIds.clear()
            pendingJumpTimeMs = 0L
            lastBreadcrumbTimeMs = 0L
            lastBreadcrumbHeartbeatMs = 0L
            lastLocalTrailTimeMs = 0L
            _isAdminPasscodeUnlockedToday.value = false
            _appUser.value = null
            _selectedOfficer.value = null
            _isProfileLoaded.value = true
            _isRegistered.value = false
            _isOICLoggedIn.value = false
        }
    }

    init {
        NotificationHelper.createNotificationChannels(application)
        auth.addAuthStateListener(authStateListener)
        viewModelScope.launch {
            stationChatMessages.collect { list ->
                val user = _appUser.value ?: return@collect
                val appCtx = getApplication<Application>()
                val viewingGroupChat = _isAppInForeground.value && _isChatDialogOpen.value && _activePrivatePeer.value == null
                if (baselineChatUid != user.uid) {
                    baselineChatUid = user.uid
                    list.forEach { msg -> playedChatMessageIds.add(msg.uniqueKey()) }
                    val lastRead = _lastReadChatMs.value
                    val unseenOnStart = if (viewingGroupChat) emptyList() else list.filter { msg ->
                        val ts = msg.effectiveTimestampMs()
                        msg.senderUid != user.uid && ts > lastRead &&
                            NotificationWatermarkStore.tryClaimNotification(
                                context = appCtx,
                                uid = user.uid,
                                bucket = NotificationWatermarkStore.BUCKET_GROUP_CHAT,
                                itemId = msg.uniqueKey(),
                                itemTsMs = ts,
                                minReadWatermarkMs = lastRead
                            )
                    }
                    if (unseenOnStart.isNotEmpty()) {
                        val latest = unseenOnStart.last()
                        val photoB64 = latest.senderPhotoBase64.ifBlank {
                            stationAllUsers.value.firstOrNull { it.uid == latest.senderUid }?.profilePhotoBase64.orEmpty()
                        }
                        val previewBody = latest.message.ifBlank {
                            when (latest.messageType) {
                                "AUDIO" -> "🎤 හඬ පණිවිඩයක් එවා ඇත"
                                "IMAGE" -> "🖼 ඡායාරූපයක් එවා ඇත"
                                "PDF" -> "📄 PDF ගොනුවක් එවා ඇත"
                                else -> "📎 ගොනුවක්: ${latest.attachmentName}"
                            }
                        }
                        NotificationHelper.showChatSystemNotification(
                            context = appCtx,
                            threadId = "group_${user.oicStationCode.orEmpty()}",
                            isPrivate = false,
                            senderName = latest.senderName.ifBlank { latest.senderRole },
                            body = previewBody,
                            senderPhotoBase64 = photoB64
                        )
                    }
                    return@collect
                }
                if (viewingGroupChat) {
                    list.forEach { msg -> playedChatMessageIds.add(msg.uniqueKey()) }
                    NotificationWatermarkStore.seedExistingIds(
                        context = appCtx,
                        uid = user.uid,
                        bucket = NotificationWatermarkStore.BUCKET_GROUP_CHAT,
                        ids = list.map { it.uniqueKey() },
                        maxTsMs = list.maxOfOrNull { it.effectiveTimestampMs() } ?: 0L
                    )
                    markChatAsRead()
                    return@collect
                }
                val lastRead = _lastReadChatMs.value
                val newestIncoming = mutableListOf<StationChatMessage>()
                list.forEach { msg ->
                    val key = msg.uniqueKey()
                    if (key !in playedChatMessageIds) {
                        playedChatMessageIds.add(key)
                        val ts = msg.effectiveTimestampMs()
                        if (msg.senderUid != user.uid && ts > lastRead &&
                            NotificationWatermarkStore.tryClaimNotification(
                                context = appCtx,
                                uid = user.uid,
                                bucket = NotificationWatermarkStore.BUCKET_GROUP_CHAT,
                                itemId = key,
                                itemTsMs = ts,
                                minReadWatermarkMs = lastRead
                            )
                        ) {
                            newestIncoming.add(msg)
                        }
                    }
                }
                if (newestIncoming.isNotEmpty()) {
                    ChatSoundHelper.playNewMessageSound(appCtx)
                    val latest = newestIncoming.last()
                    val photoB64 = latest.senderPhotoBase64.ifBlank {
                        stationAllUsers.value.firstOrNull { it.uid == latest.senderUid }?.profilePhotoBase64.orEmpty()
                    }
                    val previewBody = latest.message.ifBlank {
                        when (latest.messageType) {
                            "AUDIO" -> "🎤 හඬ පණිවිඩයක් එවා ඇත"
                            "IMAGE" -> "🖼 ඡායාරූපයක් එවා ඇත"
                            "PDF" -> "📄 PDF ගොනුවක් එවා ඇත"
                            else -> "📎 ගොනුවක්: ${latest.attachmentName}"
                        }
                    }
                    NotificationHelper.showChatSystemNotification(
                        context = appCtx,
                        threadId = "group_${user.oicStationCode.orEmpty()}",
                        isPrivate = false,
                        senderName = latest.senderName.ifBlank { latest.senderRole },
                        body = previewBody,
                        senderPhotoBase64 = photoB64
                    )
                }
            }
        }
        viewModelScope.launch {
            privateThreads.collect { threads ->
                val user = _appUser.value ?: return@collect
                val appCtx = getApplication<Application>()
                val isFirstRun = baselinePrivateUid != user.uid
                if (isFirstRun) {
                    baselinePrivateUid = user.uid
                }
                threads.forEach { t ->
                    val tid = t.threadId.ifBlank { t.id }
                    if (tid.isBlank() || t.lastSenderUid == user.uid || t.lastMessageAtMs <= 0L) return@forEach
                    val prevNotified = notifiedPrivateThreadWatermarks[tid] ?: 0L
                    val lastRead = prefs.getLong(lastReadPrivatePrefKey(user.uid, tid), 0L)
                    if (t.lastMessageAtMs > prevNotified && t.lastMessageAtMs > lastRead) {
                        notifiedPrivateThreadWatermarks[tid] = t.lastMessageAtMs
                        val peerUid = t.participants.firstOrNull { it != user.uid } ?: t.lastSenderUid
                        val viewingThisPrivate = _isAppInForeground.value &&
                            _isChatDialogOpen.value &&
                            _activePrivatePeer.value?.uid == peerUid
                        if (viewingThisPrivate) {
                            NotificationWatermarkStore.seedExistingIds(
                                context = appCtx,
                                uid = user.uid,
                                bucket = NotificationWatermarkStore.BUCKET_PRIVATE_CHAT,
                                ids = listOf("${tid}_${t.lastMessageAtMs}"),
                                maxTsMs = t.lastMessageAtMs
                            )
                            markPrivateThreadRead(tid, t.lastMessageAtMs)
                        } else if (NotificationWatermarkStore.tryClaimNotification(
                                context = appCtx,
                                uid = user.uid,
                                bucket = NotificationWatermarkStore.BUCKET_PRIVATE_CHAT,
                                itemId = "${tid}_${t.lastMessageAtMs}",
                                itemTsMs = t.lastMessageAtMs,
                                minReadWatermarkMs = lastRead
                            )
                        ) {
                            if (!isFirstRun || _isAppInForeground.value) {
                                ChatSoundHelper.playNewMessageSound(appCtx)
                            }
                            val peerPhoto = stationAllUsers.value.firstOrNull { it.uid == peerUid }?.profilePhotoBase64.orEmpty()
                            NotificationHelper.showChatSystemNotification(
                                context = appCtx,
                                threadId = tid,
                                isPrivate = true,
                                senderName = t.lastSenderName.ifBlank { "නිලධාරී" },
                                body = t.lastMessage.ifBlank { "නව පෞද්ගලික පණිවිඩයක්" },
                                senderPhotoBase64 = peerPhoto
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            activePrivateMessages.collect { msgs ->
                val tid = activePrivateThreadId.value ?: return@collect
                if (_isAppInForeground.value && _isChatDialogOpen.value && _activePrivatePeer.value != null && msgs.isNotEmpty()) {
                    val maxTs = msgs.maxOfOrNull { it.effectiveTimestampMs() } ?: System.currentTimeMillis()
                    markPrivateThreadRead(tid, maxTs)
                }
            }
        }
        viewModelScope.launch {
            incomingRingingCall.collect { ringing ->
                val user = _appUser.value
                val appCtx = getApplication<Application>()
                if (ringing != null && user != null && ringing.callId.isNotBlank()) {
                    if (ringing.callId !in notifiedCallIds) {
                        notifiedCallIds.add(ringing.callId)
                        val ts = ringing.createdAt?.toDate()?.time ?: ringing.createdAtMs
                        if (NotificationWatermarkStore.tryClaimNotification(
                                context = appCtx,
                                uid = user.uid,
                                bucket = NotificationWatermarkStore.BUCKET_CALL,
                                itemId = ringing.callId,
                                itemTsMs = ts,
                                enforceTimestampWindow = false
                            )
                        ) {
                            val callerPhoto = ringing.initiatorPhotoBase64.ifBlank {
                                stationAllUsers.value.firstOrNull { it.uid == ringing.initiatorUid }?.profilePhotoBase64.orEmpty()
                            }
                            NotificationHelper.showIncomingCallNotification(
                                context = appCtx,
                                callId = ringing.callId,
                                callerName = ringing.initiatorName,
                                callType = ringing.callType,
                                isGroupCall = ringing.callScope == "GROUP",
                                callerPhotoBase64 = callerPhoto
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            activeCallSession.collect { call ->
                if (_activeCallId.value != null && (call == null || call.status == "ENDED")) {
                    callMediaEngine.stopAll()
                    _activeCallId.value = null
                    _isCallCameraOn.value = false
                    _isCallMuted.value = false
                }
            }
        }
        viewModelScope.launch {
            notifications.collect { list ->
                val user = _appUser.value ?: return@collect
                val appCtx = getApplication<Application>()
                if (baselineNotifUid != user.uid) {
                    baselineNotifUid = user.uid
                }
                if (_isAppInForeground.value && _isNotificationsDialogOpen.value) {
                    list.forEach { if (it.id.isNotBlank()) alertedNotificationIds.add(it.id) }
                    NotificationWatermarkStore.seedExistingIds(
                        context = appCtx,
                        uid = user.uid,
                        bucket = NotificationWatermarkStore.BUCKET_NOTICE,
                        ids = list.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } },
                        maxTsMs = list.maxOfOrNull { it.createdAt?.toDate()?.time ?: it.createdAtMs } ?: 0L
                    )
                    markNotificationsAsRead()
                    return@collect
                }
                val lastRead = _lastReadNotifMs.value
                list.forEach { notif ->
                    if (notif.id.isNotBlank() &&
                        notif.id !in alertedNotificationIds &&
                        notif.senderUid != user.uid
                    ) {
                        alertedNotificationIds.add(notif.id)
                        val ts = notif.createdAt?.toDate()?.time ?: notif.createdAtMs
                        if (ts > lastRead && NotificationWatermarkStore.tryClaimNotification(
                                context = appCtx,
                                uid = user.uid,
                                bucket = NotificationWatermarkStore.BUCKET_NOTICE,
                                itemId = notif.id,
                                itemTsMs = ts,
                                minReadWatermarkMs = lastRead
                            )
                        ) {
                            val senderPhoto = notif.senderPhotoBase64.ifBlank {
                                stationAllUsers.value.firstOrNull { it.uid == notif.senderUid }?.profilePhotoBase64.orEmpty()
                            }
                            NotificationHelper.showSystemNotification(
                                context = appCtx,
                                title = notif.title,
                                body = "${notif.senderName}: ${notif.message}",
                                notificationId = notif.id.hashCode(),
                                isUrgent = notif.priority == "URGENT",
                                senderPhotoBase64 = senderPhoto
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            activeTeamDutySession.collect { session ->
                val uid = activeOfficerUid.value.ifBlank { auth.currentUser?.uid ?: "" }
                if (uid.isBlank()) return@collect
                if (session != null && session.status == "ENDED" && session.sessionId.isNotBlank()) {
                    if (session.leaderUid != uid &&
                        session.sessionId !in handledEndedTeamSessionIds &&
                        _activeTeamDutyId.value == session.sessionId
                    ) {
                        handledEndedTeamSessionIds.add(session.sessionId)
                        autoLeaveEndedTeamDuty(session)
                    } else if (session.leaderUid == uid && _activeTeamDutyId.value == session.sessionId) {
                        prefs.edit().remove(teamDutyPrefKey(uid)).remove("active_team_duty_id").apply()
                        _activeTeamDutyId.value = ""
                    }
                }
            }
        }
        viewModelScope.launch {
            nearbyEmergencyAlerts.collect { alerts ->
                val user = _appUser.value ?: return@collect
                val appCtx = getApplication<Application>()
                val now = System.currentTimeMillis()
                if (baselineEmergencyUid != user.uid) {
                    baselineEmergencyUid = user.uid
                    alerts.forEach { alert ->
                        if (alert.id.isNotBlank()) {
                            val ts = alert.createdAt?.toDate()?.time ?: alert.createdAtMs
                            if (alert.senderUid != user.uid && (now - ts) <= 180_000L) {
                                alertedEmergencyIds.add(alert.id)
                                _activeEmergencyPopup.value = alert
                                if (NotificationWatermarkStore.tryClaimNotification(
                                        context = appCtx,
                                        uid = user.uid,
                                        bucket = NotificationWatermarkStore.BUCKET_SOS,
                                        itemId = alert.id,
                                        itemTsMs = ts
                                    )
                                ) {
                                    val photoB64 = alert.senderPhotoBase64.ifBlank {
                                        stationAllUsers.value.firstOrNull { it.uid == alert.senderUid }?.profilePhotoBase64.orEmpty()
                                    }
                                    NotificationHelper.showEmergencyNotification(
                                        context = appCtx,
                                        alertId = alert.id,
                                        senderName = alert.senderName.ifBlank { alert.senderRole },
                                        message = alert.message,
                                        lat = alert.lat,
                                        lng = alert.lng,
                                        phone = alert.senderPhone,
                                        senderPhotoBase64 = photoB64
                                    )
                                }
                            } else {
                                alertedEmergencyIds.add(alert.id)
                            }
                        }
                    }
                    return@collect
                }
                alerts.forEach { alert ->
                    if (alert.id.isNotBlank() &&
                        alert.id !in alertedEmergencyIds &&
                        alert.senderUid != user.uid
                    ) {
                        alertedEmergencyIds.add(alert.id)
                        _activeEmergencyPopup.value = alert
                        val ts = alert.createdAt?.toDate()?.time ?: alert.createdAtMs
                        if (NotificationWatermarkStore.tryClaimNotification(
                                context = appCtx,
                                uid = user.uid,
                                bucket = NotificationWatermarkStore.BUCKET_SOS,
                                itemId = alert.id,
                                itemTsMs = ts
                            )
                        ) {
                            val photoB64 = alert.senderPhotoBase64.ifBlank {
                                stationAllUsers.value.firstOrNull { it.uid == alert.senderUid }?.profilePhotoBase64.orEmpty()
                            }
                            NotificationHelper.showEmergencyNotification(
                                context = appCtx,
                                alertId = alert.id,
                                senderName = alert.senderName.ifBlank { alert.senderRole },
                                message = alert.message,
                                lat = alert.lat,
                                lng = alert.lng,
                                phone = alert.senderPhone,
                                senderPhotoBase64 = photoB64
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            stationBulletins.collect { bulletins ->
                val user = _appUser.value ?: return@collect
                val appCtx = getApplication<Application>()
                if (baselineBulletinUid != user.uid) {
                    baselineBulletinUid = user.uid
                }
                val viewingBoard = _isAppInForeground.value && _isBulletinDialogOpen.value
                if (viewingBoard) {
                    bulletins.forEach { if (it.id.isNotBlank()) notifiedBulletinIds.add(it.id) }
                    NotificationWatermarkStore.seedExistingIds(
                        context = appCtx,
                        uid = user.uid,
                        bucket = NotificationWatermarkStore.BUCKET_BULLETIN,
                        ids = bulletins.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } },
                        maxTsMs = bulletins.maxOfOrNull { it.effectiveTimestampMs() } ?: 0L
                    )
                    markBulletinsAsRead()
                    return@collect
                }
                val lastRead = _lastReadBulletinMs.value
                bulletins.forEach { item ->
                    if (item.id.isNotBlank() &&
                        item.id !in notifiedBulletinIds &&
                        item.senderUid != user.uid &&
                        item.effectiveTimestampMs() > lastRead
                    ) {
                        notifiedBulletinIds.add(item.id)
                        val ts = item.effectiveTimestampMs()
                        if (NotificationWatermarkStore.tryClaimNotification(
                                context = appCtx,
                                uid = user.uid,
                                bucket = NotificationWatermarkStore.BUCKET_BULLETIN,
                                itemId = item.id,
                                itemTsMs = ts,
                                minReadWatermarkMs = lastRead
                            )
                        ) {
                            val senderPhoto = item.senderPhotoBase64.ifBlank {
                                stationAllUsers.value.firstOrNull { it.uid == item.senderUid }?.profilePhotoBase64.orEmpty()
                            }
                            NotificationHelper.showBulletinNotification(
                                context = appCtx,
                                bulletinId = item.id,
                                categoryLabel = item.formatCategorySinhala(),
                                title = item.title,
                                senderName = item.senderName.ifBlank { item.senderRole },
                                isUrgent = item.isUrgent() || item.isWarrant(),
                                senderPhotoBase64 = senderPhoto
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            combine(incomingMonitorSession, _appUser) { session, user -> Pair(session, user) }
                .collect { (session, user) ->
                    val appCtx = getApplication<Application>()
                    if (user == null || user.role == "OIC" || user.status != "APPROVED") {
                        LiveMonitorService.stopCompletely(appCtx)
                        return@collect
                    }
                    if (!user.isOnDuty) {
                        if (session != null && session.status != "ENDED") {
                            repository.endAndCleanupLiveMonitorSession(session.sessionId)
                        }
                        LiveMonitorService.stopCompletely(appCtx)
                        return@collect
                    }
                    LiveMonitorService.ensureStandbyIfOnDuty(appCtx, user)
                    if (session != null && session.status != "ENDED") {
                        if (session.status == "REQUESTED" &&
                            LiveMonitorService.activeStreamingSessionId.value != session.sessionId
                        ) {
                            LiveMonitorService.start(appCtx, session)
                        }
                    } else if (LiveMonitorService.activeStreamingSessionId.value != null) {
                        LiveMonitorService.endSessionToStandby(appCtx)
                    }
                }
        }
        viewModelScope.launch {
            oicLiveMonitorSession.collect { session ->
                if (session?.status == "ENDED") {
                    oicAudioPlaybackJob?.cancel()
                    oicAudioPlaybackJob = null
                }
            }
        }
    }

    override fun onCleared() {
        stopRealtimeLocationUpdates()
        oicAudioPlaybackJob?.cancel()
        callMediaEngine.stopAll()
        super.onCleared()
        auth.removeAuthStateListener(authStateListener)
        fetchUserJob?.cancel()
        locationJob?.cancel()
    }

    private fun fetchAppUser(uid: String) {
        fetchUserJob?.cancel()
        val cached = if (_appUser.value?.uid == uid) _appUser.value else loadCachedAppUser(uid)
        if (cached != null) {
            _appUser.value = cached
            _isRegistered.value = cached.status == "APPROVED" || cached.status == "PENDING"
            _isOICLoggedIn.value = cached.role == "OIC"
            _isProfileLoaded.value = true
            updateLocationTracking(cached)
        } else {
            _isProfileLoaded.value = false
        }
        fetchUserJob = viewModelScope.launch {
            repository.observeUser(uid)
                .catch { e ->
                    if (e is CancellationException && e.cause == null) throw e
                    Log.w("PoliceViewModel", "Error observing user profile", e)
                    _isProfileLoaded.value = true
                }
                .collect { user ->
                    _appUser.value = user
                    _isProfileLoaded.value = true
                    if (user != null) {
                        cacheAppUser(user)
                        _isRegistered.value = user.status == "APPROVED" || user.status == "PENDING"
                        _isOICLoggedIn.value = user.role == "OIC"
                        prefs.edit()
                            .putBoolean("is_registered", _isRegistered.value)
                            .putBoolean("is_oic_logged_in", _isOICLoggedIn.value)
                            .apply()
                        if (user.role == "OFFICER") {
                            repository.saveOfficerProfile(
                                OfficerProfile(
                                    name = user.displayName,
                                    rank = user.rank.ifBlank { "Police Constable" },
                                    badgeNumber = user.badgeNumber,
                                    station = user.stationName.ifBlank { user.oicStationCode ?: "" },
                                    phoneNumber = user.phoneNumber,
                                    address = user.address
                                )
                            )
                            if (user.status == "APPROVED" && hydratedUid != user.uid) {
                                hydratedUid = user.uid
                                viewModelScope.launch(Dispatchers.IO) {
                                    repository.hydrateOfficerLocalDataFromFirestoreIfEmpty(user.uid)
                                }
                            }
                        } else {
                            // OIC should never carry an officer team duty session
                            _activeTeamDutyId.value = ""
                        }
                        NotificationWatermarkStore.activeUid = user.uid
                        PoliceNotificationSyncService.startIfApproved(getApplication(), user)
                        updateLocationTracking(user)
                        syncMediaPermissions(getApplication())
                        syncFcmTokenAndTopics(user)
                        triggerExpiredChatCleanup(force = false)
                    } else {
                        PoliceNotificationSyncService.stop(getApplication())
                        clearCachedAppUser()
                        _activeTeamDutyId.value = ""
                        prefs.edit().remove(teamDutyPrefKey(uid)).apply()
                        repository.clearLocalProfile()
                        locationJob?.cancel()
                        locationJob = null
                        stopRealtimeLocationUpdates()
                        _liveLocalTrail.value = emptyList()
                        activeTrackingKey = null
                        lastFcmSyncKey = null
                    }
                }
        }
    }

    private fun hasLocationPermission(): Boolean {
        val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
            getApplication(),
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
            getApplication(),
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return hasFine || hasCoarse
    }

    private fun getBestPlatformLastKnownLocation(preferGpsOnly: Boolean = true): android.location.Location? {
        if (!hasLocationPermission()) return null
        val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
            ?: return null
        val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
            getApplication(),
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val providers = buildList {
            if (hasFine) add(android.location.LocationManager.GPS_PROVIDER)
            if (!preferGpsOnly) {
                add(android.location.LocationManager.NETWORK_PROVIDER)
            }
        }
        val candidates = providers.mapNotNull { provider ->
            try {
                lm.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
        }.filter { (it.latitude != 0.0 || it.longitude != 0.0) && it.accuracy in 0.1f..60f }
        val now = System.currentTimeMillis()
        return candidates
            .filter { (now - it.time) <= 5 * 60_000L }
            .minWithOrNull(compareBy<android.location.Location> { it.accuracy }.thenByDescending { it.time })
    }

    private suspend fun obtainFreshLocation(): android.location.Location? {
        if (!hasLocationPermission()) return null

        val fusedLast = try {
            fusedLocationClient.lastLocation.await()
        } catch (_: Exception) {
            null
        }?.takeIf {
            (it.latitude != 0.0 || it.longitude != 0.0) &&
                it.accuracy in 0.1f..55f &&
                (System.currentTimeMillis() - it.time) <= 120_000L
        }
        val gpsLast = getBestPlatformLastKnownLocation(preferGpsOnly = true)
        val bestCached = listOfNotNull(gpsLast, fusedLast)
            .minWithOrNull(compareBy<android.location.Location> { it.accuracy }.thenByDescending { it.time })
        if (bestCached != null && _myCurrentLocation.value == null) {
            processIncomingLocation(bestCached, overrideIsOnDuty = null, persistToFirestore = false)
        }

        // Request fresh true high-accuracy GPS fix
        var loc: android.location.Location? = null
        try {
            withTimeoutOrNull(6500) {
                loc = fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            }
        } catch (_: Exception) {
        }
        if (loc == null || loc!!.accuracy > 35f) {
            val freshGps = getBestPlatformLastKnownLocation(preferGpsOnly = true)
            if (freshGps != null && (loc == null || freshGps.accuracy < loc!!.accuracy)) {
                loc = freshGps
            }
        }
        val finalLoc = loc ?: bestCached
        finalLoc?.let { processIncomingLocation(it, overrideIsOnDuty = null, persistToFirestore = false) }
        return finalLoc
    }

    private fun processIncomingLocation(
        location: android.location.Location,
        overrideIsOnDuty: Boolean? = null,
        persistToFirestore: Boolean = true
    ) {
        if (location.latitude == 0.0 && location.longitude == 0.0) return
        if (!location.hasAccuracy() || location.accuracy <= 0f) return

        val nowMs = System.currentTimeMillis()
        val provider = location.provider?.lowercase(java.util.Locale.US).orEmpty()
        val isNetworkProvider = provider == android.location.LocationManager.NETWORK_PROVIDER ||
            provider == android.location.LocationManager.PASSIVE_PROVIDER
        val fixAgeMs = ((SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L)

        val prevFix = _myCurrentLocation.value
        val prevAcc = _myLocationAccuracyMeters.value

        // Ignore coarse Wi-Fi/Cell updates when we already have a recent accurate GPS fix
        if (prevFix != null && prevAcc != null && prevAcc <= 32f &&
            (location.accuracy > 38f || isNetworkProvider) &&
            (nowMs - lastLocationFixTimeMs) < 180_000L &&
            overrideIsOnDuty == null
        ) {
            return
        }

        // Ignore stale cached fixes once we already have an active fix
        if (prevFix != null && fixAgeMs > 20_000L && overrideIsOnDuty == null) {
            return
        }

        // Two-fix confirmation against GPS teleport / multipath spikes (> 65m & > 36 m/s)
        if (prevFix != null && lastLocationFixTimeMs > 0L && overrideIsOnDuty == null) {
            val dtSec = ((nowMs - lastLocationFixTimeMs) / 1000.0).coerceAtLeast(1.0)
            val distFromCurr = GeoRouteUtils.distanceMeters(prevFix.first, prevFix.second, location.latitude, location.longitude)
            val speedMps = distFromCurr / dtSec
            if (distFromCurr > 65.0 && speedMps > 36.0) {
                val confirmedNearPending = pendingJumpTimeMs > 0L &&
                    (nowMs - pendingJumpTimeMs) <= 20_000L &&
                    GeoRouteUtils.distanceMeters(pendingJumpLat, pendingJumpLng, location.latitude, location.longitude) <= 35.0
                if (!confirmedNearPending) {
                    pendingJumpLat = location.latitude
                    pendingJumpLng = location.longitude
                    pendingJumpTimeMs = nowMs
                    return
                }
            }
            pendingJumpTimeMs = 0L
        }

        // Smooth blue dot when stationary within GPS jitter circle
        val requiredBlueDotShift = if (prevFix == null) 0.0 else maxOf(6.0, (location.accuracy * 0.9).coerceAtMost(20.0))
        val distToPrevDot = if (prevFix == null) Double.MAX_VALUE
        else GeoRouteUtils.distanceMeters(prevFix.first, prevFix.second, location.latitude, location.longitude)
        val isDopplerStationaryDot = location.hasSpeed() && location.speed < 0.45f && distToPrevDot < maxOf(14.0, location.accuracy * 1.4)

        if (prevFix == null || (distToPrevDot >= requiredBlueDotShift && !isDopplerStationaryDot) || location.accuracy < (prevAcc ?: 999f)) {
            _myCurrentLocation.value = Pair(location.latitude, location.longitude)
        }
        _myLocationAccuracyMeters.value = location.accuracy
        lastLocationFixTimeMs = nowMs

        val user = _appUser.value ?: return
        val latestDuty = overrideIsOnDuty ?: user.isOnDuty
        val dutyTypeStr = if (latestDuty) "ON_DUTY" else "OFF_DUTY"
        val today = DateTimeUtils.getTodayKey()
        val cleanStation = user.oicStationCode?.trim()?.uppercase().orEmpty()

        // Only true high-accuracy GPS points (<= 32m, non-network) may advance patrol trails
        val isTrueHighAccuracyGps = !isNetworkProvider && location.accuracy <= 32f
        val localMovedMeters = if (lastLocalTrailTimeMs == 0L) Double.MAX_VALUE
        else GeoRouteUtils.distanceMeters(lastLocalTrailLat, lastLocalTrailLng, location.latitude, location.longitude)
        val requiredTrailMove = maxOf(10.0, (location.accuracy * 1.35).coerceAtMost(28.0))
        val isDopplerStationary = location.hasSpeed() && location.speed < 0.45f && localMovedMeters < maxOf(16.0, location.accuracy * 1.6)

        val acceptLocalMove = when {
            overrideIsOnDuty != null && location.accuracy <= 65f -> true
            lastLocalTrailTimeMs == 0L -> isTrueHighAccuracyGps
            isTrueHighAccuracyGps && localMovedMeters >= requiredTrailMove && !isDopplerStationary -> true
            else -> false
        }

        if (acceptLocalMove && user.status == "APPROVED" && !user.pauseLocationLogging) {
            lastLocalTrailLat = location.latitude
            lastLocalTrailLng = location.longitude
            lastLocalTrailTimeMs = nowMs
            val pt = LocationHistoryPoint(
                officerId = user.uid,
                officerName = user.displayName.ifBlank { user.email },
                oicStationCode = cleanStation,
                dateKey = today,
                dayStationKey = "${cleanStation}_$today",
                officerDayKey = "${user.uid}_$today",
                lat = location.latitude,
                lng = location.longitude,
                accuracy = location.accuracy,
                dutyType = dutyTypeStr,
                timestamp = nowMs
            )
            val cutoffMs = nowMs - 14L * 24L * 60L * 60L * 1000L
            val existingRecent = _liveLocalTrail.value.filter { it.officerId == user.uid && it.timestamp >= cutoffMs }
            _liveLocalTrail.value = (existingRecent + pt).takeLast(600)
        }

        if (!persistToFirestore || user.status != "APPROVED" || user.pauseLocationLogging || user.hiddenOnMap) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val anchorLat = if (lastBreadcrumbTimeMs > 0L && !acceptLocalMove) lastBreadcrumbLat else location.latitude
                val anchorLng = if (lastBreadcrumbTimeMs > 0L && !acceptLocalMove) lastBreadcrumbLng else location.longitude
                val movedFromCloudAnchor = if (lastBreadcrumbTimeMs == 0L) Double.MAX_VALUE
                else GeoRouteUtils.distanceMeters(lastBreadcrumbLat, lastBreadcrumbLng, location.latitude, location.longitude)
                val cloudMoveThreshold = maxOf(10.0, (location.accuracy * 1.4).coerceAtMost(28.0))
                val movedMeaningfullyCloud = overrideIsOnDuty != null ||
                    lastBreadcrumbTimeMs == 0L ||
                    (isTrueHighAccuracyGps && movedFromCloudAnchor >= cloudMoveThreshold && !isDopplerStationary)

                if (user.role == "OFFICER") {
                    val isExplicitOffDuty = overrideIsOnDuty == false
                    val shouldUpdateUserPin = isExplicitOffDuty ||
                        overrideIsOnDuty != null ||
                        (movedMeaningfullyCloud && isTrueHighAccuracyGps) ||
                        (lastBreadcrumbTimeMs > 0L && (nowMs - lastBreadcrumbHeartbeatMs) >= 60_000L)
                    if (shouldUpdateUserPin && (isTrueHighAccuracyGps || overrideIsOnDuty != null)) {
                        repository.updateLastLocation(
                            uid = user.uid,
                            lat = anchorLat,
                            lng = anchorLng,
                            isOnDuty = latestDuty,
                            recordOffDutySpot = isExplicitOffDuty
                        )
                    }
                }

                // Log cloud trail breadcrumb ONLY on true movement or 90s anchored stay heartbeat (zero stationary jitter!)
                val throttleElapsed = (nowMs - lastBreadcrumbTimeMs) >= 4_500L
                val isHeartbeatDue = lastBreadcrumbTimeMs > 0L && (nowMs - lastBreadcrumbHeartbeatMs) >= 90_000L
                val isTrailActive = (latestDuty || user.role == "OIC")
                val shouldLogMove = isTrueHighAccuracyGps && throttleElapsed && isTrailActive &&
                    (movedMeaningfullyCloud || lastBreadcrumbDutyType != dutyTypeStr)
                val shouldLogStayHeartbeat = !movedMeaningfullyCloud && isTrueHighAccuracyGps && isTrailActive && isHeartbeatDue

                if (overrideIsOnDuty != null || shouldLogMove) {
                    lastBreadcrumbLat = location.latitude
                    lastBreadcrumbLng = location.longitude
                    lastBreadcrumbTimeMs = nowMs
                    lastBreadcrumbHeartbeatMs = nowMs
                    lastBreadcrumbDutyType = dutyTypeStr
                    repository.addLocationBreadcrumb(
                        LocationHistoryPoint(
                            officerId = user.uid,
                            officerName = user.displayName.ifBlank { user.email },
                            oicStationCode = cleanStation,
                            dateKey = today,
                            dayStationKey = "${cleanStation}_$today",
                            officerDayKey = "${user.uid}_$today",
                            lat = location.latitude,
                            lng = location.longitude,
                            accuracy = location.accuracy,
                            dutyType = dutyTypeStr,
                            timestamp = nowMs
                        )
                    )
                } else if (shouldLogStayHeartbeat) {
                    lastBreadcrumbHeartbeatMs = nowMs
                    repository.addLocationBreadcrumb(
                        LocationHistoryPoint(
                            officerId = user.uid,
                            officerName = user.displayName.ifBlank { user.email },
                            oicStationCode = cleanStation,
                            dateKey = today,
                            dayStationKey = "${cleanStation}_$today",
                            officerDayKey = "${user.uid}_$today",
                            lat = lastBreadcrumbLat,
                            lng = lastBreadcrumbLng,
                            accuracy = location.accuracy,
                            dutyType = dutyTypeStr,
                            timestamp = nowMs
                        )
                    )
                }
            } catch (e: Exception) {
                Log.w("PoliceViewModel", "Error syncing GPS point", e)
            }
        }
    }

    private fun startRealtimeLocationUpdates() {
        if (!hasLocationPermission()) return
        val user = _appUser.value
        val bgRunning = user?.role == "OFFICER" && user.isOnDuty && BackgroundLocationService.isRunning.value
        // Avoid duplicate high-power Fused + GPS listeners when BackgroundLocationService handles patrol tracking and map is hidden
        if (bgRunning && !_isMapUiVisible.value) {
            stopRealtimeLocationUpdates()
            return
        }

        if (activeLocationCallback == null) {
            val mapActive = _isMapUiVisible.value
            val priority = if (mapActive) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY
            val intervalMs = if (mapActive) 5_000L else 15_000L
            val minDistMeters = if (mapActive) 5.0f else 15.0f
            val request = LocationRequest.Builder(priority, intervalMs)
                .setMinUpdateIntervalMillis(if (mapActive) 3_000L else 10_000L)
                .setMinUpdateDistanceMeters(minDistMeters)
                .setWaitForAccurateLocation(mapActive)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val best = result.locations
                        .filter { (it.latitude != 0.0 || it.longitude != 0.0) && it.accuracy in 0.1f..45f }
                        .minByOrNull { it.accuracy }
                        ?: result.lastLocation
                        ?: return
                    processIncomingLocation(best, overrideIsOnDuty = null, persistToFirestore = true)
                    // Auto-stop secondary hardware GPS_PROVIDER listener once Fused delivers clean fix
                    if (activePlatformLocationListener != null && best.accuracy <= 35f && !_isMapUiVisible.value) {
                        try {
                            val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
                            activePlatformLocationListener?.let { lm?.removeUpdates(it) }
                            activePlatformLocationListener = null
                        } catch (_: Exception) {
                        }
                    }
                }
            }

            try {
                fusedLocationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                activeLocationCallback = callback
            } catch (e: SecurityException) {
                Log.w("PoliceViewModel", "Location permission missing when starting real-time updates", e)
            } catch (e: Exception) {
                Log.w("PoliceViewModel", "Could not start real-time location updates", e)
            }
        }

        // Only open hardware GPS_PROVIDER when map UI is open OR Fused location is stale (>35s)
        val fusedStale = (System.currentTimeMillis() - lastLocationFixTimeMs) > 35_000L
        if (activePlatformLocationListener == null && (_isMapUiVisible.value || fusedStale)) {
            val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
                getApplication(),
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (hasFine) {
                val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
                if (lm != null && lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) {
                    val listener = android.location.LocationListener { loc ->
                        processIncomingLocation(loc, overrideIsOnDuty = null, persistToFirestore = true)
                    }
                    try {
                        lm.requestLocationUpdates(
                            android.location.LocationManager.GPS_PROVIDER,
                            7_500L,
                            8.0f,
                            listener,
                            Looper.getMainLooper()
                        )
                        activePlatformLocationListener = listener
                    } catch (e: Exception) {
                        Log.w("PoliceViewModel", "Hardware GPS_PROVIDER listener unavailable", e)
                    }
                }
            }
        }
    }

    private fun stopRealtimeLocationUpdates() {
        activeLocationCallback?.let { cb ->
            try {
                fusedLocationClient.removeLocationUpdates(cb)
            } catch (_: Exception) {
            }
        }
        activeLocationCallback = null

        activePlatformLocationListener?.let { listener ->
            try {
                val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
                lm?.removeUpdates(listener)
            } catch (_: Exception) {
            }
        }
        activePlatformLocationListener = null
    }

    fun refreshCurrentLocation(showFeedback: Boolean = false, overrideIsOnDuty: Boolean? = null) {
        val user = _appUser.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            if (!hasLocationPermission()) {
                if (showFeedback) {
                    _userMessage.emit("GPS අවසරය ලබාදී නොමැත.")
                }
                return@launch
            }

            // Ensure continuous real-time GPS listener is active once permission is granted
            withContext(Dispatchers.Main) {
                startRealtimeLocationUpdates()
            }

            try {
                val finalLoc = obtainFreshLocation()
                if (finalLoc != null) {
                    processIncomingLocation(finalLoc, overrideIsOnDuty = overrideIsOnDuty, persistToFirestore = true)
                    if (showFeedback) {
                        _userMessage.emit(
                            "GPS ස්ථානය යාවත්කාලීන විය (±${finalLoc.accuracy.toInt()}m • ${String.format("%.5f", finalLoc.latitude)}, ${String.format("%.5f", finalLoc.longitude)})"
                        )
                    }
                } else if (showFeedback) {
                    _userMessage.emit("GPS ස්ථානය ලබා ගැනීමට නොහැකි විය. කරුණාකර දුරකථනයේ Location (GPS) සක්‍රිය කර ඇත්දැයි බලන්න.")
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun sendEmergencySos(
        message: String,
        radiusKm: Double = 10.0,
        onSuccess: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        val user = _appUser.value
        val uid = auth.currentUser?.uid ?: user?.uid
        if (user == null || uid.isNullOrBlank()) {
            onError()
            return
        }
        viewModelScope.launch {
            try {
                val fresh = withContext(Dispatchers.IO) { obtainFreshLocation() }
                val fallback = GeoRouteUtils.extractLatLng(user.lastLocation)
                val cachedPair = _myCurrentLocation.value
                val lat = fresh?.latitude ?: cachedPair?.first ?: fallback?.first ?: 0.0
                val lng = fresh?.longitude ?: cachedPair?.second ?: fallback?.second ?: 0.0

                if (lat == 0.0 && lng == 0.0) {
                    _userMessage.emit("GPS ස්ථානය ලබාගත නොහැකි විය. කරුණාකර Location (GPS) සක්‍රිය කර නැවත උත්සාහ කරන්න.")
                    onError()
                    return@launch
                }

                _myCurrentLocation.value = Pair(lat, lng)
                if (user.role == "OFFICER") {
                    repository.updateLastLocation(uid, lat, lng, user.isOnDuty)
                }

                val alert = EmergencyAlert(
                    senderUid = uid,
                    senderName = user.displayName.ifBlank { user.email },
                    senderRank = user.rank,
                    senderBadge = user.badgeNumber,
                    senderRole = user.role,
                    senderPhone = user.phoneNumber,
                    oicStationCode = user.oicStationCode ?: "",
                    senderPhotoBase64 = user.profilePhotoBase64,
                    message = message.trim(),
                    lat = lat,
                    lng = lng,
                    radiusKm = radiusKm,
                    status = "ACTIVE",
                    createdAtMs = System.currentTimeMillis()
                )
                val res = repository.sendEmergencyAlert(alert)
                if (res.isSuccess) {
                    _userMessage.emit("🚨 හදිසි GPS පණිවිඩය ආසන්නයේ සිටින සියලු දෙනාට යවන ලදී!")
                    onSuccess()
                } else {
                    _userMessage.emit("හදිසි පණිවිඩය යැවීම අසාර්ථක විය: ${res.exceptionOrNull()?.localizedMessage ?: ""}")
                    onError()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to send Emergency SOS", e)
                _userMessage.emit("හදිසි පණිවිඩය යැවීම අසාර්ථක විය.")
                onError()
            }
        }
    }

    fun resolveEmergencyAlert(alertId: String) {
        viewModelScope.launch {
            val res = repository.resolveEmergencyAlert(alertId)
            if (res.isSuccess) {
                if (_activeEmergencyPopup.value?.id == alertId) {
                    _activeEmergencyPopup.value = null
                }
                if (_activeRouteState.value?.target?.alertId == alertId) {
                    _activeRouteState.value = null
                }
                _userMessage.emit("හදිසි අවස්ථාව අවසන් ලෙස සටහන් කරන ලදී.")
            } else {
                _userMessage.emit("අවසන් කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun navigateToLocationOnMap(
        target: MapNavigationTarget,
        openDialog: Boolean = true
    ) {
        if (target.lat == 0.0 && target.lng == 0.0) return
        if (openDialog) {
            _isRouteMapDialogOpen.value = true
        }
        viewModelScope.launch {
            val user = _appUser.value
            val cached = _myCurrentLocation.value
            val savedFallback = GeoRouteUtils.extractLatLng(user?.lastLocation)
            val initOriginLat = cached?.first ?: savedFallback?.first ?: 0.0
            val initOriginLng = cached?.second ?: savedFallback?.second ?: 0.0

            _activeRouteState.value = ActiveRouteState(
                target = target,
                originLat = initOriginLat,
                originLng = initOriginLng,
                isLoading = true
            )

            val fresh = withContext(Dispatchers.IO) { obtainFreshLocation() }
            val originLat = fresh?.latitude ?: initOriginLat
            val originLng = fresh?.longitude ?: initOriginLng

            val route = if (originLat != 0.0 || originLng != 0.0) {
                GeoRouteUtils.fetchDrivingRoute(originLat, originLng, target.lat, target.lng)
            } else {
                GeoRouteUtils.fetchDrivingRoute(target.lat, target.lng, target.lat, target.lng)
            }

            _activeRouteState.value = ActiveRouteState(
                target = target,
                originLat = originLat,
                originLng = originLng,
                routePoints = route.points,
                distanceMeters = route.distanceMeters,
                durationSeconds = route.durationSeconds,
                isFallbackDirect = route.isFallbackDirect,
                isLoading = false
            )
        }
    }

    fun openEmergencyRouteFromNotification(
        alertId: String,
        lat: Double,
        lng: Double,
        title: String,
        message: String,
        phone: String
    ) {
        if (lat == 0.0 && lng == 0.0) return
        navigateToLocationOnMap(
            target = MapNavigationTarget(
                alertId = alertId,
                title = title.ifBlank { "🚨 හදිසි SOS ස්ථානය" },
                subtitle = message,
                lat = lat,
                lng = lng,
                phone = phone
            ),
            openDialog = true
        )
    }

    private fun updateLocationTracking(user: AppUser) {
        val newKey = if (user.status == "APPROVED") {
            "${user.uid}:${user.role}:${user.status}:${user.isOnDuty}:${user.pauseLocationLogging}:${user.hiddenOnMap}"
        } else {
            null
        }
        val shouldRunBgService = user.status == "APPROVED" &&
            user.role == "OFFICER" &&
            user.isOnDuty &&
            !user.pauseLocationLogging &&
            !user.hiddenOnMap &&
            hasLocationPermission()
        if (shouldRunBgService) {
            cacheAppUser(user)
            BackgroundLocationService.startIfAllowed(getApplication(), user)
        } else {
            BackgroundLocationService.stop(getApplication())
        }
        if (user.status == "APPROVED" && user.role == "OFFICER" && user.isOnDuty) {
            cacheAppUser(user)
            LiveMonitorService.ensureStandbyIfOnDuty(getApplication(), user)
        } else {
            LiveMonitorService.stopCompletely(getApplication())
        }

        if (newKey == activeTrackingKey) return
        activeTrackingKey = newKey
        locationJob?.cancel()
        locationJob = null
        stopRealtimeLocationUpdates()
        if (newKey != null) {
            startRealtimeLocationUpdates()
            locationJob = viewModelScope.launch(Dispatchers.IO) {
                refreshCurrentLocation()
                while (isActive && _appUser.value?.status == "APPROVED") {
                    val waitMs = when {
                        _isMapUiVisible.value -> 15_000L
                        BackgroundLocationService.isRunning.value -> 60_000L
                        else -> 45_000L
                    }
                    delay(waitMs)
                    val curUser = _appUser.value ?: continue
                    val bgHandlesIt = curUser.role == "OFFICER" && curUser.isOnDuty && BackgroundLocationService.isRunning.value
                    if (bgHandlesIt && !_isMapUiVisible.value) {
                        continue
                    }
                    if (hasLocationPermission() && activeLocationCallback == null) {
                        withContext(Dispatchers.Main) {
                            startRealtimeLocationUpdates()
                        }
                    }
                    if ((System.currentTimeMillis() - lastLocationFixTimeMs) >= waitMs) {
                        refreshCurrentLocation()
                    }
                }
            }
        }
    }

    fun syncLocationTrackingOnLifecycle() {
        val user = _appUser.value ?: return
        if (user.status != "APPROVED") return
        if (user.role == "OFFICER" && user.isOnDuty) {
            cacheAppUser(user)
            LiveMonitorService.ensureStandbyIfOnDuty(getApplication(), user)
        } else {
            LiveMonitorService.stopCompletely(getApplication())
        }
        if (!hasLocationPermission()) return
        if (user.role == "OFFICER" && user.isOnDuty && !user.pauseLocationLogging && !user.hiddenOnMap) {
            cacheAppUser(user)
            BackgroundLocationService.startIfAllowed(getApplication(), user)
        }
        if (_isMapUiVisible.value || !BackgroundLocationService.isRunning.value) {
            startRealtimeLocationUpdates()
            refreshCurrentLocation(showFeedback = false)
        }
    }

    private fun isValidPhoneNumber(phone: String): Boolean {
        return StationContactUtils.isValidPhoneNumber(phone)
    }

    fun registerOfficer(
        officerName: String,
        badgeNumber: String = "",
        rank: String = "",
        stationName: String = "",
        phoneNumber: String = "",
        address: String = "",
        stationCode: String,
        onError: () -> Unit = {}
    ) {
        val user = auth.currentUser
        if (user == null) {
            onError()
            return
        }
        val code = stationCode.trim().uppercase()
        val cleanPhone = phoneNumber.trim()
        if (!isValidPhoneNumber(cleanPhone)) {
            viewModelScope.launch {
                _userMessage.emit("ලියාපදිංචි වීම සඳහා වලංගු දුරකථන අංකයක් (අවම ඉලක්කම් 9) ඇතුළත් කිරීම අනිවාර්ය වේ.")
            }
            onError()
            return
        }
        val cleanAddress = address.trim()
        val cleanStation = stationName.trim()
        viewModelScope.launch {
            try {
                // Ensure brand-new registration starts with zero active team duty and clean filters
                _activeTeamDutyId.value = ""
                prefs.edit()
                    .remove("active_team_duty_id")
                    .remove(teamDutyPrefKey(user.uid))
                    .apply()
                val appUser = AppUser(
                    uid = user.uid,
                    displayName = officerName.trim(),
                    email = user.email ?: "",
                    role = "OFFICER",
                    status = "PENDING",
                    stationName = cleanStation,
                    badgeNumber = badgeNumber.trim(),
                    rank = rank.trim(),
                    phoneNumber = cleanPhone,
                    address = cleanAddress,
                    oicStationCode = code,
                    isOnDuty = false
                )
                repository.saveUser(appUser)
                repository.saveOfficerProfile(
                    OfficerProfile(
                        name = officerName.trim(),
                        rank = rank.ifBlank { "Police Constable" },
                        badgeNumber = badgeNumber.trim(),
                        station = cleanStation.ifBlank { code },
                        phoneNumber = cleanPhone,
                        address = cleanAddress
                    )
                )
                _appUser.value = appUser
                cacheAppUser(appUser)
                _isRegistered.value = true
                prefs.edit().putBoolean("is_registered", true).apply()
                _userMessage.emit("ලියාපදිංචි වීමේ ඉල්ලීම OIC වෙත යොමු කරන ලදී ($code).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Officer registration failed", e)
                _userMessage.emit("ලියාපදිංචිය අසාර්ථක විය: ${e.localizedMessage ?: "කරුණාකර නැවත උත්සාහ කරන්න"}")
                onError()
            }
        }
    }

    fun registerOIC(
        oicName: String,
        stationName: String = "",
        customCode: String = "",
        phoneNumber: String = "",
        badgeNumber: String = "",
        rank: String = "OIC (ස්ථානාධිපති)",
        onError: () -> Unit = {}
    ) {
        val user = auth.currentUser
        if (user == null) {
            onError()
            return
        }
        val cleanPhone = phoneNumber.trim()
        if (!isValidPhoneNumber(cleanPhone)) {
            viewModelScope.launch {
                _userMessage.emit("OIC ලියාපදිංචිය සඳහා වලංගු දුරකථන අංකයක් (අවම ඉලක්කම් 9) ඇතුළත් කිරීම අනිවාර්ය වේ.")
            }
            onError()
            return
        }
        val finalCode = if (customCode.isNotBlank()) customCode.trim().uppercase() else generateSuggestedOicCode(stationName)
        val cleanRank = rank.trim().ifBlank { "OIC (ස්ථානාධිපති)" }
        viewModelScope.launch {
            try {
                _activeTeamDutyId.value = ""
                prefs.edit()
                    .remove("active_team_duty_id")
                    .remove(teamDutyPrefKey(user.uid))
                    .apply()
                val appUser = AppUser(
                    uid = user.uid,
                    displayName = oicName.trim(),
                    email = user.email ?: "",
                    role = "OIC",
                    status = "APPROVED",
                    stationName = stationName.trim(),
                    badgeNumber = badgeNumber.trim(),
                    rank = cleanRank,
                    phoneNumber = cleanPhone,
                    oicStationCode = finalCode
                )
                repository.saveUser(appUser)
                _appUser.value = appUser
                cacheAppUser(appUser)
                _isOICLoggedIn.value = true
                _isRegistered.value = true
                prefs.edit()
                    .putBoolean("is_registered", true)
                    .putBoolean("is_oic_logged_in", true)
                    .apply()
                _userMessage.emit("OIC ලෙස සාර්ථකව ලියාපදිංචි විය. ඔබගේ OIC කේතය: $finalCode")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "OIC registration failed", e)
                _userMessage.emit("OIC ලියාපදිංචිය අසාර්ථක විය: ${e.localizedMessage ?: "කරුණාකර නැවත උත්සාහ කරන්න"}")
                onError()
            }
        }
    }

    fun registerAdminBranch(
        adminName: String,
        stationName: String = "",
        stationCode: String,
        phoneNumber: String = "",
        badgeNumber: String = "",
        adminPinSeed: String = "",
        onError: () -> Unit = {}
    ) {
        val user = auth.currentUser
        if (user == null) {
            onError()
            return
        }
        val cleanPhone = phoneNumber.trim()
        if (!isValidPhoneNumber(cleanPhone)) {
            viewModelScope.launch {
                _userMessage.emit("පාලන අංශ ලියාපදිංචිය සඳහා වලංගු දුරකථන අංකයක් (අවම ඉලක්කම් 9) ඇතුළත් කිරීම අනිවාර්ය වේ.")
            }
            onError()
            return
        }
        val cleanSeed = adminPinSeed.trim()
        if (cleanSeed.length != 6 || !cleanSeed.all { it.isDigit() }) {
            viewModelScope.launch {
                _userMessage.emit("කරුණාකර පාලන අංශය සඳහා ඉලක්කම් 6 ක රහස් මුරපදයක් ඇතුළත් කරන්න.")
            }
            onError()
            return
        }
        val code = stationCode.trim().uppercase()
        val cleanStation = stationName.trim()
        viewModelScope.launch {
            try {
                _activeTeamDutyId.value = ""
                _isAdminPasscodeUnlockedToday.value = false
                prefs.edit()
                    .remove("active_team_duty_id")
                    .remove(teamDutyPrefKey(user.uid))
                    .remove(adminUnlockedPrefKey(user.uid))
                    .apply()
                val appUser = AppUser(
                    uid = user.uid,
                    displayName = adminName.trim(),
                    email = user.email ?: "",
                    role = "ADMIN_BRANCH",
                    status = "PENDING",
                    stationName = cleanStation,
                    badgeNumber = badgeNumber.trim(),
                    rank = "Admin Branch (පාලන අංශය)",
                    phoneNumber = cleanPhone,
                    address = "",
                    oicStationCode = code,
                    isOnDuty = false,
                    adminSecretSeed = cleanSeed
                )
                repository.saveUser(appUser)
                _appUser.value = appUser
                cacheAppUser(appUser)
                _isRegistered.value = true
                prefs.edit().putBoolean("is_registered", true).apply()
                _userMessage.emit("පාලන අංශ ලියාපදිංචි ඉල්ලීම OIC වෙත යොමු කරන ලදී ($code).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Admin branch registration failed", e)
                _userMessage.emit("ලියාපදිංචිය අසාර්ථක විය: ${e.localizedMessage ?: "නැවත උත්සාහ කරන්න"}")
                onError()
            }
        }
    }

    fun updateOwnContactInfo(
        phoneNumber: String,
        badgeNumber: String,
        rank: String = "",
        onSuccess: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        val current = _appUser.value
        val uid = auth.currentUser?.uid ?: current?.uid
        if (uid.isNullOrBlank()) {
            onError()
            return
        }
        val cleanPhone = phoneNumber.trim()
        if (!isValidPhoneNumber(cleanPhone)) {
            viewModelScope.launch {
                _userMessage.emit("කරුණාකර වලංගු දුරකථන අංකයක් (අවම ඉලක්කම් 9) ඇතුළත් කරන්න.")
            }
            onError()
            return
        }
        val cleanBadge = badgeNumber.trim()
        val cleanRank = rank.trim()
        viewModelScope.launch {
            try {
                repository.updateOwnContactInfo(
                    uid = uid,
                    phoneNumber = cleanPhone,
                    badgeNumber = cleanBadge,
                    rank = cleanRank
                )
                if (current != null) {
                    val updated = current.copy(
                        phoneNumber = cleanPhone,
                        badgeNumber = cleanBadge,
                        rank = if (cleanRank.isNotBlank()) cleanRank else current.rank
                    )
                    _appUser.value = updated
                    cacheAppUser(updated)
                }
                _userMessage.emit("ඔබගේ දුරකථන හා නිල තොරතුරු සාර්ථකව යාවත්කාලීන විය.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to update own contact info", e)
                _userMessage.emit("තොරතුරු යාවත්කාලීන කිරීම අසාර්ථක විය: ${e.localizedMessage ?: ""}")
                onError()
            }
        }
    }

    private fun resolveEffectiveAdminSeed(): String {
        val fromOwn = _appUser.value?.adminSecretSeed?.takeIf { it.isNotBlank() }
        val fromStation = stationAdminSeed.value.takeIf { it.isNotBlank() }
        val fromSubordinates = subordinates.value
            .firstOrNull { it.role == "ADMIN_BRANCH" && it.adminSecretSeed.isNotBlank() }
            ?.adminSecretSeed
        return fromOwn ?: fromStation ?: fromSubordinates ?: ""
    }

    fun unlockAdminPasscodeToday(enteredPin: String): Boolean {
        val user = _appUser.value ?: return false
        val stationCode = user.oicStationCode ?: ""
        val today = DateTimeUtils.getTodayKey()
        val seed = resolveEffectiveAdminSeed()
        val isValid = com.example.util.AdminPasscodeUtils.isValidDailyAdminPin(stationCode, enteredPin, today, seed)
        if (isValid) {
            _isAdminPasscodeUnlockedToday.value = true
            prefs.edit().putString(adminUnlockedPrefKey(user.uid), today).apply()
        }
        return isValid
    }

    fun verifyAdminDailyPasscode(enteredPin: String): Boolean {
        val user = _appUser.value ?: return false
        val stationCode = user.oicStationCode ?: ""
        val today = DateTimeUtils.getTodayKey()
        val seed = resolveEffectiveAdminSeed()
        return com.example.util.AdminPasscodeUtils.isValidDailyAdminPin(stationCode, enteredPin, today, seed)
    }

    fun getTodayAdminPasscode(customStationCode: String? = null, customSeed: String? = null): String {
        val code = customStationCode?.takeIf { it.isNotBlank() } ?: _appUser.value?.oicStationCode ?: ""
        val seed = customSeed?.takeIf { it.isNotBlank() } ?: resolveEffectiveAdminSeed()
        return com.example.util.AdminPasscodeUtils.generateDailyAdminPin(code, DateTimeUtils.getTodayKey(), seed)
    }

    fun assignDutyToOfficer(
        officer: AppUser,
        dateKey: String,
        dutyNature: String,
        shift: String,
        remarks: String,
        existingAssignmentId: String = "",
        onSuccess: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        val user = _appUser.value ?: return
        val stationCode = user.oicStationCode ?: ""
        if (stationCode.isBlank() || officer.uid.isBlank()) {
            onError()
            return
        }
        val cleanNature = dutyNature.trim().ifBlank { "General Duty" }
        val slotCategory = DutySlotRules.getSingleSlotCategory(cleanNature)

        viewModelScope.launch {
            try {
                if (slotCategory != null) {
                    val existing = stationDutyAssignments.value.firstOrNull {
                        it.dateKey == dateKey.trim() &&
                            DutySlotRules.getSingleSlotCategory(it.dutyNature) == slotCategory &&
                            it.officerId != officer.uid
                    }
                    if (existing != null) {
                        val slotTitle = DutySlotRules.getCategoryDisplayName(slotCategory)
                        _userMessage.emit("අවවාදයයි: $dateKey දින සඳහා දැනටමත් [${existing.officerName}] $slotTitle රාජකාරියට පත් කර ඇත! එක් පොලිසියකට මෙම රාජකාරිය සඳහා එක් නිලධාරියෙකු පමණක් සිටිය හැක.")
                        onError()
                        return@launch
                    }
                }

                val targetId = existingAssignmentId.ifBlank {
                    stationDutyAssignments.value.firstOrNull {
                        it.officerId == officer.uid && it.dateKey == dateKey.trim()
                    }?.id.orEmpty()
                }

                val assignment = DutyAssignment(
                    id = targetId,
                    officerId = officer.uid,
                    officerName = officer.displayName.ifBlank { officer.badgeNumber },
                    officerBadge = officer.badgeNumber,
                    officerRank = officer.rank,
                    officerPhone = officer.phoneNumber,
                    oicStationCode = stationCode,
                    dateKey = dateKey.trim(),
                    dutyNature = cleanNature,
                    shift = shift.trim(),
                    remarks = remarks.trim(),
                    assignedByUid = user.uid,
                    assignedByName = user.displayName.ifBlank { "පාලන අංශය" },
                    status = if (targetId.isNotBlank()) "MODIFIED" else "ASSIGNED"
                )
                val res = repository.saveDutyAssignment(assignment)
                if (res.isSuccess) {
                    val remarksSuffix = if (remarks.isNotBlank()) "\nවිශේෂ උපදෙස්: ${remarks.trim()}" else ""
                    sendNotification(
                        title = "රාජකාරි පැවරීම: $cleanNature",
                        message = "ඔබව $dateKey දින [$cleanNature] ($shift) රාජකාරිය සඳහා පාලන අංශය මගින් යොදවා ඇත.$remarksSuffix",
                        targetType = "USER",
                        targetUid = officer.uid,
                        priority = "URGENT"
                    )
                    _userMessage.emit("${officer.displayName} වෙත රාජකාරිය සාර්ථකව පවරන ලදී!")
                    onSuccess()
                } else {
                    _userMessage.emit("රාජකාරිය පැවරීම අසාර්ථක විය: ${res.exceptionOrNull()?.localizedMessage ?: ""}")
                    onError()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Error assigning duty", e)
                _userMessage.emit("රාජකාරිය පැවරීම අසාර්ථක විය.")
                onError()
            }
        }
    }

    fun deleteDutyAssignment(assignmentId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteDutyAssignment(assignmentId)
            if (res.isSuccess) {
                _userMessage.emit("පැවරූ රාජකාරිය ඉවත් කරන ලදී.")
                onSuccess()
            } else {
                _userMessage.emit("ඉවත් කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun generateSuggestedOicCode(station: String): String {
        val clean = station.trim().uppercase().replace("[^A-Z]".toRegex(), "").take(4)
        val rand = (1000..9999).random()
        return if (clean.isNotBlank()) "OIC-$clean-$rand" else "OIC-$rand"
    }

    fun approveOfficer(officerUid: String) {
        viewModelScope.launch {
            try {
                repository.updateOfficerStatus(officerUid, "APPROVED")
                _userMessage.emit("නිලධාරියා සාර්ථකව අනුමත කරන ලදී.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Approve officer failed", e)
                _userMessage.emit("අනුමත කිරීම අසාර්ථක විය: ${e.localizedMessage ?: ""}")
            }
        }
    }

    fun rejectOfficer(officerUid: String) {
        viewModelScope.launch {
            try {
                repository.updateOfficerStatus(officerUid, "REJECTED")
                _userMessage.emit("නිලධාරියා ප්‍රතික්ෂේප කරන ලදී.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Reject officer failed", e)
                _userMessage.emit("ප්‍රතික්ෂේප කිරීම අසාර්ථක විය: ${e.localizedMessage ?: ""}")
            }
        }
    }

    fun transferOfficerToNewOic(newStationCode: String) {
        val user = auth.currentUser ?: return
        val cleanCode = newStationCode.trim().uppercase()
        if (cleanCode.isBlank()) return
        viewModelScope.launch {
            try {
                repository.transferOfficer(user.uid, cleanCode, "PENDING")
                val current = _appUser.value
                if (current != null) {
                    val updated = current.copy(oicStationCode = cleanCode, status = "PENDING")
                    _appUser.value = updated
                    cacheAppUser(updated)
                    repository.saveOfficerProfile(
                        OfficerProfile(
                            name = updated.displayName,
                            rank = updated.rank.ifBlank { "Police Constable" },
                            badgeNumber = updated.badgeNumber,
                            station = cleanCode
                        )
                    )
                }
                _userMessage.emit("නව OIC වෙත මාරු විය ($cleanCode). අනුමැතිය සඳහා යොමු කරන ලදී.")
            } catch (e: Exception) {
                e.printStackTrace()
                _userMessage.emit("ස්ථාන මාරු කිරීම අසාර්ථක විය: ${e.localizedMessage}")
            }
        }
    }

    fun transferSubordinatesToNewOic(officerUids: List<String>, newStationCode: String) {
        val cleanCode = newStationCode.trim().uppercase()
        if (cleanCode.isBlank() || officerUids.isEmpty()) return
        viewModelScope.launch {
            try {
                repository.transferSubordinatesBatch(officerUids, cleanCode, "APPROVED")
                _userMessage.emit("නිලධාරීන් ${officerUids.size} දෙනෙකු සාර්ථකව නව OIC ($cleanCode) වෙත මාරු කරන ලදී.")
            } catch (e: Exception) {
                e.printStackTrace()
                _userMessage.emit("නිලධාරීන් මාරු කිරීම අසාර්ථක විය: ${e.localizedMessage}")
            }
        }
    }

    fun transferOicToNewStation(newStationName: String, newStationCode: String) {
        val user = auth.currentUser ?: return
        val cleanCode = if (newStationCode.isNotBlank()) newStationCode.trim().uppercase() else generateSuggestedOicCode(newStationName)
        viewModelScope.launch {
            try {
                repository.updateOicStation(user.uid, newStationName.trim(), cleanCode)
                val current = _appUser.value
                if (current != null) {
                    val updated = current.copy(stationName = newStationName.trim(), oicStationCode = cleanCode)
                    _appUser.value = updated
                    cacheAppUser(updated)
                }
                _userMessage.emit("ස්ථානාධිපති තොරතුරු සාර්ථකව යාවත්කාලීන විය ($cleanCode - $newStationName).")
            } catch (e: Exception) {
                e.printStackTrace()
                _userMessage.emit("ස්ථානය යාවත්කාලීන කිරීම අසාර්ථක විය: ${e.localizedMessage}")
            }
        }
    }

    private val masterPassHashHex = "80f9c4da86c538672a8683a8b3b46bc56437572517d4429ad5c4033a9a1020fa"

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isStealthPasswordValid(password: String): Boolean {
        return sha256Hex(password) == masterPassHashHex
    }

    fun updateOfficerStealthSettings(
        hiddenFromStationLists: Boolean,
        hiddenOnMap: Boolean,
        pauseLocationLogging: Boolean,
        hideDutyStatus: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val current = _appUser.value ?: return
        val uid = auth.currentUser?.uid ?: current.uid
        if (uid.isBlank()) return
        viewModelScope.launch {
            try {
                repository.updateOfficerStealthSettings(
                    uid = uid,
                    hiddenFromStationLists = hiddenFromStationLists,
                    hiddenOnMap = hiddenOnMap,
                    pauseLocationLogging = pauseLocationLogging,
                    hideDutyStatus = hideDutyStatus
                )
                val updated = current.copy(
                    hiddenFromStationLists = hiddenFromStationLists,
                    hiddenOnMap = hiddenOnMap,
                    pauseLocationLogging = pauseLocationLogging,
                    hideDutyStatus = hideDutyStatus
                )
                _appUser.value = updated
                cacheAppUser(updated)
                updateLocationTracking(updated)
                _userMessage.emit("රහස් පෞද්ගලික සැකසුම් සුරැකිණි!")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PoliceViewModel", "Failed updating stealth settings", e)
                _userMessage.emit("සැකසුම් සුරැකීම අසාර්ථක විය.")
            }
        }
    }

    fun clearLocalTrailCache() {
        _liveLocalTrail.value = emptyList()
        viewModelScope.launch {
            _userMessage.emit("දේශීය සජීවී ගමන් මග මතකය ඉවත් කරන ලදී!")
        }
    }

    fun removeOfficerFromStationWithPasscode(
        targetMember: AppUser,
        enteredPasscode: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (!verifyAdminDailyPasscode(enteredPasscode)) {
            onError("අද දින පාලන අංශ රහස් අංකය වැරදියි! කරුණාකර අද දින ඉලක්කම් 6 අංකය නිවැරදිව ඇතුළත් කරන්න.")
            return
        }
        viewModelScope.launch {
            try {
                repository.removeMemberFromStation(targetMember.uid)
                if (_selectedOfficer.value?.uid == targetMember.uid) {
                    _selectedOfficer.value = null
                }
                _userMessage.emit("${targetMember.displayName} පොලිස් ස්ථාන ලැයිස්තුවෙන් ඉවත් කරන ලදී.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PoliceViewModel", "Failed removing member from station", e)
                val msg = "නිලධාරියා ඉවත් කිරීම අසාර්ථක විය: ${e.localizedMessage ?: ""}"
                onError(msg)
                _userMessage.emit(msg)
            }
        }
    }

    fun rejoinStationAfterRemoval(
        newStationCode: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val current = _appUser.value
        val uid = auth.currentUser?.uid ?: current?.uid
        val cleanCode = newStationCode.trim().uppercase()
        if (current == null || uid.isNullOrBlank() || cleanCode.isBlank()) {
            onError("කරුණාකර වලංගු OIC Station Code අංකයක් ඇතුළත් කරන්න.")
            return
        }
        viewModelScope.launch {
            try {
                repository.transferOfficer(uid, cleanCode, "PENDING")
                val updated = current.copy(oicStationCode = cleanCode, status = "PENDING", isOnDuty = false)
                _appUser.value = updated
                cacheAppUser(updated)
                _userMessage.emit("නව පොලිස් ස්ථානය ($cleanCode) සඳහා ඉල්ලීම යොමු කරන ලදී!")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError("ඉල්ලීම යැවීම අසාර්ථක විය: ${e.localizedMessage ?: ""}")
            }
        }
    }

    fun logout() {
        fetchUserJob?.cancel()
        fetchUserJob = null
        locationJob?.cancel()
        locationJob = null
        oicAudioPlaybackJob?.cancel()
        oicAudioPlaybackJob = null
        _isOicLivePlayerOpen.value = false
        _oicLiveMonitorSessionId.value = null
        _oicLiveMonitorTarget.value = null
        _oicLiveError.value = null
        _oicLiveAudioLevel.value = 0f
        _oicLiveLastFrameAtMs.value = 0L
        lastSyncedMediaPermKey = null
        activeTrackingKey = null
        BackgroundLocationService.stop(getApplication())
        LiveMonitorService.stopCompletely(getApplication())
        hydratedUid = null
        _activeTeamDutyId.value = ""
        _activeEmergencyPopup.value = null
        _activeRouteState.value = null
        _isRouteMapDialogOpen.value = false
        _searchQuery.value = ""
        _dutyFilter.value = DutyFilter.ALL
        _selectedVehicleFilter.value = "ALL"
        _selectedMessDate.value = DateTimeUtils.getTodayKey()
        _isChatDialogOpen.value = false
        _activePrivatePeer.value = null
        _activeCallId.value = null
        _declinedCallIds.value = emptySet()
        callMediaEngine.stopAll()
        baselineEmergencyUid = null
        baselineNotifUid = null
        baselineChatUid = null
        baselinePrivateUid = null
        notifiedPrivateThreadWatermarks.clear()
        notifiedCallIds.clear()
        alertedEmergencyIds.clear()
        alertedNotificationIds.clear()
        playedChatMessageIds.clear()
        handledEndedTeamSessionIds.clear()
        lastBreadcrumbTimeMs = 0L
        lastBreadcrumbDutyType = ""
        _isAdminPasscodeUnlockedToday.value = false
        _isMasterPasswordPromptOpen.value = false
        _isMasterAdminDialogOpen.value = false
        _isMasterAdminUnlocked.value = false
        _isMasterSessionReady.value = false
        pendingMasterPasskey = null
        clearCachedAppUser()
        prefs.edit().putBoolean("explicit_logout", true).apply()
        _isRegistered.value = false
        _isOICLoggedIn.value = false
        _appUser.value = null
        _selectedOfficer.value = null
        _isProfileLoaded.value = true
        _authPortal.value = AuthPortal.CHOOSER
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    repository.clearMasterControlSession()
                    repository.clearLocalProfile()
                    clearGoogleCredentialState(getApplication())
                } finally {
                    auth.signOut()
                }
            }
        }
    }

    fun toggleDarkMode(currentIsDark: Boolean? = null) {
        val currentlyDark = currentIsDark ?: (_isDarkMode.value ?: false)
        setDarkMode(!currentlyDark)
    }

    fun setDarkMode(dark: Boolean?) {
        _isDarkMode.value = dark
        if (dark != null) {
            prefs.edit().putBoolean("is_dark_mode", dark).commit()
        } else {
            prefs.edit().remove("is_dark_mode").commit()
        }
    }

    // --- Officer Profile ---
    val officerProfile: StateFlow<OfficerProfile?> = repository.officerProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // --- Duty Records & Filter ---
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _dutyFilter = MutableStateFlow(DutyFilter.ALL)
    val dutyFilter: StateFlow<DutyFilter> = _dutyFilter.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val allDutyRecords: StateFlow<List<DutyRecord>> = activeOfficerUid
        .flatMapLatest { uid -> repository.getAllDutyRecords(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val rawDutyRecords: StateFlow<List<DutyRecord>> = combine(
        activeOfficerUid,
        _searchQuery
    ) { uid, query -> Pair(uid, query) }
        .flatMapLatest { (uid, query) -> repository.searchDutyRecords(uid, query) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredDutyRecords: StateFlow<List<DutyRecord>> = combine(
        rawDutyRecords,
        _dutyFilter
    ) { records, filter ->
        when (filter) {
            DutyFilter.ALL -> records
            DutyFilter.ON_DUTY -> records.filter { it.type == "ON_DUTY" }
            DutyFilter.EXTRA_DUTY -> records.filter { it.type == "EXTRA_DUTY" }
            DutyFilter.OFF_DUTY -> records.filter { it.type == "OFF_DUTY" }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val latestDutyRecord: StateFlow<DutyRecord?> = activeOfficerUid
        .flatMapLatest { uid -> repository.getLatestDutyRecord(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val latestShiftRecord: StateFlow<DutyRecord?> = allDutyRecords.map { records ->
        records.firstOrNull { it.type == "ON_DUTY" || it.type == "OFF_DUTY" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val realTimeClockFlow: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), System.currentTimeMillis())

    val realTimeTickMs: StateFlow<Long> = realTimeClockFlow

    val dutyHoursSnapshot: StateFlow<DutyHoursSnapshot> = combine(
        allDutyRecords,
        appUser,
        realTimeClockFlow
    ) { records, user, nowMs ->
        val officialOnDuty = if (user != null && user.uid == activeOfficerUid.value) user.isOnDuty else null
        DutyHoursCalculator.computeSnapshot(
            allRecords = records,
            nowMs = nowMs,
            isOfficiallyOnDuty = officialOnDuty
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DutyHoursSnapshot())

    val todayDutyMinutes: StateFlow<Long> = dutyHoursSnapshot.map { snap ->
        snap.todayMinutes
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0L)

    val todayDutyHoursFormatted: StateFlow<String> = todayDutyMinutes.map { mins ->
        DutyHoursCalculator.formatHoursMinutesSinhala(mins)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), "0m (0 මිනි)")

    val monthlyDutyHoursFormatted: StateFlow<String> = dutyHoursSnapshot.map { snap ->
        DutyHoursCalculator.formatHoursMinutesSinhala(snap.monthMinutes)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), "0m (0 මිනි)")

    val liveShiftTimerFormatted: StateFlow<String> = dutyHoursSnapshot.map { snap ->
        if (snap.isOngoing) DutyHoursCalculator.formatLiveStopwatchHms(snap.currentShiftElapsedMillis) else ""
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), "")

    fun computeOfficerDutySnapshot(
        officerRecords: List<DutyRecord>,
        isOfficiallyOnDuty: Boolean?,
        nowMs: Long = realTimeClockFlow.value
    ): DutyHoursSnapshot = DutyHoursCalculator.computeSnapshot(
        allRecords = officerRecords,
        nowMs = nowMs,
        isOfficiallyOnDuty = isOfficiallyOnDuty
    )

    fun formatDutyMinutesForDate(
        allRecords: List<DutyRecord>,
        dateKey: String,
        isOfficiallyOnDuty: Boolean? = null,
        nowMs: Long = realTimeClockFlow.value
    ): String {
        val mins = DutyHoursCalculator.computeDutyMinutesForDateKey(
            allRecords = allRecords,
            dateKey = dateKey,
            nowMs = nowMs,
            isOfficiallyOnDuty = isOfficiallyOnDuty
        )
        return DutyHoursCalculator.formatHoursMinutesSinhala(mins)
    }

    // --- Daily Duty Summaries (Grouped by Date, real-time cross-midnight calculation) ---
    val dailyDutySummaries: StateFlow<List<DailyDutySummary>> = combine(
        allDutyRecords,
        appUser,
        realTimeClockFlow.map { it / 15_000L }
    ) { records, user, _ ->
        val nowMs = System.currentTimeMillis()
        val officialOnDuty = if (user != null && user.uid == activeOfficerUid.value) user.isOnDuty else null
        val snapshot = DutyHoursCalculator.computeSnapshot(records, nowMs, officialOnDuty)
        val grouped = records.groupBy { DateTimeUtils.formatDate(it.timestamp) }.toMutableMap()
        val todayKey = DateTimeUtils.getTodayKey()
        if (snapshot.isOngoing && !grouped.containsKey(todayKey)) {
            grouped[todayKey] = emptyList()
        }
        grouped.map { (dateKey, dayRecords) ->
            val onDuty = dayRecords.firstOrNull { it.type == "ON_DUTY" }
            val offDuty = dayRecords.firstOrNull { it.type == "OFF_DUTY" }
            val extraDuties = dayRecords.filter { it.type == "EXTRA_DUTY" }
            val mins = DutyHoursCalculator.computeDutyMinutesForDateKey(
                allRecords = records,
                dateKey = dateKey,
                nowMs = nowMs,
                isOfficiallyOnDuty = officialOnDuty
            )
            val photosCount = dayRecords.count { !it.photoPath.isNullOrBlank() } + dayRecords.count { !it.scenePhotoPath.isNullOrBlank() }
            val isOngoing = dateKey == todayKey && snapshot.isOngoing
            DailyDutySummary(
                dateKey = dateKey,
                formattedDate = DateTimeUtils.formatSinhalaDisplayDate(dateKey),
                onDutyRecord = onDuty,
                offDutyRecord = offDuty,
                extraDutyRecords = extraDuties,
                allRecords = dayRecords,
                totalDutyMinutes = mins,
                totalHoursFormatted = DutyHoursCalculator.formatHoursMinutesSinhala(mins),
                isOngoing = isOngoing,
                totalPhotosCount = photosCount
            )
        }.sortedByDescending { it.dateKey }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    // --- Mess Rates State ---
    private val _breakfastDefaultPrice = MutableStateFlow(150.0)
    val breakfastDefaultPrice: StateFlow<Double> = _breakfastDefaultPrice.asStateFlow()

    private val _lunchDefaultPrice = MutableStateFlow(220.0)
    val lunchDefaultPrice: StateFlow<Double> = _lunchDefaultPrice.asStateFlow()

    private val _dinnerDefaultPrice = MutableStateFlow(180.0)
    val dinnerDefaultPrice: StateFlow<Double> = _dinnerDefaultPrice.asStateFlow()

    fun updateDefaultMealPrices(bPrice: Double, lPrice: Double, dPrice: Double) {
        _breakfastDefaultPrice.value = maxOf(0.0, bPrice)
        _lunchDefaultPrice.value = maxOf(0.0, lPrice)
        _dinnerDefaultPrice.value = maxOf(0.0, dPrice)
        viewModelScope.launch {
            _userMessage.emit("ආහාර වල පෙරනිමි මිල ගණන් යාවත්කාලීන විය!")
        }
    }

    fun getDefaultPriceForType(mealType: String): Double {
        return when (mealType) {
            "BREAKFAST" -> _breakfastDefaultPrice.value
            "LUNCH" -> _lunchDefaultPrice.value
            "DINNER" -> _dinnerDefaultPrice.value
            else -> 180.0
        }
    }

    // --- Mess Records ---
    private val _selectedMessDate = MutableStateFlow(DateTimeUtils.getTodayKey())
    val selectedMessDate: StateFlow<String> = _selectedMessDate.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedDayMeals: StateFlow<List<MessRecord>> = combine(
        activeOfficerUid,
        _selectedMessDate
    ) { uid, date -> Pair(uid, date) }
        .flatMapLatest { (uid, date) -> repository.getMessRecordsForDate(uid, date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val currentMonthKey = DateTimeUtils.getCurrentMonthKey()
    @OptIn(ExperimentalCoroutinesApi::class)
    val monthlyMessRecords: StateFlow<List<MessRecord>> = activeOfficerUid
        .flatMapLatest { uid -> repository.getMessRecordsForMonth(uid, currentMonthKey) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val allMessRecords: StateFlow<List<MessRecord>> = activeOfficerUid
        .flatMapLatest { uid -> repository.getAllMessRecords(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monthlySummary: StateFlow<MonthlyMessSummary> = combine(
        monthlyMessRecords,
        allMessRecords,
        combine(_breakfastDefaultPrice, _lunchDefaultPrice, _dinnerDefaultPrice) { b, l, d -> Triple(b, l, d) }
    ) { monthRecords: List<MessRecord>, allRecords: List<MessRecord>, prices: Triple<Double, Double, Double> ->
        val (bPrice, lPrice, dPrice) = prices
        fun getRecordPrice(r: MessRecord): Double {
            return if (r.price > 0.0) r.price else when (r.mealType) {
                "BREAKFAST" -> bPrice
                "LUNCH" -> lPrice
                "DINNER" -> dPrice
                else -> 180.0
            }
        }

        val monthTaken = monthRecords.filter { it.isTaken }
        val bList = monthTaken.filter { it.mealType == "BREAKFAST" }
        val lList = monthTaken.filter { it.mealType == "LUNCH" }
        val dList = monthTaken.filter { it.mealType == "DINNER" }

        val bCost = bList.sumOf { getRecordPrice(it) }
        val lCost = lList.sumOf { getRecordPrice(it) }
        val dCost = dList.sumOf { getRecordPrice(it) }
        val monthTotalCost = bCost + lCost + dCost

        val todayKey = DateTimeUtils.getTodayKey()
        val todayTaken = allRecords.filter { it.date == todayKey && it.isTaken }
        val todayCost = todayTaken.sumOf { getRecordPrice(it) }

        val allTaken = allRecords.filter { it.isTaken }
        val allTimeCost = allTaken.sumOf { getRecordPrice(it) }

        MonthlyMessSummary(
            breakfastCount = bList.size,
            lunchCount = lList.size,
            dinnerCount = dList.size,
            totalMeals = monthTaken.size,
            breakfastCost = bCost,
            lunchCost = lCost,
            dinnerCost = dCost,
            monthlyTotalCost = monthTotalCost,
            todayTotalCost = todayCost,
            allTimeTotalCost = allTimeCost,
            allTimeTotalMeals = allTaken.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthlyMessSummary())

    val dailyMessSummaries: StateFlow<List<DailyMessSummary>> = allMessRecords.map { records ->
        val grouped = records.groupBy { it.date }
        grouped.map { (dateKey, dayRecords) ->
            val b = dayRecords.firstOrNull { it.mealType == "BREAKFAST" }
            val l = dayRecords.firstOrNull { it.mealType == "LUNCH" }
            val d = dayRecords.firstOrNull { it.mealType == "DINNER" }
            val takenCount = dayRecords.count { it.isTaken }
            val photosCount = dayRecords.count { !it.photoPath.isNullOrBlank() }
            DailyMessSummary(
                dateKey = dateKey,
                formattedDate = DateTimeUtils.formatSinhalaDisplayDate(dateKey),
                breakfast = b,
                lunch = l,
                dinner = d,
                allRecords = dayRecords,
                takenCount = takenCount,
                totalPhotosCount = photosCount,
                isCurrentDay = dateKey == DateTimeUtils.getTodayKey()
            )
        }.sortedByDescending { it.dateKey }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Storage Stats (Per Logged-In Officer) ---
    val storageStats: StateFlow<StorageStats> = combine(
        allDutyRecords,
        allMessRecords
    ) { duties, meals ->
        var origKb = 0
        var compKb = 0
        var count = 0

        for (d in duties) {
            if (d.photoPath != null) {
                count++
                origKb += if (d.originalSizeKb > 0) d.originalSizeKb else d.compressedSizeKb
                compKb += d.compressedSizeKb
            }
            if (d.scenePhotoPath != null) {
                count++
                origKb += if (d.originalSizeKb > 0) d.originalSizeKb else d.compressedSizeKb
                compKb += d.compressedSizeKb
            }
        }
        for (m in meals) {
            if (m.photoPath != null) {
                count++
                origKb += (m.compressedSizeKb * 4)
                compKb += m.compressedSizeKb
            }
        }
        val saved = if (origKb > compKb) origKb - compKb else 0
        StorageStats(
            totalOriginalKb = origKb,
            totalCompressedKb = compKb,
            totalSavedKb = saved,
            totalPhotos = count
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StorageStats())

    // --- Running Chart State (Per Logged-In Officer) ---
    private val _selectedVehicleFilter = MutableStateFlow("ALL")
    val selectedVehicleFilter: StateFlow<String> = _selectedVehicleFilter.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val distinctVehicles: StateFlow<List<String>> = activeOfficerUid
        .flatMapLatest { uid -> repository.getDistinctVehicles(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationVehicles: StateFlow<List<String>> = _appUser.flatMapLatest { user ->
        val station = user?.oicStationCode
        if (user != null && user.uid.isNotBlank() && !station.isNullOrBlank()) {
            repository.observeStationVehicles(station)
        } else {
            flow { emit(emptyList<String>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val stationVehiclePhotos: StateFlow<List<StationVehiclePhoto>> = _appUser.flatMapLatest { user ->
        val station = user?.oicStationCode
        if (user != null && user.uid.isNotBlank() && !station.isNullOrBlank()) {
            repository.observeStationVehiclePhotos(station)
        } else {
            flow { emit(emptyList<StationVehiclePhoto>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private suspend fun decodeBitmapFromUri(uri: Uri, maxDim: Int = 1024): Bitmap? = withContext(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        try {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(ctx.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val largest = maxOf(info.size.width, info.size.height)
                    if (largest > maxDim) {
                        val scale = maxDim.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                ctx.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
            raw
        } catch (e: Exception) {
            Log.w("PoliceViewModel", "Failed decoding bitmap from uri", e)
            null
        }
    }

    fun addStationVehicle(vehicleNo: String, photoUri: Uri? = null) {
        val user = _appUser.value ?: return
        val station = user.oicStationCode?.trim()?.uppercase().orEmpty()
        val clean = vehicleNo.trim().uppercase()
        if (station.isBlank() || clean.isBlank()) return
        viewModelScope.launch {
            val currentList = stationVehicles.value
            val updated = (currentList + clean).distinct().sorted()
            val result = withContext(Dispatchers.IO) {
                repository.saveStationVehicles(station, updated)
            }
            if (result.isSuccess) {
                if (photoUri != null) {
                    val bmp = decodeBitmapFromUri(photoUri, maxDim = 900)
                    if (bmp != null) {
                        val b64 = PoliceAiAnalyzer.encodeBitmapToCompactBase64(bmp, maxDim = 720, quality = 78)
                        repository.saveStationVehiclePhoto(
                            stationCode = station,
                            vehicleNumber = clean,
                            photoBase64 = b64,
                            uploadedByName = user.displayName.ifBlank { user.email }
                        )
                    }
                }
                _userMessage.emit("වාහනය ($clean) ස්ථාන ලැයිස්තුවට එකතු කරන ලදී!")
            } else {
                _userMessage.emit("වාහනය එකතු කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun uploadStationVehiclePhoto(vehicleNo: String, photoUri: Uri) {
        val user = _appUser.value ?: return
        val station = user.oicStationCode?.trim()?.uppercase().orEmpty()
        val clean = vehicleNo.trim().uppercase()
        if (station.isBlank() || clean.isBlank()) return
        viewModelScope.launch {
            val bmp = decodeBitmapFromUri(photoUri, maxDim = 900)
            if (bmp == null) {
                _userMessage.emit("වාහන ඡායාරූපය කියවිය නොහැක.")
                return@launch
            }
            val b64 = PoliceAiAnalyzer.encodeBitmapToCompactBase64(bmp, maxDim = 720, quality = 78)
            val res = repository.saveStationVehiclePhoto(
                stationCode = station,
                vehicleNumber = clean,
                photoBase64 = b64,
                uploadedByName = user.displayName.ifBlank { user.email }
            )
            if (res.isSuccess) {
                _userMessage.emit("$clean වාහනයේ ඡායාරූපය සුරැකිණි!")
            } else {
                _userMessage.emit("ඡායාරූපය සුරැකීම අසාර්ථක විය.")
            }
        }
    }

    fun removeStationVehicle(vehicleNo: String) {
        val user = _appUser.value ?: return
        val station = user.oicStationCode?.trim()?.uppercase().orEmpty()
        if (station.isBlank()) return
        viewModelScope.launch {
            val currentList = stationVehicles.value
            val updated = currentList.filter { !it.equals(vehicleNo, ignoreCase = true) }
            val result = withContext(Dispatchers.IO) {
                repository.saveStationVehicles(station, updated)
            }
            if (result.isSuccess) {
                repository.deleteStationVehiclePhoto(station, vehicleNo)
                _userMessage.emit("වාහනය ($vehicleNo) ලැයිස්තුවෙන් ඉවත් කරන ලදී")
            } else {
                _userMessage.emit("වාහනය ඉවත් කිරීම අසාර්ථක විය.")
            }
        }
    }

    // --- AI Warrants / Wanted Registry (30-Day Retention) & Real-Time Field Inspection ---

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeWarrantsWanted: StateFlow<List<WarrantWantedRecord>> = _appUser.flatMapLatest { user ->
        if (user != null && user.uid.isNotBlank() && user.status == "APPROVED") {
            repository.observeActiveWarrantsWanted()
        } else {
            flow { emit(emptyList<WarrantWantedRecord>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val fieldInspections: StateFlow<List<FieldInspectionRecord>> = _appUser.flatMapLatest { user ->
        if (user != null && user.uid.isNotBlank() && user.status == "APPROVED") {
            repository.observeFieldInspections(user.uid, user.oicStationCode, user.role)
        } else {
            flow { emit(emptyList<FieldInspectionRecord>()) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val _warrantAiSaving = MutableStateFlow(false)
    val warrantAiSaving: StateFlow<Boolean> = _warrantAiSaving.asStateFlow()

    private val _fieldAnalysisLoading = MutableStateFlow(false)
    val fieldAnalysisLoading: StateFlow<Boolean> = _fieldAnalysisLoading.asStateFlow()

    private val _latestFieldAnalysisResult = MutableStateFlow<FieldAnalysisUiResult?>(null)
    val latestFieldAnalysisResult: StateFlow<FieldAnalysisUiResult?> = _latestFieldAnalysisResult.asStateFlow()

    private val _fieldAnalysisError = MutableStateFlow<String?>(null)
    val fieldAnalysisError: StateFlow<String?> = _fieldAnalysisError.asStateFlow()

    fun clearFieldAnalysisState() {
        _latestFieldAnalysisResult.value = null
        _fieldAnalysisError.value = null
    }

    fun addWarrantWantedWithAi(
        category: String,
        title: String,
        targetName: String,
        idNumber: String,
        vehicleNumber: String,
        description: String,
        photoUri: Uri?,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null || user.uid.isBlank()) {
            onError("කරුණාකර පුරනය වන්න.")
            return
        }
        if (title.isBlank() && targetName.isBlank() && idNumber.isBlank() && vehicleNumber.isBlank() && photoUri == null) {
            onError("අවම වශයෙන් නමක්, අංකයක් හෝ ඡායාරූපයක් ඇතුළත් කරන්න.")
            return
        }

        viewModelScope.launch {
            _warrantAiSaving.value = true
            try {
                val bmp = photoUri?.let { decodeBitmapFromUri(it, maxDim = 1024) }
                val photoB64 = bmp?.let { PoliceAiAnalyzer.encodeBitmapToCompactBase64(it, maxDim = 720, quality = 76) }.orEmpty()

                val aiExtract = try {
                    PoliceAiAnalyzer.analyzeWarrantOrWantedEntry(
                        title = title,
                        description = description,
                        category = category,
                        idHint = idNumber,
                        plateHint = vehicleNumber,
                        bitmap = bmp
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.w("PoliceViewModel", "Warrant AI analysis fallback: ${e.message}")
                    null
                }

                val resolvedName = targetName.trim().ifBlank { aiExtract?.extractedName.orEmpty() }
                val resolvedTitle = title.trim().ifBlank {
                    resolvedName.ifBlank {
                        vehicleNumber.trim().ifBlank {
                            idNumber.trim().ifBlank { "Wanted / Warrant Record" }
                        }
                    }
                }
                val resolvedId = PoliceAiAnalyzer.normalizeId(idNumber.ifBlank { aiExtract?.extractedIdNumber.orEmpty() })
                val resolvedPlate = PoliceAiAnalyzer.normalizePlate(vehicleNumber.ifBlank { aiExtract?.extractedVehicleNumber.orEmpty() })

                val record = WarrantWantedRecord(
                    oicStationCode = user.oicStationCode?.trim()?.uppercase().orEmpty(),
                    category = category,
                    title = resolvedTitle,
                    targetName = resolvedName,
                    idNumber = resolvedId,
                    vehicleNumber = resolvedPlate,
                    description = description.trim(),
                    aiExtractedSummary = aiExtract?.conciseSummary.orEmpty().ifBlank { description.trim() },
                    aiVisualTraits = aiExtract?.visualTraits.orEmpty(),
                    photoBase64 = photoB64,
                    createdByUid = user.uid,
                    createdByName = user.displayName.ifBlank { user.email },
                    createdByRole = user.role,
                    createdByPhotoBase64 = user.profilePhotoBase64,
                    status = "ACTIVE"
                )
                val saveRes = repository.saveWarrantWantedRecord(record)
                _warrantAiSaving.value = false
                if (saveRes.isSuccess) {
                    _userMessage.emit("🚨 AI විශ්ලේෂණය කර දින 30ක් සඳහා ගබඩා විය & සියලු නිලධාරීන්ට දැනුම් දෙන ලදී!")
                    onSuccess()
                } else {
                    val err = resolveChatSendError(saveRes.exceptionOrNull())
                    onError(err)
                }
            } catch (e: CancellationException) {
                _warrantAiSaving.value = false
                throw e
            } catch (e: Exception) {
                _warrantAiSaving.value = false
                onError(e.localizedMessage ?: "AI වරෙන්තු ගබඩා කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun toggleWarrantWantedStatus(record: WarrantWantedRecord) {
        if (record.id.isBlank()) return
        val next = if (record.status == "EXECUTED") "ACTIVE" else "EXECUTED"
        viewModelScope.launch {
            val res = repository.updateWarrantWantedStatus(record.id, next)
            if (res.isSuccess) {
                _userMessage.emit(
                    if (next == "EXECUTED") "වරෙන්තුව ක්‍රියාත්මක කළ ලෙස සටහන් විය." else "වරෙන්තුව නැවත සක්‍රීය කෙරිණි."
                )
            }
        }
    }

    fun deleteWarrantWantedRecord(record: WarrantWantedRecord) {
        if (record.id.isBlank()) return
        viewModelScope.launch {
            repository.deleteWarrantWantedRecord(record.id)
            _userMessage.emit("AI වරෙන්තු / Wanted සටහන ඉවත් කරන ලදී.")
        }
    }

    fun runFieldPhotoInspectionAndMatch(
        photoUri: Uri,
        modeHint: String,
        onCompleted: (FieldAnalysisUiResult) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        if (user == null || user.uid.isBlank()) {
            onError("පරීක්ෂා කිරීමට පුරනය වී සිටිය යුතුය.")
            return
        }
        viewModelScope.launch {
            _fieldAnalysisLoading.value = true
            _fieldAnalysisError.value = null
            try {
                val bmp = decodeBitmapFromUri(photoUri, maxDim = 1024)
                if (bmp == null) {
                    _fieldAnalysisLoading.value = false
                    val msg = "ඡායාරූපය කියවිය නොහැක. කරුණාකර නැවත උත්සාහ කරන්න."
                    _fieldAnalysisError.value = msg
                    onError(msg)
                    return@launch
                }

                val compactB64 = PoliceAiAnalyzer.encodeBitmapToCompactBase64(bmp, maxDim = 720, quality = 76)
                val warrants = activeWarrantsWanted.value
                val result = PoliceAiAnalyzer.analyzeFieldInspectionAndMatch(
                    capturedBitmap = bmp,
                    modeHint = modeHint,
                    activeWarrants = warrants,
                    stationBulletins = stationBulletins.value,
                    stationVehicles = stationVehicles.value,
                    stationVehiclePhotos = stationVehiclePhotos.value,
                    stationUsers = stationAllUsers.value,
                    dutyRecords = allDutyRecords.value,
                    runningCharts = allRunningChartRecords.value,
                    currentStationCode = user.oicStationCode.orEmpty()
                )

                val topMatch = result.matches.firstOrNull()
                val myLoc = _myCurrentLocation.value
                val vehicleTypeCombined = listOfNotNull(
                    result.vehicleCategory.takeIf { it.isNotBlank() },
                    result.vehicleMakeModel.takeIf { it.isNotBlank() },
                    result.vehicleColor.takeIf { it.isNotBlank() }
                ).joinToString(" • ")

                val inspection = FieldInspectionRecord(
                    oicStationCode = user.oicStationCode?.trim()?.uppercase().orEmpty(),
                    officerUid = user.uid,
                    officerName = user.displayName.ifBlank { user.email },
                    officerRank = user.rank,
                    officerBadge = user.badgeNumber,
                    inspectionType = if (modeHint == "VEHICLE" || result.subjectType == "VEHICLE") "VEHICLE" else "ID_OR_PERSON",
                    capturedPhotoBase64 = compactB64,
                    extractedIdNumber = result.extractedIdNumber,
                    extractedName = result.extractedName,
                    extractedAddress = result.extractedAddress,
                    extractedVehicleNumber = result.extractedVehicleNumber,
                    vehicleTypeModel = vehicleTypeCombined,
                    aiDetailsSummary = listOfNotNull(
                        result.realTimeDetailsSummary.takeIf { it.isNotBlank() },
                        result.extractedAddress.takeIf { it.isNotBlank() }?.let { "ලිපිනය: $it" },
                        result.extractedAdditionalIdInfo.takeIf { it.isNotBlank() },
                        result.vehicleDetails.takeIf { it.isNotBlank() },
                        result.visualDescription.takeIf { it.isNotBlank() },
                        result.riskIndicators.takeIf { it.isNotBlank() }?.let { "⚠️ $it" }
                    ).joinToString("\n"),
                    databaseMatchSummary = result.databaseMatchSummary,
                    bestMatchWarrantId = topMatch?.warrant?.id.orEmpty(),
                    bestMatchTitle = topMatch?.warrant?.let { it.targetName.ifBlank { it.title } }.orEmpty(),
                    bestMatchPercentage = result.bestMatchPercentage,
                    isWantedMatch = result.isWanted,
                    matchReason = topMatch?.reason.orEmpty(),
                    lat = myLoc?.first ?: 0.0,
                    lng = myLoc?.second ?: 0.0
                )
                val saveRes = repository.saveFieldInspectionRecord(inspection)
                val enriched = result.copy(savedInspectionId = saveRes.getOrNull().orEmpty())
                _latestFieldAnalysisResult.value = enriched
                _fieldAnalysisLoading.value = false

                if (enriched.isWanted) {
                    _userMessage.emit("🚨 අවවාදයයි: WANTED පුද්ගලයෙක් / වාහනයක් (${enriched.bestMatchPercentage}%) හඳුනාගැනිණි!")
                } else {
                    _userMessage.emit("සජීවී AI පරීක්ෂාව සම්පූර්ණයි (${enriched.bestMatchPercentage}% ගැළපුම)")
                }
                onCompleted(enriched)
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                _fieldAnalysisLoading.value = false
                val msg = "AI විශ්ලේෂණ කාලය ඉකුත් විය (60s). කරුණාකර අන්තර්ජාල සබඳතාව පරීක්ෂා කර නැවත උත්සාහ කරන්න."
                Log.e("PoliceViewModel", "Field inspection timed out", e)
                _fieldAnalysisError.value = msg
                onError(msg)
            } catch (e: CancellationException) {
                _fieldAnalysisLoading.value = false
                throw e
            } catch (e: Exception) {
                _fieldAnalysisLoading.value = false
                Log.e("PoliceViewModel", "Field inspection AI error", e)
                val rawMsg = e.localizedMessage.orEmpty()
                val msg = when {
                    rawMsg.contains("App Check", ignoreCase = true) ->
                        "Firebase App Check සත්‍යාපන දෝෂය: $rawMsg (කරුණාකර යාවත්කාලීන කළ APK ස්ථාපනය කර අන්තර්ජාල සබඳතාව සක්‍රීය කරන්න)"
                    rawMsg.isNotBlank() -> rawMsg
                    else -> "AI විශ්ලේෂණය අසාර්ථක විය."
                }
                _fieldAnalysisError.value = msg
                onError(msg)
            }
        }
    }

    // --- Saved Duty GPS Locations (Bookmarks + Google Maps Navigation) ---

    @OptIn(ExperimentalCoroutinesApi::class)
    val savedDutyLocations: StateFlow<List<SavedDutyLocation>> = activeOfficerUid
        .flatMapLatest { uid -> repository.observeSavedDutyLocations(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun saveDutyLocationBookmark(
        name: String,
        note: String,
        lat: Double? = null,
        lng: Double? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = _appUser.value
        val uid = activeOfficerUid.value.ifBlank { user?.uid.orEmpty() }
        if (uid.isBlank()) {
            onError("පුරනය වී සිටිය යුතුය.")
            return
        }
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            onError("කරුණාකර ස්ථානයේ නම ඇතුළත් කරන්න.")
            return
        }
        val currentLoc = _myCurrentLocation.value
        val targetLat = lat ?: currentLoc?.first
        val targetLng = lng ?: currentLoc?.second
        if (targetLat == null || targetLng == null || (targetLat == 0.0 && targetLng == 0.0)) {
            onError("වලංගු GPS ස්ථානයක් තවම හමු නොවීය. GPS refresh කර නැවත උත්සාහ කරන්න.")
            return
        }

        viewModelScope.launch {
            val res = repository.saveDutyLocation(
                SavedDutyLocation(
                    officerUid = uid,
                    oicStationCode = user?.oicStationCode?.trim()?.uppercase().orEmpty(),
                    name = cleanName,
                    note = note.trim(),
                    lat = targetLat,
                    lng = targetLng
                )
            )
            if (res.isSuccess) {
                _userMessage.emit("📍 '$cleanName' ස්ථානය GPS සමඟ සුරැකිණි!")
                onSuccess()
            } else {
                onError(res.exceptionOrNull()?.localizedMessage ?: "GPS ස්ථානය සුරැකීම අසාර්ථක විය.")
            }
        }
    }

    fun deleteDutyLocationBookmark(locationId: String) {
        if (locationId.isBlank()) return
        viewModelScope.launch {
            val res = repository.deleteDutyLocation(locationId)
            if (res.isSuccess) {
                _userMessage.emit("සුරැකි GPS ස්ථානය ඉවත් කරන ලදී.")
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val allRunningChartRecords: StateFlow<List<RunningChartRecord>> = activeOfficerUid
        .flatMapLatest { uid -> repository.getAllRunningChartRecords(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val runningChartRecords: StateFlow<List<RunningChartRecord>> = combine(
        activeOfficerUid,
        _selectedVehicleFilter
    ) { uid, vehicle -> Pair(uid, vehicle) }
        .flatMapLatest { (uid, vehicle) -> repository.getRunningChartRecordsByVehicle(uid, vehicle) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Police Contacts & Directory State ---
    private val _rawContacts = MutableStateFlow<List<PoliceContact>>(emptyList())
    private val _contactSearchQuery = MutableStateFlow("")
    val contactSearchQuery: StateFlow<String> = _contactSearchQuery.asStateFlow()

    private val _contactFilter = MutableStateFlow("ALL")
    val contactFilter: StateFlow<String> = _contactFilter.asStateFlow()

    private val _isContactsLoading = MutableStateFlow(false)
    val isContactsLoading: StateFlow<Boolean> = _isContactsLoading.asStateFlow()

    private val _searchedOfficers = MutableStateFlow<List<OfficialSearchedOfficer>>(emptyList())
    val searchedOfficers: StateFlow<List<OfficialSearchedOfficer>> = _searchedOfficers.asStateFlow()

    private val _isSearchingOfficers = MutableStateFlow(false)
    val isSearchingOfficers: StateFlow<Boolean> = _isSearchingOfficers.asStateFlow()

    private val _officerSearchError = MutableStateFlow<String?>(null)
    val officerSearchError: StateFlow<String?> = _officerSearchError.asStateFlow()

    val filteredContacts: StateFlow<List<PoliceContact>> = combine(
        _rawContacts,
        _contactSearchQuery,
        _contactFilter
    ) { contacts, query, filter ->
        val q = query.trim().lowercase()
        contacts.filter { contact ->
            val matchesQuery = q.isEmpty() ||
                contact.designation.lowercase().contains(q) ||
                contact.name.lowercase().contains(q) ||
                contact.rank.lowercase().contains(q) ||
                contact.locationAddress.lowercase().contains(q) ||
                contact.officeNo.contains(q) ||
                contact.mobileNo.contains(q) ||
                contact.email.lowercase().contains(q) ||
                contact.oicTraffic.contains(q) ||
                contact.oicCrime.contains(q)

            val matchesFilter = when (filter) {
                "ALL" -> true
                "OFFICERS_API" -> contact.source == "OFFICERS_API"
                "STATION_API" -> contact.source == "STATION_API"
                "SHEET" -> contact.source == "SHEET"
                "POLICE" -> contact.designation.contains("Police", ignoreCase = true) || contact.rank.isNotBlank()
                "EMERGENCY" -> contact.designation.contains("Emergency", ignoreCase = true) || contact.oicCrime.isNotBlank()
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Feedback Messages
    private val _userMessage = MutableSharedFlow<String>()
    val userMessage: SharedFlow<String> = _userMessage.asSharedFlow()

    // --- Actions ---

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setDutyFilter(filter: DutyFilter) {
        _dutyFilter.value = filter
    }

    fun selectMessDate(date: String) {
        _selectedMessDate.value = date
    }

    fun setVehicleFilter(vehicle: String) {
        _selectedVehicleFilter.value = vehicle
    }

    fun setContactSearchQuery(query: String) {
        _contactSearchQuery.value = query
    }

    fun setContactFilter(filter: String) {
        _contactFilter.value = filter
    }

    fun saveOfficerProfile(
        name: String,
        rank: String,
        badgeNumber: String,
        station: String,
        phoneNumber: String = "",
        address: String = "",
        onSuccess: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val cleanName = name.trim()
                val cleanRank = rank.trim()
                val cleanBadge = badgeNumber.trim()
                val cleanStation = station.trim()
                val cleanPhone = phoneNumber.trim()
                val cleanAddress = address.trim()

                val profile = OfficerProfile(
                    id = 1,
                    name = cleanName,
                    rank = cleanRank,
                    badgeNumber = cleanBadge,
                    station = cleanStation,
                    phoneNumber = cleanPhone,
                    address = cleanAddress
                )
                repository.saveOfficerProfile(profile)

                val current = _appUser.value
                val uid = auth.currentUser?.uid ?: current?.uid
                if (!uid.isNullOrBlank() && current != null) {
                    repository.updateOfficerFullProfile(
                        uid = uid,
                        displayName = cleanName,
                        rank = cleanRank,
                        badgeNumber = cleanBadge,
                        stationName = cleanStation,
                        phoneNumber = cleanPhone,
                        address = cleanAddress
                    )
                    val updated = current.copy(
                        displayName = cleanName,
                        rank = cleanRank,
                        badgeNumber = cleanBadge,
                        stationName = cleanStation,
                        phoneNumber = cleanPhone,
                        address = cleanAddress
                    )
                    _appUser.value = updated
                    cacheAppUser(updated)
                }
                _userMessage.emit("නිලධාරී තොරතුරු සාර්ථකව සුරැකිණි!")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to save officer profile", e)
                _userMessage.emit("තොරතුරු සුරැකීම අසාර්ථක විය: ${e.localizedMessage ?: ""}")
                onError()
            }
        }
    }

    private fun applyDutyStateLocallyAndRemote(uid: String, isOnDuty: Boolean) {
        val current = _appUser.value
        if (current != null && current.uid == uid) {
            val updated = current.copy(isOnDuty = isOnDuty)
            _appUser.value = updated
            cacheAppUser(updated)
            updateLocationTracking(updated)
        }
    }

    // Submit duty with custom timestamp, dual photos, duration, and single-slot / Station Reserve relief rules
    fun submitDutyReport(
        context: Context,
        type: String, // "ON_DUTY", "EXTRA_DUTY", or "OFF_DUTY"
        timestamp: Long,
        ibPage: String,
        ibParagraph: String,
        dutyNature: String,
        remarks: String,
        photoUri: Uri?,
        scenePhotoUri: Uri? = null,
        dutyDurationMinutes: Long = 0L,
        vehicleNumber: String = "",
        isHandoverConfirmed: Boolean = false,
        onSuccess: () -> Unit,
        onError: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val uid = activeOfficerUid.value.ifBlank { auth.currentUser?.uid ?: "" }
                if (uid.isBlank()) {
                    _userMessage.emit("කරුණාකර නැවත පුරනය වන්න.")
                    onError()
                    return@launch
                }

                val stationCode = appUser.value?.oicStationCode?.trim()?.uppercase().orEmpty()
                var relievedReserveHolder: ReserveHolderInfo? = null

                if (stationCode.isNotBlank()) {
                    val (stationUsers, stationRecords) = withContext(Dispatchers.IO) {
                        repository.fetchStationDutyAndUsersState(stationCode)
                    }
                    val activeHolders = DutySlotRules.resolveActiveSingleSlotHolders(stationUsers, stationRecords)
                    val activeReserve = activeHolders[DutySlotRules.SLOT_RESERVE]
                    val targetSlotCategory = DutySlotRules.getSingleSlotCategory(dutyNature)

                    when (type) {
                        "OFF_DUTY" -> {
                            if (activeReserve != null && activeReserve.officerUid == uid) {
                                _userMessage.emit("උපසේවා (Station Reserve) රාජකාරිය වෙනත් නිලධාරියෙකු විසින් භාර ගන්නා තෙක් ඔබට Off Duty (බැහැරවීම) විය නොහැක! නව නිලධාරියෙකු Station Reserve වාර්තා කළ පසු බැහැරවන්න.")
                                onError()
                                return@launch
                            }
                        }
                        "EXTRA_DUTY" -> {
                            val holder = targetSlotCategory?.let { activeHolders[it] }
                            if (holder != null && holder.officerUid != uid) {
                                val slotTitle = DutySlotRules.getCategoryDisplayName(targetSlotCategory)
                                _userMessage.emit("අවවාදයයි: මෙම පොලිස් ස්ථානයේ [$slotTitle] රාජකාරිය දැනටමත් [${holder.rank.ifBlank { "Officer" }} ${holder.officerName}] විසින් සිදු කරමින් පවතී! එක් පොලිසියකට එක් අයෙකු පමණක් සිටිය හැක.")
                                onError()
                                return@launch
                            }
                        }
                        "ON_DUTY" -> {
                            if (activeReserve != null && activeReserve.officerUid == uid && !DutySlotRules.isReserveDuty(dutyNature)) {
                                _userMessage.emit("ඔබ දැනට උපසේවා (Station Reserve) රාජකාරියේ සිටින බැවින් වෙනත් නිලධාරියෙකු එම රාජකාරිය භාරගන්නා තෙක් වෙනත් රාජකාරියකට මාරු විය නොහැක.")
                                onError()
                                return@launch
                            }
                            val holder = targetSlotCategory?.let { activeHolders[it] }
                            if (holder != null && holder.officerUid != uid) {
                                if (targetSlotCategory == DutySlotRules.SLOT_RESERVE) {
                                    if (!isHandoverConfirmed) {
                                        _userMessage.emit("දැනට [${holder.rank.ifBlank { "Officer" }} ${holder.officerName}] උපසේවා රාජකාරියේ සිටී. කරුණාකර රාජකාරිය භාරගැනීම (Relieve / Handover) ස්ථිර කර නැවත ඉදිරිපත් කරන්න.")
                                        onError()
                                        return@launch
                                    } else {
                                        relievedReserveHolder = holder
                                    }
                                } else {
                                    val slotTitle = DutySlotRules.getCategoryDisplayName(targetSlotCategory)
                                    _userMessage.emit("අවවාදයයි: මෙම පොලිස් ස්ථානයේ [$slotTitle] රාජකාරිය දැනටමත් [${holder.rank.ifBlank { "Officer" }} ${holder.officerName}] විසින් සිදු කරමින් පවතී!")
                                    onError()
                                    return@launch
                                }
                            }
                        }
                    }
                }

                var photoPath: String? = null
                var scenePhotoPath: String? = null
                var origKb = 0
                var compKb = 0

                // 1. Information book photo
                if (photoUri != null) {
                    val compression = ImageCompressor.compressAndSave(context, photoUri, prefix = "duty_ib")
                    if (compression != null) {
                        photoPath = compression.filePath
                        origKb += compression.originalSizeKb
                        compKb += compression.compressedSizeKb
                    }
                }

                // 2. Incident / Scene photo
                if (scenePhotoUri != null) {
                    val sceneCompression = ImageCompressor.compressAndSave(context, scenePhotoUri, prefix = "duty_scene")
                    if (sceneCompression != null) {
                        scenePhotoPath = sceneCompression.filePath
                        origKb += sceneCompression.originalSizeKb
                        compKb += sceneCompression.compressedSizeKb
                    }
                }

                val record = DutyRecord(
                    type = type,
                    timestamp = timestamp,
                    officerId = uid,
                    oicStationCode = stationCode,
                    ibPage = ibPage.trim(),
                    ibParagraph = ibParagraph.trim(),
                    dutyNature = dutyNature.trim(),
                    remarks = remarks.trim(),
                    vehicleNumber = vehicleNumber.trim().uppercase(),
                    photoPath = photoPath,
                    scenePhotoPath = scenePhotoPath,
                    dutyDurationMinutes = dutyDurationMinutes,
                    originalSizeKb = origKb,
                    compressedSizeKb = compKb
                )
                repository.insertDutyRecord(record)
                repository.syncDutyRecordToFirestore(record)

                if (type == "ON_DUTY" || type == "OFF_DUTY") {
                    val isOnDuty = type == "ON_DUTY"
                    auth.currentUser?.let { user ->
                        applyDutyStateLocallyAndRemote(user.uid, isOnDuty)
                        repository.updateDutyStatus(user.uid, isOnDuty)
                        refreshCurrentLocation(overrideIsOnDuty = isOnDuty)
                    }
                }

                if (relievedReserveHolder != null) {
                    val myName = appUser.value?.displayName?.ifBlank { "නව නිලධාරියා" } ?: "නව නිලධාරියා"
                    repository.sendNotification(
                        title = "උපසේවා රාජකාරිය භාරගන්නා ලදී",
                        message = "$myName විසින් උපසේවා (Station Reserve) රාජකාරිය භාරගත් බැවින් ඔබට දැන් රාජකාරියෙන් බැහැරවීමට (Off Duty) හැකිය.",
                        senderName = myName,
                        senderRole = appUser.value?.role ?: "OFFICER",
                        targetType = "USER",
                        targetStationCode = stationCode,
                        targetUid = relievedReserveHolder.officerUid,
                        priority = "URGENT"
                    )
                }

                val photoCount = (if (photoPath != null) 1 else 0) + (if (scenePhotoPath != null) 1 else 0)
                val msg = when (type) {
                    "ON_DUTY" -> if (relievedReserveHolder != null) {
                        "උපසේවා රාජකාරිය භාරගැනීම සාර්ථකයි! (${relievedReserveHolder.officerName} වෙත දැනුම් දෙන ලදී)"
                    } else if (photoCount > 0) {
                        "රාජකාරිය වාර්තා විය! (ඡායාරූප $photoCount ක් සුරැකිණි - ${compKb}KB)"
                    } else {
                        "රාජකාරිය සාර්ථකව වාර්තා විය!"
                    }
                    "EXTRA_DUTY" -> if (photoCount > 0) "අමතර රාජකාරිය සටහන් විය! (ඡායාරූප $photoCount ක් සුරැකිණි - ${compKb}KB)" else "අමතර රාජකාරිය සාර්ථකව සටහන් විය!"
                    else -> if (photoCount > 0) "බැහැරවීම සටහන් විය! (ඡායාරූප $photoCount ක් සුරැකිණි - ${compKb}KB)" else "බැහැරවීම සාර්ථකව සටහන් විය!"
                }
                _userMessage.emit(msg)
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to submit duty report", e)
                _userMessage.emit("රාජකාරි සටහන සුරැකීම අසාර්ථක විය: ${e.localizedMessage ?: ""}")
                onError()
            }
        }
    }

    fun updateDutyRecord(
        context: Context,
        recordId: Long,
        type: String,
        timestamp: Long,
        ibPage: String,
        ibParagraph: String,
        dutyNature: String,
        remarks: String,
        photoUri: Uri?,
        scenePhotoUri: Uri?,
        dutyDurationMinutes: Long,
        vehicleNumber: String = "",
        onSuccess: () -> Unit,
        onError: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                var photoPath: String? = null
                var scenePhotoPath: String? = null
                var origKb = 0
                var compKb = 0

                if (photoUri != null) {
                    val compression = ImageCompressor.compressAndSave(context, photoUri, prefix = "duty")
                    if (compression != null) {
                        photoPath = compression.filePath
                        origKb = compression.originalSizeKb
                        compKb = compression.compressedSizeKb
                    }
                }

                if (scenePhotoUri != null) {
                    val sceneCompression = ImageCompressor.compressAndSave(context, scenePhotoUri, prefix = "duty_scene")
                    if (sceneCompression != null) {
                        scenePhotoPath = sceneCompression.filePath
                        origKb += sceneCompression.originalSizeKb
                        compKb += sceneCompression.compressedSizeKb
                    }
                }

                val uid = activeOfficerUid.value.ifBlank { auth.currentUser?.uid ?: "" }
                if (uid.isBlank()) {
                    _userMessage.emit("කරුණාකර නැවත පුරනය වන්න.")
                    onError()
                    return@launch
                }

                val record = DutyRecord(
                    id = recordId,
                    officerId = uid,
                    oicStationCode = appUser.value?.oicStationCode ?: "",
                    type = type,
                    timestamp = timestamp,
                    ibPage = ibPage.trim(),
                    ibParagraph = ibParagraph.trim(),
                    dutyNature = dutyNature.trim(),
                    remarks = remarks.trim(),
                    vehicleNumber = vehicleNumber.trim().uppercase(),
                    photoPath = photoPath,
                    scenePhotoPath = scenePhotoPath,
                    dutyDurationMinutes = dutyDurationMinutes,
                    originalSizeKb = origKb,
                    compressedSizeKb = compKb
                )
                repository.updateDutyRecord(record)
                repository.syncDutyRecordToFirestore(record)
                _userMessage.emit("රාජකාරි සටහන යාවත්කාලීන විය!")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to update duty record", e)
                _userMessage.emit("රාජකාරි සටහන යාවත්කාලීන කිරීම අසාර්ථක විය: ${e.localizedMessage ?: ""}")
                onError()
            }
        }
    }

    fun updateDutyRecord(record: DutyRecord) {
        viewModelScope.launch {
            repository.updateDutyRecord(record)
            repository.syncDutyRecordToFirestore(record)
            _userMessage.emit("රාජකාරි සටහන යාවත්කාලීන විය!")
        }
    }

    private fun formatHoursMinutesSinhala(totalMinutes: Long): String {
        return DutyHoursCalculator.formatHoursMinutesSinhala(totalMinutes)
    }

    fun deleteDutyRecord(record: DutyRecord) {
        viewModelScope.launch {
            repository.deleteDutyRecord(record)
            _userMessage.emit("රාජකාරි සටහන ඉවත් කරන ලදී")
        }
    }

    fun toggleMealTaken(mealType: String, isTaken: Boolean) {
        val uid = activeOfficerUid.value
        val stationCode = appUser.value?.oicStationCode ?: ""
        if (uid.isBlank()) return
        viewModelScope.launch {
            val date = _selectedMessDate.value
            val defaultPrice = getDefaultPriceForType(mealType)
            repository.toggleMealTaken(
                officerId = uid,
                oicStationCode = stationCode,
                date = date,
                mealType = mealType,
                isTaken = isTaken,
                defaultPrice = defaultPrice
            )
            val messRecord = MessRecord(
                officerId = uid,
                oicStationCode = stationCode,
                date = date,
                mealType = mealType,
                isTaken = isTaken,
                price = defaultPrice
            )
            repository.syncMessRecordToFirestore(messRecord)
        }
    }

    fun saveMealDetails(
        context: Context,
        mealType: String,
        isTaken: Boolean,
        notes: String,
        price: Double = 0.0,
        photoUri: Uri?,
        onSuccess: () -> Unit,
        onError: () -> Unit = {}
    ) {
        val uid = activeOfficerUid.value
        val stationCode = appUser.value?.oicStationCode ?: ""
        if (uid.isBlank()) {
            onError()
            return
        }
        viewModelScope.launch {
            try {
                val date = _selectedMessDate.value
                var photoPath: String? = null
                var compKb = 0

                if (photoUri != null) {
                    val compression = ImageCompressor.compressAndSave(context, photoUri, prefix = "meal")
                    if (compression != null) {
                        photoPath = compression.filePath
                        compKb = compression.compressedSizeKb
                    }
                }

                val finalPrice = if (price > 0.0) price else getDefaultPriceForType(mealType)

                repository.saveMealRecord(
                    officerId = uid,
                    oicStationCode = stationCode,
                    date = date,
                    mealType = mealType,
                    isTaken = isTaken,
                    notes = notes.trim(),
                    price = finalPrice,
                    photoPath = photoPath,
                    compressedSizeKb = compKb
                )

                val messRecord = MessRecord(
                    officerId = uid,
                    oicStationCode = stationCode,
                    date = date,
                    mealType = mealType,
                    isTaken = isTaken,
                    mealNotes = notes.trim(),
                    price = finalPrice,
                    photoPath = photoPath,
                    compressedSizeKb = compKb
                )
                repository.syncMessRecordToFirestore(messRecord)

                val priceFormatted = "රු. %.2f".format(finalPrice)
                val msg = if (compKb > 0) "ආහාර සටහන ($priceFormatted) සුරැකිණි! Photo compress විය."
                else "ආහාර සටහන ($priceFormatted) සුරැකිණි!"
                _userMessage.emit(msg)
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to save meal details", e)
                _userMessage.emit("ආහාර සටහන සුරැකීම අසාර්ථක විය: ${e.localizedMessage ?: ""}")
                onError()
            }
        }
    }

    fun deleteMealRecord(record: MessRecord) {
        viewModelScope.launch {
            repository.deleteMessRecord(record)
            _userMessage.emit("ආහාර සටහන ඉවත් කරන ලදී")
        }
    }

    // --- Running Chart Actions ---

    fun saveRunningChartRecord(
        date: String,
        vehicleNumber: String,
        startMeter: Double,
        endMeter: Double,
        kmPerLiter: Double,
        startFuel: Double,
        addedFuel: Double,
        notes: String,
        customRemainingFuel: Double? = null,
        existingId: Long = 0,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val distanceKm = max(0.0, endMeter - startMeter)
            val effectiveKmpL = if (kmPerLiter > 0) kmPerLiter else 1.0
            val consumedFuel = distanceKm / effectiveKmpL
            val remainingFuel = customRemainingFuel ?: (startFuel + addedFuel - consumedFuel)

            val record = RunningChartRecord(
                id = existingId,
                officerId = activeOfficerUid.value,
                oicStationCode = appUser.value?.oicStationCode ?: "",
                date = date.trim(),
                vehicleNumber = vehicleNumber.trim().uppercase(),
                startMeter = startMeter,
                endMeter = endMeter,
                distanceKm = distanceKm,
                kmPerLiter = kmPerLiter,
                startFuel = startFuel,
                addedFuel = addedFuel,
                consumedFuel = consumedFuel,
                remainingFuel = remainingFuel,
                notes = notes.trim(),
                timestamp = System.currentTimeMillis()
            )

            if (existingId > 0) {
                repository.updateRunningChartRecord(record)
                repository.syncRunningChartRecordToFirestore(record)
                _userMessage.emit("ගමන් සටහන යාවත්කාලීන විය!")
            } else {
                repository.insertRunningChartRecord(record)
                repository.syncRunningChartRecordToFirestore(record)
                _userMessage.emit("ගමන් සටහන සාර්ථකව සුරැකිණි!")
            }
            onSuccess()
        }
    }

    fun deleteRunningChartRecord(record: RunningChartRecord) {
        viewModelScope.launch {
            repository.deleteRunningChartRecord(record)
            _userMessage.emit("ගමන් සටහන ඉවත් කරන ලදී")
        }
    }

    suspend fun getLatestRecordForVehicle(vehicleNumber: String): RunningChartRecord? {
        return repository.getLatestRecordForVehicle(activeOfficerUid.value, vehicleNumber.trim().uppercase())
    }

    // --- Team Duty QR Session Actions ---

    fun startTeamDuty(
        dutyNature: String,
        ibPage: String,
        ibParagraph: String,
        remarks: String,
        onSuccess: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        val user = _appUser.value
        val uid = auth.currentUser?.uid ?: user?.uid
        if (uid.isNullOrBlank() || user == null) {
            onError()
            return
        }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val sessionId = UUID.randomUUID().toString()
                val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
                val joinCode = (1..6).map { chars.random() }.joinToString("")
                val session = TeamDutySession(
                    sessionId = sessionId,
                    joinCode = joinCode,
                    leaderUid = uid,
                    leaderName = user.displayName.ifBlank { user.email },
                    leaderBadge = user.badgeNumber,
                    leaderRank = user.rank,
                    oicStationCode = user.oicStationCode ?: "",
                    dutyNature = dutyNature.trim().ifBlank { "Group Patrol Duty" },
                    ibPage = ibPage.trim(),
                    ibParagraph = ibParagraph.trim(),
                    remarks = remarks.trim(),
                    status = "ACTIVE",
                    startedAtMs = now
                )
                val leaderMember = TeamDutyMember(
                    uid = uid,
                    displayName = user.displayName.ifBlank { user.email },
                    rank = user.rank,
                    badgeNumber = user.badgeNumber,
                    phoneNumber = user.phoneNumber,
                    roleInTeam = "LEADER",
                    status = "ACTIVE",
                    joinedAtMs = now
                )
                val res = repository.createTeamDutySession(session, leaderMember)
                if (res.isFailure) {
                    _userMessage.emit("කණ්ඩායම් රාජකාරිය ඇරඹීම අසාර්ථක විය: ${res.exceptionOrNull()?.localizedMessage ?: ""}")
                    onError()
                    return@launch
                }

                prefs.edit().putString(teamDutyPrefKey(uid), sessionId).apply()
                _activeTeamDutyId.value = sessionId

                val record = DutyRecord(
                    type = "ON_DUTY",
                    timestamp = now,
                    officerId = uid,
                    oicStationCode = user.oicStationCode ?: "",
                    ibPage = ibPage.trim(),
                    ibParagraph = ibParagraph.trim(),
                    dutyNature = "[කණ්ඩායම් $joinCode] ${session.dutyNature}",
                    remarks = "ප්‍රධාන නිලධාරියා ලෙස කණ්ඩායම් රාජකාරිය ආරම්භ කරන ලදී. ${remarks.trim()}".trim()
                )
                repository.insertDutyRecord(record)
                repository.syncDutyRecordToFirestore(record)
                applyDutyStateLocallyAndRemote(uid, true)
                repository.updateDutyStatus(uid, true)
                refreshCurrentLocation(overrideIsOnDuty = true)

                _userMessage.emit("කණ්ඩායම් රාජකාරිය ඇරඹිණි! කේතය: $joinCode")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to start team duty", e)
                _userMessage.emit("කණ්ඩායම් රාජකාරිය ඇරඹීම අසාර්ථක විය.")
                onError()
            }
        }
    }

    fun joinTeamDuty(
        rawQrOrCode: String,
        onSuccess: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        val user = _appUser.value
        val uid = auth.currentUser?.uid ?: user?.uid
        if (uid.isNullOrBlank() || user == null) {
            onError()
            return
        }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val member = TeamDutyMember(
                    uid = uid,
                    displayName = user.displayName.ifBlank { user.email },
                    rank = user.rank,
                    badgeNumber = user.badgeNumber,
                    phoneNumber = user.phoneNumber,
                    roleInTeam = "MEMBER",
                    status = "ACTIVE",
                    joinedAtMs = now
                )
                val result = repository.findAndJoinTeamDuty(rawQrOrCode, member)
                if (result.isFailure) {
                    _userMessage.emit(result.exceptionOrNull()?.message ?: "QR කේතය හඳුනාගත නොහැකි විය.")
                    onError()
                    return@launch
                }
                val session = result.getOrThrow()
                if (_activeTeamDutyId.value != session.sessionId) {
                    val record = DutyRecord(
                        type = "ON_DUTY",
                        timestamp = now,
                        officerId = uid,
                        oicStationCode = user.oicStationCode ?: "",
                        ibPage = session.ibPage,
                        ibParagraph = session.ibParagraph,
                        dutyNature = "[කණ්ඩායම් ${session.joinCode}] ${session.dutyNature}",
                        remarks = "ප්‍රධාන නිලධාරී ${session.leaderName} සමඟ QR මගින් එක්විය. ${session.remarks}".trim()
                    )
                    repository.insertDutyRecord(record)
                    repository.syncDutyRecordToFirestore(record)
                    applyDutyStateLocallyAndRemote(uid, true)
                    repository.updateDutyStatus(uid, true)
                    refreshCurrentLocation(overrideIsOnDuty = true)
                }
                prefs.edit().putString(teamDutyPrefKey(uid), session.sessionId).apply()
                _activeTeamDutyId.value = session.sessionId
                _userMessage.emit("${session.leaderName} ගේ කණ්ඩායම් රාජකාරියට එක්විය (${session.joinCode})!")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to join team duty", e)
                _userMessage.emit("කණ්ඩායම් රාජකාරියට එක්වීම අසාර්ථක විය.")
                onError()
            }
        }
    }

    fun endTeamDutyAsLeader(onSuccess: () -> Unit = {}, onError: () -> Unit = {}) {
        val session = activeTeamDutySession.value
        val uid = auth.currentUser?.uid ?: _appUser.value?.uid
        val stationCode = _appUser.value?.oicStationCode ?: ""
        if (session == null || uid.isNullOrBlank()) {
            onError()
            return
        }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val res = repository.endTeamDutyAsLeader(session.sessionId, uid, now)
                if (res.isFailure) {
                    _userMessage.emit("රාජකාරිය අවසන් කිරීම අසාර්ථක විය.")
                    onError()
                    return@launch
                }
                val durationMins = max(0L, (now - session.startedAtMs) / 60000L)
                val record = DutyRecord(
                    type = "OFF_DUTY",
                    timestamp = now,
                    officerId = uid,
                    oicStationCode = stationCode,
                    ibPage = session.ibPage,
                    ibParagraph = session.ibParagraph,
                    dutyNature = "[කණ්ඩායම් ${session.joinCode}] ${session.dutyNature}",
                    remarks = "ප්‍රධාන නිලධාරියා කණ්ඩායම් රාජකාරිය අවසන් කළේය. සියලු සාමාජිකයන්ද ඉවත් කරන ලදී.",
                    dutyDurationMinutes = durationMins
                )
                repository.insertDutyRecord(record)
                repository.syncDutyRecordToFirestore(record)
                applyDutyStateLocallyAndRemote(uid, false)
                repository.updateDutyStatus(uid, false)
                refreshCurrentLocation(overrideIsOnDuty = false)

                prefs.edit().remove(teamDutyPrefKey(uid)).remove("active_team_duty_id").apply()
                _activeTeamDutyId.value = ""
                _userMessage.emit("කණ්ඩායම් රාජකාරිය අවසන් විය! සම්බන්ධ වී සිටි සියලු නිලධාරීන් ස්වයංක්‍රීයව ඉවත් වනු ඇත.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to end team duty", e)
                onError()
            }
        }
    }

    fun leaveTeamDutyAsMember(onSuccess: () -> Unit = {}) {
        val session = activeTeamDutySession.value
        val uid = auth.currentUser?.uid ?: _appUser.value?.uid ?: return
        val stationCode = _appUser.value?.oicStationCode ?: ""
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                if (session != null) {
                    repository.updateMyTeamMembershipStatus(session.sessionId, uid, "LEFT")
                    val durationMins = max(0L, (now - session.startedAtMs) / 60000L)
                    val record = DutyRecord(
                        type = "OFF_DUTY",
                        timestamp = now,
                        officerId = uid,
                        oicStationCode = stationCode,
                        ibPage = session.ibPage,
                        ibParagraph = session.ibParagraph,
                        dutyNature = "[කණ්ඩායම් ${session.joinCode}] ${session.dutyNature}",
                        remarks = "කණ්ඩායම් රාජකාරියෙන් ස්වේච්ඡාවෙන් ඉවත් විය.",
                        dutyDurationMinutes = durationMins
                    )
                    repository.insertDutyRecord(record)
                    repository.syncDutyRecordToFirestore(record)
                }
                applyDutyStateLocallyAndRemote(uid, false)
                repository.updateDutyStatus(uid, false)
                refreshCurrentLocation(overrideIsOnDuty = false)
                prefs.edit().remove(teamDutyPrefKey(uid)).remove("active_team_duty_id").apply()
                _activeTeamDutyId.value = ""
                _userMessage.emit("ඔබ කණ්ඩායම් රාජකාරියෙන් ඉවත් විය.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to leave team duty", e)
            }
        }
    }

    private suspend fun autoLeaveEndedTeamDuty(session: TeamDutySession) {
        val uid = auth.currentUser?.uid ?: _appUser.value?.uid ?: return
        val stationCode = _appUser.value?.oicStationCode ?: ""
        try {
            val now = System.currentTimeMillis()
            repository.updateMyTeamMembershipStatus(session.sessionId, uid, "ENDED_BY_LEADER")
            val durationMins = max(0L, (now - session.startedAtMs) / 60000L)
            val record = DutyRecord(
                type = "OFF_DUTY",
                timestamp = now,
                officerId = uid,
                oicStationCode = stationCode,
                ibPage = session.ibPage,
                ibParagraph = session.ibParagraph,
                dutyNature = "[කණ්ඩායම් ${session.joinCode}] ${session.dutyNature}",
                remarks = "ප්‍රධාන නිලධාරියා (${session.leaderName}) රාජකාරිය අවසන් කළ බැවින් ස්වයංක්‍රීයව බැහැරවීම සටහන් විය.",
                dutyDurationMinutes = durationMins
            )
            repository.insertDutyRecord(record)
            repository.syncDutyRecordToFirestore(record)
            applyDutyStateLocallyAndRemote(uid, false)
            repository.updateDutyStatus(uid, false)
            refreshCurrentLocation(overrideIsOnDuty = false)
            prefs.edit().remove(teamDutyPrefKey(uid)).remove("active_team_duty_id").apply()
            _activeTeamDutyId.value = ""

            val msg = "ප්‍රධාන නිලධාරී ${session.leaderName} කණ්ඩායම් රාජකාරිය අවසන් කළ බැවින් ඔබද රාජකාරියෙන් ඉවත් විය."
            NotificationHelper.showSystemNotification(
                context = getApplication(),
                title = "කණ්ඩායම් රාජකාරිය අවසන් විය",
                body = msg,
                notificationId = session.sessionId.hashCode(),
                isUrgent = true
            )
            _userMessage.emit(msg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PoliceViewModel", "Failed to auto-leave ended team duty", e)
        }
    }

    fun saveTeamIncidentPhotoNote(
        context: Context,
        noteTitle: String,
        noteDetails: String,
        photoUri: Uri?,
        onSuccess: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                var scenePhotoPath: String? = null
                var origKb = 0
                var compKb = 0
                if (photoUri != null) {
                    val compressed = ImageCompressor.compressAndSave(context, photoUri, prefix = "team_incident")
                    if (compressed != null) {
                        scenePhotoPath = compressed.filePath
                        origKb = compressed.originalSizeKb
                        compKb = compressed.compressedSizeKb
                    }
                }
                val uid = activeOfficerUid.value.ifBlank { auth.currentUser?.uid ?: "" }
                if (uid.isBlank()) {
                    _userMessage.emit("කරුණාකර නැවත පුරනය වන්න.")
                    onError()
                    return@launch
                }
                val session = activeTeamDutySession.value
                val joinTag = session?.joinCode?.takeIf { it.isNotBlank() }?.let { "[කණ්ඩායම් $it] " } ?: "[විශේෂ සිද්ධි] "
                val record = DutyRecord(
                    type = "EXTRA_DUTY",
                    timestamp = System.currentTimeMillis(),
                    officerId = uid,
                    oicStationCode = _appUser.value?.oicStationCode ?: "",
                    ibPage = session?.ibPage ?: "",
                    ibParagraph = session?.ibParagraph ?: "",
                    dutyNature = "$joinTag${noteTitle.trim().ifBlank { "විශේෂ සටහන / සිද්ධිය" }}",
                    remarks = noteDetails.trim(),
                    scenePhotoPath = scenePhotoPath,
                    originalSizeKb = origKb,
                    compressedSizeKb = compKb
                )
                repository.insertDutyRecord(record)
                repository.syncDutyRecordToFirestore(record)
                val msg = if (scenePhotoPath != null) {
                    "විශේෂ සටහන හා ඡායාරූපය Local Storage හි සුරැකිණි (${compKb}KB)!"
                } else {
                    "විශේෂ සටහන සාර්ථකව සුරැකිණි!"
                }
                _userMessage.emit(msg)
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PoliceViewModel", "Failed to save team incident photo note", e)
                _userMessage.emit("විශේෂ සටහන සුරැකීම අසාර්ථක විය.")
                onError()
            }
        }
    }

    // --- Contacts Actions ---

    fun loadContacts(context: Context) {
        if (_rawContacts.value.isNotEmpty()) return
        viewModelScope.launch {
            _isContactsLoading.value = true
            val cachedOrBundled = repository.loadOfflineContacts(context)
            _rawContacts.value = cachedOrBundled
            _isContactsLoading.value = false
        }
    }

    fun refreshContactsOnline(silent: Boolean = false) {
        viewModelScope.launch {
            _isContactsLoading.value = true
            val current = _rawContacts.value
            val result = repository.refreshContactsIfChanged(getApplication(), current)
            if (result.contacts.isNotEmpty() && (result.hasChanges || current.isEmpty())) {
                _rawContacts.value = result.contacts
                if (!silent) {
                    _userMessage.emit("වෙනස් වූ සබඳතා යාවත්කාලීන විය (${result.contacts.size} සබඳතා)")
                }
            } else if (!silent) {
                val msg = if (result.loadedFromCache) {
                    "මාර්ගගත යාවත්කාලීන කිරීම අසාර්ථක විය. සුරැකි දත්ත භාවිතා කරයි."
                } else {
                    "දුරකථන නාමාවලිය දැනටමත් යාවත්කාලීනයි (වෙනස්කම් නොමැත)."
                }
                _userMessage.emit(msg)
            }
            _isContactsLoading.value = false
        }
    }

    fun searchOfficialOfficers(keyword: String) {
        val clean = keyword.trim()
        if (clean.length < 2) {
            _officerSearchError.value = "අවම වශයෙන් අකුරු 2ක් ඇතුළත් කර සොයන්න."
            _searchedOfficers.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearchingOfficers.value = true
            _officerSearchError.value = null
            val res = repository.searchOfficialOfficers(clean)
            _isSearchingOfficers.value = false
            res.onSuccess { list ->
                _searchedOfficers.value = list
                if (list.isEmpty()) {
                    _officerSearchError.value = "'$clean' සඳහා නිලධාරී දත්ත හමු නොවීය."
                }
            }.onFailure { err ->
                _officerSearchError.value = err.localizedMessage ?: "සේවාදායක සෙවුම අසාර්ථක විය."
            }
        }
    }

    // =========================================================================
    // SECRET MASTER CONTROL PANEL (Full System Oversight, Edit & Download Vault)
    // =========================================================================

    private var pendingMasterPasskey: String? = null

    private val _isMasterPasswordPromptOpen = MutableStateFlow(false)
    val isMasterPasswordPromptOpen: StateFlow<Boolean> = _isMasterPasswordPromptOpen.asStateFlow()

    private val _isMasterAdminDialogOpen = MutableStateFlow(false)
    val isMasterAdminDialogOpen: StateFlow<Boolean> = _isMasterAdminDialogOpen.asStateFlow()

    private val _isMasterAdminUnlocked = MutableStateFlow(false)
    val isMasterAdminUnlocked: StateFlow<Boolean> = _isMasterAdminUnlocked.asStateFlow()

    private val _isMasterSessionReady = MutableStateFlow(false)
    val isMasterSessionReady: StateFlow<Boolean> = _isMasterSessionReady.asStateFlow()

    private val _isMasterSyncingSession = MutableStateFlow(false)
    val isMasterSyncingSession: StateFlow<Boolean> = _isMasterSyncingSession.asStateFlow()

    private val _masterSessionError = MutableStateFlow<String?>(null)
    val masterSessionError: StateFlow<String?> = _masterSessionError.asStateFlow()

    private val masterStreamGate: StateFlow<Boolean> = combine(
        _currentUser,
        _isMasterAdminUnlocked,
        _isMasterSessionReady
    ) { fbUser, unlocked, sessionReady ->
        fbUser != null && unlocked && sessionReady
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllUsers: StateFlow<List<AppUser>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllUsersGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllDuties: StateFlow<List<PoliceRepository.MasterDoc<DutyRecord>>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllDutyRecordsGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllMess: StateFlow<List<PoliceRepository.MasterDoc<MessRecord>>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllMessRecordsGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllRunningCharts: StateFlow<List<PoliceRepository.MasterDoc<RunningChartRecord>>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllRunningChartsGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllAssignments: StateFlow<List<DutyAssignment>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllDutyAssignmentsGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllNotifications: StateFlow<List<AppNotification>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllNotificationsGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllBulletins: StateFlow<List<StationBulletin>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllBulletinsGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllChats: StateFlow<List<StationChatMessage>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllStationChatsGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllAlerts: StateFlow<List<EmergencyAlert>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllEmergencyAlertsGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllLocations: StateFlow<List<LocationHistoryPoint>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllLocationHistoryGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllStationVehicles: StateFlow<Map<String, List<String>>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllStationVehiclesGlobal() else flow { emit(emptyMap()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllWarrantsWanted: StateFlow<List<WarrantWantedRecord>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllWarrantsWantedGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllFieldInspections: StateFlow<List<FieldInspectionRecord>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllFieldInspectionsGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val masterAllStationVehiclePhotos: StateFlow<List<StationVehiclePhoto>> = masterStreamGate
        .flatMapLatest { enabled ->
            if (enabled) repository.observeAllStationVehiclePhotosGlobal() else flow { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun masterUploadStationVehiclePhoto(stationCode: String, vehicleNumber: String, photoUri: Uri) {
        val cleanSt = stationCode.trim().uppercase()
        val cleanVeh = vehicleNumber.trim().uppercase()
        if (cleanSt.isBlank() || cleanVeh.isBlank()) return
        viewModelScope.launch {
            val bmp = decodeBitmapFromUri(photoUri, maxDim = 900) ?: return@launch
            val b64 = PoliceAiAnalyzer.encodeBitmapToCompactBase64(bmp, maxDim = 720, quality = 78)
            val res = repository.saveStationVehiclePhoto(
                stationCode = cleanSt,
                vehicleNumber = cleanVeh,
                photoBase64 = b64,
                uploadedByName = "Master Control"
            )
            if (res.isSuccess) {
                _userMessage.emit("$cleanSt - $cleanVeh වාහන ඡායාරූපය සුරැකිණි!")
            }
        }
    }

    fun openMasterPasswordPrompt() {
        if (_isMasterAdminUnlocked.value) {
            _isMasterAdminDialogOpen.value = true
            syncMasterSessionAfterSignIn()
        } else {
            _masterSessionError.value = null
            _isMasterPasswordPromptOpen.value = true
        }
    }

    fun dismissMasterPasswordPrompt() {
        _isMasterPasswordPromptOpen.value = false
    }

    fun dismissMasterAdminDialog() {
        if (signedInInsideMasterVault && _appUser.value == null) {
            lockMasterControl()
        } else {
            _isMasterAdminDialogOpen.value = false
        }
    }

    fun unlockMasterControl(
        password: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (!isStealthPasswordValid(password)) {
            onError("රහස් මුරපදය වැරදියි!")
            return
        }
        pendingMasterPasskey = password
        _masterSessionError.value = null
        _isMasterAdminUnlocked.value = true
        _isMasterPasswordPromptOpen.value = false
        _isMasterAdminDialogOpen.value = true

        val signedUser = auth.currentUser
        if (signedUser != null) {
            activateRemoteMasterSession(password)
        }
        onSuccess()
    }

    fun syncMasterSessionAfterSignIn() {
        _currentUser.value = auth.currentUser
        val pass = pendingMasterPasskey ?: return
        if (auth.currentUser != null && _isMasterAdminUnlocked.value && !_isMasterSessionReady.value) {
            activateRemoteMasterSession(pass)
        }
    }

    private fun activateRemoteMasterSession(passkey: String) {
        val emailMatch = auth.currentUser?.email.equals("ishankasthuri930814@gmail.com", ignoreCase = true)
        if (emailMatch) {
            _isMasterSessionReady.value = true
        }
        viewModelScope.launch {
            _isMasterSyncingSession.value = !emailMatch
            _masterSessionError.value = null
            val res = repository.activateMasterControlSession(passkey)
            _isMasterSyncingSession.value = false
            if (res.isSuccess || emailMatch) {
                _isMasterSessionReady.value = true
            } else {
                _masterSessionError.value = "Cloud Master Session සක්‍රීය කිරීම අසාර්ථක විය: ${res.exceptionOrNull()?.localizedMessage ?: ""}"
            }
        }
    }

    private var signedInInsideMasterVault = false

    fun markSignedInFromMasterVault() {
        markSignedIn()
        if (_appUser.value == null) {
            signedInInsideMasterVault = true
        }
    }

    fun lockMasterControl() {
        val shouldSignOutToPortal = signedInInsideMasterVault && _appUser.value == null
        signedInInsideMasterVault = false
        _isMasterAdminDialogOpen.value = false
        _isMasterPasswordPromptOpen.value = false
        _isMasterAdminUnlocked.value = false
        _isMasterSessionReady.value = false
        pendingMasterPasskey = null
        _masterSessionError.value = null
        if (shouldSignOutToPortal) {
            logout()
            viewModelScope.launch {
                _userMessage.emit("ප්‍රධාන පාලක පුවරුව ආරක්ෂිතව අගුළු දැමිණි.")
            }
        } else {
            viewModelScope.launch {
                repository.clearMasterControlSession()
                _userMessage.emit("ප්‍රධාන පාලක පුවරුව ආරක්ෂිතව අගුළු දැමිණි.")
            }
        }
    }

    fun masterUpdateUser(
        targetUid: String,
        displayName: String,
        role: String,
        status: String,
        oicStationCode: String,
        stationName: String,
        rank: String,
        badgeNumber: String,
        phoneNumber: String,
        address: String,
        isOnDuty: Boolean,
        hiddenFromStationLists: Boolean,
        hiddenOnMap: Boolean,
        pauseLocationLogging: Boolean,
        hideDutyStatus: Boolean,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.masterUpdateUser(
                targetUid = targetUid,
                displayName = displayName,
                role = role,
                status = status,
                oicStationCode = oicStationCode,
                stationName = stationName,
                rank = rank,
                badgeNumber = badgeNumber,
                phoneNumber = phoneNumber,
                address = address,
                isOnDuty = isOnDuty,
                hiddenFromStationLists = hiddenFromStationLists,
                hiddenOnMap = hiddenOnMap,
                pauseLocationLogging = pauseLocationLogging,
                hideDutyStatus = hideDutyStatus
            )
            if (res.isSuccess) {
                _userMessage.emit("$displayName ගේ තොරතුරු සාර්ථකව යාවත්කාලීන විය!")
                onComplete(true)
            } else {
                _userMessage.emit("යාවත්කාලීන කිරීම අසාර්ථක විය: ${res.exceptionOrNull()?.localizedMessage ?: ""}")
                onComplete(false)
            }
        }
    }

    fun masterDeleteUser(targetUid: String, displayName: String) {
        viewModelScope.launch {
            val res = repository.masterDeleteUser(targetUid)
            if (res.isSuccess) {
                _userMessage.emit("$displayName පද්ධතියෙන් ඉවත් කරන ලදී.")
            } else {
                _userMessage.emit("පරිශීලක ඉවත් කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun masterDeleteDoc(collection: String, docId: String, label: String = "සටහන") {
        viewModelScope.launch {
            val res = repository.masterDeleteDocument(collection, docId)
            if (res.isSuccess) {
                _userMessage.emit("$label මකා දමන ලදී.")
            } else {
                _userMessage.emit("$label මකා දැමීම අසාර්ථක විය.")
            }
        }
    }

    fun masterDeleteBulletin(bulletin: StationBulletin) {
        viewModelScope.launch {
            val res = repository.deleteStationBulletin(bulletin)
            if (res.isSuccess) {
                _userMessage.emit("දැන්වීම / වරෙන්තුව මකා දමන ලදී.")
            } else {
                _userMessage.emit("මකා දැමීම අසාර්ථක විය.")
            }
        }
    }

    fun masterToggleWarrantStatus(bulletinId: String, newStatus: String) {
        viewModelScope.launch {
            val res = repository.updateBulletinWarrantStatus(bulletinId, newStatus)
            if (res.isSuccess) {
                _userMessage.emit("වරෙන්තු තත්ත්වය යාවත්කාලීන විය ($newStatus).")
            } else {
                _userMessage.emit("වරෙන්තු තත්ත්වය යාවත්කාලීන කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun masterResolveSos(alertId: String) {
        viewModelScope.launch {
            repository.resolveEmergencyAlert(alertId)
            _userMessage.emit("SOS ඇඟවීම විසඳන ලදී.")
        }
    }

    fun masterSaveStationVehicles(stationCode: String, vehicles: List<String>) {
        val clean = stationCode.trim().uppercase()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val res = repository.saveStationVehicles(clean, vehicles)
            if (res.isSuccess) {
                _userMessage.emit("$clean ස්ථාන වාහන ලැයිස්තුව යාවත්කාලීන විය!")
            } else {
                _userMessage.emit("වාහන යාවත්කාලීන කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun masterSendNotification(
        title: String,
        message: String,
        targetType: String, // "ALL", "STATION", "USER"
        targetStationCode: String = "",
        targetUid: String = "",
        isUrgent: Boolean = false,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.sendNotification(
                title = title,
                message = message,
                senderName = "ප්‍රධාන පාලක (Master Control)",
                senderRole = "MASTER_ADMIN",
                targetType = targetType,
                targetStationCode = targetStationCode,
                targetUid = targetUid,
                priority = if (isUrgent) "URGENT" else "NORMAL",
                senderPhotoBase64 = ""
            )
            if (res.isSuccess) {
                _userMessage.emit("ප්‍රධාන පාලක දැනුම්දීම සාර්ථකව යවන ලදී!")
                onComplete(true)
            } else {
                _userMessage.emit("දැනුම්දීම යැවීම අසාර්ථක විය: ${res.exceptionOrNull()?.localizedMessage ?: ""}")
                onComplete(false)
            }
        }
    }

    fun masterApproveAllPending() {
        val pendingUids = masterAllUsers.value.filter { it.status == "PENDING" }.map { it.uid }
        if (pendingUids.isEmpty()) {
            viewModelScope.launch { _userMessage.emit("අනුමැතිය අපේක්ෂිත ගිණුම් නොමැත.") }
            return
        }
        viewModelScope.launch {
            val res = repository.masterApproveAllPendingUsers(pendingUids)
            if (res.isSuccess) {
                _userMessage.emit("ගිණුම් ${res.getOrDefault(0)} ක් එකවර අනුමත කරන ලදී!")
            } else {
                _userMessage.emit("සමූහ අනුමත කිරීම අසාර්ථක විය.")
            }
        }
    }

    fun masterResolveAllSos() {
        val activeIds = masterAllAlerts.value.filter { it.status == "ACTIVE" }.map { it.id }
        if (activeIds.isEmpty()) {
            viewModelScope.launch { _userMessage.emit("සක්‍රීය SOS ඇඟවීම් නොමැත.") }
            return
        }
        viewModelScope.launch {
            val res = repository.masterResolveAllActiveSos(activeIds)
            if (res.isSuccess) {
                _userMessage.emit("සක්‍රීය SOS ඇඟවීම් ${res.getOrDefault(0)} ක් විසඳන ලදී!")
            } else {
                _userMessage.emit("SOS ඇඟවීම් විසඳීම අසාර්ථක විය.")
            }
        }
    }
}

class PoliceViewModelFactory(
    private val repository: PoliceRepository,
    private val application: Application
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PoliceViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return PoliceViewModel(repository, application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
