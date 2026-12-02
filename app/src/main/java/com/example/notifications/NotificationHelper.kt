package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.util.ProfilePhotoUtils

object NotificationHelper {
    const val CHANNEL_ID_ALERTS = "police_alerts_channel"
    const val CHANNEL_ID_EMERGENCY = "police_emergency_channel"
    const val CHANNEL_ID_CHAT = "police_chat_messages_channel"
    const val CHANNEL_ID_CALLS = "police_calls_channel"
    const val CHANNEL_ID_LIVE_MONITOR = "police_live_monitor_req_channel"
    const val CHANNEL_ID_SYNC = "police_notif_sync_channel"

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID_ALERTS,
                "පොලිස් දැනුම්දීම් (Police Alerts)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "OIC සහ මූලස්ථානය මගින් එවන හදිසි හා සාමාන්‍ය දැනුම්දීම්"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)

            val emergencyChannel = NotificationChannel(
                CHANNEL_ID_EMERGENCY,
                "හදිසි GPS ඇමතුම් (Emergency SOS)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "ආසන්නයේ සිටින නිලධාරීන්ගෙන් සහ OIC වෙතින් ලැබෙන හදිසි GPS ඇමතුම්"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 500)
            }
            manager.createNotificationChannel(emergencyChannel)

            val chatChannel = NotificationChannel(
                CHANNEL_ID_CHAT,
                "සංවාද පණිවිඩ (Chat Messages)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "ස්ථාන කණ්ඩායම් හා පෞද්ගලික සංවාද වල නව පණිවිඩ"
                enableVibration(true)
            }
            manager.createNotificationChannel(chatChannel)

            val callChannel = NotificationChannel(
                CHANNEL_ID_CALLS,
                "කණ්ඩායම් සහ පෞද්ගලික ඇමතුම් (Calls)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "නිලධාරීන් අතර පැමිණෙන ශ්‍රව්‍ය සහ වීඩියෝ ඇමතුම්"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500)
            }
            manager.createNotificationChannel(callChannel)

