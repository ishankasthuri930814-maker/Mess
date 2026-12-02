package com.example.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.data.FieldAnalysisUiResult
import com.example.data.WarrantMatchCandidateResult
import com.example.data.WarrantWantedRecord
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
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
                "extractedIdNumber" to Schema.string("Normalized NIC, Passport, or ID number if visible or mentioned"),
                "extractedVehicleNumber" to Schema.string("Vehicle registration plate if visible or mentioned"),
                "visualTraits" to Schema.string("Distinguishing facial, clothing, build, scar, or vehicle traits"),
                "conciseSummary" to Schema.string("Concise bilingual Sinhala/English police summary")
            ),
            optionalProperties = listOf("extractedIdNumber", "extractedVehicleNumber")
        )
    }

    private val fieldExtractionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "subjectType" to Schema.string("ID_CARD, PERSON, or VEHICLE"),
                "idNumber" to Schema.string("Extracted NIC/ID/License number or empty string"),
                "fullName" to Schema.string("Extracted full name or empty string"),
                "vehicleNumber" to Schema.string("Extracted vehicle registration plate number or empty string"),
                "vehicleDetails" to Schema.string("Vehicle color, make, model, body type or visible labels"),
                "visualDescription" to Schema.string("Appearance details of person, photo, or vehicle"),
                "realTimeDetailsSummary" to Schema.string("Clear real-time Sinhala & English inspection summary of all observed details"),
                "riskIndicators" to Schema.string("Any tampered document, suspicious plate, or notable risk cues")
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

    private fun modelForSchema(schema: Schema) = Firebase.ai(
        backend = GenerativeBackend.googleAI()
    ).generativeModel(
        modelName = MODEL_NAME,
        generationConfig = generationConfig {
            temperature = 0.15f
            responseMimeType = "application/json"
            responseSchema = schema
        }
    )

    suspend fun analyzeWarrantOrWantedEntry(
        title: String,
        description: String,
        category: String,
        idHint: String,
        plateHint: String,
        bitmap: Bitmap?
    ): WarrantEntryAiExtraction = withContext(Dispatchers.Default) {
        val model = modelForSchema(warrantExtractionSchema)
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
            - visualTraits: face shape, hair, beard, glasses, clothing, marks, or vehicle make/color/distinctive markings.
            - conciseSummary: 1-2 short factual lines in Sinhala + English summarizing identifying features.
        """.trimIndent()

        val response = withTimeout(60_000L) {
            model.generateContent(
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
        activeWarrants: List<WarrantWantedRecord>
    ): FieldAnalysisUiResult = withContext(Dispatchers.Default) {
        val scaledCaptured = scaleBitmapMax(capturedBitmap, 1024)
        val extractionModel = modelForSchema(fieldExtractionSchema)

        val extractPrompt = """
            You are assisting a Sri Lanka Police officer conducting a real-time field inspection.
            Inspection Mode Hint: $modeHint
            Carefully inspect the uploaded/captured photo and extract ALL readable and observable real-time details.
            - If it is an ID card / National Identity Card (NIC) / Driving License: extract exact ID number, full name, date/notes, and check for visible photo/text.
            - If it is a person: describe estimated age range, facial features, hair, beard/mustache, glasses, clothing, scars/marks.
            - If it is a vehicle: extract exact license plate number (e.g., WP CAB-1234), vehicle type, make/model, color, and distinguishing damage/stickers.
            Provide 'realTimeDetailsSummary' clearly in Sinhala with key English identifiers so the officer on duty can read everything immediately.
        """.trimIndent()

        val extractResp = withTimeout(60_000L) {
            extractionModel.generateContent(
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
        val exPlate = normalizePlate(exObj.optString("vehicleNumber", ""))
        val vehicleDetails = exObj.optString("vehicleDetails", "").trim()
        val visualDesc = exObj.optString("visualDescription", "").trim()
        val summary = exObj.optString("realTimeDetailsSummary", "").trim()
        val risk = exObj.optString("riskIndicators", "").trim()

        val now = System.currentTimeMillis()
        val validCandidates = activeWarrants.filter { it.status == "ACTIVE" && !it.isExpired(now) }
        if (validCandidates.isEmpty()) {
            return@withContext FieldAnalysisUiResult(
                subjectType = subjectType,
                extractedIdNumber = exId,
                extractedName = exName,
                extractedVehicleNumber = exPlate,
                vehicleDetails = vehicleDetails,
                visualDescription = visualDesc,
                realTimeDetailsSummary = summary,
                riskIndicators = risk,
                matches = emptyList(),
                bestMatchPercentage = 0,
                isWanted = false
            )
        }

        // Deterministic pre-scoring across all active warrants
        val heuristicScored = validCandidates.map { record ->
            record to computeDeterministicScore(exId, exName, exPlate, "$visualDesc $vehicleDetails $summary", record)
        }.sortedByDescending { it.second.first }

        // Select top candidates for deep multimodal Gemini verification (max 6 candidates with images/descriptions)
        val topCandidates = heuristicScored.take(6).map { it.first }
        val aiScores = mutableMapOf<String, Pair<Int, String>>()

        try {
            val matchModel = modelForSchema(warrantMatchSchema)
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
                matchModel.generateContent(
                    content {
                        text("FIELD CAPTURED PHOTO (Subject under inspection):")
                        image(scaledCaptured)
                        text(
                            """
                            Extracted details from field photo:
                            subjectType=$subjectType
                            idNumber=$exId
                            fullName=$exName
                            vehicleNumber=$exPlate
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
                            - Score each candidate warrantId from 0 to 100 based on NIC/ID exact or partial match, name similarity, vehicle plate match, and visual facial/vehicle similarity.
                            - Exact NIC/ID or exact Vehicle Plate match should score 88-99.
                            - Same person visually or strong multi-trait alignment + matching name should score 76-95.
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
            val (detScore, detReason) = computeDeterministicScore(exId, exName, exPlate, "$visualDesc $vehicleDetails $summary", record)
            val aiPair = aiScores[record.id]
            val finalPct = when {
                aiPair != null -> {
                    // Preserve high confidence exact ID/plate hit while trusting multimodal vision comparisons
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
            extractedVehicleNumber = exPlate,
            vehicleDetails = vehicleDetails,
            visualDescription = visualDesc,
            realTimeDetailsSummary = summary,
            riskIndicators = risk,
            matches = combinedResults.take(5),
            bestMatchPercentage = bestPct,
            isWanted = bestPct > 75
        )
    }

    private fun computeDeterministicScore(
        exId: String,
        exName: String,
        exPlate: String,
        exVisual: String,
        record: WarrantWantedRecord
    ): Pair<Int, String> {
        val recId = normalizeId(record.idNumber)
        val recPlate = normalizePlate(record.vehicleNumber)
        val recName = record.targetName.ifBlank { record.title }.trim().lowercase()
        val queryName = exName.trim().lowercase()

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

        // Minor boost if visual/text tokens overlap
        if (best in 1..74 && exVisual.isNotBlank() && record.aiVisualTraits.isNotBlank()) {
            val v1 = exVisual.lowercase().split(Regex("\\W+")).filter { it.length >= 4 }.toSet()
            val v2 = record.aiVisualTraits.lowercase().split(Regex("\\W+")).filter { it.length >= 4 }.toSet()
            if (v1.intersect(v2).size >= 3) {
                best = (best + 8).coerceAtMost(82)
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
