package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class WarrantWantedRecord(
    @DocumentId val id: String = "",
    val oicStationCode: String = "",
    val category: String = CATEGORY_WARRANT, // "WARRANT", "WANTED_PERSON", "WANTED_VEHICLE"
    val title: String = "",
    val targetName: String = "",
    val idNumber: String = "",
    val vehicleNumber: String = "",
    val description: String = "",
    val aiExtractedSummary: String = "",
    val aiVisualTraits: String = "",
    val photoBase64: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdByRole: String = "OFFICER",
    val createdByPhotoBase64: String = "",
    val status: String = "ACTIVE", // "ACTIVE", "EXECUTED"
    val createdAtMs: Long = 0L,
    val expiresAtMs: Long = 0L, // createdAtMs + 30 days (1 month retention)
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun effectiveCreatedAtMs(): Long = createdAt?.toDate()?.time ?: createdAtMs

    fun effectiveExpiresAtMs(): Long {
        if (expiresAtMs > 0L) return expiresAtMs
        val c = effectiveCreatedAtMs()
        return if (c > 0L) c + RETENTION_30_DAYS_MS else 0L
    }

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = effectiveExpiresAtMs()
        return exp in 1L..nowMs
    }

    fun remainingDays(nowMs: Long = System.currentTimeMillis()): Int {
        val exp = effectiveExpiresAtMs()
        if (exp <= 0L) return 30
        val rem = (exp - nowMs).coerceAtLeast(0L)
        return ((rem + 86_399_999L) / 86_400_000L).toInt()
    }

    companion object {
        const val RETENTION_30_DAYS_MS = 30L * 24L * 60L * 60L * 1000L
        const val CATEGORY_WARRANT = "WARRANT"
        const val CATEGORY_WANTED_PERSON = "WANTED_PERSON"
        const val CATEGORY_WANTED_VEHICLE = "WANTED_VEHICLE"
    }
}

@Keep
@IgnoreExtraProperties
data class FieldInspectionRecord(
    @DocumentId val id: String = "",
    val oicStationCode: String = "",
    val officerUid: String = "",
    val officerName: String = "",
    val officerRank: String = "",
    val officerBadge: String = "",
    val inspectionType: String = "ID_OR_PERSON", // "ID_OR_PERSON", "VEHICLE"
    val capturedPhotoBase64: String = "",
    val extractedIdNumber: String = "",
    val extractedName: String = "",
    val extractedAddress: String = "",
    val extractedVehicleNumber: String = "",
    val vehicleTypeModel: String = "",
    val aiDetailsSummary: String = "",
    val databaseMatchSummary: String = "",
    val bestMatchWarrantId: String = "",
    val bestMatchTitle: String = "",
    val bestMatchPercentage: Int = 0,
    @get:PropertyName("isWantedMatch")
    @PropertyName("isWantedMatch")
    val isWantedMatch: Boolean = false,
    val matchReason: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val createdAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedDutyLocation(
    @DocumentId val id: String = "",
    val officerUid: String = "",
    val oicStationCode: String = "",
    val name: String = "",
    val note: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StationVehiclePhoto(
    @DocumentId val id: String = "",
    val vehicleNumber: String = "",
    val oicStationCode: String = "",
    val photoBase64: String = "",
    val uploadedByUid: String = "",
    val uploadedByName: String = "",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

data class WarrantMatchCandidateResult(
    val warrant: WarrantWantedRecord,
    val matchPercentage: Int,
    val isWanted: Boolean,
    val reason: String
)

data class DatabaseMatchItem(
    val sourceType: String, // "STATION_VEHICLE", "BULLETIN", "OFFICER", "DUTY_LOG", "RUNNING_CHART"
    val title: String,
    val subtitle: String,
    val badgeLabel: String,
    val photoBase64: String = "",
    val isAlert: Boolean = false
)

data class FieldAnalysisUiResult(
    val subjectType: String = "ID_OR_PERSON", // "ID_CARD", "PERSON", "VEHICLE"
    val extractedIdNumber: String = "",
    val extractedName: String = "",
    val extractedAddress: String = "",
    val extractedAdditionalIdInfo: String = "",
    val extractedVehicleNumber: String = "",
    val vehicleCategory: String = "",
    val vehicleMakeModel: String = "",
    val vehicleColor: String = "",
    val vehicleDetails: String = "",
    val visualDescription: String = "",
    val realTimeDetailsSummary: String = "",
    val riskIndicators: String = "",
    val matches: List<WarrantMatchCandidateResult> = emptyList(),
    val databaseMatches: List<DatabaseMatchItem> = emptyList(),
    val databaseMatchSummary: String = "",
    val bestMatchPercentage: Int = 0,
    val isWanted: Boolean = false,
    val savedInspectionId: String = ""
)

data class ContactRefreshResult(
    val contacts: List<PoliceContact>,
    val hasChanges: Boolean,
    val updatedCount: Int,
    val loadedFromCache: Boolean = false
)