            val syncChannel = NotificationChannel(
                CHANNEL_ID_SYNC,
                "සජීවී පණිවිඩ සබඳතාව (Background Message Sync)",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "යෙදුම වසා තිබියදී පවා නව පණිවිඩ හා දැනුම්දීම් ලබාගැනීමේ සේවාව"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(syncChannel)
        }
    }

    private fun hasPostNotificationsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showSystemNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
        isUrgent: Boolean = false,
        senderPhotoBase64: String = ""
    ) {
        createNotificationChannels(context)
        if (!hasPostNotificationsPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_notifications_inbox", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.ifBlank { "All In One Police" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (isUrgent) NotificationCompat.PRIORITY_MAX
                else NotificationCompat.PRIORITY_HIGH
            )
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        ProfilePhotoUtils.decodeBase64ToCircularBitmap(senderPhotoBase64)?.let {
            builder.setLargeIcon(it)
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showChatSystemNotification(
        context: Context,
        threadId: String,
        isPrivate: Boolean,
        senderName: String,
        body: String,
        senderPhotoBase64: String = ""
    ) {
        createNotificationChannels(context)
        if (!hasPostNotificationsPermission(context)) return

        val notifId = ("chat_${if (isPrivate) threadId else "group"}").hashCode()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_chat_hub", true)
            if (isPrivate && threadId.isNotBlank()) {
                putExtra("open_chat_thread_id", threadId)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isPrivate) {
            "💬 $senderName (පෞද්ගලික)"
        } else {
            "👥 ස්ථාන සංවාදය • $senderName"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID_CHAT)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        ProfilePhotoUtils.decodeBase64ToCircularBitmap(senderPhotoBase64)?.let {
            builder.setLargeIcon(it)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        callType: String,
        isGroupCall: Boolean,
        callerPhotoBase64: String = ""
    ) {
        createNotificationChannels(context)
        if (!hasPostNotificationsPermission(context)) return

        val notifId = ("call_$callId").hashCode()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_call_id", callId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val modeLabel = if (callType == "VIDEO") "වීඩියෝ ඇමතුමක්" else "ශ්‍රව්‍ය ඇමතුමක්"
        val scopeLabel = if (isGroupCall) "කණ්ඩායම් $modeLabel" else "පෞද්ගලික $modeLabel"
        val body = "${callerName.ifBlank { "නිලධාරී" }} වෙතින් $scopeLabel පැමිණේ — පිළිගැනීමට ඔබන්න."

        val builder = NotificationCompat.Builder(context, CHANNEL_ID_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("📞 $scopeLabel")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        ProfilePhotoUtils.decodeBase64ToCircularBitmap(callerPhotoBase64)?.let {
            builder.setLargeIcon(it)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        try {
            NotificationManagerCompat.from(context).cancel(("call_$callId").hashCode())
        } catch (_: Exception) {
        }
    }

    fun showEmergencyNotification(
        context: Context,
        alertId: String,
        senderName: String,
        message: String,
        lat: Double,
        lng: Double,
        phone: String = "",
        senderPhotoBase64: String = ""
    ) {
        createNotificationChannels(context)
        if (!hasPostNotificationsPermission(context)) return

        val notifId = alertId.hashCode()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_sos_alert_id", alertId)
            putExtra("open_sos_lat", lat)
            putExtra("open_sos_lng", lng)
            putExtra("open_sos_title", "🚨 හදිසි SOS: $senderName")
            putExtra("open_sos_msg", message)
            putExtra("open_sos_phone", phone)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = "$message\n📍 සිතියමේ මාර්ගය බැලීමට මෙය Click කරන්න."
        val builder = NotificationCompat.Builder(context, CHANNEL_ID_EMERGENCY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("🚨 හදිසි ආධාර ඇමතුමක් ($senderName)")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        ProfilePhotoUtils.decodeBase64ToCircularBitmap(senderPhotoBase64)?.let {
            builder.setLargeIcon(it)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showLiveMonitorRequestNotification(
        context: Context,
        sessionId: String,
        oicName: String,
        requestedCamera: Boolean,
        requestedAudio: Boolean
    ) {
        createNotificationChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID_LIVE_MONITOR) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID_LIVE_MONITOR,
                    "සජීවී OIC කැමරා / ශ්‍රව්‍ය නිරීක්ෂණය",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "OIC විසින් සජීවී කැමරා සහ ශ්‍රව්‍ය නිරීක්ෂණය ඉල්ලූ විට දැනුම් දෙයි"
                    enableVibration(true)
                }
                manager.createNotificationChannel(ch)
            }
        }
        if (!hasPostNotificationsPermission(context)) return

        val notifId = ("live_req_$sessionId").hashCode()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_live_monitor_session_id", sessionId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val mediaDesc = when {
            requestedCamera && requestedAudio -> "සජීවී කැමරාව සහ ශ්‍රව්‍ය"
            requestedCamera -> "සජීවී කැමරාව"
            else -> "සජීවී ශ්‍රව්‍ය"
        }
        val body = "${oicName.ifBlank { "OIC" }} විසින් ඔබගේ $mediaDesc සජීවී නිරීක්ෂණය ඉල්ලා ඇත. සක්‍රීය කිරීමට මෙය ඔබන්න."
        val builder = NotificationCompat.Builder(context, CHANNEL_ID_LIVE_MONITOR)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("📹 OIC සජීවී නිරීක්ෂණ ඉල්ලීම")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showBulletinNotification(
        context: Context,
        bulletinId: String,
        categoryLabel: String,
        title: String,
        senderName: String,
        isUrgent: Boolean,
        senderPhotoBase64: String = ""
    ) {
        createNotificationChannels(context)
        if (!hasPostNotificationsPermission(context)) return

        val notifId = ("bulletin_$bulletinId").hashCode()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_bulletin_board", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = "$title • යොමු කළේ: ${senderName.ifBlank { "නිලධාරී" }}"
        val builder = NotificationCompat.Builder(
            context,
            if (isUrgent) CHANNEL_ID_EMERGENCY else CHANNEL_ID_ALERTS
        )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${if (isUrgent) "🚨 " else "⚖️ "}$categoryLabel")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isUrgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        ProfilePhotoUtils.decodeBase64ToCircularBitmap(senderPhotoBase64)?.let {
            builder.setLargeIcon(it)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showWantedBroadcastNotification(
        context: Context,
        recordId: String,
        targetType: String,
        subjectName: String,
        vehiclePlate: String,
        nicNumber: String,
        postedByName: String,
        photoBase64: String = ""
    ) {
        createNotificationChannels(context)
        if (!hasPostNotificationsPermission(context)) return

        val notifId = ("wanted_$recordId").hashCode()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_bulletin_board", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subjectLabel = listOfNotNull(
            subjectName.takeIf { it.isNotBlank() },
            vehiclePlate.takeIf { it.isNotBlank() }?.let { "වාහන: $it" },
            nicNumber.takeIf { it.isNotBlank() }?.let { "NIC: $it" }
        ).joinToString(" • ").ifBlank { "සැකකරු / වාහනය" }

        val title = if (targetType == "VEHICLE") {
            "🚨 WANTED වාහන අනතුරු ඇඟවීම!"
        } else {
            "🚨 WANTED පුද්ගල / වරෙන්තු අනතුරු ඇඟවීම!"
        }
        val body = "$subjectLabel • ඇතුළත් කළේ: ${postedByName.ifBlank { "නිලධාරී" }}"

        val builder = NotificationCompat.Builder(context, CHANNEL_ID_EMERGENCY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        val cleanB64 = photoBase64.removePrefix("b64:")
        val decodedBitmap = try {
            if (cleanB64.isNotBlank()) {
                val raw = android.util.Base64.decode(cleanB64, android.util.Base64.DEFAULT)
                android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size)
            } else null
        } catch (_: Exception) {
            null
        }

        if (decodedBitmap != null) {
            builder.setLargeIcon(decodedBitmap)
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(decodedBitmap)
                    .setSummaryText(body)
            )
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }
}
