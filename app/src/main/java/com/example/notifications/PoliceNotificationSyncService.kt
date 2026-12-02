package com.example.notifications

import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AppNotification
import com.example.data.AppUser
import com.example.data.EmergencyAlert
import com.example.data.PrivateChatThread
import com.example.data.StationBulletin
import com.example.data.StationCallSession
import com.example.data.StationChatMessage
import com.example.data.WarrantWantedRecord
import com.example.util.ChatSoundHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight background/closed-app Firestore messaging & notice listener service.
 * Keeps real-time listeners active for Station Chats, Private Chats, Notices, Warrants/Bulletins,
 * Incoming Calls, and Emergency SOS alerts even when the Activity is closed or backgrounded.
 */
class PoliceNotificationSyncService : Service() {

    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
    }

    private var boundUid: String = ""
    private var boundStation: String = ""

    private var userListener: ListenerRegistration? = null
    private var stationUsersListener: ListenerRegistration? = null
    private var groupChatListener: ListenerRegistration? = null
    private var privateChatsListener: ListenerRegistration? = null
    private var allNotifsListener: ListenerRegistration? = null
    private var directNotifsListener: ListenerRegistration? = null
    private var stationNotifsListener: ListenerRegistration? = null
    private var bulletinsListener: ListenerRegistration? = null
    private var callsListener: ListenerRegistration? = null
    private var sosListener: ListenerRegistration? = null
    private var wantedListener: ListenerRegistration? = null

    private val stationUserPhotos = ConcurrentHashMap<String, String>()
    private var groupBaselineLoaded = false
    private var privateBaselineLoaded = false
    private var noticeAllBaselineLoaded = false
    private var noticeDirectBaselineLoaded = false
    private var noticeStationBaselineLoaded = false
    private var bulletinBaselineLoaded = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopGracefully()
            return START_NOT_STICKY
        }

        if (intent != null && intent.hasExtra(EXTRA_UID)) {
            persistUserExtras(intent)
        }

        if (!enterForegroundSafely()) {
            stopSelf()
            return START_NOT_STICKY
        }

        val prefs = getSharedPreferences("police_prefs", Context.MODE_PRIVATE)
        val authUid = try { Firebase.auth.currentUser?.uid } catch (_: Exception) { null }
        val explicitLogout = prefs.getBoolean("explicit_logout", false)
        val uid = authUid?.takeIf { it.isNotBlank() } ?: prefs.getString("cached_uid", "").orEmpty()
        val status = prefs.getString("cached_status", "").orEmpty()
        val station = prefs.getString("cached_oic_station_code", "").orEmpty().trim().uppercase()

        if (explicitLogout || uid.isBlank() || status != "APPROVED") {
            stopGracefully()
            return START_NOT_STICKY
        }

        cancelRestartAlarm(this)
        NotificationWatermarkStore.ensureInitializedForUser(this, uid)
        bindListeners(uid, station)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val prefs = getSharedPreferences("police_prefs", Context.MODE_PRIVATE)
        val explicitLogout = prefs.getBoolean("explicit_logout", false)
        val uid = try {
            Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        } ?: prefs.getString("cached_uid", "").orEmpty()
        val status = prefs.getString("cached_status", "").orEmpty()

        if (!explicitLogout && uid.isNotBlank() && status == "APPROVED") {
            scheduleRestartAlarm(this)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        clearListeners()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun persistUserExtras(intent: Intent) {
        val uid = intent.getStringExtra(EXTRA_UID).orEmpty()
        if (uid.isBlank()) return
        val prefs = getSharedPreferences("police_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("cached_uid", uid)
            .putString("cached_oic_station_code", intent.getStringExtra(EXTRA_STATION).orEmpty().trim().uppercase())
            .putString("cached_status", intent.getStringExtra(EXTRA_STATUS).orEmpty())
            .putString("cached_role", intent.getStringExtra(EXTRA_ROLE).orEmpty())
            .apply()
    }

    private fun enterForegroundSafely(): Boolean {
        return try {
            NotificationHelper.createNotificationChannels(this)
            val openAppIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                4201,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification: Notification = NotificationCompat.Builder(this, NotificationHelper.CHANNEL_ID_SYNC)
                .setContentTitle("All In One Police")
                .setContentText("පණිවිඩ සහ දැනුම්දීම් සජීවීව සම්බන්ධයි")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(pendingIntent)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enter foreground state safely: ${e.message}")
            false
        }
    }

    private fun bindListeners(uid: String, stationCode: String) {
        val cleanStation = stationCode.trim().uppercase()
        if (uid == boundUid && cleanStation == boundStation && userListener != null) {
            return
        }
        clearListeners()
        boundUid = uid
        boundStation = cleanStation
        groupBaselineLoaded = false
        privateBaselineLoaded = false
        noticeAllBaselineLoaded = false
        noticeDirectBaselineLoaded = false
        noticeStationBaselineLoaded = false
        bulletinBaselineLoaded = false

        userListener = db.collection("users").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null || !snap.exists()) return@addSnapshotListener
                val status = snap.getString("status") ?: ""
                val newStation = (snap.getString("oicStationCode") ?: "").trim().uppercase()
                val role = snap.getString("role") ?: ""
                getSharedPreferences("police_prefs", Context.MODE_PRIVATE).edit()
                    .putString("cached_status", status)
                    .putString("cached_oic_station_code", newStation)
                    .putString("cached_role", role)
                    .apply()

                if (status != "APPROVED") {
                    stopGracefully()
                    return@addSnapshotListener
                }
                if (newStation != boundStation) {
                    bindListeners(uid, newStation)
                }
            }

        if (cleanStation.isNotBlank()) {
            stationUsersListener = db.collection("users")
                .whereEqualTo("oicStationCode", cleanStation)
                .addSnapshotListener { snap, _ ->
                    if (snap == null) return@addSnapshotListener
                    snap.documents.forEach { doc ->
                        val docUid = doc.id
                        val photo = doc.getString("profilePhotoBase64").orEmpty()
                        if (docUid.isNotBlank() && photo.isNotBlank()) {
                            stationUserPhotos[docUid] = photo
                        }
                    }
                }
        }

        // 1. Station Group Chat Listener
        if (cleanStation.isNotBlank()) {
            groupChatListener = db.collection("station_chats")
                .whereEqualTo("oicStationCode", cleanStation)
                .addSnapshotListener { snap, err ->
                    if (err != null || snap == null) return@addSnapshotListener
                    val now = System.currentTimeMillis()
                    val messages = snap.documents.mapNotNull { doc ->
                        doc.toObject(StationChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.copy(id = doc.id)
                    }.filter { it.expiresAtMs <= 0L || it.expiresAtMs > now }
                        .sortedBy { it.effectiveTimestampMs() }

                    val lastRead = NotificationWatermarkStore.getLastReadChatMs(this, uid)
                    if (!groupBaselineLoaded) {
                        groupBaselineLoaded = true
                        val toNotify = messages.filter {
                            it.senderUid != uid &&
                                it.effectiveTimestampMs() > lastRead &&
                                !NotificationWatermarkStore.isActivelyViewingGroupChat(uid)
                        }
                        val notifiedNow = toNotify.filter { msg ->
                            NotificationWatermarkStore.tryClaimNotification(
                                context = this,
                                uid = uid,
                                bucket = NotificationWatermarkStore.BUCKET_GROUP_CHAT,
                                itemId = msg.uniqueKey(),
                                itemTsMs = msg.effectiveTimestampMs(),
                                minReadWatermarkMs = lastRead
                            )
                        }
                        if (notifiedNow.isNotEmpty()) {
                            notifyStationChatMessage(uid, cleanStation, notifiedNow.last())
                        }
                        return@addSnapshotListener
                    }

                    if (NotificationWatermarkStore.isActivelyViewingGroupChat(uid)) {
                        NotificationWatermarkStore.seedExistingIds(
                            context = this,
                            uid = uid,
                            bucket = NotificationWatermarkStore.BUCKET_GROUP_CHAT,
                            ids = messages.map { it.uniqueKey() },
                            maxTsMs = messages.maxOfOrNull { it.effectiveTimestampMs() } ?: 0L
                        )
                        return@addSnapshotListener
                    }

                    val incoming = messages.filter { msg ->
                        msg.senderUid != uid &&
                            NotificationWatermarkStore.tryClaimNotification(
                                context = this,
                                uid = uid,
                                bucket = NotificationWatermarkStore.BUCKET_GROUP_CHAT,
                                itemId = msg.uniqueKey(),
                                itemTsMs = msg.effectiveTimestampMs(),
                                minReadWatermarkMs = lastRead
                            )
                    }
                    if (incoming.isNotEmpty()) {
                        notifyStationChatMessage(uid, cleanStation, incoming.last())
                    }
                }
        }

        // 2. Private 1-to-1 Chat Threads Listener
        privateChatsListener = db.collection("private_chats")
            .whereArrayContains("participants", uid)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val threads = snap.documents.mapNotNull { doc ->
                    doc.toObject(PrivateChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }
                privateBaselineLoaded = true
                threads.forEach { thread ->
                    val tid = thread.threadId.ifBlank { thread.id }
                    if (tid.isBlank() || thread.lastSenderUid == uid || thread.lastMessageAtMs <= 0L) {
                        return@forEach
                    }
                    val peerUid = thread.participants.firstOrNull { it != uid } ?: thread.lastSenderUid
                    val lastRead = NotificationWatermarkStore.getLastReadPrivateMs(this, uid, tid)
                    if (NotificationWatermarkStore.isActivelyViewingPrivateThread(uid, peerUid)) {
                        NotificationWatermarkStore.seedExistingIds(
                            context = this,
                            uid = uid,
                            bucket = NotificationWatermarkStore.BUCKET_PRIVATE_CHAT,
                            ids = listOf("${tid}_${thread.lastMessageAtMs}"),
                            maxTsMs = thread.lastMessageAtMs
                        )
                        return@forEach
                    }
                    val claimKey = "${tid}_${thread.lastMessageAtMs}"
                    if (NotificationWatermarkStore.tryClaimNotification(
                            context = this,
                            uid = uid,
                            bucket = NotificationWatermarkStore.BUCKET_PRIVATE_CHAT,
                            itemId = claimKey,
                            itemTsMs = thread.lastMessageAtMs,
                            minReadWatermarkMs = lastRead
                        )
                    ) {
                        if (!NotificationWatermarkStore.isAppInForeground) {
                            ChatSoundHelper.playNewMessageSound(this)
                        }
                        val peerPhoto = stationUserPhotos[peerUid].orEmpty()
                        NotificationHelper.showChatSystemNotification(
                            context = this,
                            threadId = tid,
                            isPrivate = true,
                            senderName = thread.lastSenderName.ifBlank { "නිලධාරී" },
                            body = thread.lastMessage.ifBlank { "නව පෞද්ගලික පණිවිඩයක්" },
                            senderPhotoBase64 = peerPhoto
                        )
                    }
                }
            }

        // 3. Notifications Inbox (ALL, USER, STATION) - 48h auto-expiry
        val handleNotifSnapshot: (com.google.firebase.firestore.QuerySnapshot?) -> Unit = { snap ->
            if (snap != null) {
                val now = System.currentTimeMillis()
                val list = snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { !it.isExpired(now) }
                val lastRead = NotificationWatermarkStore.getLastReadNotifMs(this, uid)
                if (NotificationWatermarkStore.isActivelyViewingNotices(uid)) {
                    NotificationWatermarkStore.seedExistingIds(
                        context = this,
                        uid = uid,
                        bucket = NotificationWatermarkStore.BUCKET_NOTICE,
                        ids = list.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } },
                        maxTsMs = list.maxOfOrNull { it.effectiveCreatedMs() } ?: 0L
                    )
                } else {
                    list.forEach { notif ->
                        if (notif.id.isBlank() || notif.senderUid == uid) return@forEach
                        val ts = notif.effectiveCreatedMs()
                        if (NotificationWatermarkStore.tryClaimNotification(
                                context = this,
                                uid = uid,
                                bucket = NotificationWatermarkStore.BUCKET_NOTICE,
                                itemId = notif.id,
                                itemTsMs = ts,
                                minReadWatermarkMs = lastRead
                            )
                        ) {
                            val senderPhoto = notif.senderPhotoBase64.ifBlank {
                                stationUserPhotos[notif.senderUid].orEmpty()
                            }
                            val attachPrefix = when (notif.attachmentType.uppercase()) {
                                "IMAGE" -> "[🖼 ඡායාරූපය] "
                                "PDF" -> "[📄 PDF] "
                                else -> ""
                            }
                            NotificationHelper.showSystemNotification(
                                context = this,
                                title = notif.title,
                                body = "$attachPrefix${notif.senderName}: ${notif.message}",
                                notificationId = notif.id.hashCode(),
                                isUrgent = notif.priority == "URGENT",
                                senderPhotoBase64 = senderPhoto
                            )
                        }
                    }
                }
            }
        }

        allNotifsListener = db.collection("notifications")
            .whereEqualTo("targetType", "ALL")
            .addSnapshotListener { snap, _ ->
                noticeAllBaselineLoaded = true
                handleNotifSnapshot(snap)
            }
        directNotifsListener = db.collection("notifications")
            .whereEqualTo("targetUid", uid)
            .addSnapshotListener { snap, _ ->
                noticeDirectBaselineLoaded = true
                handleNotifSnapshot(snap)
            }
        if (cleanStation.isNotBlank()) {
            stationNotifsListener = db.collection("notifications")
                .whereEqualTo("targetType", "STATION")
                .whereEqualTo("targetStationCode", cleanStation)
                .addSnapshotListener { snap, _ ->
                    noticeStationBaselineLoaded = true
                    handleNotifSnapshot(snap)
                }
        }

        // 4. Warrants & Important Notices Board
        if (cleanStation.isNotBlank()) {
            bulletinsListener = db.collection("station_bulletins")
                .whereEqualTo("oicStationCode", cleanStation)
                .addSnapshotListener { snap, err ->
                    if (err != null || snap == null) return@addSnapshotListener
                    val items = snap.documents.mapNotNull { doc ->
                        doc.toObject(StationBulletin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.copy(id = doc.id)
                    }
                    bulletinBaselineLoaded = true
                    val lastRead = NotificationWatermarkStore.getLastReadBulletinMs(this, uid)
                    if (NotificationWatermarkStore.isActivelyViewingBulletins(uid)) {
                        NotificationWatermarkStore.seedExistingIds(
                            context = this,
                            uid = uid,
                            bucket = NotificationWatermarkStore.BUCKET_BULLETIN,
                            ids = items.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } },
                            maxTsMs = items.maxOfOrNull { it.effectiveTimestampMs() } ?: 0L
                        )
                        return@addSnapshotListener
                    }
                    items.forEach { item ->
                        if (item.id.isBlank() || item.senderUid == uid) return@forEach
                        val ts = item.effectiveTimestampMs()
                        if (NotificationWatermarkStore.tryClaimNotification(
                                context = this,
                                uid = uid,
                                bucket = NotificationWatermarkStore.BUCKET_BULLETIN,
                                itemId = item.id,
                                itemTsMs = ts,
                                minReadWatermarkMs = lastRead
                            )
                        ) {
                            val senderPhoto = item.senderPhotoBase64.ifBlank {
                                stationUserPhotos[item.senderUid].orEmpty()
                            }
                            NotificationHelper.showBulletinNotification(
                                context = this,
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

        // 5. Incoming Station Calls
        if (cleanStation.isNotBlank()) {
            callsListener = db.collection("station_calls")
                .whereEqualTo("oicStationCode", cleanStation)
                .whereEqualTo("status", "RINGING")
                .addSnapshotListener { snap, err ->
                    if (err != null || snap == null) return@addSnapshotListener
                    val now = System.currentTimeMillis()
                    snap.documents.forEach { doc ->
                        val call = doc.toObject(StationCallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { it.copy(callId = it.callId.ifBlank { doc.id }) } ?: return@forEach
                        val notExpired = call.expiresAtMs <= 0L || call.expiresAtMs > now
                        val targetsMe = call.callScope == "GROUP" || call.targetUid == uid
                        val activeAlready = uid in call.activeMemberUids || call.initiatorUid == uid
                        if (notExpired && targetsMe && !activeAlready && !NotificationWatermarkStore.isAppInForeground) {
                            val ts = call.createdAt?.toDate()?.time ?: call.createdAtMs
                            if (NotificationWatermarkStore.tryClaimNotification(
                                    context = this,
                                    uid = uid,
                                    bucket = NotificationWatermarkStore.BUCKET_CALL,
                                    itemId = call.callId,
                                    itemTsMs = ts,
                                    enforceTimestampWindow = false
                                )
                            ) {
                                val callerPhoto = call.initiatorPhotoBase64.ifBlank {
                                    stationUserPhotos[call.initiatorUid].orEmpty()
                                }
                                NotificationHelper.showIncomingCallNotification(
                                    context = this,
                                    callId = call.callId,
                                    callerName = call.initiatorName,
                                    callType = call.callType,
                                    isGroupCall = call.callScope == "GROUP",
                                    callerPhotoBase64 = callerPhoto
                                )
                            }
                        }
                    }
                }
        }

        // 6. Emergency SOS Alerts
        sosListener = db.collection("emergency_alerts")
            .whereEqualTo("status", "ACTIVE")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val now = System.currentTimeMillis()
                snap.documents.forEach { doc ->
                    val alert = doc.toObject(EmergencyAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id) ?: return@forEach
                    val ts = alert.createdAt?.toDate()?.time ?: alert.createdAtMs
                    val ageMs = now - ts
                    val sameStation = cleanStation.isNotBlank() && alert.oicStationCode.equals(cleanStation, ignoreCase = true)
                    if (alert.senderUid != uid && ageMs <= 24 * 60 * 60 * 1000L && sameStation) {
                        if (NotificationWatermarkStore.tryClaimNotification(
                                context = this,
                                uid = uid,
                                bucket = NotificationWatermarkStore.BUCKET_SOS,
                                itemId = alert.id,
                                itemTsMs = ts
                            )
                        ) {
                            val photoB64 = alert.senderPhotoBase64.ifBlank {
                                stationUserPhotos[alert.senderUid].orEmpty()
                            }
                            NotificationHelper.showEmergencyNotification(
                                context = this,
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

        // 7. Real-time WANTED Person / Vehicle Broadcast Alerts
        wantedListener = db.collection("warrants_wanted")
            .whereEqualTo("status", "ACTIVE")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val now = System.currentTimeMillis()
                snap.documents.forEach { doc ->
                    val record = doc.toObject(WarrantWantedRecord::class.java)?.copy(id = doc.id) ?: return@forEach
                    if (record.id.isBlank() || record.createdByUid == uid) return@forEach
                    if (record.isExpired(now)) return@forEach
                    val ts = record.effectiveCreatedAtMs()
                    if (NotificationWatermarkStore.tryClaimNotification(
                            context = this,
                            uid = uid,
                            bucket = NotificationWatermarkStore.BUCKET_WANTED,
                            itemId = record.id,
                            itemTsMs = ts
                        )
                    ) {
                        val broadcastType = if (record.category == WarrantWantedRecord.CATEGORY_WANTED_VEHICLE) "VEHICLE" else "PERSON"
                        NotificationHelper.showWantedBroadcastNotification(
                            context = this,
                            recordId = record.id,
                            targetType = broadcastType,
                            subjectName = record.targetName.ifBlank { record.title },
                            vehiclePlate = record.vehicleNumber,
                            nicNumber = record.idNumber,
                            postedByName = record.createdByName,
                            photoBase64 = record.photoBase64
                        )
                    }
                }
            }
    }

    private fun notifyStationChatMessage(uid: String, stationCode: String, latest: StationChatMessage) {
        if (!NotificationWatermarkStore.isAppInForeground) {
            ChatSoundHelper.playNewMessageSound(this)
        }
        val photoB64 = latest.senderPhotoBase64.ifBlank {
            stationUserPhotos[latest.senderUid].orEmpty()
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
            context = this,
            threadId = "group_$stationCode",
            isPrivate = false,
            senderName = latest.senderName.ifBlank { latest.senderRole },
            body = previewBody,
            senderPhotoBase64 = photoB64
        )
    }

    private fun clearListeners() {
        userListener?.remove()
        userListener = null
        stationUsersListener?.remove()
        stationUsersListener = null
        groupChatListener?.remove()
        groupChatListener = null
        privateChatsListener?.remove()
        privateChatsListener = null
        allNotifsListener?.remove()
        allNotifsListener = null
        directNotifsListener?.remove()
        directNotifsListener = null
        stationNotifsListener?.remove()
        stationNotifsListener = null
        bulletinsListener?.remove()
        bulletinsListener = null
        callsListener?.remove()
        callsListener = null
        sosListener?.remove()
        sosListener = null
        wantedListener?.remove()
        wantedListener = null
        boundUid = ""
        boundStation = ""
    }

    private fun stopGracefully() {
        cancelRestartAlarm(this)
        clearListeners()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    companion object {
        private const val TAG = "NotifSyncService"
        private const val NOTIFICATION_ID = 4202
        private const val RESTART_ALARM_REQ_CODE = 4203

        const val ACTION_START = "com.example.action.START_NOTIF_SYNC"
        const val ACTION_STOP = "com.example.action.STOP_NOTIF_SYNC"

        private const val EXTRA_UID = "extra_uid"
        private const val EXTRA_STATION = "extra_station"
        private const val EXTRA_STATUS = "extra_status"
        private const val EXTRA_ROLE = "extra_role"

        fun startIfApproved(context: Context, user: AppUser?) {
            if (user == null || user.uid.isBlank() || user.status != "APPROVED") {
                stop(context)
                return
            }
            val intent = Intent(context, PoliceNotificationSyncService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_UID, user.uid)
                putExtra(EXTRA_STATION, user.oicStationCode ?: "")
                putExtra(EXTRA_STATUS, user.status)
                putExtra(EXTRA_ROLE, user.role)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start notification sync service: ${e.message}")
            }
        }

        fun stop(context: Context) {
            cancelRestartAlarm(context)
            try {
                context.stopService(Intent(context, PoliceNotificationSyncService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Unable to stop notification sync service: ${e.message}")
            }
        }

        private fun buildRestartPendingIntent(context: Context): PendingIntent {
            val restartIntent = Intent(context, PoliceNotificationSyncService::class.java).apply {
                action = ACTION_START
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(context, RESTART_ALARM_REQ_CODE, restartIntent, flags)
            } else {
                PendingIntent.getService(context, RESTART_ALARM_REQ_CODE, restartIntent, flags)
            }
        }

        private fun scheduleRestartAlarm(context: Context) {
            try {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val triggerAt = SystemClock.elapsedRealtime() + 2000L
                val pi = buildRestartPendingIntent(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                } else {
                    alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to schedule notif sync restart alarm", e)
            }
        }

        private fun cancelRestartAlarm(context: Context) {
            try {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                alarmManager.cancel(buildRestartPendingIntent(context))
            } catch (_: Exception) {
            }
        }
    }
}
