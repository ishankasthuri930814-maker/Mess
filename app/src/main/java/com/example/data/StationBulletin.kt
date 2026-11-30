package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class StationBulletin(
    @DocumentId val id: String = "",
    val oicStationCode: String = "",
    val category: String = CATEGORY_WARRANT, // "WARRANT", "IMPORTANT_NOTICE", "MISSING_WANTED", "TRAFFIC_ORDER"
    val title: String = "",
    val referenceNumber: String = "",
    val description: String = "",
    val priority: String = "NORMAL", // "NORMAL", "URGENT"
    val warrantStatus: String = "ACTIVE", // "ACTIVE", "EXECUTED", "INFO"
    val attachmentType: String = "NONE", // "NONE", "IMAGE", "PDF", "FILE"
    val attachmentName: String = "",
    val attachmentMimeType: String = "",
    val attachmentSizeBytes: Long = 0L,
    val attachmentChunkCount: Int = 0,
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = "OFFICER",
    val senderRank: String = "",
    val senderBadge: String = "",
    val senderPhotoBase64: String = "",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun effectiveTimestampMs(): Long = createdAt?.toDate()?.time ?: createdAtMs

    fun hasAttachment(): Boolean = attachmentType != "NONE" && attachmentChunkCount > 0

    fun isWarrant(): Boolean = category == CATEGORY_WARRANT

    fun isUrgent(): Boolean = priority == "URGENT"

    fun isExecuted(): Boolean = warrantStatus == "EXECUTED"

    fun formatCategorySinhala(): String = when (category) {
        CATEGORY_WARRANT -> "වරෙන්තු (Warrant)"
        CATEGORY_IMPORTANT_NOTICE -> "වැදගත් දැන්වීම් (Notice)"
        CATEGORY_MISSING_WANTED -> "සොයන / අතුරුදහන්"
        CATEGORY_TRAFFIC_ORDER -> "රථවාහන / නියෝග"
        else -> category
    }

    fun formatSenderHeader(): String {
        val cleanName = senderName.ifBlank { "නිලධාරී" }
        val rankShort = when {
            senderRank.contains("(") && senderRank.contains(")") ->
                senderRank.substringAfter("(").substringBefore(")").trim()
            else -> senderRank.trim()
        }
        return when (senderRole) {
            "OIC" -> "ස්ථානාධිපති (OIC) • $cleanName"
            "ADMIN_BRANCH" -> "පාලන අංශය (Admin) • $cleanName"
            else -> {
                val badge = senderBadge.trim()
                when {
                    rankShort.isNotBlank() && badge.isNotBlank() -> "$rankShort ($badge) • $cleanName"
                    rankShort.isNotBlank() -> "$rankShort • $cleanName"
                    badge.isNotBlank() -> "No: $badge • $cleanName"
                    else -> cleanName
                }
            }
        }
    }

    fun toTemporaryAttachmentMessage(): StationChatMessage = StationChatMessage(
        id = "bulletin_$id",
        oicStationCode = oicStationCode,
        senderUid = senderUid,
        senderName = senderName,
        senderRole = senderRole,
        senderRank = senderRank,
        senderBadge = senderBadge,
        senderPhotoBase64 = senderPhotoBase64,
        message = description,
        messageType = if (attachmentType in listOf("IMAGE", "PDF", "FILE")) attachmentType else "FILE",
        attachmentName = attachmentName,
        attachmentMimeType = attachmentMimeType,
        attachmentSizeBytes = attachmentSizeBytes,
        attachmentDurationMs = 0L,
        attachmentChunkCount = attachmentChunkCount,
        expiresAtMs = Long.MAX_VALUE,
        createdAtMs = createdAtMs,
        createdAt = createdAt
    )

    companion object {
        const val CATEGORY_WARRANT = "WARRANT"
        const val CATEGORY_IMPORTANT_NOTICE = "IMPORTANT_NOTICE"
        const val CATEGORY_MISSING_WANTED = "MISSING_WANTED"
        const val CATEGORY_TRAFFIC_ORDER = "TRAFFIC_ORDER"
    }
}
