package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = "OIC",
    val senderPhotoBase64: String = "",
    val targetType: String = "STATION", // "ALL", "STATION", "USER"
    val targetStationCode: String = "",
    val targetUid: String = "",
    val priority: String = "NORMAL", // "NORMAL", "URGENT"
    val attachmentType: String = "NONE", // "NONE", "IMAGE", "PDF"
    val attachmentName: String = "",
    val attachmentMimeType: String = "",
    val attachmentSizeBytes: Long = 0L,
    val attachmentChunkCount: Int = 0,
    val expiresAtMs: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun effectiveCreatedMs(): Long = createdAt?.toDate()?.time ?: createdAtMs

    fun hasAttachment(): Boolean =
        attachmentType in listOf("IMAGE", "PDF") && attachmentChunkCount > 0

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val created = effectiveCreatedMs()
        if (expiresAtMs > 0L && nowMs >= expiresAtMs) return true
        return created > 0L && (nowMs - created) >= EXPIRY_MS
    }

    companion object {
        const val EXPIRY_MS: Long = 48L * 60L * 60L * 1000L // 2 days
    }
}
