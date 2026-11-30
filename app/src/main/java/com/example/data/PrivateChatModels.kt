package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class PrivateChatMessage(
    @DocumentId val id: String = "",
    val threadId: String = "",
    val participants: List<String> = emptyList(),
    val oicStationCode: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = "OFFICER",
    val senderRank: String = "",
    val senderBadge: String = "",
    val senderPhotoBase64: String = "",
    val recipientUid: String = "",
    val message: String = "",
    val messageType: String = "TEXT", // "TEXT", "AUDIO", "IMAGE", "PDF", "FILE"
    val attachmentName: String = "",
    val attachmentMimeType: String = "",
    val attachmentSizeBytes: Long = 0L,
    val attachmentDurationMs: Long = 0L,
    val attachmentChunkCount: Int = 0,
    val expiresAtMs: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun effectiveTimestampMs(): Long = createdAt?.toDate()?.time ?: createdAtMs

    fun hasAttachment(): Boolean = messageType != "TEXT" && attachmentChunkCount > 0

    fun uniqueKey(): String = id.ifBlank { "${threadId}_${senderUid}_${createdAtMs}_${attachmentName}" }

    fun toStationChatMessageForCache(): StationChatMessage = StationChatMessage(
        id = "priv_${threadId}_${id}",
        oicStationCode = oicStationCode,
        senderUid = senderUid,
        senderName = senderName,
        senderRole = senderRole,
        senderRank = senderRank,
        senderBadge = senderBadge,
        senderPhotoBase64 = senderPhotoBase64,
        message = message,
        messageType = messageType,
        attachmentName = attachmentName,
        attachmentMimeType = attachmentMimeType,
        attachmentSizeBytes = attachmentSizeBytes,
        attachmentDurationMs = attachmentDurationMs,
        attachmentChunkCount = attachmentChunkCount,
        expiresAtMs = expiresAtMs,
        createdAtMs = createdAtMs,
        createdAt = createdAt
    )

    companion object {
        fun buildThreadId(uid1: String, uid2: String): String {
            val a = uid1.trim()
            val b = uid2.trim()
            return if (a <= b) "${a}__${b}" else "${b}__${a}"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class PrivateChatThread(
    @DocumentId val id: String = "",
    val threadId: String = "",
    val participants: List<String> = emptyList(),
    val oicStationCode: String = "",
    val lastMessage: String = "",
    val lastSenderUid: String = "",
    val lastSenderName: String = "",
    val lastMessageAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

data class PrivateChatThreadSummary(
    val peer: AppUser,
    val threadId: String,
    val lastMessage: String,
    val lastMessageAtMs: Long,
    val unreadCount: Int
)

@Keep
@IgnoreExtraProperties
data class StationCallSession(
    @DocumentId val id: String = "",
    val callId: String = "",
    val oicStationCode: String = "",
    val callScope: String = "GROUP", // "GROUP" | "PRIVATE"
    val callType: String = "VIDEO", // "AUDIO" | "VIDEO"
    val initiatorUid: String = "",
    val initiatorName: String = "",
    val initiatorRole: String = "OFFICER",
    val initiatorPhotoBase64: String = "",
    val targetUid: String = "",
    val participantUids: List<String> = emptyList(),
    val activeMemberUids: List<String> = emptyList(),
    val status: String = "RINGING", // "RINGING" | "ACTIVE" | "ENDED"
    @get:PropertyName("lowDataMode")
    @field:PropertyName("lowDataMode")
    val lowDataMode: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StationCallParticipant(
    @DocumentId val id: String = "",
    val uid: String = "",
    val oicStationCode: String = "",
    val displayName: String = "",
    val role: String = "OFFICER",
    val rank: String = "",
    val badgeNumber: String = "",
    val photoBase64: String = "",
    val state: String = "RINGING", // "RINGING" | "JOINED" | "DECLINED" | "LEFT"
    @get:PropertyName("isMuted")
    @field:PropertyName("isMuted")
    val isMuted: Boolean = false,
    @get:PropertyName("isCameraOn")
    @field:PropertyName("isCameraOn")
    val isCameraOn: Boolean = false,
    val updatedAtMs: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class CallVideoFrame(
    val uid: String = "",
    val oicStationCode: String = "",
    val seq: Long = 0L,
    val jpegBase64: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val timestampMs: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class CallAudioChunk(
    val uid: String = "",
    val oicStationCode: String = "",
    val slotIndex: Int = 0,
    val seq: Long = 0L,
    val adpcmBase64: String = "",
    val sampleRate: Int = 16_000,
    val sampleCount: Int = 0,
    val timestampMs: Long = 0L
)
