package com.example.notifications

import android.content.Context

/**
 * Shared thread-safe watermark and ID deduplication store persisted in SharedPreferences.
 * Coordinates between PoliceViewModel (foreground UI), PoliceNotificationSyncService
 * (background / closed-app listener service), and PoliceFirebaseMessagingService (FCM push)
 * so notifications fire reliably when closed or in background without duplicates.
 */
object NotificationWatermarkStore {

    private const val PREFS_NAME = "police_prefs"
    private const val MAX_RECENT_IDS = 80

    const val BUCKET_GROUP_CHAT = "group_chat"
    const val BUCKET_PRIVATE_CHAT = "priv_chat"
    const val BUCKET_NOTICE = "notice"
    const val BUCKET_BULLETIN = "bulletin"
    const val BUCKET_SOS = "sos"
    const val BUCKET_CALL = "call"
    const val BUCKET_WANTED = "wanted"

    @Volatile var activeUid: String = ""
    @Volatile var isAppInForeground: Boolean = false
    @Volatile var isChatDialogOpen: Boolean = false
    @Volatile var activePrivatePeerUid: String? = null
    @Volatile var isBulletinDialogOpen: Boolean = false
    @Volatile var isNotificationsDialogOpen: Boolean = false

    fun isActivelyViewingGroupChat(uid: String): Boolean {
        return isAppInForeground && activeUid == uid && isChatDialogOpen && activePrivatePeerUid.isNullOrBlank()
    }

    fun isActivelyViewingPrivateThread(uid: String, peerUid: String): Boolean {
        return isAppInForeground && activeUid == uid && isChatDialogOpen &&
            !peerUid.isBlank() && activePrivatePeerUid == peerUid
    }

    fun isActivelyViewingBulletins(uid: String): Boolean {
        return isAppInForeground && activeUid == uid && isBulletinDialogOpen
    }

    fun isActivelyViewingNotices(uid: String): Boolean {
        return isAppInForeground && activeUid == uid && isNotificationsDialogOpen
    }

    @Synchronized
    fun ensureInitializedForUser(context: Context, uid: String): Long {
        if (uid.isBlank()) return 0L
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val initKey = "notif_init_at_$uid"
        var initAt = prefs.getLong(initKey, 0L)
        if (initAt <= 0L) {
            initAt = System.currentTimeMillis() - 5_000L
            prefs.edit().putLong(initKey, initAt).apply()
        }
        return initAt
    }

    @Synchronized
    fun seedExistingIds(
        context: Context,
        uid: String,
        bucket: String,
        ids: Collection<String>,
        maxTsMs: Long = 0L
    ) {
        if (uid.isBlank() || ids.isEmpty()) return
        ensureInitializedForUser(context, uid)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val idsKey = "notif_ids_${bucket}_$uid"
        val wmKey = "notif_wm_${bucket}_$uid"
        val existing = parseIds(prefs.getString(idsKey, ""))
        ids.filter { it.isNotBlank() }.forEach { existing.add(it) }
        val trimmed = existing.takeLast(MAX_RECENT_IDS)
        val prevWm = prefs.getLong(wmKey, 0L)
        prefs.edit()
            .putString(idsKey, trimmed.joinToString("\n"))
            .putLong(wmKey, maxOf(prevWm, maxTsMs))
            .apply()
    }

    @Synchronized
    fun tryClaimNotification(
        context: Context,
        uid: String,
        bucket: String,
        itemId: String,
        itemTsMs: Long,
        minReadWatermarkMs: Long = 0L,
        enforceTimestampWindow: Boolean = true
    ): Boolean {
        if (uid.isBlank() || itemId.isBlank()) return false
        val initAt = ensureInitializedForUser(context, uid)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val idsKey = "notif_ids_${bucket}_$uid"
        val wmKey = "notif_wm_${bucket}_$uid"

        val recentIds = parseIds(prefs.getString(idsKey, ""))
        if (itemId in recentIds) {
            return false
        }

        val lastWm = prefs.getLong(wmKey, 0L)
        val cutoff = maxOf(initAt, minReadWatermarkMs)
        if (enforceTimestampWindow && itemTsMs > 0L && itemTsMs <= cutoff && lastWm == 0L) {
            // Historic item predating initial session / already read
            return false
        }
        if (enforceTimestampWindow && itemTsMs > 0L && itemTsMs <= minReadWatermarkMs) {
            return false
        }
        if (enforceTimestampWindow && itemTsMs > 0L && itemTsMs <= initAt) {
            return false
        }

        recentIds.add(itemId)
        val trimmed = recentIds.takeLast(MAX_RECENT_IDS)
        prefs.edit()
            .putString(idsKey, trimmed.joinToString("\n"))
            .putLong(wmKey, maxOf(lastWm, itemTsMs))
            .commit()
        return true
    }

    fun getLastReadChatMs(context: Context, uid: String): Long {
        if (uid.isBlank()) return 0L
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("last_read_chat_ms_$uid", 0L)
    }

    fun getLastReadPrivateMs(context: Context, uid: String, threadId: String): Long {
        if (uid.isBlank() || threadId.isBlank()) return 0L
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("last_read_private_${uid}_$threadId", 0L)
    }

    fun getLastReadNotifMs(context: Context, uid: String): Long {
        if (uid.isBlank()) return 0L
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("last_read_notif_ms_$uid", 0L)
    }

    fun getLastReadBulletinMs(context: Context, uid: String): Long {
        if (uid.isBlank()) return 0L
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("last_read_bulletin_ms_$uid", 0L)
    }

    private fun parseIds(raw: String?): MutableList<String> {
        if (raw.isNullOrBlank()) return mutableListOf()
        return raw.split('\n')
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()
    }
}
