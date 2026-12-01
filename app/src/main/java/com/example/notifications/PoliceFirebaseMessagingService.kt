package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class PoliceFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("PoliceFCM", "Refreshed FCM token")
        getSharedPreferences("police_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("pending_fcm_token", token)
            .apply()

        val uid = Firebase.auth.currentUser?.uid
        if (!uid.isNullOrBlank()) {
            try {
                val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
                db.collection("users").document(uid)
                    .update(
                        mapOf(
                            "fcmToken" to token,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
            } catch (e: Exception) {
                Log.w("PoliceFCM", "Could not sync refreshed FCM token immediately", e)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val notif = message.notification

        val type = (data["type"] ?: data["category"] ?: "NOTICE").uppercase()
        val title = notif?.title ?: data["title"] ?: "All In One Police"
        val body = notif?.body ?: data["body"] ?: data["message"] ?: ""
        if (body.isBlank() && title.isBlank()) return

        val senderName = data["senderName"] ?: data["sender"] ?: "පොලිස් නිලධාරී"
        val senderPhoto = data["senderPhotoBase64"] ?: ""
        val threadId = data["threadId"] ?: data["chatThreadId"] ?: ""
        val isPrivate = data["isPrivate"]?.toBooleanStrictOrNull() ?: (data["chatType"]?.equals("PRIVATE", ignoreCase = true) == true)
        val isUrgent = data["priority"]?.equals("URGENT", ignoreCase = true) == true || data["urgent"] == "true"

        val uid = Firebase.auth.currentUser?.uid
            ?: getSharedPreferences("police_prefs", Context.MODE_PRIVATE).getString("cached_uid", "")
            ?: ""
        val dedupId = data["docId"] ?: data["messageId"] ?: data["notificationId"] ?: data["bulletinId"] ?: message.messageId ?: ""
        val tsMs = data["createdAtMs"]?.toLongOrNull() ?: System.currentTimeMillis()
        if (uid.isNotBlank() && dedupId.isNotBlank()) {
            val bucket = when (type) {
                "CHAT", "MESSAGE" -> if (isPrivate) NotificationWatermarkStore.BUCKET_PRIVATE_CHAT else NotificationWatermarkStore.BUCKET_GROUP_CHAT
                "CALL" -> NotificationWatermarkStore.BUCKET_CALL
                "EMERGENCY", "SOS" -> NotificationWatermarkStore.BUCKET_SOS
                "BULLETIN" -> NotificationWatermarkStore.BUCKET_BULLETIN
                else -> NotificationWatermarkStore.BUCKET_NOTICE
            }
            val claimed = NotificationWatermarkStore.tryClaimNotification(
                context = applicationContext,
                uid = uid,
                bucket = bucket,
                itemId = dedupId,
                itemTsMs = tsMs,
                enforceTimestampWindow = false
            )
            if (!claimed) return
        }

        when (type) {
            "CHAT", "MESSAGE" -> {
                NotificationHelper.showChatSystemNotification(
                    context = applicationContext,
                    threadId = threadId,
                    isPrivate = isPrivate,
                    senderName = senderName,
                    body = body.ifBlank { "නව පණිවිඩයක් ලැබී ඇත" },
                    senderPhotoBase64 = senderPhoto
                )
            }
            "BULLETIN" -> {
                NotificationHelper.showBulletinNotification(
                    context = applicationContext,
                    bulletinId = dedupId.ifBlank { System.currentTimeMillis().toString() },
                    categoryLabel = data["categoryLabel"] ?: "පොලිස් දැන්වීම",
                    title = title,
                    senderName = senderName,
                    isUrgent = isUrgent,
                    senderPhotoBase64 = senderPhoto
                )
            }
            "CALL" -> {
                val callId = data["callId"] ?: message.messageId ?: System.currentTimeMillis().toString()
                val callType = data["callType"] ?: "AUDIO"
                val isGroup = data["isGroup"]?.toBooleanStrictOrNull() ?: false
                NotificationHelper.showIncomingCallNotification(
                    context = applicationContext,
                    callId = callId,
                    callerName = senderName,
                    callType = callType,
                    isGroupCall = isGroup,
                    callerPhotoBase64 = senderPhoto
                )
            }
            "EMERGENCY", "SOS" -> {
                val lat = data["lat"]?.toDoubleOrNull() ?: 0.0
                val lng = data["lng"]?.toDoubleOrNull() ?: 0.0
                val phone = data["senderPhone"] ?: ""
                NotificationHelper.showEmergencyNotification(
                    context = applicationContext,
                    alertId = data["alertId"] ?: message.messageId ?: System.currentTimeMillis().toString(),
                    senderName = senderName,
                    message = body.ifBlank { "හදිසි ආධාර අවශ්‍යයි!" },
                    lat = lat,
                    lng = lng,
                    phone = phone,
                    senderPhotoBase64 = senderPhoto
                )
            }
            "LIVE_MONITOR_REQ" -> {
                val sessionId = data["sessionId"] ?: ""
                val oicName = data["oicName"] ?: senderName
                val reqCam = data["requestedCamera"]?.toBooleanStrictOrNull() ?: true
                val reqMic = data["requestedAudio"]?.toBooleanStrictOrNull() ?: true
                NotificationHelper.showLiveMonitorRequestNotification(
                    context = applicationContext,
                    sessionId = sessionId,
                    oicName = oicName,
                    requestedCamera = reqCam,
                    requestedAudio = reqMic
                )
            }
            else -> {
                NotificationHelper.showSystemNotification(
                    context = applicationContext,
                    title = title,
                    body = body,
                    notificationId = (dedupId.ifBlank { title }.hashCode()),
                    isUrgent = isUrgent,
                    senderPhotoBase64 = senderPhoto
                )
            }
        }
    }
}
