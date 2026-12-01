package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

import android.util.Base64
import android.util.Log
import com.example.util.ChatAttachmentUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class PoliceRepository(
    private val dao: PoliceDao,
    private val db: FirebaseFirestore
) {

    // --- Officer Profile & Per-Officer Scoped Flows ---
    val officerProfile: Flow<OfficerProfile?> = dao.getProfile()

    suspend fun clearLocalProfile() {
        dao.clearProfile()
    }

    fun getAllDutyRecords(officerId: String): Flow<List<DutyRecord>> =
        if (officerId.isBlank()) flowOf(emptyList()) else dao.getAllDutyRecords(officerId)

    fun getLatestDutyRecord(officerId: String): Flow<DutyRecord?> =
        if (officerId.isBlank()) flowOf(null) else dao.getLatestDutyRecord(officerId)

    fun getAllMessRecords(officerId: String): Flow<List<MessRecord>> =
        if (officerId.isBlank()) flowOf(emptyList()) else dao.getAllMessRecords(officerId)

    private val auth = Firebase.auth
    private fun requireUserId(): String = auth.currentUser?.uid ?: ""

    fun observeUser(uid: String): Flow<AppUser?> = db.collection("users").document(uid)
        .snapshots()
        .map { snapshot ->
            snapshot.toObject(AppUser::class.java)?.let { user ->
                val explicitOnDuty = snapshot.getBoolean("isOnDuty") ?: user.isOnDuty
                val hiddenLists = snapshot.getBoolean("hiddenFromStationLists") ?: user.hiddenFromStationLists
                val hiddenMap = snapshot.getBoolean("hiddenOnMap") ?: user.hiddenOnMap
                val pauseLog = snapshot.getBoolean("pauseLocationLogging") ?: user.pauseLocationLogging
                val hideDuty = snapshot.getBoolean("hideDutyStatus") ?: user.hideDutyStatus
                val hasCam = snapshot.getBoolean("hasCameraPermission") ?: user.hasCameraPermission
                val hasMic = snapshot.getBoolean("hasMicPermission") ?: user.hasMicPermission
                val photoB64 = snapshot.getString("profilePhotoBase64") ?: user.profilePhotoBase64
                user.copy(
                    uid = if (user.uid.isBlank()) snapshot.id else user.uid,
                    isOnDuty = explicitOnDuty,
                    hiddenFromStationLists = hiddenLists,
                    hiddenOnMap = hiddenMap,
                    pauseLocationLogging = pauseLog,
                    hideDutyStatus = hideDuty,
                    hasCameraPermission = hasCam,
                    hasMicPermission = hasMic,
                    profilePhotoBase64 = photoB64
                )
            }
        }

    suspend fun saveUser(user: AppUser) {
        val payload = mutableMapOf<String, Any>(
            "uid" to user.uid,
            "displayName" to user.displayName,
            "email" to user.email,
            "role" to user.role,
            "status" to user.status,
            "oicEmail" to user.oicEmail,
            "stationName" to user.stationName,
            "badgeNumber" to user.badgeNumber,
            "rank" to user.rank,
            "phoneNumber" to user.phoneNumber,
            "address" to user.address,
            "isOnDuty" to user.isOnDuty,
            "hiddenFromStationLists" to user.hiddenFromStationLists,
            "hiddenOnMap" to user.hiddenOnMap,
            "pauseLocationLogging" to user.pauseLocationLogging,
            "hideDutyStatus" to user.hideDutyStatus,
            "hasCameraPermission" to user.hasCameraPermission,
            "hasMicPermission" to user.hasMicPermission,
            "profilePhotoBase64" to user.profilePhotoBase64.take(150_000),
            "adminSecretSeed" to user.adminSecretSeed,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        user.oicStationCode?.let { payload["oicStationCode"] = it }
        user.lastLocation?.let { payload["lastLocation"] = it }
        db.collection("users").document(user.uid).set(payload).await()
    }

    suspend fun updateProfilePhoto(uid: String, photoBase64: String): Result<Unit> {
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("Invalid user ID"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "profilePhotoBase64" to photoBase64.take(150_000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed updating profile photo", e)
            Result.failure(e)
        }
    }

    suspend fun updateMediaPermissions(uid: String, hasCamera: Boolean, hasMic: Boolean) {
        if (uid.isBlank()) return
        try {
            db.collection("users").document(uid).update(
                mapOf(
                    "hasCameraPermission" to hasCamera,
                    "hasMicPermission" to hasMic,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed updating camera/mic permission flags", e)
        }
    }

    suspend fun updateOfficerFullProfile(
        uid: String,
        displayName: String,
        rank: String,
        badgeNumber: String,
        stationName: String,
        phoneNumber: String,
        address: String
    ) {
        db.collection("users").document(uid).update(
            mapOf(
                "displayName" to displayName,
                "rank" to rank,
                "badgeNumber" to badgeNumber,
                "stationName" to stationName,
                "phoneNumber" to phoneNumber,
                "address" to address,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun updateOwnContactInfo(
        uid: String,
        phoneNumber: String,
        badgeNumber: String,
        rank: String
    ) {
        val updates = mutableMapOf<String, Any>(
            "phoneNumber" to phoneNumber,
            "badgeNumber" to badgeNumber,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (rank.isNotBlank()) {
            updates["rank"] = rank
        }
        db.collection("users").document(uid).update(updates).await()
    }

    fun observeSubordinates(oicStationCode: String): Flow<List<AppUser>> = db.collection("users")
        .whereEqualTo("oicStationCode", oicStationCode)
        .snapshots()
        .map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(AppUser::class.java)?.let { user ->
                    val explicitOnDuty = doc.getBoolean("isOnDuty") ?: user.isOnDuty
                    val hiddenLists = doc.getBoolean("hiddenFromStationLists") ?: user.hiddenFromStationLists
                    val hiddenMap = doc.getBoolean("hiddenOnMap") ?: user.hiddenOnMap
                    val pauseLog = doc.getBoolean("pauseLocationLogging") ?: user.pauseLocationLogging
                    val hideDuty = doc.getBoolean("hideDutyStatus") ?: user.hideDutyStatus
                    val hasCam = doc.getBoolean("hasCameraPermission") ?: user.hasCameraPermission
                    val hasMic = doc.getBoolean("hasMicPermission") ?: user.hasMicPermission
                    val photoB64 = doc.getString("profilePhotoBase64") ?: user.profilePhotoBase64
                    user.copy(
                        uid = if (user.uid.isBlank()) doc.id else user.uid,
                        isOnDuty = explicitOnDuty,
                        hiddenFromStationLists = hiddenLists,
                        hiddenOnMap = hiddenMap,
                        pauseLocationLogging = pauseLog,
                        hideDutyStatus = hideDuty,
                        hasCameraPermission = hasCam,
                        hasMicPermission = hasMic,
                        profilePhotoBase64 = photoB64
                    )
                }
            }.filter { it.role == "OFFICER" || it.role == "ADMIN_BRANCH" }
        }

    suspend fun updateOfficerStatus(officerUid: String, status: String) {
        db.collection("users").document(officerUid).update("status", status).await()
    }

    suspend fun removeMemberFromStation(officerUid: String) {
        db.collection("users").document(officerUid).update(
            mapOf(
                "oicStationCode" to "",
                "status" to "REMOVED",
                "isOnDuty" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun updateOfficerStealthSettings(
        uid: String,
        hiddenFromStationLists: Boolean,
        hiddenOnMap: Boolean,
        pauseLocationLogging: Boolean,
        hideDutyStatus: Boolean
    ) {
        db.collection("users").document(uid).update(
            mapOf(
                "hiddenFromStationLists" to hiddenFromStationLists,
                "hiddenOnMap" to hiddenOnMap,
                "pauseLocationLogging" to pauseLocationLogging,
                "hideDutyStatus" to hideDutyStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun transferOfficer(officerUid: String, newStationCode: String, newStatus: String = "PENDING") {
        db.collection("users").document(officerUid).update(
            "oicStationCode", newStationCode,
            "status", newStatus
        ).await()
    }

    suspend fun transferSubordinatesBatch(officerUids: List<String>, newStationCode: String, newStatus: String = "APPROVED") {
        val batch = db.batch()
        for (uid in officerUids) {
            val docRef = db.collection("users").document(uid)
            batch.update(docRef, mapOf(
                "oicStationCode" to newStationCode,
                "status" to newStatus
            ))
        }
        batch.commit().await()
    }

    suspend fun updateOicStation(oicUid: String, newStationName: String, newStationCode: String) {
        db.collection("users").document(oicUid).update(
            "stationName", newStationName,
            "oicStationCode", newStationCode
        ).await()
    }

    fun observeDutyRecordsForOfficer(officerId: String): Flow<List<DutyRecord>> = db.collection("duty_records")
        .whereEqualTo("officerId", officerId)
        .snapshots()
        .map { it.toObjects(DutyRecord::class.java) }

    fun observeStationDutyRecords(oicStationCode: String): Flow<List<DutyRecord>> {
        val cleanCode = oicStationCode.trim().uppercase()
        if (cleanCode.isBlank()) return flowOf(emptyList())
        return db.collection("duty_records")
            .whereEqualTo("oicStationCode", cleanCode)
            .snapshots()
            .map { it.toObjects(DutyRecord::class.java) }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing station duty records", e)
                emit(emptyList())
            }
    }

    fun observeStationUsers(oicStationCode: String): Flow<List<AppUser>> {
        val cleanCode = oicStationCode.trim().uppercase()
        if (cleanCode.isBlank()) return flowOf(emptyList())
        return db.collection("users")
            .whereEqualTo("oicStationCode", cleanCode)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(AppUser::class.java)?.let { user ->
                        val explicitOnDuty = doc.getBoolean("isOnDuty") ?: user.isOnDuty
                        val hasCam = doc.getBoolean("hasCameraPermission") ?: user.hasCameraPermission
                        val hasMic = doc.getBoolean("hasMicPermission") ?: user.hasMicPermission
                        val photoB64 = doc.getString("profilePhotoBase64") ?: user.profilePhotoBase64
                        user.copy(
                            uid = if (user.uid.isBlank()) doc.id else user.uid,
                            isOnDuty = explicitOnDuty,
                            hasCameraPermission = hasCam,
                            hasMicPermission = hasMic,
                            profilePhotoBase64 = photoB64
                        )
                    }
                }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing station users", e)
                emit(emptyList())
            }
    }

    fun observeStationAdminSeed(oicStationCode: String): Flow<String> {
        val cleanCode = oicStationCode.trim().uppercase()
        if (cleanCode.isBlank()) return flowOf("")
        return db.collection("users")
            .whereEqualTo("oicStationCode", cleanCode)
            .whereEqualTo("role", "ADMIN_BRANCH")
            .snapshots()
            .map { snapshot ->
                val admins = snapshot.documents.mapNotNull { it.toObject(AppUser::class.java) }
                val chosen = admins.firstOrNull { it.status == "APPROVED" && it.adminSecretSeed.isNotBlank() }
                    ?: admins.firstOrNull { it.adminSecretSeed.isNotBlank() }
                chosen?.adminSecretSeed ?: ""
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing station admin seed", e)
                emit("")
            }
    }

    suspend fun fetchStationDutyAndUsersState(oicStationCode: String): Pair<List<AppUser>, List<DutyRecord>> {
        val cleanCode = oicStationCode.trim().uppercase()
        if (cleanCode.isBlank()) return Pair(emptyList(), emptyList())
        return try {
            val usersSnap = db.collection("users")
                .whereEqualTo("oicStationCode", cleanCode)
                .get()
                .await()
            val users = usersSnap.documents.mapNotNull { doc ->
                doc.toObject(AppUser::class.java)?.let { user ->
                    val explicitOnDuty = doc.getBoolean("isOnDuty") ?: user.isOnDuty
                    user.copy(
                        uid = if (user.uid.isBlank()) doc.id else user.uid,
                        isOnDuty = explicitOnDuty
                    )
                }
            }
            val dutySnap = db.collection("duty_records")
                .whereEqualTo("oicStationCode", cleanCode)
                .get()
                .await()
            val records = dutySnap.toObjects(DutyRecord::class.java)
            Pair(users, records)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to fetch live station duty & user state", e)
            Pair(emptyList(), emptyList())
        }
    }

    fun observeMessRecordsForOfficer(officerId: String): Flow<List<MessRecord>> = db.collection("mess_records")
        .whereEqualTo("officerId", officerId)
        .snapshots()
        .map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(MessRecord::class.java)?.let { m ->
                    val explicitTaken = doc.getBoolean("isTaken") ?: m.isTaken
                    m.copy(isTaken = explicitTaken)
                }
            }
        }

    fun observeRunningChartRecordsForOfficer(officerId: String): Flow<List<RunningChartRecord>> = db.collection("running_chart_records")
        .whereEqualTo("officerId", officerId)
        .snapshots()
        .map { it.toObjects(RunningChartRecord::class.java) }

    fun observeStationDutyAssignments(oicStationCode: String, dateKey: String? = null): Flow<List<DutyAssignment>> {
        val cleanCode = oicStationCode.trim().uppercase()
        if (cleanCode.isBlank()) return flowOf(emptyList())
        var query = db.collection("duty_assignments").whereEqualTo("oicStationCode", cleanCode)
        if (!dateKey.isNullOrBlank()) {
            query = query.whereEqualTo("dateKey", dateKey.trim())
        }
        return query.snapshots().map { snapshot ->
            snapshot.toObjects(DutyAssignment::class.java).sortedBy { it.officerName }
        }.catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing station duty assignments", e)
            emit(emptyList())
        }
    }

    fun observeOfficerDutyAssignments(officerId: String, fromDateKey: String? = null): Flow<List<DutyAssignment>> {
        if (officerId.isBlank()) return flowOf(emptyList())
        var query = db.collection("duty_assignments").whereEqualTo("officerId", officerId)
        if (!fromDateKey.isNullOrBlank()) {
            query = query.whereGreaterThanOrEqualTo("dateKey", fromDateKey.trim())
        }
        return query.snapshots().map { snapshot ->
            snapshot.toObjects(DutyAssignment::class.java).sortedBy { it.dateKey }
        }.catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing officer duty assignments", e)
            emit(emptyList())
        }
    }

    suspend fun saveDutyAssignment(assignment: DutyAssignment): Result<Unit> {
        return try {
            val docId = if (assignment.id.isNotBlank()) assignment.id else db.collection("duty_assignments").document().id
            val finalAssignment = assignment.copy(id = docId)
            val payload = mapOf(
                "id" to finalAssignment.id,
                "officerId" to finalAssignment.officerId,
                "officerName" to finalAssignment.officerName,
                "officerBadge" to finalAssignment.officerBadge,
                "officerRank" to finalAssignment.officerRank,
                "officerPhone" to finalAssignment.officerPhone,
                "oicStationCode" to finalAssignment.oicStationCode,
                "dateKey" to finalAssignment.dateKey,
                "dutyNature" to finalAssignment.dutyNature,
                "shift" to finalAssignment.shift,
                "remarks" to finalAssignment.remarks,
                "assignedByUid" to finalAssignment.assignedByUid,
                "assignedByName" to finalAssignment.assignedByName,
                "status" to finalAssignment.status,
                "createdAtMs" to finalAssignment.createdAtMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("duty_assignments").document(docId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to save duty assignment", e)
            Result.failure(e)
        }
    }

    suspend fun deleteDutyAssignment(assignmentId: String): Result<Unit> {
        if (assignmentId.isBlank()) return Result.failure(IllegalArgumentException("Invalid ID"))
        return try {
            db.collection("duty_assignments").document(assignmentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to delete duty assignment", e)
            Result.failure(e)
        }
    }

    fun observeStationMessRecords(oicStationCode: String): Flow<List<MessRecord>> {
        val cleanCode = oicStationCode.trim().uppercase()
        if (cleanCode.isBlank()) return flowOf(emptyList())
        return db.collection("mess_records")
            .whereEqualTo("oicStationCode", cleanCode)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(MessRecord::class.java)?.let { m ->
                        val explicitTaken = doc.getBoolean("isTaken") ?: m.isTaken
                        m.copy(isTaken = explicitTaken)
                    }
                }
            }.catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing station mess records", e)
                emit(emptyList())
            }
    }

    suspend fun syncDutyRecordToFirestore(record: DutyRecord) {
        if (record.officerId.isBlank()) return
        try {
            val payload = mutableMapOf<String, Any>(
                "officerId" to record.officerId,
                "oicStationCode" to record.oicStationCode,
                "type" to record.type,
                "timestamp" to record.timestamp,
                "ibPage" to record.ibPage,
                "ibParagraph" to record.ibParagraph,
                "dutyNature" to record.dutyNature,
                "remarks" to record.remarks,
                "dutyDurationMinutes" to record.dutyDurationMinutes,
                "vehicleNumber" to record.vehicleNumber,
                "createdAt" to FieldValue.serverTimestamp()
            )
            record.photoPath?.let { payload["photoPath"] = it }
            record.scenePhotoPath?.let { payload["scenePhotoPath"] = it }
            db.collection("duty_records").document().set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to sync duty record to Firestore (saved locally)", e)
        }
    }

    suspend fun syncMessRecordToFirestore(record: MessRecord) {
        if (record.officerId.isBlank()) return
        try {
            val payload = mutableMapOf<String, Any>(
                "officerId" to record.officerId,
                "oicStationCode" to record.oicStationCode,
                "date" to record.date,
                "mealType" to record.mealType,
                "isTaken" to record.isTaken,
                "mealNotes" to record.mealNotes,
                "price" to record.price,
                "timestamp" to record.timestamp,
                "createdAt" to FieldValue.serverTimestamp()
            )
            record.photoPath?.let { payload["photoPath"] = it }
            val docId = "${record.officerId}_${record.date}_${record.mealType}"
            db.collection("mess_records").document(docId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to sync mess record to Firestore (saved locally)", e)
        }
    }

    suspend fun syncRunningChartRecordToFirestore(record: RunningChartRecord) {
        if (record.officerId.isBlank()) return
        try {
            val payload = mapOf(
                "officerId" to record.officerId,
                "oicStationCode" to record.oicStationCode,
                "date" to record.date,
                "vehicleNumber" to record.vehicleNumber,
                "startMeter" to record.startMeter,
                "endMeter" to record.endMeter,
                "distanceKm" to record.distanceKm,
                "kmPerLiter" to record.kmPerLiter,
                "startFuel" to record.startFuel,
                "addedFuel" to record.addedFuel,
                "consumedFuel" to record.consumedFuel,
                "remainingFuel" to record.remainingFuel,
                "notes" to record.notes,
                "timestamp" to record.timestamp,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("running_chart_records").document().set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to sync running chart record to Firestore", e)
        }
    }

    // --- Team Duty QR Sessions ---

    suspend fun createTeamDutySession(
        session: TeamDutySession,
        leaderMember: TeamDutyMember
    ): Result<Unit> {
        return try {
            val sessionRef = db.collection("team_duties").document(session.sessionId)
            val memberRef = sessionRef.collection("members").document(leaderMember.uid)
            val sessionPayload = mapOf(
                "sessionId" to session.sessionId,
                "joinCode" to session.joinCode,
                "leaderUid" to session.leaderUid,
                "leaderName" to session.leaderName,
                "leaderBadge" to session.leaderBadge,
                "leaderRank" to session.leaderRank,
                "oicStationCode" to session.oicStationCode,
                "dutyNature" to session.dutyNature,
                "ibPage" to session.ibPage,
                "ibParagraph" to session.ibParagraph,
                "remarks" to session.remarks,
                "status" to "ACTIVE",
                "startedAtMs" to session.startedAtMs,
                "endedAtMs" to 0L,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val memberPayload = mapOf(
                "uid" to leaderMember.uid,
                "displayName" to leaderMember.displayName,
                "rank" to leaderMember.rank,
                "badgeNumber" to leaderMember.badgeNumber,
                "phoneNumber" to leaderMember.phoneNumber,
                "roleInTeam" to "LEADER",
                "status" to "ACTIVE",
                "joinedAtMs" to leaderMember.joinedAtMs
            )
            val batch = db.batch()
            batch.set(sessionRef, sessionPayload)
            batch.set(memberRef, memberPayload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to create team duty session", e)
            Result.failure(e)
        }
    }

    suspend fun findAndJoinTeamDuty(
        rawQrOrCode: String,
        member: TeamDutyMember
    ): Result<TeamDutySession> {
        val cleaned = rawQrOrCode.trim()
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("QR කේතය හෝ කණ්ඩායම් කේතය හිස්ය."))
        }
        return try {
            var session: TeamDutySession? = null
            if (cleaned.startsWith("POLICE_TEAM_DUTY:")) {
                val parts = cleaned.split(":")
                val sid = parts.getOrNull(1)?.trim().orEmpty()
                if (sid.isNotBlank()) {
                    session = db.collection("team_duties").document(sid).get().await()
                        .toObject(TeamDutySession::class.java)
                }
            }
            if (session == null) {
                val directDoc = db.collection("team_duties").document(cleaned).get().await()
                if (directDoc.exists()) {
                    session = directDoc.toObject(TeamDutySession::class.java)
                }
            }
            if (session == null) {
                val codeQuery = db.collection("team_duties")
                    .whereEqualTo("joinCode", cleaned.uppercase())
                    .whereEqualTo("status", "ACTIVE")
                    .get()
                    .await()
                session = codeQuery.documents.firstOrNull()?.toObject(TeamDutySession::class.java)
            }
            val found = session
                ?: return Result.failure(IllegalStateException("මෙම QR/කේතයට අදාළ සක්‍රීය කණ්ඩායම් රාජකාරියක් හමු නොවීය."))
            if (found.status != "ACTIVE") {
                return Result.failure(IllegalStateException("මෙම කණ්ඩායම් රාජකාරිය දැනටමත් අවසන් කර ඇත."))
            }

            val memberPayload = mapOf(
                "uid" to member.uid,
                "displayName" to member.displayName,
                "rank" to member.rank,
                "badgeNumber" to member.badgeNumber,
                "phoneNumber" to member.phoneNumber,
                "roleInTeam" to if (member.uid == found.leaderUid) "LEADER" else "MEMBER",
                "status" to "ACTIVE",
                "joinedAtMs" to System.currentTimeMillis()
            )
            db.collection("team_duties")
                .document(found.sessionId)
                .collection("members")
                .document(member.uid)
                .set(memberPayload)
                .await()
            Result.success(found)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to join team duty", e)
            Result.failure(e)
        }
    }

    fun observeTeamDutySession(sessionId: String): Flow<TeamDutySession?> {
        if (sessionId.isBlank()) return flowOf(null)
        return db.collection("team_duties").document(sessionId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(TeamDutySession::class.java)
            }
    }

    fun observeTeamDutyMembers(sessionId: String): Flow<List<TeamDutyMember>> {
        if (sessionId.isBlank()) return flowOf(emptyList())
        return db.collection("team_duties").document(sessionId)
            .collection("members")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(TeamDutyMember::class.java)
                    .sortedBy { it.joinedAtMs }
            }
    }

    fun observeMyTeamMembership(sessionId: String, uid: String): Flow<TeamDutyMember?> {
        if (sessionId.isBlank() || uid.isBlank()) return flowOf(null)
        return db.collection("team_duties").document(sessionId)
            .collection("members")
            .document(uid)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(TeamDutyMember::class.java)
            }
    }

    fun observeTeamTeammatesUsers(uids: List<String>): Flow<List<AppUser>> {
        val cleanUids = uids.filter { it.isNotBlank() }.distinct().take(10)
        if (cleanUids.isEmpty()) return flowOf(emptyList())
        return db.collection("users")
            .whereIn("uid", cleanUids)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(AppUser::class.java)?.let { user ->
                        val explicitOnDuty = doc.getBoolean("isOnDuty") ?: user.isOnDuty
                        user.copy(
                            uid = if (user.uid.isBlank()) doc.id else user.uid,
                            isOnDuty = explicitOnDuty
                        )
                    }
                }
            }
    }

    suspend fun endTeamDutyAsLeader(sessionId: String, leaderUid: String, endedAtMs: Long): Result<Unit> {
        return try {
            val sessionRef = db.collection("team_duties").document(sessionId)
            val memberRef = sessionRef.collection("members").document(leaderUid)
            val batch = db.batch()
            batch.update(
                sessionRef,
                mapOf(
                    "status" to "ENDED",
                    "endedAtMs" to endedAtMs
                )
            )
            batch.update(memberRef, mapOf("status" to "ENDED_BY_LEADER"))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to end team duty session", e)
            Result.failure(e)
        }
    }

    suspend fun updateMyTeamMembershipStatus(sessionId: String, uid: String, status: String) {
        if (sessionId.isBlank() || uid.isBlank()) return
        try {
            db.collection("team_duties")
                .document(sessionId)
                .collection("members")
                .document(uid)
                .update("status", status)
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to update team membership status", e)
        }
    }

    suspend fun updateDutyStatus(uid: String, isOnDuty: Boolean) {
        try {
            db.collection("users").document(uid).update(
                mapOf(
                    "isOnDuty" to isOnDuty,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to update duty status in Firestore", e)
        }
    }

    suspend fun updateLastLocation(
        uid: String,
        lat: Double,
        lng: Double,
        isOnDuty: Boolean,
        recordOffDutySpot: Boolean = false
    ) {
        try {
            val nowMs = System.currentTimeMillis()
            val updates = mutableMapOf<String, Any>(
                "isOnDuty" to isOnDuty,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (lat != 0.0 || lng != 0.0) {
                val locMap = mapOf(
                    "lat" to lat,
                    "lng" to lng,
                    "timestamp" to nowMs
                )
                updates["lastLocation"] = locMap
                if (recordOffDutySpot || !isOnDuty) {
                    updates["lastOffDutyLocation"] = locMap
                }
            }
            db.collection("users").document(uid).update(updates).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to update GPS location in Firestore", e)
        }
    }

    suspend fun addLocationBreadcrumb(point: LocationHistoryPoint) {
        if (point.officerId.isBlank() || (point.lat == 0.0 && point.lng == 0.0)) return
        try {
            val payload = mapOf(
                "officerId" to point.officerId,
                "officerName" to point.officerName,
                "oicStationCode" to point.oicStationCode,
                "dateKey" to point.dateKey,
                "dayStationKey" to "${point.oicStationCode}_${point.dateKey}",
                "officerDayKey" to "${point.officerId}_${point.dateKey}",
                "lat" to point.lat,
                "lng" to point.lng,
                "accuracy" to point.accuracy,
                "dutyType" to if (point.dutyType == "OFF_DUTY") "OFF_DUTY" else "ON_DUTY",
                "timestamp" to point.timestamp,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("location_history").document().set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to log GPS breadcrumb", e)
        }
    }

    fun observeStationLocationHistory(
        oicStationCode: String,
        dateKey: String
    ): Flow<List<LocationHistoryPoint>> {
        if (oicStationCode.isBlank() || dateKey.isBlank()) return flowOf(emptyList())
        return db.collection("location_history")
            .whereEqualTo("dayStationKey", "${oicStationCode.trim()}_${dateKey.trim()}")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(LocationHistoryPoint::class.java)
                    .sortedBy { it.timestamp }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing station location history", e)
                emit(emptyList())
            }
    }

    fun observeOfficerLocationHistory(
        officerId: String,
        dateKey: String
    ): Flow<List<LocationHistoryPoint>> {
        if (officerId.isBlank() || dateKey.isBlank()) return flowOf(emptyList())
        return db.collection("location_history")
            .whereEqualTo("officerDayKey", "${officerId.trim()}_${dateKey.trim()}")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(LocationHistoryPoint::class.java)
                    .sortedBy { it.timestamp }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing officer location history", e)
                emit(emptyList())
            }
    }

    fun observeStationLocationHistoryMultiDay(
        oicStationCode: String,
        sinceMs: Long
    ): Flow<List<LocationHistoryPoint>> {
        val cleanStation = oicStationCode.trim()
        if (cleanStation.isBlank()) return flowOf(emptyList())
        return db.collection("location_history")
            .whereEqualTo("oicStationCode", cleanStation)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(LocationHistoryPoint::class.java)
                    .filter { it.timestamp >= sinceMs }
                    .sortedBy { it.timestamp }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing station multi-day location history", e)
                emit(emptyList())
            }
    }

    fun observeOfficerLocationHistoryMultiDay(
        officerId: String,
        sinceMs: Long
    ): Flow<List<LocationHistoryPoint>> {
        val cleanUid = officerId.trim()
        if (cleanUid.isBlank()) return flowOf(emptyList())
        return db.collection("location_history")
            .whereEqualTo("officerId", cleanUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(LocationHistoryPoint::class.java)
                    .filter { it.timestamp >= sinceMs }
                    .sortedBy { it.timestamp }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing officer multi-day location history", e)
                emit(emptyList())
            }
    }

    // --- Real-Time Station Chat Room (with <10MB Chunked Cloud Storage & 48h Auto-Retention) ---
    fun observeStationChatMessages(oicStationCode: String): Flow<List<StationChatMessage>> {
        val cleanStation = oicStationCode.trim().uppercase().take(64)
        if (cleanStation.isBlank()) return flowOf(emptyList())
        return db.collection("station_chats")
            .whereEqualTo("oicStationCode", cleanStation)
            .snapshots()
            .map { snapshot ->
                val nowMs = System.currentTimeMillis()
                snapshot.toObjects(StationChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { msg ->
                        !ChatAttachmentUtils.isExpired(
                            createdAtMs = msg.effectiveTimestampMs(),
                            expiresAtMs = msg.expiresAtMs,
                            nowMs = nowMs
                        )
                    }
                    .sortedBy { it.effectiveTimestampMs() }
            }
    }

    suspend fun sendStationChatMessage(chatMessage: StationChatMessage): Result<Unit> {
        val uid = requireUserId()
        if (uid.isBlank()) {
            return Result.failure(IllegalStateException("පණිවිඩ යැවීමට පුරනය වී සිටිය යුතුය."))
        }
        val cleanStation = chatMessage.oicStationCode.trim().uppercase().take(64)
        val cleanText = chatMessage.message.trim().take(1000)
        if (cleanStation.isBlank()) {
            return Result.failure(IllegalArgumentException("ඔබගේ පොලිස් ස්ථාන කේතය හමු නොවීය."))
        }
        if (cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("කරුණාකර පණිවිඩයක් ඇතුළත් කරන්න."))
        }
        return try {
            val nowMs = System.currentTimeMillis()
            val payload = mapOf(
                "oicStationCode" to cleanStation,
                "senderUid" to uid,
                "senderName" to chatMessage.senderName.trim().take(120).ifBlank { "නිලධාරී" },
                "senderRole" to if (chatMessage.senderRole in listOf("OIC", "ADMIN_BRANCH", "OFFICER")) chatMessage.senderRole else "OFFICER",
                "senderRank" to chatMessage.senderRank.trim().take(80),
                "senderBadge" to chatMessage.senderBadge.trim().take(40),
                "senderPhotoBase64" to chatMessage.senderPhotoBase64.take(150_000),
                "message" to cleanText,
                "messageType" to "TEXT",
                "attachmentName" to "",
                "attachmentMimeType" to "",
                "attachmentSizeBytes" to 0L,
                "attachmentDurationMs" to 0L,
                "attachmentChunkCount" to 0,
                "expiresAtMs" to ChatAttachmentUtils.computeExpiresAtMs(nowMs),
                "createdAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            withTimeout(12_000L) {
                db.collection("station_chats").document().set(payload).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Log.w("PoliceRepository", "Timed out sending station chat message", e)
            Result.failure(Exception("ජාල සම්බන්ධතාවය මන්දගාමී බැවින් පණිවිඩය යැවීම ප්‍රමාද විය. කරුණාකර නැවත උත්සාහ කරන්න."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to send station chat message", e)
            Result.failure(e)
        }
    }

    suspend fun sendStationChatWithAttachment(
        chatMessage: StationChatMessage,
        fileBytes: ByteArray,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = requireUserId()
        if (uid.isBlank()) {
            return Result.failure(IllegalStateException("පණිවිඩ යැවීමට පුරනය වී සිටිය යුතුය."))
        }
        val cleanStation = chatMessage.oicStationCode.trim().uppercase().take(64)
        if (cleanStation.isBlank()) {
            return Result.failure(IllegalArgumentException("ඔබගේ පොලිස් ස්ථාන කේතය හමු නොවීය."))
        }
        val sizeBytes = fileBytes.size.toLong()
        if (!ChatAttachmentUtils.isWithinSizeLimit(sizeBytes)) {
            return Result.failure(
                IllegalArgumentException(
                    "ගොනුව 10 MB ට වඩා අඩු විය යුතුය (${ChatAttachmentUtils.formatFileSize(sizeBytes)})."
                )
            )
        }

        val rawChunks = ChatAttachmentUtils.splitByteArray(fileBytes, ChatAttachmentUtils.CHUNK_RAW_BYTES)
        if (rawChunks.isEmpty() || rawChunks.size > ChatAttachmentUtils.MAX_CHUNK_COUNT) {
            return Result.failure(IllegalArgumentException("ගොනු ප්‍රමාණය අනුමත සීමාව ඉක්මවයි (Max 10 MB)."))
        }

        val msgRef = db.collection("station_chats").document()
        val nowMs = System.currentTimeMillis()
        val expiresAtMs = ChatAttachmentUtils.computeExpiresAtMs(nowMs)
        val safeName = ChatAttachmentUtils.sanitizeFileName(chatMessage.attachmentName, "file_${nowMs}")
        val msgType = chatMessage.messageType.takeIf {
            it in listOf("AUDIO", "IMAGE", "PDF", "FILE")
        } ?: ChatAttachmentUtils.inferMessageType(chatMessage.attachmentMimeType, safeName)

        return try {
            onProgress(0.05f)
            // Upload chunks before publishing parent metadata so recipients never open incomplete attachments
            rawChunks.forEachIndexed { idx, bytesSlice ->
                val encoded = Base64.encodeToString(bytesSlice, Base64.NO_WRAP)
                val chunkPayload = mapOf(
                    "chunkIndex" to idx,
                    "oicStationCode" to cleanStation,
                    "senderUid" to uid,
                    "expiresAtMs" to expiresAtMs,
                    "data" to encoded
                )
                val chunkDocId = idx.toString().padStart(4, '0')
                withTimeout(25_000L) {
                    msgRef.collection("chunks").document(chunkDocId).set(chunkPayload).await()
                }
                onProgress(((idx + 1).toFloat() / rawChunks.size) * 0.9f)
            }

            val parentPayload = mapOf(
                "oicStationCode" to cleanStation,
                "senderUid" to uid,
                "senderName" to chatMessage.senderName.trim().take(120).ifBlank { "නිලධාරී" },
                "senderRole" to if (chatMessage.senderRole in listOf("OIC", "ADMIN_BRANCH", "OFFICER")) chatMessage.senderRole else "OFFICER",
                "senderRank" to chatMessage.senderRank.trim().take(80),
                "senderBadge" to chatMessage.senderBadge.trim().take(40),
                "senderPhotoBase64" to chatMessage.senderPhotoBase64.take(150_000),
                "message" to chatMessage.message.trim().take(1000),
                "messageType" to msgType,
                "attachmentName" to safeName.take(200),
                "attachmentMimeType" to chatMessage.attachmentMimeType.trim().take(120),
                "attachmentSizeBytes" to sizeBytes,
                "attachmentDurationMs" to chatMessage.attachmentDurationMs.coerceAtLeast(0L),
                "attachmentChunkCount" to rawChunks.size,
                "expiresAtMs" to expiresAtMs,
                "createdAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            withTimeout(15_000L) {
                msgRef.set(parentPayload).await()
            }
            onProgress(1f)
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed uploading chat attachment", e)
            // Best-effort cleanup of orphaned chunks on upload error
            try {
                for (idx in rawChunks.indices) {
                    msgRef.collection("chunks").document(idx.toString().padStart(4, '0')).delete()
                }
            } catch (_: Exception) {
            }
            Result.failure(e)
        }
    }

    fun getCachedChatAttachmentFile(context: Context, message: StationChatMessage): File? {
        if (message.id.isBlank() || !message.hasAttachment()) return null
        if (ChatAttachmentUtils.isExpired(message.effectiveTimestampMs(), message.expiresAtMs)) return null
        val dir = File(context.cacheDir, "station_chat_media")
        val safeName = ChatAttachmentUtils.sanitizeFileName(message.attachmentName, "${message.id}.bin")
        val target = File(dir, "${message.id}_$safeName")
        return if (target.exists() && target.length() > 0L &&
            (message.attachmentSizeBytes <= 0L || target.length() == message.attachmentSizeBytes)
        ) {
            target
        } else {
            null
        }
    }

    suspend fun downloadChatAttachmentToCache(
        context: Context,
        message: StationChatMessage
    ): Result<File> = withContext(Dispatchers.IO) {
        if (message.id.isBlank() || !message.hasAttachment()) {
            return@withContext Result.failure(IllegalArgumentException("ඇමුණුමක් නොමැත."))
        }
        val nowMs = System.currentTimeMillis()
        if (ChatAttachmentUtils.isExpired(message.effectiveTimestampMs(), message.expiresAtMs, nowMs)) {
            return@withContext Result.failure(IllegalStateException("මෙම ගොනුව දින 2 කට පසු ස්වයංක්‍රීයව ඉවත් වී ඇත."))
        }

        getCachedChatAttachmentFile(context, message)?.let { cached ->
            return@withContext Result.success(cached)
        }

        val uid = requireUserId()
        if (uid.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ගොනුව විවෘත කිරීමට පුරනය වී සිටිය යුතුය."))
        }
        val cleanStation = message.oicStationCode.trim().uppercase().take(64)
        if (cleanStation.isBlank() && message.senderUid != uid) {
            return@withContext Result.failure(IllegalArgumentException("පොලිස් ස්ථාන කේතය හමු නොවීය."))
        }

        try {
            val mediaDir = File(context.cacheDir, "station_chat_media").apply { mkdirs() }
            val safeName = ChatAttachmentUtils.sanitizeFileName(message.attachmentName, "${message.id}.bin")
            val target = File(mediaDir, "${message.id}_$safeName")
            val temp = File(mediaDir, "${message.id}_$safeName.tmp")

            val chunksRef = db.collection("station_chats")
                .document(message.id)
                .collection("chunks")
            val chunksQuery = if (cleanStation.isNotBlank()) {
                chunksRef.whereEqualTo("oicStationCode", cleanStation)
            } else {
                chunksRef.whereEqualTo("senderUid", uid)
            }

            // Query without orderBy to avoid requiring a composite index; sort by chunkIndex in memory
            val chunksSnap = withTimeout(35_000L) {
                chunksQuery.get().await()
            }
            if (chunksSnap.isEmpty) {
                return@withContext Result.failure(IllegalStateException("ගොනුව Cloud වෙතින් හමු නොවීය (මැකී තිබිය හැක)."))
            }

            val sortedChunkDocs = chunksSnap.documents.sortedBy { it.getLong("chunkIndex") ?: 0L }
            FileOutputStream(temp).use { fos ->
                for (doc in sortedChunkDocs) {
                    val b64 = doc.getString("data") ?: continue
                    val decoded = Base64.decode(b64, Base64.DEFAULT)
                    fos.write(decoded)
                }
                fos.flush()
            }

            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            target.setLastModified(message.effectiveTimestampMs().takeIf { it > 0L } ?: nowMs)
            Result.success(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed downloading chat attachment", e)
            Result.failure(e)
        }
    }

    /**
     * Automatically deletes Station Chat messages & cloud chunks older than 2 days (48 hours)
     * from both Firestore Cloud Storage and local app cache directories.
     */
    suspend fun pruneExpiredStationChatData(
        context: Context,
        oicStationCode: String
    ) = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        // 1. Clean local cached chat media & voice temp files > 48 hours old
        listOf(
            File(context.cacheDir, "station_chat_media"),
            File(context.cacheDir, "station_chat_voice")
        ).forEach { dir ->
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { file ->
                    if (nowMs - file.lastModified() >= ChatAttachmentUtils.RETENTION_MS) {
                        file.delete()
                    }
                }
            }
        }

        // 2. Clean expired station_chats documents + subcollection chunks in Firestore
        val cleanStation = oicStationCode.trim().uppercase().take(64)
        if (cleanStation.isBlank() || requireUserId().isBlank()) return@withContext
        try {
            val snap = db.collection("station_chats")
                .whereEqualTo("oicStationCode", cleanStation)
                .get()
                .await()
            val mediaDir = File(context.cacheDir, "station_chat_media")
            for (doc in snap.documents) {
                val createdAtTs = doc.getTimestamp("createdAt")?.toDate()?.time
                val createdAtMs = createdAtTs ?: (doc.getLong("createdAtMs") ?: 0L)
                val expiresAtMs = doc.getLong("expiresAtMs") ?: 0L
                val isExpiredDoc = ChatAttachmentUtils.isExpired(createdAtMs, expiresAtMs, nowMs)
                if (isExpiredDoc) {
                    try {
                        val chunks = doc.reference.collection("chunks")
                            .whereEqualTo("oicStationCode", cleanStation)
                            .get()
                            .await()
                        if (!chunks.isEmpty) {
                            chunks.documents.chunked(350).forEach { group ->
                                val batch = db.batch()
                                group.forEach { batch.delete(it.reference) }
                                batch.commit().await()
                            }
                        }
                        doc.reference.delete().await()
                        if (mediaDir.exists()) {
                            mediaDir.listFiles { f -> f.name.startsWith("${doc.id}_") }?.forEach { it.delete() }
                        }
                    } catch (e: Exception) {
                        Log.w("PoliceRepository", "Skipping cloud prune for chat ${doc.id}: ${e.message}")
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Error pruning expired station chats", e)
        }
    }

    suspend fun sendEmergencyAlert(alert: EmergencyAlert): Result<String> {
        val uid = requireUserId()
        if (uid.isBlank()) {
            return Result.failure(IllegalStateException("හදිසි පණිවිඩ යැවීමට පුරනය වී සිටිය යුතුය."))
        }
        val cleanMsg = alert.message.trim().take(600)
        if (cleanMsg.isBlank()) {
            return Result.failure(IllegalArgumentException("කරුණාකර හදිසි පණිවිඩය ඇතුළත් කරන්න."))
        }
        return try {
            val docRef = db.collection("emergency_alerts").document()
            val payload = mapOf(
                "senderUid" to uid,
                "senderName" to alert.senderName.trim().take(120),
                "senderRank" to alert.senderRank.trim(),
                "senderBadge" to alert.senderBadge.trim(),
                "senderRole" to if (alert.senderRole in listOf("OIC", "OFFICER", "ADMIN_BRANCH")) alert.senderRole else "OFFICER",
                "senderPhone" to alert.senderPhone.trim(),
                "oicStationCode" to alert.oicStationCode.trim().uppercase(),
                "senderPhotoBase64" to alert.senderPhotoBase64.take(150_000),
                "message" to cleanMsg,
                "lat" to alert.lat,
                "lng" to alert.lng,
                "radiusKm" to alert.radiusKm.coerceIn(1.0, 200.0),
                "status" to "ACTIVE",
                "createdAtMs" to alert.createdAtMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to send emergency alert", e)
            Result.failure(e)
        }
    }

    suspend fun resolveEmergencyAlert(alertId: String): Result<Unit> {
        if (alertId.isBlank()) return Result.failure(IllegalArgumentException("Invalid alert ID"))
        return try {
            db.collection("emergency_alerts").document(alertId)
                .update("status", "RESOLVED")
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to resolve emergency alert", e)
            Result.failure(e)
        }
    }

    fun observeActiveEmergencyAlerts(): Flow<List<EmergencyAlert>> =
        db.collection("emergency_alerts")
            .whereEqualTo("status", "ACTIVE")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(EmergencyAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: it.createdAtMs }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing active emergency alerts", e)
                emit(emptyList())
            }

    suspend fun saveFcmToken(uid: String, token: String) {
        if (uid.isBlank() || token.isBlank()) return
        try {
            db.collection("users").document(uid).update(
                mapOf(
                    "fcmToken" to token,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to save FCM token to Firestore", e)
        }
    }

    suspend fun sendNotification(
        title: String,
        message: String,
        senderName: String,
        senderRole: String,
        targetType: String,
        targetStationCode: String = "",
        targetUid: String = "",
        priority: String = "NORMAL",
        senderPhotoBase64: String = ""
    ): Result<Unit> {
        val uid = requireUserId()
        if (uid.isBlank()) {
            return Result.failure(IllegalStateException("User must be signed in to send notifications."))
        }
        val cleanTitle = title.trim().take(120)
        val cleanMsg = message.trim().take(1000)
        if (cleanTitle.isBlank() || cleanMsg.isBlank()) {
            return Result.failure(IllegalArgumentException("Title and message must not be empty."))
        }
        return try {
            val nowMs = System.currentTimeMillis()
            val payload = mapOf(
                "title" to cleanTitle,
                "message" to cleanMsg,
                "senderUid" to uid,
                "senderName" to senderName.trim().take(100),
                "senderPhotoBase64" to senderPhotoBase64.take(150_000),
                "senderRole" to if (senderRole in listOf("OIC", "OFFICER", "ADMIN_BRANCH", "MASTER_ADMIN")) senderRole else "OFFICER",
                "targetType" to targetType,
                "targetStationCode" to targetStationCode.trim().uppercase(),
                "targetUid" to targetUid.trim(),
                "priority" to if (priority == "URGENT" || priority == "HIGH") "URGENT" else "NORMAL",
                "createdAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("notifications").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to send notification", e)
            Result.failure(e)
        }
    }

    fun observeNotifications(uid: String, stationCode: String?): Flow<List<AppNotification>> {
        if (uid.isBlank()) return flowOf(emptyList())

        val allFlow = db.collection("notifications")
            .whereEqualTo("targetType", "ALL")
            .snapshots()
            .map { it.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing ALL notifications", e)
                emit(emptyList())
            }

        val directFlow = db.collection("notifications")
            .whereEqualTo("targetUid", uid)
            .snapshots()
            .map { it.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing direct notifications", e)
                emit(emptyList())
            }

        val cleanStation = stationCode?.trim()?.uppercase().orEmpty()
        val stationFlow = if (cleanStation.isNotBlank()) {
            db.collection("notifications")
                .whereEqualTo("targetType", "STATION")
                .whereEqualTo("targetStationCode", cleanStation)
                .snapshots()
                .map { it.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (e is CancellationException && e.cause == null) throw e
                    Log.w("PoliceRepository", "Error observing station notifications", e)
                    emit(emptyList())
                }
        } else {
            flowOf(emptyList())
        }

        return combine(allFlow, directFlow, stationFlow) { allList, directList, stationList ->
            (allList + directList + stationList)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: it.createdAtMs }
        }
    }

    suspend fun deleteNotification(notificationId: String) {
        if (notificationId.isBlank()) return
        try {
            db.collection("notifications").document(notificationId).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to delete notification", e)
        }
    }

    fun searchDutyRecords(officerId: String, query: String): Flow<List<DutyRecord>> {
        if (officerId.isBlank()) return flowOf(emptyList())
        return if (query.isBlank()) {
            dao.getAllDutyRecords(officerId)
        } else {
            dao.searchDutyRecords(officerId, query.trim())
        }
    }

    suspend fun saveOfficerProfile(profile: OfficerProfile) {
        dao.saveProfile(profile)
    }

    suspend fun insertDutyRecord(record: DutyRecord): Long {
        return dao.insertDutyRecord(record)
    }

    suspend fun updateDutyRecord(record: DutyRecord) {
        dao.insertDutyRecord(record)
    }

    suspend fun deleteDutyRecord(record: DutyRecord) {
        record.photoPath?.let { path ->
            try {
                val file = File(path)
                if (file.exists()) file.delete()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        record.scenePhotoPath?.let { path ->
            try {
                val file = File(path)
                if (file.exists()) file.delete()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        dao.deleteDutyRecord(record.id)
        if (record.officerId.isNotBlank()) {
            try {
                val snap = db.collection("duty_records")
                    .whereEqualTo("officerId", record.officerId)
                    .whereEqualTo("timestamp", record.timestamp)
                    .get()
                    .await()
                for (doc in snap.documents) {
                    doc.reference.delete().await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PoliceRepository", "Failed to delete duty record from Firestore", e)
            }
        }
    }

    // --- Mess Records ---
    fun getMessRecordsForDate(officerId: String, date: String): Flow<List<MessRecord>> {
        if (officerId.isBlank()) return flowOf(emptyList())
        return dao.getMessRecordsForDate(officerId, date)
    }

    fun getMessRecordsForMonth(officerId: String, monthPrefix: String): Flow<List<MessRecord>> {
        if (officerId.isBlank()) return flowOf(emptyList())
        return dao.getMessRecordsForMonth(officerId, monthPrefix)
    }

    suspend fun toggleMealTaken(
        officerId: String,
        oicStationCode: String,
        date: String,
        mealType: String,
        isTaken: Boolean,
        defaultPrice: Double = 0.0
    ) {
        if (officerId.isBlank()) return
        val existing = dao.findMessRecord(officerId, date, mealType)
        if (existing != null) {
            dao.updateMessRecord(existing.copy(isTaken = isTaken))
        } else {
            dao.insertMessRecord(
                MessRecord(
                    officerId = officerId,
                    oicStationCode = oicStationCode,
                    date = date,
                    mealType = mealType,
                    isTaken = isTaken,
                    price = defaultPrice,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun saveMealRecord(
        officerId: String,
        oicStationCode: String,
        date: String,
        mealType: String,
        isTaken: Boolean,
        notes: String,
        price: Double,
        photoPath: String?,
        compressedSizeKb: Int
    ) {
        if (officerId.isBlank()) return
        val existing = dao.findMessRecord(officerId, date, mealType)
        if (existing != null) {
            dao.updateMessRecord(
                existing.copy(
                    officerId = officerId,
                    oicStationCode = oicStationCode,
                    isTaken = isTaken,
                    mealNotes = notes,
                    price = price,
                    photoPath = photoPath ?: existing.photoPath,
                    compressedSizeKb = if (photoPath != null) compressedSizeKb else existing.compressedSizeKb
                )
            )
        } else {
            dao.insertMessRecord(
                MessRecord(
                    officerId = officerId,
                    oicStationCode = oicStationCode,
                    date = date,
                    mealType = mealType,
                    isTaken = isTaken,
                    mealNotes = notes,
                    price = price,
                    photoPath = photoPath,
                    compressedSizeKb = compressedSizeKb,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteMessRecord(record: MessRecord) {
        record.photoPath?.let { path ->
            try {
                val file = File(path)
                if (file.exists()) file.delete()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        dao.deleteMessRecord(record.id)
        if (record.officerId.isNotBlank()) {
            try {
                val snap = db.collection("mess_records")
                    .whereEqualTo("officerId", record.officerId)
                    .whereEqualTo("date", record.date)
                    .whereEqualTo("mealType", record.mealType)
                    .get()
                    .await()
                for (doc in snap.documents) {
                    doc.reference.delete().await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PoliceRepository", "Failed to delete mess record from Firestore", e)
            }
        }
    }

    // --- Running Chart Records ---
    fun getAllRunningChartRecords(officerId: String): Flow<List<RunningChartRecord>> =
        if (officerId.isBlank()) flowOf(emptyList()) else dao.getAllRunningChartRecords(officerId)

    fun getDistinctVehicles(officerId: String): Flow<List<String>> =
        if (officerId.isBlank()) flowOf(emptyList()) else dao.getDistinctVehicles(officerId)

    fun getRunningChartRecordsByVehicle(officerId: String, vehicle: String): Flow<List<RunningChartRecord>> {
        if (officerId.isBlank()) return flowOf(emptyList())
        return if (vehicle.isBlank() || vehicle == "ALL" || vehicle == "සියල්ල") {
            dao.getAllRunningChartRecords(officerId)
        } else {
            dao.getRunningChartRecordsByVehicle(officerId, vehicle)
        }
    }

    fun getRunningChartRecordsForMonth(officerId: String, monthPrefix: String): Flow<List<RunningChartRecord>> {
        if (officerId.isBlank()) return flowOf(emptyList())
        return dao.getRunningChartRecordsForMonth(officerId, monthPrefix)
    }

    suspend fun getLatestRecordForVehicle(officerId: String, vehicle: String): RunningChartRecord? {
        if (officerId.isBlank()) return null
        return dao.getLatestRecordForVehicle(officerId, vehicle)
    }

    suspend fun insertRunningChartRecord(record: RunningChartRecord): Long {
        return dao.insertRunningChartRecord(record)
    }

    suspend fun updateRunningChartRecord(record: RunningChartRecord) {
        dao.updateRunningChartRecord(record)
    }

    suspend fun deleteRunningChartRecord(record: RunningChartRecord) {
        dao.deleteRunningChartRecord(record.id)
        if (record.officerId.isNotBlank()) {
            try {
                val snap = db.collection("running_chart_records")
                    .whereEqualTo("officerId", record.officerId)
                    .whereEqualTo("timestamp", record.timestamp)
                    .get()
                    .await()
                for (doc in snap.documents) {
                    doc.reference.delete().await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PoliceRepository", "Failed to delete running chart record from Firestore", e)
            }
        }
    }

    /**
     * Imports ONLY this officer's own records from Firestore when Room is empty for this UID
     * (for example after reinstalling or signing into a new device). Never touches other users' records.
     */
    suspend fun hydrateOfficerLocalDataFromFirestoreIfEmpty(officerId: String) {
        if (officerId.isBlank()) return
        try {
            if (dao.getDutyCountForOfficer(officerId) == 0) {
                val dutySnap = db.collection("duty_records")
                    .whereEqualTo("officerId", officerId)
                    .get()
                    .await()
                val duties = dutySnap.toObjects(DutyRecord::class.java)
                    .filter { it.officerId == officerId }
                for (d in duties) {
                    dao.insertDutyRecord(
                        d.copy(
                            id = 0,
                            photoPath = d.photoPath?.takeIf { File(it).exists() },
                            scenePhotoPath = d.scenePhotoPath?.takeIf { File(it).exists() }
                        )
                    )
                }
            }

            if (dao.getMessCountForOfficer(officerId) == 0) {
                val messSnap = db.collection("mess_records")
                    .whereEqualTo("officerId", officerId)
                    .get()
                    .await()
                for (doc in messSnap.documents) {
                    val m = doc.toObject(MessRecord::class.java) ?: continue
                    if (m.officerId != officerId) continue
                    val explicitTaken = doc.getBoolean("isTaken") ?: m.isTaken
                    dao.insertMessRecord(
                        m.copy(
                            id = 0,
                            isTaken = explicitTaken,
                            photoPath = m.photoPath?.takeIf { File(it).exists() }
                        )
                    )
                }
            }

            if (dao.getRunningChartCountForOfficer(officerId) == 0) {
                val rcSnap = db.collection("running_chart_records")
                    .whereEqualTo("officerId", officerId)
                    .get()
                    .await()
                val records = rcSnap.toObjects(RunningChartRecord::class.java)
                    .filter { it.officerId == officerId }
                for (r in records) {
                    dao.insertRunningChartRecord(r.copy(id = 0))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to hydrate officer local data from Firestore", e)
        }
    }

    // --- Police Contacts & Directory ---
    suspend fun loadOfflineContacts(context: Context): List<PoliceContact> = withContext(Dispatchers.IO) {
        try {
            val jsonString = context.assets.open("police_contacts.json").bufferedReader().use { it.readText() }
            val jsonArray = JSONArray(jsonString)
            val list = mutableListOf<PoliceContact>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    PoliceContact(
                        designation = obj.optString("designation", ""),
                        rank = obj.optString("rank", ""),
                        name = obj.optString("name", ""),
                        officeNo = obj.optString("officeNo", ""),
                        officeNo2 = obj.optString("officeNo2", ""),
                        mobileNo = obj.optString("mobileNo", ""),
                        officeNo3 = obj.optString("officeNo3", ""),
                        fax = obj.optString("fax", ""),
                        email = obj.optString("email", ""),
                        oicTraffic = obj.optString("oicTraffic", ""),
                        oicCrime = obj.optString("oicCrime", ""),
                        oicVice = obj.optString("oicVice", ""),
                        oicCommunity = obj.optString("oicCommunity", ""),
                        locationGeo = obj.optString("locationGeo", ""),
                        locationAddress = obj.optString("locationAddress", ""),
                        source = "SHEET"
                    )
                )
            }
            list
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    suspend fun fetchLiveGoogleSheetContacts(): List<PoliceContact>? = withContext(Dispatchers.IO) {
        try {
            val list = mutableListOf<PoliceContact>()

            // 1. Fetch Google Sheet contacts
            try {
                val urlString = "https://sheets.googleapis.com/v4/spreadsheets/1tMu-Wpwht7dH0NF4YSfiWjlttS_WOsgrbfJ3_zsJYd0/values/Sheet1!A1:Z1000?key=AIzaSyC6wDD_qFJmgK3tQICKrmgh6IgtWUbI0ps"
                val connection = URL(urlString).openConnection() as HttpURLConnection
                connection.connectTimeout = 4000
                connection.readTimeout = 4000
                connection.requestMethod = "GET"

                if (connection.responseCode == 200) {
                    val response = connection.inputStream.bufferedReader().use { it.readText() }
                    val root = JSONObject(response)
                    val values = root.optJSONArray("values")
                    if (values != null) {
                        for (i in 1 until values.length()) {
                            val row = values.getJSONArray(i)
                            fun col(idx: Int): String = if (idx < row.length()) row.optString(idx, "").trim() else ""
                            val contact = PoliceContact(
                                designation = col(0),
                                rank = col(1),
                                name = col(2),
                                officeNo = col(3),
                                officeNo2 = col(4),
                                mobileNo = col(5),
                                officeNo3 = col(6),
                                fax = col(7),
                                email = col(8),
                                oicTraffic = col(9),
                                oicCrime = col(10),
                                oicVice = col(11),
                                oicCommunity = col(12),
                                locationGeo = col(13),
                                locationAddress = col(14),
                                source = "SHEET"
                            )
                            if (contact.displayName.isNotBlank() || contact.primaryPhone.isNotBlank()) {
                                list.add(contact)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("PoliceRepository", "Failed fetching Google Sheet contacts", e)
            }

            // 2. Fetch officers contact list
            try {
                val url1 = URL("http://apps.police.lk:45565/officers/contact-list")
                val conn1 = url1.openConnection() as HttpURLConnection
                conn1.connectTimeout = 4000
                conn1.readTimeout = 4000
                conn1.requestMethod = "GET"
                if (conn1.responseCode == 200) {
                    val resp1 = conn1.inputStream.bufferedReader().use { it.readText() }
                    val arr1 = JSONArray(resp1)
                    for (i in 0 until arr1.length()) {
                        val obj = arr1.getJSONObject(i)
                        val contact = PoliceContact(
                            designation = obj.optString("designation", ""),
                            rank = obj.optString("rank", ""),
                            name = obj.optString("name", ""),
                            officeNo = obj.optString("general_no", obj.optString("officeNo", "")),
                            officeNo2 = obj.optString("other_contacts", ""),
                            mobileNo = obj.optString("mobile_no", obj.optString("mobileNo", "")),
                            officeNo3 = "",
                            fax = obj.optString("fax", ""),
                            email = obj.optString("email", ""),
                            locationAddress = obj.optString("station", ""),
                            source = "OFFICERS_API"
                        )
                        if (contact.displayName.isNotBlank() || contact.primaryPhone.isNotBlank()) {
                            list.add(contact)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("PoliceRepository", "Failed fetching officers contact-list", e)
            }

            // 3. Fetch station contacts list
            try {
                val url2 = URL("http://apps.police.lk:45565/station-contacts/list")
                val conn2 = url2.openConnection() as HttpURLConnection
                conn2.connectTimeout = 4000
                conn2.readTimeout = 4000
                conn2.requestMethod = "GET"
                if (conn2.responseCode == 200) {
                    val resp2 = conn2.inputStream.bufferedReader().use { it.readText() }
                    val arr2 = JSONArray(resp2)
                    for (i in 0 until arr2.length()) {
                        val obj = arr2.getJSONObject(i)
                        val contact = PoliceContact(
                            designation = obj.optString("designation", "Station Contact"),
                            rank = obj.optString("rank", ""),
                            name = obj.optString("name", ""),
                            officeNo = obj.optString("genaral_number", obj.optString("officeNo", "")),
                            officeNo2 = "",
                            mobileNo = obj.optString("official_mobile_no", obj.optString("mobileNo", "")),
                            fax = obj.optString("fax_no", obj.optString("fax", "")),
                            email = obj.optString("email", ""),
                            locationAddress = obj.optString("station", ""),
                            source = "STATION_API"
                        )
                        if (contact.displayName.isNotBlank() || contact.primaryPhone.isNotBlank()) {
                            list.add(contact)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("PoliceRepository", "Failed fetching station-contacts/list", e)
            }

            if (list.isNotEmpty()) list else null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // --- Live OIC Camera & Audio Monitoring ---

    suspend fun startLiveMonitorSession(
        oicUser: AppUser,
        officerUser: AppUser,
        requestedCamera: Boolean,
        requestedAudio: Boolean
    ): Result<LiveMonitorSession> {
        val oicUid = requireUserId().ifBlank { oicUser.uid }
        val stationCode = (oicUser.oicStationCode ?: officerUser.oicStationCode ?: "").trim().uppercase()
        if (oicUid.isBlank() || officerUser.uid.isBlank() || stationCode.isBlank()) {
            return Result.failure(IllegalArgumentException("වලංගු OIC හෝ නිලධාරී තොරතුරු නොමැත."))
        }
        return try {
            // End any stale previous active sessions for this officer initiated by this OIC
            try {
                val existing = db.collection("live_monitors")
                    .whereEqualTo("officerUid", officerUser.uid)
                    .get()
                    .await()
                for (doc in existing.documents) {
                    val status = doc.getString("status") ?: ""
                    val docOic = doc.getString("oicUid") ?: ""
                    if (docOic == oicUid && status != "ENDED") {
                        doc.reference.update(
                            mapOf(
                                "status" to "ENDED",
                                "updatedAtMs" to System.currentTimeMillis()
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }

            val now = System.currentTimeMillis()
            val expiresAtMs = now + 20 * 60_000L
            val docRef = db.collection("live_monitors").document()
            val session = LiveMonitorSession(
                sessionId = docRef.id,
                oicStationCode = stationCode,
                oicUid = oicUid,
                oicName = oicUser.displayName.ifBlank { oicUser.email },
                officerUid = officerUser.uid,
                officerName = officerUser.displayName.ifBlank { officerUser.badgeNumber },
                status = "REQUESTED",
                requestedCamera = requestedCamera,
                requestedAudio = requestedAudio,
                cameraActive = false,
                micActive = false,
                lensFacing = "BACK",
                createdAtMs = now,
                updatedAtMs = now,
                expiresAtMs = expiresAtMs
            )
            val payload = mapOf(
                "sessionId" to session.sessionId,
                "oicStationCode" to session.oicStationCode,
                "oicUid" to session.oicUid,
                "oicName" to session.oicName,
                "officerUid" to session.officerUid,
                "officerName" to session.officerName,
                "status" to session.status,
                "requestedCamera" to session.requestedCamera,
                "requestedAudio" to session.requestedAudio,
                "cameraActive" to false,
                "micActive" to false,
                "lensFacing" to session.lensFacing,
                "createdAtMs" to now,
                "updatedAtMs" to now,
                "expiresAtMs" to expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed creating live monitor session", e)
            Result.failure(e)
        }
    }

    fun observeLiveMonitorSession(sessionId: String): Flow<LiveMonitorSession?> {
        if (sessionId.isBlank()) return flowOf(null)
        return db.collection("live_monitors").document(sessionId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null else snap.toObject(LiveMonitorSession::class.java)?.copy(
                    sessionId = snap.id
                )
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing live monitor session", e)
                emit(null)
            }
    }

    fun observeIncomingMonitorRequestForOfficer(officerUid: String): Flow<LiveMonitorSession?> {
        if (officerUid.isBlank()) return flowOf(null)
        return db.collection("live_monitors")
            .whereEqualTo("officerUid", officerUid)
            .snapshots()
            .map { snap ->
                val now = System.currentTimeMillis()
                snap.documents.mapNotNull { doc ->
                    doc.toObject(LiveMonitorSession::class.java)?.copy(sessionId = doc.id)
                }
                    .filter { it.status != "ENDED" && (it.expiresAtMs == 0L || it.expiresAtMs > now) }
                    .maxByOrNull { it.createdAtMs }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing officer incoming live monitor request", e)
                emit(null)
            }
    }

    suspend fun updateLiveMonitorControl(
        sessionId: String,
        lensFacing: String? = null,
        requestedAudio: Boolean? = null,
        status: String? = null,
        lowDataMode: Boolean? = null
    ) {
        if (sessionId.isBlank()) return
        try {
            val updates = mutableMapOf<String, Any>("updatedAtMs" to System.currentTimeMillis())
            if (lensFacing != null) updates["lensFacing"] = lensFacing
            if (requestedAudio != null) updates["requestedAudio"] = requestedAudio
            if (status != null) updates["status"] = status
            if (lowDataMode != null) updates["lowDataMode"] = lowDataMode
            db.collection("live_monitors").document(sessionId).update(updates).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed updating live monitor control", e)
        }
    }

    suspend fun endAndCleanupLiveMonitorSession(sessionId: String) {
        if (sessionId.isBlank()) return
        try {
            val uid = requireUserId()
            val docRef = db.collection("live_monitors").document(sessionId)
            val sessionSnap = try { docRef.get().await() } catch (_: Exception) { null }
            val filterField = if (sessionSnap?.getString("officerUid") == uid) "officerUid" else "oicUid"
            try {
                docRef.update(
                    mapOf(
                        "status" to "ENDED",
                        "updatedAtMs" to System.currentTimeMillis()
                    )
                ).await()
            } catch (_: Exception) {
            }
            if (uid.isNotBlank()) {
                try {
                    val videoDocs = docRef.collection("video_slots")
                        .whereEqualTo(filterField, uid)
                        .get()
                        .await()
                    for (d in videoDocs.documents) {
                        d.reference.delete()
                    }
                    val audioDocs = docRef.collection("audio_chunks")
                        .whereEqualTo(filterField, uid)
                        .get()
                        .await()
                    for (d in audioDocs.documents) {
                        d.reference.delete()
                    }
                } catch (_: Exception) {
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed ending live monitor session", e)
        }
    }

    fun observeLatestVideoFrame(sessionId: String): Flow<LiveVideoSlot?> {
        val uid = requireUserId()
        if (sessionId.isBlank() || uid.isBlank()) return flowOf(null)
        return db.collection("live_monitors").document(sessionId)
            .collection("video_slots")
            .whereEqualTo("oicUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(LiveVideoSlot::class.java) }
                    .maxByOrNull { it.seq }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing video slots", e)
                emit(null)
            }
    }

    fun observeAudioChunks(sessionId: String): Flow<List<LiveAudioChunk>> {
        val uid = requireUserId()
        if (sessionId.isBlank() || uid.isBlank()) return flowOf(emptyList())
        return db.collection("live_monitors").document(sessionId)
            .collection("audio_chunks")
            .whereEqualTo("oicUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(LiveAudioChunk::class.java) }
                    .sortedBy { it.seq }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing audio chunks", e)
                emit(emptyList())
            }
    }

    // --- Private 1-to-1 Station Chats (<10 MB Attachments & 48h Auto-Delete) ---

    fun observePrivateThreads(uid: String): Flow<List<PrivateChatThread>> {
        if (uid.isBlank()) return flowOf(emptyList())
        return db.collection("private_chats")
            .whereArrayContains("participants", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(PrivateChatThread::class.java)
                    .sortedByDescending { it.lastMessageAtMs.takeIf { ts -> ts > 0L } ?: it.updatedAtMs }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing private threads", e)
                emit(emptyList())
            }
    }

    fun observePrivateMessages(threadId: String, myUid: String): Flow<List<PrivateChatMessage>> {
        if (threadId.isBlank() || myUid.isBlank()) return flowOf(emptyList())
        return db.collection("private_chats").document(threadId)
            .collection("messages")
            .whereArrayContains("participants", myUid)
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.toObjects(PrivateChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { msg ->
                        !ChatAttachmentUtils.isExpired(
                            createdAtMs = msg.effectiveTimestampMs(),
                            expiresAtMs = msg.expiresAtMs,
                            nowMs = nowMs
                        )
                    }
                    .sortedBy { it.effectiveTimestampMs() }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing private messages", e)
                emit(emptyList())
            }
    }

    suspend fun sendPrivateTextMessage(msg: PrivateChatMessage): Result<Unit> {
        val uid = requireUserId()
        if (uid.isBlank()) return Result.failure(IllegalStateException("පුරනය වී සිටිය යුතුය."))
        val recipientUid = msg.recipientUid.trim()
        val cleanStation = msg.oicStationCode.trim().uppercase().take(64)
        val cleanText = msg.message.trim().take(1000)
        if (recipientUid.isBlank() || recipientUid == uid || cleanStation.isBlank()) {
            return Result.failure(IllegalArgumentException("වලංගු ලබන්නෙකු නොමැත."))
        }
        if (cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("පණිවිඩයක් ඇතුළත් කරන්න."))
        }

        val threadId = PrivateChatMessage.buildThreadId(uid, recipientUid)
        val participants = listOf(uid, recipientUid).sorted()
        val nowMs = System.currentTimeMillis()
        val expiresAtMs = ChatAttachmentUtils.computeExpiresAtMs(nowMs)
        return try {
            val threadRef = db.collection("private_chats").document(threadId)
            val msgRef = threadRef.collection("messages").document()
            val msgPayload = mapOf(
                "threadId" to threadId,
                "participants" to participants,
                "oicStationCode" to cleanStation,
                "senderUid" to uid,
                "senderName" to msg.senderName.trim().take(120).ifBlank { "නිලධාරී" },
                "senderRole" to if (msg.senderRole in listOf("OIC", "ADMIN_BRANCH", "OFFICER")) msg.senderRole else "OFFICER",
                "senderRank" to msg.senderRank.trim().take(80),
                "senderBadge" to msg.senderBadge.trim().take(40),
                "senderPhotoBase64" to msg.senderPhotoBase64.take(150_000),
                "recipientUid" to recipientUid,
                "message" to cleanText,
                "messageType" to "TEXT",
                "attachmentName" to "",
                "attachmentMimeType" to "",
                "attachmentSizeBytes" to 0L,
                "attachmentDurationMs" to 0L,
                "attachmentChunkCount" to 0,
                "expiresAtMs" to expiresAtMs,
                "createdAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val threadPayload = mapOf(
                "threadId" to threadId,
                "participants" to participants,
                "oicStationCode" to cleanStation,
                "lastMessage" to cleanText,
                "lastSenderUid" to uid,
                "lastSenderName" to msg.senderName.trim().take(120).ifBlank { "නිලධාරී" },
                "lastMessageAtMs" to nowMs,
                "updatedAtMs" to nowMs
            )
            withTimeout(12_000L) {
                threadRef.set(threadPayload).await()
                msgRef.set(msgPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed sending private message", e)
            Result.failure(e)
        }
    }

    suspend fun sendPrivateWithAttachment(
        msg: PrivateChatMessage,
        fileBytes: ByteArray,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = requireUserId()
        if (uid.isBlank()) return Result.failure(IllegalStateException("පුරනය වී සිටිය යුතුය."))
        val recipientUid = msg.recipientUid.trim()
        val cleanStation = msg.oicStationCode.trim().uppercase().take(64)
        if (recipientUid.isBlank() || recipientUid == uid || cleanStation.isBlank()) {
            return Result.failure(IllegalArgumentException("වලංගු ලබන්නෙකු නොමැත."))
        }
        val sizeBytes = fileBytes.size.toLong()
        if (!ChatAttachmentUtils.isWithinSizeLimit(sizeBytes)) {
            return Result.failure(
                IllegalArgumentException("ගොනුව 10 MB ට වඩා අඩු විය යුතුය (${ChatAttachmentUtils.formatFileSize(sizeBytes)}).")
            )
        }
        val rawChunks = ChatAttachmentUtils.splitByteArray(fileBytes, ChatAttachmentUtils.CHUNK_RAW_BYTES)
        if (rawChunks.isEmpty() || rawChunks.size > ChatAttachmentUtils.MAX_CHUNK_COUNT) {
            return Result.failure(IllegalArgumentException("ගොනු ප්‍රමාණය අනුමත සීමාව ඉක්මවයි (Max 10 MB)."))
        }

        val threadId = PrivateChatMessage.buildThreadId(uid, recipientUid)
        val participants = listOf(uid, recipientUid).sorted()
        val nowMs = System.currentTimeMillis()
        val expiresAtMs = ChatAttachmentUtils.computeExpiresAtMs(nowMs)
        val safeName = ChatAttachmentUtils.sanitizeFileName(msg.attachmentName, "file_${nowMs}")
        val msgType = msg.messageType.takeIf { it in listOf("AUDIO", "IMAGE", "PDF", "FILE") }
            ?: ChatAttachmentUtils.inferMessageType(msg.attachmentMimeType, safeName)

        val threadRef = db.collection("private_chats").document(threadId)
        val msgRef = threadRef.collection("messages").document()
        return try {
            onProgress(0.05f)
            rawChunks.forEachIndexed { idx, bytesSlice ->
                val encoded = Base64.encodeToString(bytesSlice, Base64.NO_WRAP)
                val chunkPayload = mapOf(
                    "chunkIndex" to idx,
                    "participants" to participants,
                    "oicStationCode" to cleanStation,
                    "senderUid" to uid,
                    "expiresAtMs" to expiresAtMs,
                    "data" to encoded
                )
                withTimeout(25_000L) {
                    msgRef.collection("chunks").document(idx.toString().padStart(4, '0')).set(chunkPayload).await()
                }
                onProgress(((idx + 1).toFloat() / rawChunks.size) * 0.9f)
            }

            val summaryText = msg.message.trim().ifBlank {
                when (msgType) {
                    "AUDIO" -> "🎤 හඬ පණිවිඩය"
                    "IMAGE" -> "🖼 $safeName"
                    "PDF" -> "📄 $safeName"
                    else -> "📎 $safeName"
                }
            }.take(1000)

            val parentPayload = mapOf(
                "threadId" to threadId,
                "participants" to participants,
                "oicStationCode" to cleanStation,
                "senderUid" to uid,
                "senderName" to msg.senderName.trim().take(120).ifBlank { "නිලධාරී" },
                "senderRole" to if (msg.senderRole in listOf("OIC", "ADMIN_BRANCH", "OFFICER")) msg.senderRole else "OFFICER",
                "senderRank" to msg.senderRank.trim().take(80),
                "senderBadge" to msg.senderBadge.trim().take(40),
                "senderPhotoBase64" to msg.senderPhotoBase64.take(150_000),
                "recipientUid" to recipientUid,
                "message" to summaryText,
                "messageType" to msgType,
                "attachmentName" to safeName.take(200),
                "attachmentMimeType" to msg.attachmentMimeType.trim().take(120),
                "attachmentSizeBytes" to sizeBytes,
                "attachmentDurationMs" to msg.attachmentDurationMs.coerceAtLeast(0L),
                "attachmentChunkCount" to rawChunks.size,
                "expiresAtMs" to expiresAtMs,
                "createdAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val threadPayload = mapOf(
                "threadId" to threadId,
                "participants" to participants,
                "oicStationCode" to cleanStation,
                "lastMessage" to summaryText,
                "lastSenderUid" to uid,
                "lastSenderName" to msg.senderName.trim().take(120).ifBlank { "නිලධාරී" },
                "lastMessageAtMs" to nowMs,
                "updatedAtMs" to nowMs
            )
            withTimeout(15_000L) {
                threadRef.set(threadPayload).await()
                msgRef.set(parentPayload).await()
            }
            onProgress(1f)
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed uploading private attachment", e)
            try {
                for (idx in rawChunks.indices) {
                    msgRef.collection("chunks").document(idx.toString().padStart(4, '0')).delete()
                }
            } catch (_: Exception) {
            }
            Result.failure(e)
        }
    }

    suspend fun downloadPrivateAttachmentToCache(
        context: Context,
        message: PrivateChatMessage
    ): Result<File> = withContext(Dispatchers.IO) {
        if (message.id.isBlank() || message.threadId.isBlank() || !message.hasAttachment()) {
            return@withContext Result.failure(IllegalArgumentException("ඇමුණුමක් නොමැත."))
        }
        val nowMs = System.currentTimeMillis()
        if (ChatAttachmentUtils.isExpired(message.effectiveTimestampMs(), message.expiresAtMs, nowMs)) {
            return@withContext Result.failure(IllegalStateException("මෙම ගොනුව දින 2 කට පසු ස්වයංක්‍රීයව ඉවත් වී ඇත."))
        }
        val mapped = message.toStationChatMessageForCache()
        getCachedChatAttachmentFile(context, mapped)?.let { cached ->
            return@withContext Result.success(cached)
        }
        val uid = requireUserId()
        if (uid.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ගොනුව විවෘත කිරීමට පුරනය වී සිටිය යුතුය."))
        }

        try {
            val mediaDir = File(context.cacheDir, "station_chat_media").apply { mkdirs() }
            val safeName = ChatAttachmentUtils.sanitizeFileName(mapped.attachmentName, "${mapped.id}.bin")
            val target = File(mediaDir, "${mapped.id}_$safeName")
            val temp = File(mediaDir, "${mapped.id}_$safeName.tmp")

            val chunksSnap = withTimeout(35_000L) {
                db.collection("private_chats").document(message.threadId)
                    .collection("messages").document(message.id)
                    .collection("chunks")
                    .whereArrayContains("participants", uid)
                    .get()
                    .await()
            }
            if (chunksSnap.isEmpty) {
                return@withContext Result.failure(IllegalStateException("ගොනුව Cloud වෙතින් හමු නොවීය."))
            }
            val sortedDocs = chunksSnap.documents.sortedBy { it.getLong("chunkIndex") ?: 0L }
            FileOutputStream(temp).use { fos ->
                for (doc in sortedDocs) {
                    val b64 = doc.getString("data") ?: continue
                    fos.write(Base64.decode(b64, Base64.DEFAULT))
                }
                fos.flush()
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            target.setLastModified(message.effectiveTimestampMs().takeIf { it > 0L } ?: nowMs)
            Result.success(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed downloading private attachment", e)
            Result.failure(e)
        }
    }

    suspend fun pruneExpiredPrivateChats(
        context: Context,
        myUid: String
    ) = withContext(Dispatchers.IO) {
        if (myUid.isBlank()) return@withContext
        val nowMs = System.currentTimeMillis()
        try {
            val threadsSnap = db.collection("private_chats")
                .whereArrayContains("participants", myUid)
                .get()
                .await()
            val mediaDir = File(context.cacheDir, "station_chat_media")
            for (threadDoc in threadsSnap.documents) {
                val msgsSnap = threadDoc.reference.collection("messages")
                    .whereArrayContains("participants", myUid)
                    .get()
                    .await()
                for (doc in msgsSnap.documents) {
                    val createdAtTs = doc.getTimestamp("createdAt")?.toDate()?.time
                    val createdAtMs = createdAtTs ?: (doc.getLong("createdAtMs") ?: 0L)
                    val expiresAtMs = doc.getLong("expiresAtMs") ?: 0L
                    if (ChatAttachmentUtils.isExpired(createdAtMs, expiresAtMs, nowMs)) {
                        try {
                            val chunks = doc.reference.collection("chunks")
                                .whereArrayContains("participants", myUid)
                                .get()
                                .await()
                            if (!chunks.isEmpty) {
                                chunks.documents.chunked(350).forEach { grp ->
                                    val batch = db.batch()
                                    grp.forEach { batch.delete(it.reference) }
                                    batch.commit().await()
                                }
                            }
                            doc.reference.delete().await()
                            if (mediaDir.exists()) {
                                val prefix = "priv_${threadDoc.id}_${doc.id}_"
                                mediaDir.listFiles { f -> f.name.startsWith(prefix) }?.forEach { it.delete() }
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Error pruning expired private chats", e)
        }
    }

    // --- Group & Private Station Voice/Video Calls ---

    suspend fun startStationCall(
        initiator: AppUser,
        stationUsers: List<AppUser>,
        callScope: String,
        callType: String,
        targetUser: AppUser? = null,
        lowDataMode: Boolean = false
    ): Result<StationCallSession> {
        val uid = requireUserId().ifBlank { initiator.uid }
        val cleanStation = initiator.oicStationCode?.trim()?.uppercase().orEmpty()
        if (uid.isBlank() || cleanStation.isBlank()) {
            return Result.failure(IllegalArgumentException("වලංගු ස්ථාන කේතයක් නොමැත."))
        }
        val cleanScope = if (callScope == "PRIVATE" && targetUser != null) "PRIVATE" else "GROUP"
        val cleanType = if (callType == "AUDIO") "AUDIO" else "VIDEO"
        val participantUids = if (cleanScope == "PRIVATE" && targetUser != null) {
            listOf(uid, targetUser.uid).distinct().take(200)
        } else {
            (listOf(uid) + stationUsers.map { it.uid }).filter { it.isNotBlank() }.distinct().take(200)
        }
        val nowMs = System.currentTimeMillis()
        val expiresAtMs = nowMs + 60 * 60_000L
        val docRef = db.collection("station_calls").document()
        val session = StationCallSession(
            id = docRef.id,
            callId = docRef.id,
            oicStationCode = cleanStation,
            callScope = cleanScope,
            callType = cleanType,
            initiatorUid = uid,
            initiatorName = initiator.displayName.ifBlank { initiator.email }.take(120),
            initiatorRole = if (initiator.role in listOf("OIC", "ADMIN_BRANCH", "OFFICER")) initiator.role else "OFFICER",
            initiatorPhotoBase64 = initiator.profilePhotoBase64.take(150_000),
            targetUid = targetUser?.uid ?: "",
            participantUids = participantUids,
            activeMemberUids = listOf(uid),
            status = "RINGING",
            lowDataMode = lowDataMode,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
            expiresAtMs = expiresAtMs
        )
        return try {
            val callPayload = mapOf(
                "callId" to session.callId,
                "oicStationCode" to session.oicStationCode,
                "callScope" to session.callScope,
                "callType" to session.callType,
                "initiatorUid" to session.initiatorUid,
                "initiatorName" to session.initiatorName,
                "initiatorRole" to session.initiatorRole,
                "initiatorPhotoBase64" to session.initiatorPhotoBase64,
                "targetUid" to session.targetUid,
                "participantUids" to session.participantUids,
                "activeMemberUids" to session.activeMemberUids,
                "status" to session.status,
                "lowDataMode" to session.lowDataMode,
                "createdAtMs" to nowMs,
                "updatedAtMs" to nowMs,
                "expiresAtMs" to expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val meParticipantPayload = mapOf(
                "uid" to uid,
                "oicStationCode" to cleanStation,
                "displayName" to session.initiatorName,
                "role" to session.initiatorRole,
                "rank" to initiator.rank,
                "badgeNumber" to initiator.badgeNumber,
                "photoBase64" to initiator.profilePhotoBase64.take(150_000),
                "state" to "JOINED",
                "isMuted" to false,
                "isCameraOn" to (cleanType == "VIDEO"),
                "updatedAtMs" to nowMs
            )
            val batch = db.batch()
            batch.set(docRef, callPayload)
            batch.set(docRef.collection("participants").document(uid), meParticipantPayload)
            batch.commit().await()
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed starting station call", e)
            Result.failure(e)
        }
    }

    fun observeStationCalls(oicStationCode: String): Flow<List<StationCallSession>> {
        val cleanStation = oicStationCode.trim().uppercase().take(64)
        if (cleanStation.isBlank()) return flowOf(emptyList())
        return db.collection("station_calls")
            .whereEqualTo("oicStationCode", cleanStation)
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.documents.mapNotNull { doc ->
                    doc.toObject(StationCallSession::class.java)?.let { c ->
                        val lowData = doc.getBoolean("lowDataMode") ?: c.lowDataMode
                        c.copy(
                            id = doc.id,
                            callId = c.callId.ifBlank { doc.id },
                            lowDataMode = lowData
                        )
                    }
                }.filter {
                    it.status != "ENDED" && (it.expiresAtMs == 0L || it.expiresAtMs > nowMs)
                }.sortedByDescending { it.createdAtMs }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing station calls", e)
                emit(emptyList())
            }
    }

    fun observeCallParticipants(callId: String, oicStationCode: String): Flow<List<StationCallParticipant>> {
        val cleanStation = oicStationCode.trim().uppercase().take(64)
        if (callId.isBlank() || cleanStation.isBlank()) return flowOf(emptyList())
        return db.collection("station_calls").document(callId)
            .collection("participants")
            .whereEqualTo("oicStationCode", cleanStation)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(StationCallParticipant::class.java)?.let { p ->
                        p.copy(
                            id = doc.id,
                            uid = p.uid.ifBlank { doc.id },
                            isMuted = doc.getBoolean("isMuted") ?: p.isMuted,
                            isCameraOn = doc.getBoolean("isCameraOn") ?: p.isCameraOn
                        )
                    }
                }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing call participants", e)
                emit(emptyList())
            }
    }

    fun observeCallVideoSlots(callId: String, oicStationCode: String): Flow<List<CallVideoFrame>> {
        val cleanStation = oicStationCode.trim().uppercase().take(64)
        if (callId.isBlank() || cleanStation.isBlank()) return flowOf(emptyList())
        return db.collection("station_calls").document(callId)
            .collection("video_slots")
            .whereEqualTo("oicStationCode", cleanStation)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(CallVideoFrame::class.java)?.let { f ->
                        f.copy(uid = f.uid.ifBlank { doc.id })
                    }
                }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing call video slots", e)
                emit(emptyList())
            }
    }

    fun observeCallAudioSlots(callId: String, oicStationCode: String): Flow<List<CallAudioChunk>> {
        val cleanStation = oicStationCode.trim().uppercase().take(64)
        if (callId.isBlank() || cleanStation.isBlank()) return flowOf(emptyList())
        return db.collection("station_calls").document(callId)
            .collection("audio_slots")
            .whereEqualTo("oicStationCode", cleanStation)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(CallAudioChunk::class.java) }
                    .sortedBy { it.seq }
            }
            .catch { e ->
                if (e is CancellationException && e.cause == null) throw e
                Log.w("PoliceRepository", "Error observing call audio slots", e)
                emit(emptyList())
            }
    }

    suspend fun joinOrUpdateCallParticipant(
        callId: String,
        user: AppUser,
        state: String,
        isMuted: Boolean,
        isCameraOn: Boolean
    ) {
        val uid = requireUserId().ifBlank { user.uid }
        val cleanStation = user.oicStationCode?.trim()?.uppercase().orEmpty()
        if (callId.isBlank() || uid.isBlank() || cleanStation.isBlank()) return
        val nowMs = System.currentTimeMillis()
        val callRef = db.collection("station_calls").document(callId)
        val partRef = callRef.collection("participants").document(uid)
        val partPayload = mapOf(
            "uid" to uid,
            "oicStationCode" to cleanStation,
            "displayName" to user.displayName.ifBlank { user.email }.take(120),
            "role" to if (user.role in listOf("OIC", "ADMIN_BRANCH", "OFFICER")) user.role else "OFFICER",
            "rank" to user.rank,
            "badgeNumber" to user.badgeNumber,
            "photoBase64" to user.profilePhotoBase64.take(150_000),
            "state" to state,
            "isMuted" to isMuted,
            "isCameraOn" to isCameraOn,
            "updatedAtMs" to nowMs
        )
        try {
            partRef.set(partPayload).await()
            db.runTransaction { tx ->
                val snap = tx.get(callRef)
                if (!snap.exists()) return@runTransaction null
                val currentMembers = (snap.get("activeMemberUids") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.toMutableList() ?: mutableListOf()
                val curStatus = snap.getString("status") ?: "RINGING"
                if (curStatus == "ENDED") return@runTransaction null

                when (state) {
                    "JOINED" -> {
                        if (uid !in currentMembers) currentMembers.add(uid)
                        val nextStatus = if (currentMembers.size >= 2) "ACTIVE" else curStatus
                        tx.update(
                            callRef,
                            mapOf(
                                "activeMemberUids" to currentMembers.take(200),
                                "status" to nextStatus,
                                "updatedAtMs" to nowMs
                            )
                        )
                    }
                    "DECLINED", "LEFT" -> {
                        currentMembers.removeAll { it == uid }
                        val scope = snap.getString("callScope") ?: "GROUP"
                        val shouldEnd = if (scope == "PRIVATE") true else currentMembers.isEmpty()
                        tx.update(
                            callRef,
                            mapOf(
                                "activeMemberUids" to currentMembers.take(200),
                                "status" to if (shouldEnd) "ENDED" else curStatus,
                                "updatedAtMs" to nowMs
                            )
                        )
                    }
                }
                null
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed updating call participant state", e)
        }
    }

    suspend fun setStationCallLowDataMode(callId: String, lowDataMode: Boolean) {
        if (callId.isBlank()) return
        try {
            db.collection("station_calls").document(callId).update(
                mapOf(
                    "lowDataMode" to lowDataMode,
                    "updatedAtMs" to System.currentTimeMillis()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed toggling low data mode on call", e)
        }
    }

    suspend fun uploadCallVideoFrame(
        callId: String,
        uid: String,
        oicStationCode: String,
        seq: Long,
        jpegBase64: String,
        width: Int,
        height: Int
    ) {
        val cleanStation = oicStationCode.trim().uppercase()
        if (callId.isBlank() || uid.isBlank() || cleanStation.isBlank()) return
        try {
            val payload = mapOf(
                "uid" to uid,
                "oicStationCode" to cleanStation,
                "seq" to seq,
                "jpegBase64" to jpegBase64,
                "width" to width,
                "height" to height,
                "timestampMs" to System.currentTimeMillis()
            )
            db.collection("station_calls").document(callId)
                .collection("video_slots").document(uid)
                .set(payload)
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun uploadCallAudioChunk(
        callId: String,
        uid: String,
        oicStationCode: String,
        slotIndex: Int,
        seq: Long,
        adpcmBase64: String,
        sampleRate: Int,
        sampleCount: Int
    ) {
        val cleanStation = oicStationCode.trim().uppercase()
        if (callId.isBlank() || uid.isBlank() || cleanStation.isBlank()) return
        try {
            val payload = mapOf(
                "uid" to uid,
                "oicStationCode" to cleanStation,
                "slotIndex" to slotIndex,
                "seq" to seq,
                "adpcmBase64" to adpcmBase64,
                "sampleRate" to sampleRate,
                "sampleCount" to sampleCount,
                "timestampMs" to System.currentTimeMillis()
            )
            val safeUidPrefix = uid.take(24)
            db.collection("station_calls").document(callId)
                .collection("audio_slots").document("${safeUidPrefix}_$slotIndex")
                .set(payload)
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun endStationCall(callId: String, oicStationCode: String) {
        if (callId.isBlank()) return
        val cleanStation = oicStationCode.trim().uppercase()
        try {
            val callRef = db.collection("station_calls").document(callId)
            callRef.update(
                mapOf(
                    "status" to "ENDED",
                    "activeMemberUids" to emptyList<String>(),
                    "updatedAtMs" to System.currentTimeMillis()
                )
            ).await()
            if (cleanStation.isNotBlank()) {
                try {
                    val vDocs = callRef.collection("video_slots")
                        .whereEqualTo("oicStationCode", cleanStation)
                        .get()
                        .await()
                    vDocs.documents.forEach { it.reference.delete() }
                    val aDocs = callRef.collection("audio_slots")
                        .whereEqualTo("oicStationCode", cleanStation)
                        .get()
                        .await()
                    aDocs.documents.forEach { it.reference.delete() }
                } catch (_: Exception) {
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed ending station call", e)
        }
    }

    // --- Station Warrants & Important Notices Board (Real-Time) ---

    fun observeStationBulletins(oicStationCode: String): Flow<List<StationBulletin>> {
        val cleanStation = oicStationCode.trim().uppercase().take(64)
        if (cleanStation.isBlank() || requireUserId().isBlank()) return flowOf(emptyList())
        return db.collection("station_bulletins")
            .whereEqualTo("oicStationCode", cleanStation)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(StationBulletin::class.java)?.copy(id = doc.id)
                }.sortedByDescending { it.effectiveTimestampMs() }
            }
            .catch { e ->
                Log.w("PoliceRepository", "Error observing station_bulletins", e)
                emit(emptyList())
            }
    }

    suspend fun publishStationBulletin(
        bulletin: StationBulletin,
        fileBytes: ByteArray? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        val uid = requireUserId()
        if (uid.isBlank()) {
            return Result.failure(IllegalStateException("ප්‍රකාශයට පත් කිරීමට පුරනය වී සිටිය යුතුය."))
        }
        val cleanStation = bulletin.oicStationCode.trim().uppercase().take(64)
        if (cleanStation.isBlank()) {
            return Result.failure(IllegalArgumentException("ඔබගේ පොලිස් ස්ථාන කේතය හමු නොවීය."))
        }
        val cleanTitle = bulletin.title.trim().take(160)
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("මාතෘකාව ඇතුළත් කරන්න."))
        }

        val bulletinRef = db.collection("station_bulletins").document()
        val nowMs = System.currentTimeMillis()
        var uploadedChunkCount = 0
        var sizeBytes = 0L
        var safeAttachmentName = ""
        var resolvedType = "NONE"
        var safeMime = ""

        return try {
            if (fileBytes != null && fileBytes.isNotEmpty()) {
                sizeBytes = fileBytes.size.toLong()
                if (!ChatAttachmentUtils.isWithinSizeLimit(sizeBytes)) {
                    return Result.failure(
                        IllegalArgumentException(
                            "ගොනුව 10 MB ට වඩා අඩු විය යුතුය (${ChatAttachmentUtils.formatFileSize(sizeBytes)})."
                        )
                    )
                }
                val rawChunks = ChatAttachmentUtils.splitByteArray(fileBytes, ChatAttachmentUtils.CHUNK_RAW_BYTES)
                if (rawChunks.isEmpty() || rawChunks.size > ChatAttachmentUtils.MAX_CHUNK_COUNT) {
                    return Result.failure(IllegalArgumentException("ගොනු ප්‍රමාණය අනුමත සීමාව ඉක්මවයි (Max 10 MB)."))
                }
                safeAttachmentName = ChatAttachmentUtils.sanitizeFileName(bulletin.attachmentName, "notice_$nowMs")
                safeMime = bulletin.attachmentMimeType.trim().take(120)
                resolvedType = bulletin.attachmentType.takeIf { it in listOf("IMAGE", "PDF", "FILE") }
                    ?: ChatAttachmentUtils.inferMessageType(safeMime, safeAttachmentName).let { inferred ->
                        if (inferred in listOf("IMAGE", "PDF", "FILE")) inferred else "FILE"
                    }

                onProgress(0.05f)
                rawChunks.forEachIndexed { idx, bytesSlice ->
                    val encoded = Base64.encodeToString(bytesSlice, Base64.NO_WRAP)
                    val chunkPayload = mapOf(
                        "chunkIndex" to idx,
                        "oicStationCode" to cleanStation,
                        "senderUid" to uid,
                        "data" to encoded
                    )
                    withTimeout(25_000L) {
                        bulletinRef.collection("chunks")
                            .document(idx.toString().padStart(4, '0'))
                            .set(chunkPayload)
                            .await()
                    }
                    onProgress(((idx + 1).toFloat() / rawChunks.size) * 0.9f)
                }
                uploadedChunkCount = rawChunks.size
            }

            val validCategory = bulletin.category.takeIf {
                it in listOf(
                    StationBulletin.CATEGORY_WARRANT,
                    StationBulletin.CATEGORY_IMPORTANT_NOTICE,
                    StationBulletin.CATEGORY_MISSING_WANTED,
                    StationBulletin.CATEGORY_TRAFFIC_ORDER
                )
            } ?: StationBulletin.CATEGORY_IMPORTANT_NOTICE
            val validPriority = if (bulletin.priority == "URGENT") "URGENT" else "NORMAL"
            val validWarrantStatus = when {
                validCategory == StationBulletin.CATEGORY_WARRANT ->
                    bulletin.warrantStatus.takeIf { it in listOf("ACTIVE", "EXECUTED") } ?: "ACTIVE"
                else -> "INFO"
            }

            val parentPayload = mapOf(
                "oicStationCode" to cleanStation,
                "category" to validCategory,
                "title" to cleanTitle,
                "referenceNumber" to bulletin.referenceNumber.trim().take(80),
                "description" to bulletin.description.trim().take(1500),
                "priority" to validPriority,
                "warrantStatus" to validWarrantStatus,
                "attachmentType" to resolvedType,
                "attachmentName" to safeAttachmentName.take(200),
                "attachmentMimeType" to safeMime,
                "attachmentSizeBytes" to sizeBytes,
                "attachmentChunkCount" to uploadedChunkCount,
                "senderUid" to uid,
                "senderName" to bulletin.senderName.trim().take(120).ifBlank { "නිලධාරී" },
                "senderRole" to if (bulletin.senderRole in listOf("OIC", "ADMIN_BRANCH", "OFFICER")) bulletin.senderRole else "OFFICER",
                "senderRank" to bulletin.senderRank.trim().take(80),
                "senderBadge" to bulletin.senderBadge.trim().take(40),
                "senderPhotoBase64" to bulletin.senderPhotoBase64.take(150_000),
                "createdAtMs" to nowMs,
                "updatedAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            withTimeout(15_000L) {
                bulletinRef.set(parentPayload).await()
            }
            onProgress(1f)
            Result.success(bulletinRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed publishing station bulletin", e)
            try {
                for (idx in 0 until uploadedChunkCount) {
                    bulletinRef.collection("chunks").document(idx.toString().padStart(4, '0')).delete()
                }
            } catch (_: Exception) {
            }
            Result.failure(e)
        }
    }

    suspend fun updateBulletinWarrantStatus(bulletinId: String, newStatus: String): Result<Unit> {
        if (bulletinId.isBlank() || requireUserId().isBlank()) {
            return Result.failure(IllegalArgumentException("වලංගු නොවන වරෙන්තු අංකයකි."))
        }
        val cleanStatus = if (newStatus == "EXECUTED") "EXECUTED" else "ACTIVE"
        return try {
            db.collection("station_bulletins").document(bulletinId)
                .update(
                    mapOf(
                        "warrantStatus" to cleanStatus,
                        "updatedAtMs" to System.currentTimeMillis()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed updating warrant status", e)
            Result.failure(e)
        }
    }

    suspend fun deleteStationBulletin(bulletin: StationBulletin): Result<Unit> {
        if (bulletin.id.isBlank() || requireUserId().isBlank()) return Result.success(Unit)
        return try {
            val ref = db.collection("station_bulletins").document(bulletin.id)
            val cleanStation = bulletin.oicStationCode.trim().uppercase()
            if (cleanStation.isNotBlank() && bulletin.attachmentChunkCount > 0) {
                try {
                    val chunks = ref.collection("chunks")
                        .whereEqualTo("oicStationCode", cleanStation)
                        .get()
                        .await()
                    chunks.documents.chunked(350).forEach { slice ->
                        val batch = db.batch()
                        slice.forEach { batch.delete(it.reference) }
                        batch.commit().await()
                    }
                } catch (_: Exception) {
                }
            }
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed deleting station bulletin", e)
            Result.failure(e)
        }
    }

    fun getCachedBulletinAttachmentFile(context: Context, bulletin: StationBulletin): File? {
        if (bulletin.id.isBlank() || !bulletin.hasAttachment()) return null
        val dir = File(context.cacheDir, "station_bulletin_media")
        val safeName = ChatAttachmentUtils.sanitizeFileName(bulletin.attachmentName, "${bulletin.id}.bin")
        val target = File(dir, "${bulletin.id}_$safeName")
        return if (target.exists() && target.length() > 0L &&
            (bulletin.attachmentSizeBytes <= 0L || target.length() == bulletin.attachmentSizeBytes)
        ) {
            target
        } else {
            null
        }
    }

    suspend fun downloadBulletinAttachmentToCache(
        context: Context,
        bulletin: StationBulletin
    ): Result<File> = withContext(Dispatchers.IO) {
        if (bulletin.id.isBlank() || !bulletin.hasAttachment()) {
            return@withContext Result.failure(IllegalArgumentException("ඇමුණුමක් නොමැත."))
        }
        getCachedBulletinAttachmentFile(context, bulletin)?.let { cached ->
            return@withContext Result.success(cached)
        }
        val uid = requireUserId()
        if (uid.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ගොනුව බැලීමට පුරනය වී සිටිය යුතුය."))
        }
        val cleanStation = bulletin.oicStationCode.trim().uppercase().take(64)
        try {
            val mediaDir = File(context.cacheDir, "station_bulletin_media").apply { mkdirs() }
            val safeName = ChatAttachmentUtils.sanitizeFileName(bulletin.attachmentName, "${bulletin.id}.bin")
            val target = File(mediaDir, "${bulletin.id}_$safeName")
            val temp = File(mediaDir, "${bulletin.id}_$safeName.tmp")

            val chunksRef = db.collection("station_bulletins")
                .document(bulletin.id)
                .collection("chunks")
            val chunksQuery = if (cleanStation.isNotBlank()) {
                chunksRef.whereEqualTo("oicStationCode", cleanStation)
            } else {
                chunksRef.whereEqualTo("senderUid", uid)
            }
            val chunksSnap = withTimeout(35_000L) {
                chunksQuery.get().await()
            }
            if (chunksSnap.isEmpty) {
                return@withContext Result.failure(IllegalStateException("ගොනුව Cloud වෙතින් හමු නොවීය."))
            }
            val sortedChunkDocs = chunksSnap.documents.sortedBy { it.getLong("chunkIndex") ?: 0L }
            FileOutputStream(temp).use { fos ->
                for (doc in sortedChunkDocs) {
                    val b64 = doc.getString("data") ?: continue
                    fos.write(Base64.decode(b64, Base64.DEFAULT))
                }
                fos.flush()
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            Result.success(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed downloading bulletin attachment", e)
            Result.failure(e)
        }
    }

    fun observeStationVehicles(stationCode: String): Flow<List<String>> {
        val cleanStation = stationCode.trim().uppercase().take(64)
        if (cleanStation.isBlank() || requireUserId().isBlank()) return flowOf(emptyList())
        return db.collection("station_vehicles").document(cleanStation)
            .snapshots()
            .map { doc ->
                if (doc.exists()) {
                    val list = doc.get("stationVehicles") as? List<*>
                    list?.mapNotNull { it?.toString()?.trim()?.uppercase() }?.filter { it.isNotBlank() }?.distinct()?.sorted() ?: emptyList()
                } else {
                    emptyList()
                }
            }
            .catch { e ->
                Log.w("PoliceRepository", "Error observing station vehicles", e)
                emit(emptyList())
            }
    }

    suspend fun saveStationVehicles(stationCode: String, vehicles: List<String>): Result<Unit> {
        val uid = requireUserId()
        val cleanStation = stationCode.trim().uppercase().take(64)
        if (uid.isBlank() || cleanStation.isBlank()) {
            return Result.failure(IllegalStateException("User must be signed in with station code."))
        }
        return try {
            val cleanVehicles = vehicles.map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct().sorted()
            val payload = mapOf(
                "oicStationCode" to cleanStation,
                "stationVehicles" to cleanVehicles,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("station_vehicles").document(cleanStation).set(payload).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed to save station vehicles", e)
            Result.failure(e)
        }
    }

    // --- Master Control Panel (Secret Admin Vault) ---

    data class MasterDoc<T>(
        val docId: String,
        val data: T
    )

    suspend fun activateMasterControlSession(passkey: String): Result<Unit> {
        val uid = requireUserId()
        if (uid.isBlank()) {
            return Result.failure(IllegalStateException("Google ගිණුම සම්බන්ධ කර නොමැත (Not signed in)."))
        }
        return try {
            val payload = mapOf(
                "uid" to uid,
                "passkey" to passkey,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            withTimeout(12_000L) {
                db.collection("master_control_sessions").document(uid).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Failed activating master control session", e)
            Result.failure(e)
        }
    }

    suspend fun clearMasterControlSession() {
        val uid = requireUserId()
        if (uid.isBlank()) return
        try {
            db.collection("master_control_sessions").document(uid).delete().await()
        } catch (_: Exception) {
        }
    }

    fun observeAllUsersGlobal(): Flow<List<AppUser>> = db.collection("users")
        .snapshots()
        .map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(AppUser::class.java)?.let { user ->
                    val explicitOnDuty = doc.getBoolean("isOnDuty") ?: user.isOnDuty
                    val hiddenLists = doc.getBoolean("hiddenFromStationLists") ?: user.hiddenFromStationLists
                    val hiddenMap = doc.getBoolean("hiddenOnMap") ?: user.hiddenOnMap
                    val pauseLog = doc.getBoolean("pauseLocationLogging") ?: user.pauseLocationLogging
                    val hideDuty = doc.getBoolean("hideDutyStatus") ?: user.hideDutyStatus
                    val hasCam = doc.getBoolean("hasCameraPermission") ?: user.hasCameraPermission
                    val hasMic = doc.getBoolean("hasMicPermission") ?: user.hasMicPermission
                    val photoB64 = doc.getString("profilePhotoBase64") ?: user.profilePhotoBase64
                    user.copy(
                        uid = if (user.uid.isBlank()) doc.id else user.uid,
                        isOnDuty = explicitOnDuty,
                        hiddenFromStationLists = hiddenLists,
                        hiddenOnMap = hiddenMap,
                        pauseLocationLogging = pauseLog,
                        hideDutyStatus = hideDuty,
                        hasCameraPermission = hasCam,
                        hasMicPermission = hasMic,
                        profilePhotoBase64 = photoB64
                    )
                }
            }.sortedWith(compareBy({ it.oicStationCode ?: "" }, { it.role }, { it.displayName }))
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global users", e)
            emit(emptyList())
        }

    fun observeAllDutyRecordsGlobal(): Flow<List<MasterDoc<DutyRecord>>> = db.collection("duty_records")
        .snapshots()
        .map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(DutyRecord::class.java)?.let { MasterDoc(doc.id, it) }
            }.sortedByDescending { it.data.timestamp }
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global duty records", e)
            emit(emptyList())
        }

    fun observeAllMessRecordsGlobal(): Flow<List<MasterDoc<MessRecord>>> = db.collection("mess_records")
        .snapshots()
        .map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(MessRecord::class.java)?.let { m ->
                    val explicitTaken = doc.getBoolean("isTaken") ?: m.isTaken
                    MasterDoc(doc.id, m.copy(isTaken = explicitTaken))
                }
            }.sortedByDescending { it.data.timestamp }
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global mess records", e)
            emit(emptyList())
        }

    fun observeAllRunningChartsGlobal(): Flow<List<MasterDoc<RunningChartRecord>>> = db.collection("running_chart_records")
        .snapshots()
        .map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                doc.toObject(RunningChartRecord::class.java)?.let { MasterDoc(doc.id, it) }
            }.sortedByDescending { it.data.timestamp }
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global running charts", e)
            emit(emptyList())
        }

    fun observeAllDutyAssignmentsGlobal(): Flow<List<DutyAssignment>> = db.collection("duty_assignments")
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(DutyAssignment::class.java).sortedByDescending { it.dateKey }
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global duty assignments", e)
            emit(emptyList())
        }

    fun observeAllNotificationsGlobal(): Flow<List<AppNotification>> = db.collection("notifications")
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.toDate()?.time ?: it.createdAtMs }
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global notifications", e)
            emit(emptyList())
        }

    fun observeAllBulletinsGlobal(): Flow<List<StationBulletin>> = db.collection("station_bulletins")
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(StationBulletin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.effectiveTimestampMs() }
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global bulletins", e)
            emit(emptyList())
        }

    fun observeAllStationChatsGlobal(): Flow<List<StationChatMessage>> = db.collection("station_chats")
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(StationChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.effectiveTimestampMs() }
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global station chats", e)
            emit(emptyList())
        }

    fun observeAllEmergencyAlertsGlobal(): Flow<List<EmergencyAlert>> = db.collection("emergency_alerts")
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(EmergencyAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.toDate()?.time ?: it.createdAtMs }
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global emergency alerts", e)
            emit(emptyList())
        }

    fun observeAllLocationHistoryGlobal(): Flow<List<LocationHistoryPoint>> = db.collection("location_history")
        .limit(400)
        .snapshots()
        .map { snapshot ->
            snapshot.toObjects(LocationHistoryPoint::class.java)
                .sortedByDescending { it.timestamp }
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global location history", e)
            emit(emptyList())
        }

    fun observeAllStationVehiclesGlobal(): Flow<Map<String, List<String>>> = db.collection("station_vehicles")
        .snapshots()
        .map { snapshot ->
            val map = linkedMapOf<String, List<String>>()
            snapshot.documents.forEach { doc ->
                val list = (doc.get("stationVehicles") as? List<*>)
                    ?.mapNotNull { it?.toString()?.trim()?.uppercase() }
                    ?.filter { it.isNotBlank() }
                    ?.distinct()
                    ?.sorted()
                    ?: emptyList()
                map[doc.id] = list
            }
            map.toMap()
        }
        .catch { e ->
            if (e is CancellationException && e.cause == null) throw e
            Log.w("PoliceRepository", "Error observing global station vehicles", e)
            emit(emptyMap())
        }

    suspend fun masterUpdateUser(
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
        hideDutyStatus: Boolean
    ): Result<Unit> {
        if (targetUid.isBlank()) return Result.failure(IllegalArgumentException("Invalid UID"))
        return try {
            val validRole = if (role in listOf("OFFICER", "OIC", "ADMIN_BRANCH")) role else "OFFICER"
            val validStatus = if (status in listOf("PENDING", "APPROVED", "REJECTED", "REMOVED")) status else "APPROVED"
            db.collection("users").document(targetUid).update(
                mapOf(
                    "displayName" to displayName.trim(),
                    "role" to validRole,
                    "status" to validStatus,
                    "oicStationCode" to oicStationCode.trim().uppercase(),
                    "stationName" to stationName.trim(),
                    "rank" to rank.trim(),
                    "badgeNumber" to badgeNumber.trim(),
                    "phoneNumber" to phoneNumber.trim(),
                    "address" to address.trim(),
                    "isOnDuty" to isOnDuty,
                    "hiddenFromStationLists" to hiddenFromStationLists,
                    "hiddenOnMap" to hiddenOnMap,
                    "pauseLocationLogging" to pauseLocationLogging,
                    "hideDutyStatus" to hideDutyStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Master update user failed", e)
            Result.failure(e)
        }
    }

    suspend fun masterDeleteUser(targetUid: String): Result<Unit> {
        if (targetUid.isBlank()) return Result.failure(IllegalArgumentException("Invalid UID"))
        return try {
            db.collection("users").document(targetUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Master delete user failed", e)
            Result.failure(e)
        }
    }

    suspend fun masterDeleteDocument(collection: String, docId: String): Result<Unit> {
        if (collection.isBlank() || docId.isBlank()) return Result.failure(IllegalArgumentException("Invalid target"))
        return try {
            db.collection(collection).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Master delete document $collection/$docId failed", e)
            Result.failure(e)
        }
    }

    suspend fun masterApproveAllPendingUsers(pendingUids: List<String>): Result<Int> {
        if (pendingUids.isEmpty()) return Result.success(0)
        return try {
            var count = 0
            pendingUids.chunked(350).forEach { slice ->
                val batch = db.batch()
                slice.forEach { uid ->
                    batch.update(
                        db.collection("users").document(uid),
                        mapOf("status" to "APPROVED", "updatedAt" to FieldValue.serverTimestamp())
                    )
                    count++
                }
                batch.commit().await()
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Master approve all pending failed", e)
            Result.failure(e)
        }
    }

    suspend fun masterResolveAllActiveSos(alertIds: List<String>): Result<Int> {
        if (alertIds.isEmpty()) return Result.success(0)
        return try {
            var count = 0
            alertIds.chunked(350).forEach { slice ->
                val batch = db.batch()
                slice.forEach { id ->
                    batch.update(
                        db.collection("emergency_alerts").document(id),
                        mapOf("status" to "RESOLVED")
                    )
                    count++
                }
                batch.commit().await()
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PoliceRepository", "Master resolve all SOS failed", e)
            Result.failure(e)
        }
    }
}
