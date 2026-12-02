package com.example.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.data.AppUser
import com.example.data.DatabaseMatchItem
import com.example.data.DutyRecord
import com.example.data.FieldAnalysisUiResult
import com.example.data.RunningChartRecord
import com.example.data.StationBulletin
import com.example.data.StationVehiclePhoto
import com.example.data.WarrantMatchCandidateResult
import com.example.data.WarrantWantedRecord
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class WarrantEntryAiExtraction(
    val extractedName: String,
    val extractedIdNumber: String,
    val extractedVehicleNumber: String,
    val visualTraits: String,
    val conciseSummary: String
)

object PoliceAiAnalyzer {
    private const val TAG = "PoliceAiAnalyzer"
    private const val MODEL_NAME = "gemini-3.8-flash"

    private val warrantExtractionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "extractedName" to Schema.string("Full name of suspect, wanted person, or owner if found"),
                "extractedIdNumber" to Schema.string("Normalized NIC, Passport, or Driving License number if visible or mentioned"),
                "extractedVehicleNumber" to Schema.string("Vehicle registration plate if visible or mentioned"),
                "visualTraits" to Schema.string("Distinguishing facial, address, clothing, build, scar, or vehicle type/make/model/color traits"),
                "conciseSummary" to Schema.string("Concise bilingual Sinhala/English police summary")
            ),
            optionalProperties = listOf("extractedIdNumber", "extractedVehicleNumber")
        )
    }

    private val fieldExtractionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "subjectType" to Schema.string("ID_CARD, PERSON, or VEHICLE"),
                "idNumber" to Schema.string("Extracted NIC, Driving License, or Passport number, or empty string if none"),
                "fullName" to Schema.string("Extracted full name of person or ID holder, or empty string if none"),
                "address" to Schema.string("Extracted full residential/registered address from ID card/document, or empty string if none"),
                "additionalIdInfo" to Schema.string("DOB, gender, issue/expiry date, license classes, or other ID card details if visible"),
                "vehicleNumber" to Schema.string("Exact vehicle license plate number (e.g., WP CAB-1234) or empty string if no plate is visible"),
                "vehicleCategory" to Schema.string("Vehicle type e.g. Scooter, Motorcycle, Car, Van, Three-Wheeler, SUV, Lorry, Bus, or empty string if not a vehicle"),
                "vehicleMakeModel" to Schema.string("Inferred vehicle make and model e.g. Honda Dio, Bajaj Pulsar, Toyota Axio, or empty string if not a vehicle"),
                "vehicleColor" to Schema.string("Observed primary and secondary vehicle color e.g. Yellow & Black, or empty string if not a vehicle"),
                "vehicleDetails" to Schema.string("Detailed vehicle exterior cues, body shape, headlight/grille, stickers, condition, or plate visibility note"),
                "visualDescription" to Schema.string("Appearance details of person, portrait photo, document layout, or vehicle"),
                "realTimeDetailsSummary" to Schema.string("Comprehensive real-time Sinhala & English inspection summary listing all read ID fields or what vehicle this is"),
                "riskIndicators" to Schema.string("Suspicious cues, obscured plate, tampered text, or empty string if none")
            ),
            optionalProperties = listOf(
                "idNumber",
                "fullName",
                "address",
                "additionalIdInfo",
                "vehicleNumber",
                "vehicleCategory",
                "vehicleMakeModel",
                "vehicleColor",
                "vehicleDetails",
                "riskIndicators"
            )
        )
    }

    private val warrantMatchSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "results" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "warrantId" to Schema.string("Exact warrantId from candidate list"),
                            "matchPercentage" to Schema.integer("Estimated probability 0 to 100 that candidate matches captured subject/ID/vehicle"),
                            "reason" to Schema.string("Short Sinhala + English explanation of match factors")
                        )
                    )
                )
            )
        )
    }

    private val warrantExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.15f
                responseMimeType = "application/json"
                responseSchema = warrantExtractionSchema
            }
        )
    }

    private val fieldExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.15f
                responseMimeType = "application/json"
                responseSchema = fieldExtractionSchema
            }
        )
    }

    private val warrantMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.15f
                responseMimeType = "application/json"
                responseSchema = warrantMatchSchema
            }
        )
    }

    suspend fun analyzeWarrantOrWantedEntry(
        title: String,
        description: String,
        category: String,
        idHint: String,
        plateHint: String,
        bitmap: Bitmap?
    ): WarrantEntryAiExtraction = withContext(Dispatchers.Default) {
        val prompt = """
            You are assisting Sri Lanka Police intelligence analysts.
            Analyze the provided warrant / wanted notice text and optional attached image (ID card, suspect portrait, or vehicle).
            Category: $category
            Title: $title
            Description: $description
            Provided ID Hint: $idHint
            Provided Vehicle Hint: $plateHint

            Extract and normalize:
            - extractedName: person/suspect name if visible or stated.
            - extractedIdNumber: Sri Lankan NIC (9 digits+V/X or 12 digits) or Passport/DL number if visible or stated.
            - extractedVehicleNumber: registration plate like WP-CAB-1234 if visible or stated.
            - visualTraits: face shape, hair, beard, glasses, address if on ID, clothing, marks, OR vehicle type, make/model, color, distinctive features.
            - conciseSummary: 1-2 short factual lines in Sinhala + English summarizing identifying features.
        """.trimIndent()

        val response = withTimeout(60_000L) {
            warrantExtractionModel.generateContent(
                content {
                    if (bitmap != null) {
                        image(scaleBitmapMax(bitmap, 1024))
                    }
                    text(prompt)
                }
            )
        }
        val raw = response.text.orEmpty()
        val obj = JSONObject(raw)
        WarrantEntryAiExtraction(
            extractedName = obj.optString("extractedName", title).trim(),
            extractedIdNumber = normalizeId(obj.optString("extractedIdNumber", idHint).ifBlank { idHint }),
            extractedVehicleNumber = normalizePlate(obj.optString("extractedVehicleNumber", plateHint).ifBlank { plateHint }),
            visualTraits = obj.optString("visualTraits", "").trim(),
            conciseSummary = obj.optString("conciseSummary", description).trim()
        )
    }

    suspend fun analyzeFieldInspectionAndMatch(
        capturedBitmap: Bitmap,
        modeHint: String, // "ID_OR_PERSON" or "VEHICLE"
        activeWarrants: List<WarrantWantedRecord>,
        stationBulletins: List<StationBulletin> = emptyList(),
        stationVehicles: List<String> = emptyList(),
        stationVehiclePhotos: List<StationVehiclePhoto> = emptyList(),
        stationUsers: List<AppUser> = emptyList(),
        dutyRecords: List<DutyRecord> = emptyList(),
        runningCharts: List<RunningChartRecord> = emptyList(),
        currentStationCode: String = ""
    ): FieldAnalysisUiResult = withContext(Dispatchers.Default) {
        val scaledCaptured = scaleBitmapMax(capturedBitmap, 1024)

        val extractPrompt = """
            You are assisting a Sri Lanka Police officer conducting a real-time field inspection.
            Inspection Mode Hint: $modeHint
            Carefully inspect the uploaded/captured photo and extract ALL readable and observable real-time details in Sinhala and English.

            1) If it is an ID card (Sri Lankan National Identity Card / NIC, Driving License, Passport, or Official ID) or document:
               - idNumber: Exact NIC (e.g. 199312345678 or 931234567V), Driving License, or ID number visible on the card.
               - fullName: Exact full name printed on the card (translate/transliterate Sinhala/Tamil name if helpful alongside original).
               - address: Exact full residential/permanent address printed on the card (front or back), if visible.
               - additionalIdInfo: Date of birth, gender, issue/expiry date, license categories, or other printed lines.
               - subjectType: "ID_CARD".

            2) If it is a person portrait or suspect photo:
               - visualDescription: Estimated age, gender, face structure, hair, beard/mustache, glasses, clothing, marks.
               - subjectType: "PERSON".

            3) If it is a vehicle (even from a front, side, rear, or partial angle):
               - vehicleNumber: Exact license plate characters if clearly readable; return "" if no plate is visible or angle hides it (NEVER guess a fake plate).
               - vehicleCategory: Exact vehicle category in Sinhala & English (e.g. "Scooter (ස්කූටරය)", "Motorcycle (යතුරුපැදිය)", "Three-Wheeler (ත්‍රිරෝද රථය)", "Car (මෝටර් රථය)", "Van (වෑන් රථය)", "SUV / Jeep", "Lorry / Truck", "Bus").
               - vehicleMakeModel: Identify the most likely Make & Model based on headlight shape, front fairing, grille, logo, body lines (e.g. "Honda Dio", "Yamaha Ray ZR", "TVS NTorq", "Bajaj Pulsar", "Toyota Axio", "Suzuki WagonR"). State confidence clearly if partial view.
               - vehicleColor: Primary and accent colors (e.g. "Yellow & Black (කහ සහ කළු)").
               - vehicleDetails: Specific visual observations (body condition, fairing/headlight design, mirrors, stickers, scratches, and whether the number plate is visible or not in this angle).
               - subjectType: "VEHICLE".

            - realTimeDetailsSummary: Provide a rich, factual Sinhala + English summary of ALL extracted information so the officer on duty immediately sees who/what is in the photo.
            - riskIndicators: Note if plate is missing/hidden, ID text is blurry/tampered, or any anomaly exists (or "" if normal).
        """.trimIndent()

        val extractResp = withTimeout(60_000L) {
            fieldExtractionModel.generateContent(
                content {
                    image(scaledCaptured)
                    text(extractPrompt)
                }
            )
        }

        val exObj = JSONObject(extractResp.text.orEmpty())
        val subjectType = exObj.optString("subjectType", modeHint).trim().ifBlank { modeHint }
        val exId = normalizeId(exObj.optString("idNumber", ""))
        val exName = exObj.optString("fullName", "").trim()
        val exAddress = exObj.optString("address", "").trim()
        val exAddIdInfo = exObj.optString("additionalIdInfo", "").trim()
        val exPlateRaw = exObj.optString("vehicleNumber", "").trim()
        val exPlate = if (exPlateRaw.equals("NOT_VISIBLE", ignoreCase = true)) "" else normalizePlate(exPlateRaw)
        val vehCategory = exObj.optString("vehicleCategory", "").trim()
        val vehMakeModel = exObj.optString("vehicleMakeModel", "").trim()
        val vehColor = exObj.optString("vehicleColor", "").trim()
        val vehicleDetails = exObj.optString("vehicleDetails", "").trim()
        val visualDesc = exObj.optString("visualDescription", "").trim()
        val summary = exObj.optString("realTimeDetailsSummary", "").trim()
        val risk = exObj.optString("riskIndicators", "").trim()

        // Cross-check ALL non-warrant database tables (Station Fleet, Bulletins, Officers, Duty Logs, Running Charts)
        val dbMatches = buildDatabaseMatches(
            exId = exId,
            exName = exName,
            exAddress = exAddress,
            exPlate = exPlate,
            vehMakeModel = vehMakeModel,
            vehColor = vehColor,
            stationBulletins = stationBulletins,
            stationVehicles = stationVehicles,
            stationVehiclePhotos = stationVehiclePhotos,
            stationUsers = stationUsers,
            dutyRecords = dutyRecords,
            runningCharts = runningCharts,
            currentStationCode = currentStationCode
        )
        val dbMatchSummary = if (dbMatches.isEmpty()) {
            "ස්ථාන දත්ත පද්ධතියේ වාහන / නිලධාරී / නිවේදන සමඟ සෘජු ගැළපීමක් නොමැත."
        } else {
            dbMatches.take(3).joinToString(" | ") { "${it.badgeLabel}: ${it.title}" }
        }

        val now = System.currentTimeMillis()
        val validCandidates = activeWarrants.filter { it.status == "ACTIVE" && !it.isExpired(now) }
        if (validCandidates.isEmpty()) {
            return@withContext FieldAnalysisUiResult(
                subjectType = subjectType,
                extractedIdNumber = exId,
                extractedName = exName,
                extractedAddress = exAddress,
                extractedAdditionalIdInfo = exAddIdInfo,
                extractedVehicleNumber = exPlate,
                vehicleCategory = vehCategory,
                vehicleMakeModel = vehMakeModel,
                vehicleColor = vehColor,
                vehicleDetails = vehicleDetails,
                visualDescription = visualDesc,
                realTimeDetailsSummary = summary,
                riskIndicators = risk,
                matches = emptyList(),
                databaseMatches = dbMatches,
                databaseMatchSummary = dbMatchSummary,
                bestMatchPercentage = 0,
                isWanted = false
            )
        }

        val combinedVisualContext = "$visualDesc $vehCategory $vehMakeModel $vehColor $vehicleDetails $exAddress $summary"
        // Deterministic pre-scoring across all active warrants
        val heuristicScored = validCandidates.map { record ->
            record to computeDeterministicScore(exId, exName, exAddress, exPlate, combinedVisualContext, record)
        }.sortedByDescending { it.second.first }

        // Select top candidates for deep multimodal Gemini verification (max 6 candidates with images/descriptions)
        val topCandidates = heuristicScored.take(6).map { it.first }
        val aiScores = mutableMapOf<String, Pair<Int, String>>()

        try {
            val candidateSummaries = StringBuilder()
            val candidateBitmaps = mutableListOf<Pair<String, Bitmap>>()

            topCandidates.forEachIndexed { idx, w ->
                candidateSummaries.appendLine(
                    """
                    [Candidate #${idx + 1}]
                    warrantId: "${w.id}"
                    category: "${w.category}"
                    title: "${w.title}"
                    targetName: "${w.targetName}"
                    idNumber: "${w.idNumber}"
                    vehicleNumber: "${w.vehicleNumber}"
                    aiSummary: "${w.aiExtractedSummary}"
                    visualTraits: "${w.aiVisualTraits}"
                    description: "${w.description.take(280)}"
                    """.trimIndent()
                )
                decodeBase64Bitmap(w.photoBase64, maxDim = 512)?.let { bmp ->
                    candidateBitmaps.add(w.id to bmp)
                }
            }

            val matchResp = withTimeout(60_000L) {
                warrantMatchModel.generateContent(
                    content {
                        text("FIELD CAPTURED PHOTO (Subject under inspection):")
                        image(scaledCaptured)
                        text(
                            """
                            Extracted details from field photo:
                            subjectType=$subjectType
                            idNumber=$exId
                            fullName=$exName
                            address=$exAddress
                            vehicleNumber=$exPlate
                            vehicleCategory=$vehCategory
                            vehicleMakeModel=$vehMakeModel
                            vehicleColor=$vehColor
                            vehicleDetails=$vehicleDetails
                            visualDescription=$visualDesc

                            Compare the FIELD CAPTURED PHOTO and extracted fields against EVERY candidate warrant record below.
                            The attached subsequent images correspond to candidate warrants where photos exist:
                            """.trimIndent()
                        )
                        candidateBitmaps.forEachIndexed { cIdx, (wId, bmp) ->
                            text("Reference photo ${cIdx + 1} for warrantId=$wId:")
                            image(bmp)
                        }
                        text(
                            """
                            Candidate Records:
                            $candidateSummaries

                            Instructions:
                            - Score each candidate warrantId from 0 to 100 based on NIC/ID exact or partial match, name/address similarity, vehicle plate match, and visual facial/vehicle make/model/color similarity.
                            - Exact NIC/ID or exact Vehicle Plate match should score 88-99.
                            - Same person visually or strong vehicle model+color+trait alignment + matching name/address should score 76-95.
                            - Unrelated people/IDs/vehicles MUST score below 40.
                            - Return an entry for each candidate warrantId with a concise Sinhala/English reason.
                            """.trimIndent()
                        )
                    }
                )
            }

            val mObj = JSONObject(matchResp.text.orEmpty())
            val arr = mObj.optJSONArray("results") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val wid = item.optString("warrantId", "").trim()
                val pct = item.optInt("matchPercentage", 0).coerceIn(0, 100)
                val reason = item.optString("reason", "").trim()
                if (wid.isNotBlank()) {
                    aiScores[wid] = pct to reason
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini candidate scoring fallback to deterministic scoring: ${e.message}", e)
        }

        val combinedResults = validCandidates.map { record ->
            val (detScore, detReason) = computeDeterministicScore(exId, exName, exAddress, exPlate, combinedVisualContext, record)
            val aiPair = aiScores[record.id]
            val finalPct = when {
                aiPair != null -> {
                    if (detScore >= 90) max(detScore, aiPair.first) else ((aiPair.first * 0.78) + (detScore * 0.22)).roundToInt()
                }
                else -> detScore
            }.coerceIn(0, 100)

            val reasonText = listOfNotNull(
                aiPair?.second?.takeIf { it.isNotBlank() },
                detReason.takeIf { it.isNotBlank() && aiPair?.second.isNullOrBlank() }
            ).firstOrNull().orEmpty().ifBlank {
                if (finalPct > 75) "හඳුනාගැනීමේ දත්ත ඉහළ ප්‍රතිශතයකින් ගැළපේ." else "සමානතා විශ්ලේෂණය සම්පූර්ණයි."
            }

            WarrantMatchCandidateResult(
                warrant = record,
                matchPercentage = finalPct,
                isWanted = finalPct > 75,
                reason = reasonText
            )
        }.sortedByDescending { it.matchPercentage }

        val bestPct = combinedResults.firstOrNull()?.matchPercentage ?: 0
        FieldAnalysisUiResult(
            subjectType = subjectType,
            extractedIdNumber = exId,
            extractedName = exName,
            extractedAddress = exAddress,
            extractedAdditionalIdInfo = exAddIdInfo,
            extractedVehicleNumber = exPlate,
            vehicleCategory = vehCategory,
            vehicleMakeModel = vehMakeModel,
            vehicleColor = vehColor,
            vehicleDetails = vehicleDetails,
            visualDescription = visualDesc,
            realTimeDetailsSummary = summary,
            riskIndicators = risk,
            matches = combinedResults.take(5),
            databaseMatches = dbMatches,
            databaseMatchSummary = dbMatchSummary,
            bestMatchPercentage = bestPct,
            isWanted = bestPct > 75
        )
    }

    private fun buildDatabaseMatches(
        exId: String,
        exName: String,
        exAddress: String,
        exPlate: String,
        vehMakeModel: String,
        vehColor: String,
        stationBulletins: List<StationBulletin>,
        stationVehicles: List<String>,
        stationVehiclePhotos: List<StationVehiclePhoto>,
        stationUsers: List<AppUser>,
        dutyRecords: List<DutyRecord>,
        runningCharts: List<RunningChartRecord>,
        currentStationCode: String
    ): List<DatabaseMatchItem> {
        val results = mutableListOf<DatabaseMatchItem>()
        val queryName = exName.trim().lowercase()
        val queryAddr = exAddress.trim().lowercase()

        // 1. Station Fleet Vehicles (station_vehicles + photos)
        if (exPlate.isNotBlank()) {
            val photoMap = stationVehiclePhotos.associateBy { normalizePlate(it.vehicleNumber) }
            val matchedStationVeh = stationVehicles.firstOrNull {
                val np = normalizePlate(it)
                np == exPlate || (exPlate.length >= 4 && (np.contains(exPlate) || exPlate.contains(np)))
            }
            val matchedPhoto = photoMap[exPlate] ?: stationVehiclePhotos.firstOrNull {
                val np = normalizePlate(it.vehicleNumber)
                exPlate.length >= 4 && (np.contains(exPlate) || exPlate.contains(np))
            }
            if (matchedStationVeh != null || matchedPhoto != null) {
                val plateLabel = matchedStationVeh ?: matchedPhoto?.vehicleNumber.orEmpty()
                val stCode = matchedPhoto?.oicStationCode?.ifBlank { currentStationCode } ?: currentStationCode
                results.add(
                    DatabaseMatchItem(
                        sourceType = "STATION_VEHICLE",
                        title = "පොලිස් ස්ථාන වාහනයකි ($plateLabel)",
                        subtitle = "ස්ථානය: ${stCode.ifBlank { "Station Fleet" }} • ලියාපදිංචි රාජකාරි වාහන දත්ත සමඟ ගැළපේ",
                        badgeLabel = "POLICE FLEET",
                        photoBase64 = matchedPhoto?.photoBase64.orEmpty(),
                        isAlert = false
                    )
                )
            }
        }

        // 2. Station Bulletins (Warrants, Missing/Wanted, Traffic Orders)
        stationBulletins.forEach { b ->
            val blob = "${b.title} ${b.referenceNumber} ${b.description}".uppercase()
            val normBlob = blob.replace(Regex("[^A-Z0-9]"), "")
            var matchedReason = ""
            if (exId.length >= 5 && normBlob.contains(exId)) {
                matchedReason = "හැඳුනුම්පත් අංකය ($exId)"
            } else if (exPlate.length >= 4 && normBlob.contains(exPlate)) {
                matchedReason = "වාහන අංකය ($exPlate)"
            } else if (queryName.length >= 4 && "${b.title} ${b.description}".lowercase().contains(queryName)) {
                matchedReason = "නම ($exName)"
            } else if (queryAddr.length >= 6) {
                val addrTokens = queryAddr.split(Regex("[,\\s]+")).filter { it.length >= 4 }
                val hitCount = addrTokens.count { "${b.title} ${b.description}".lowercase().contains(it) }
                if (hitCount >= 2) matchedReason = "ලිපින තොරතුරු"
            }
            if (matchedReason.isNotBlank()) {
                val isWantedBulletin = b.category in listOf(
                    StationBulletin.CATEGORY_WARRANT,
                    StationBulletin.CATEGORY_MISSING_WANTED
                ) && b.warrantStatus != "EXECUTED"
                results.add(
                    DatabaseMatchItem(
                        sourceType = "BULLETIN",
                        title = b.title,
                        subtitle = "${b.formatCategorySinhala()} • ගැළපුම: $matchedReason • Ref: ${b.referenceNumber.ifBlank { "-" }}",
                        badgeLabel = if (isWantedBulletin) "BULLETIN ALERT" else "BULLETIN",
                        isAlert = isWantedBulletin
                    )
                )
            }
        }

        // 3. Registered Police Personnel (users)
        if (queryName.length >= 3 || exId.length >= 4 || queryAddr.length >= 5) {
            stationUsers.forEach { u ->
                val uName = u.displayName.trim().lowercase()
                val uBadge = normalizeId(u.badgeNumber)
                val uAddr = u.address.trim().lowercase()
                val nameMatch = queryName.length >= 4 && (uName == queryName || (uName.isNotBlank() && (uName.contains(queryName) || queryName.contains(uName))))
                val badgeMatch = exId.length >= 4 && uBadge.isNotBlank() && exId == uBadge
                val addrTokens = if (queryAddr.length >= 5 && uAddr.length >= 5) {
                    queryAddr.split(Regex("[,\\s]+")).filter { it.length >= 4 }.count { uAddr.contains(it) }
                } else 0
                if (nameMatch || badgeMatch || addrTokens >= 2) {
                    val cue = listOfNotNull(
                        "නම".takeIf { nameMatch },
                        "නිල අංකය".takeIf { badgeMatch },
                        "ලිපිනය".takeIf { addrTokens >= 2 }
                    ).joinToString(" + ")
                    results.add(
                        DatabaseMatchItem(
                            sourceType = "OFFICER",
                            title = "${u.rank.ifBlank { u.role }} ${u.displayName}",
                            subtitle = "ස්ථාන නිලධාරී දත්ත ගැළපේ ($cue) • ${u.badgeNumber} • ${u.phoneNumber}",
                            badgeLabel = "STATION OFFICER",
                            photoBase64 = u.profilePhotoBase64,
                            isAlert = false
                        )
                    )
                }
            }
        }

        // 4. Running Charts & Duty Records by Vehicle Plate
        if (exPlate.length >= 4) {
            val latestChart = runningCharts.firstOrNull {
                val np = normalizePlate(it.vehicleNumber)
                np == exPlate || np.contains(exPlate) || exPlate.contains(np)
            }
            if (latestChart != null) {
                results.add(
                    DatabaseMatchItem(
                        sourceType = "RUNNING_CHART",
                        title = "Running Chart: ${latestChart.vehicleNumber}",
                        subtitle = "අවසන් දිනය: ${latestChart.date} • දුර: ${latestChart.distanceKm} km • ඉතිරි ඉන්ධන: ${latestChart.remainingFuel}L",
                        badgeLabel = "RUNNING CHART",
                        isAlert = false
                    )
                )
            }
            val latestDuty = dutyRecords.firstOrNull {
                val np = normalizePlate(it.vehicleNumber)
                np.isNotBlank() && (np == exPlate || np.contains(exPlate) || exPlate.contains(np))
            }
            if (latestDuty != null) {
                results.add(
                    DatabaseMatchItem(
                        sourceType = "DUTY_LOG",
                        title = "රාජකාරි වාර්තාව: ${latestDuty.vehicleNumber}",
                        subtitle = "${latestDuty.dutyNature} • IB: ${latestDuty.ibPage}/${latestDuty.ibParagraph} • ${DateTimeUtils.formatFullDateTime(latestDuty.timestamp)}",
                        badgeLabel = "DUTY LOG",
                        isAlert = false
                    )
                )
            }
        }

        // 5. Helpful summary cue if vehicle has make/model/color and station has fleet photos for comparison
        if (exPlate.isBlank() && (vehMakeModel.isNotBlank() || vehColor.isNotBlank()) && stationVehicles.isNotEmpty()) {
            val stationHint = currentStationCode.ifBlank { "ස්ථාන" }
            val registeredList = stationVehicles.take(5).joinToString(", ")
            results.add(
                DatabaseMatchItem(
                    sourceType = "FLEET_NOTE",
                    title = "වාහන අංක තහඩුව ඡායාරූපයේ නොපෙනේ",
                    subtitle = "$stationHint ලියාපදිංචි වාහන (${stationVehicles.size}: $registeredList) හා වරෙන්තු සමඟ පූර්ණ සැසඳීම සඳහා අංක තහඩුව පෙනෙන ඡායාරූපයක් ගන්න.",
                    badgeLabel = "PLATE NEEDED",
                    isAlert = false
                )
            )
        }

        return results.distinctBy { "${it.sourceType}:${it.title}" }
    }

    private fun computeDeterministicScore(
        exId: String,
        exName: String,
        exAddress: String,
        exPlate: String,
        exVisual: String,
        record: WarrantWantedRecord
    ): Pair<Int, String> {
        val recId = normalizeId(record.idNumber)
        val recPlate = normalizePlate(record.vehicleNumber)
        val recName = record.targetName.ifBlank { record.title }.trim().lowercase()
        val queryName = exName.trim().lowercase()
        val queryAddress = exAddress.trim().lowercase()
        val recTextBlob = "${record.description} ${record.aiExtractedSummary} ${record.aiVisualTraits}".lowercase()

        var best = 0
        val reasons = mutableListOf<String>()

        if (exId.isNotBlank() && recId.isNotBlank()) {
            when {
                exId == recId || nicVariantsEqual(exId, recId) -> {
                    best = max(best, 96)
                    reasons.add("ජා.හැ. අංකය සම්පූර්ණයෙන් ගැළපේ ($recId)")
                }
                exId.length >= 6 && (recId.contains(exId) || exId.contains(recId)) -> {
                    best = max(best, 78)
                    reasons.add("හැඳුනුම්පත් අංකය බොහෝ දුරට ගැළපේ")
                }
            }
        }

        if (exPlate.isNotBlank() && recPlate.isNotBlank()) {
            if (exPlate == recPlate) {
                best = max(best, 97)
                reasons.add("වාහන අංකය සම්පූර්ණයෙන් ගැළපේ ($recPlate)")
            } else if (exPlate.length >= 4 && (recPlate.contains(exPlate) || exPlate.contains(recPlate))) {
                best = max(best, 76)
                reasons.add("වාහන අංක කොටසක් ගැළපේ")
            }
        }

        if (queryName.length >= 3 && recName.length >= 3) {
            val qTokens = queryName.split(Regex("\\s+")).filter { it.length >= 2 }.toSet()
            val rTokens = recName.split(Regex("\\s+")).filter { it.length >= 2 }.toSet()
            val common = qTokens.intersect(rTokens)
            if (queryName == recName) {
                best = max(best, 84)
                reasons.add("නම සම්පූර්ණයෙන් ගැළපේ")
            } else if (common.isNotEmpty() && qTokens.isNotEmpty()) {
                val overlap = (common.size.toDouble() / max(qTokens.size, rTokens.size).toDouble() * 78.0).roundToInt()
                if (overlap > best) best = overlap
                if (overlap >= 50) reasons.add("නමේ කොටස් ගැළපේ (${common.joinToString(" ")})")
            }
        }

        if (queryAddress.length >= 6 && recTextBlob.isNotBlank()) {
            val addrTokens = queryAddress.split(Regex("[,\\s/]+")).filter { it.length >= 4 }.toSet()
            val addrHits = addrTokens.count { recTextBlob.contains(it) }
            if (addrHits >= 2) {
                best = max(best, 65 + (addrHits * 5).coerceAtMost(20))
                reasons.add("ලිපින තොරතුරු ගැළපේ")
            }
        }

        // Boost if visual/model/color tokens overlap
        if (best in 0..74 && exVisual.isNotBlank() && recTextBlob.isNotBlank()) {
            val v1 = exVisual.lowercase().split(Regex("\\W+")).filter { it.length >= 4 }.toSet()
            val v2 = recTextBlob.split(Regex("\\W+")).filter { it.length >= 4 }.toSet()
            val overlapCount = v1.intersect(v2).size
            if (overlapCount >= 3) {
                best = max(best + 10, 48 + (overlapCount * 4).coerceAtMost(32))
                reasons.add("වාහන / දෘශ්‍ය ලක්ෂණ ගැළපේ")
            }
        }

        return best.coerceIn(0, 100) to reasons.joinToString(" • ")
    }

    fun normalizeId(raw: String): String {
        return raw.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
    }

    fun normalizePlate(raw: String): String {
        return raw.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
    }

    /**
     * Checks 9-digit+V old SL NIC equivalence to 12-digit NIC (e.g. 931234567V <-> 199312304567)
     */
    private fun nicVariantsEqual(a: String, b: String): Boolean {
        if (a == b) return true
        fun to12IfOld(nic: String): String? {
            if (nic.length == 10 && (nic.endsWith("V") || nic.endsWith("X")) && nic.dropLast(1).all { it.isDigit() }) {
                val yy = nic.substring(0, 2)
                val ddd = nic.substring(2, 5)
                val ssss = nic.substring(5, 9)
                return "19$yy${ddd}0$ssss"
            }
            return null
        }
        val a12 = to12IfOld(a) ?: a
        val b12 = to12IfOld(b) ?: b
        return a12 == b12
    }

    fun encodeBitmapToCompactBase64(bitmap: Bitmap, maxDim: Int = 720, quality: Int = 78): String {
        val scaled = scaleBitmapMax(bitmap, maxDim)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(45, 90), out)
        val bytes = out.toByteArray()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun decodeBase64Bitmap(b64: String, maxDim: Int = 720): Bitmap? {
        if (b64.isBlank()) return null
        return try {
            val clean = b64.substringAfter("base64,", b64)
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            scaleBitmapMax(decoded, maxDim)
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleBitmapMax(bmp: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bmp.width, bmp.height)
        if (largest <= maxDim || largest <= 0) return bmp
        val ratio = maxDim.toFloat() / largest.toFloat()
        val w = (bmp.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bmp.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bmp, w, h, true)
    }
}
