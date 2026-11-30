package com.example.util

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import org.json.JSONArray
import org.json.JSONObject

data class LegalReferenceEntry(
    val id: String,
    val category: String, // "PENAL", "TRAFFIC", "CPC_BAIL", "DRUGS_PUBLIC"
    val sectionCode: String,
    val titleSinhala: String,
    val titleEnglish: String,
    val summarySinhala: String,
    val keyActionSinhala: String
)

data class CustodyWatchEntry(
    val id: String,
    val suspectName: String,
    val caseOrIbRef: String,
    val offence: String,
    val arrestedAtMs: Long
) {
    companion object {
        const val MAX_CUSTODY_MS = 24L * 60L * 60L * 1000L
    }

    fun remainingMillis(nowMs: Long = System.currentTimeMillis()): Long {
        return (arrestedAtMs + MAX_CUSTODY_MS) - nowMs
    }
}

object OfficerFieldToolkitData {

    val legalReferences: List<LegalReferenceEntry> = listOf(
        LegalReferenceEntry(
            id = "cpc_36_37",
            category = "CPC_BAIL",
            sectionCode = "අපරාධ නඩු විධාන සංග්‍රහය • වගන්ති 36-37",
            titleSinhala = "වරෙන්තුවක් නොමැතිව අත්අඩංගුවට ගැනීම සහ පැය 24 නීතිය",
            titleEnglish = "Arrest Without Warrant & 24-Hour Magistrate Rule",
            summarySinhala = "වරෙන්තුවක් නොමැතිව අත්අඩංගුවට ගත් පුද්ගලයෙකු ගමන් කාලය හැර පැය 24 කට නොවැඩි කාලයක් තුළ ළඟම ඇති මහේස්ත්‍රාත්වරයා වෙත ඉදිරිපත් කිරීම අනිවාර්ය වේ.",
            keyActionSinhala = "අත්අඩංගුවට ගත් වේලාව IB පොතේ සටහන් කරන්න • හේතු පැහැදිලි කරන්න • තුවාල ඇත්නම් JMO වෙත යොමු කරන්න."
        ),
        LegalReferenceEntry(
            id = "cpc_23",
            category = "CPC_BAIL",
            sectionCode = "CPC වගන්තිය 23",
            titleSinhala = "අත්අඩංගුවට ගැනීමේදී දැනුම් දිය යුතු කරුණු",
            titleEnglish = "Procedure & Grounds of Arrest",
            summarySinhala = "අත්අඩංගුවට ගන්නා අවස්ථාවේදී නිලධාරියා තම අනන්‍යතාවය හෙළි කර, අත්අඩංගුවට ගැනීමට හේතුව සහ චෝදනාව සැකකරුට දැනුම් දිය යුතුය.",
            keyActionSinhala = "පවුලේ ඥාතියෙකුට දැනුම් දීමට අවස්ථාව සලසා දෙන්න • කාන්තා සැකකරුවන් කාන්තා පොලිස් නිලධාරිනියක ලවා පරීක්ෂා කරන්න."
        ),
        LegalReferenceEntry(
            id = "cpc_b_report",
            category = "CPC_BAIL",
            sectionCode = "CPC වගන්තිය 115 / B-වාර්තා",
            titleSinhala = "B-වාර්තාව (B-Report) සහ භාණ්ඩ ඉදිරිපත් කිරීම",
            titleEnglish = "Filing B-Report & Productions Checklist",
            summarySinhala = "මහේස්ත්‍රාත් අධිකරණයට කරුණු වාර්තා කිරීමේදී පැමිණිලි අංකය, සිද්ධියේ දිනය/වේලාව, සැකකරුගේ ජාතික හැඳුනුම්පත් විස්තර, සාක්ෂි සාරාංශය සහ නිෂ්පාදන (Productions) නිවැරදිව සඳහන් විය යුතුය.",
            keyActionSinhala = "PR අංකය සටහන් කරන්න • මුද්‍රා තැබූ භාණ්ඩ (Seals) සහ සාක්ෂිකරුගේ අත්සන් තහවුරු කරන්න."
        ),
        LegalReferenceEntry(
            id = "penal_183",
            category = "PENAL",
            sectionCode = "දණ්ඩ නීති සංග්‍රහය • වගන්තිය 183",
            titleSinhala = "රජයේ නිලධාරියෙකුගේ රාජකාරියට බාධා කිරීම",
            titleEnglish = "Obstructing Public Servant in Discharge of Public Functions",
            summarySinhala = "පොලිස් නිලධාරියෙකු නීත්‍යානුකූල රාජකාරියේ නිරතව සිටියදී චේතනාන්විතව බාධා කිරීම සංඥෙය වරදකි.",
            keyActionSinhala = "සිද්ධිය සිදුවූ ස්ථානය, වේලාව සහ සාක්ෂිකරුවන් සටහන් කර, වහාම IB සටහනක් යොදන්න."
        ),
        LegalReferenceEntry(
            id = "penal_314_317",
            category = "PENAL",
            sectionCode = "දණ්ඩ නීති සංග්‍රහය • වගන්ති 314-317",
            titleSinhala = "සාමාන්‍ය තුවාල සහ බරපතල තුවාල (Hurt / Grievous Hurt)",
            titleEnglish = "Voluntarily Causing Hurt & Grievous Hurt",
            summarySinhala = "තියුණු ආයුධ හෝ මාරාන්තික උපකරණ මගින් සිදුකරන තුවාල (315/317) හෝ අස්ථි බිඳීම්/දින 20ට වැඩි වේදනා (311) බරපතල තුවාල ගණයට වැටේ.",
            keyActionSinhala = "වහාම රෝහල්ගත කර MLR (වෛද්‍ය නීති වාර්තාව) ඉල්ලුම් කරන්න • ආයුධ සොයා මුද්‍රා තබන්න."
        ),
        LegalReferenceEntry(
            id = "penal_366_380",
            category = "PENAL",
            sectionCode = "දණ්ඩ නීති සංග්‍රහය • වගන්ති 366-380",
            titleSinhala = "සොරකම (Theft) සහ කොල්ලකෑම (Robbery)",
            titleEnglish = "Theft (366) & Robbery (380)",
            summarySinhala = "හිමිකරුගේ අනුමැතියෙන් තොරව දේපළක් වංක ලෙස රැගෙන යාම සොරකම වන අතර, බිය ගැන්වීමක් හෝ ප්‍රචණ්ඩත්වයක් සහිත නම් එය කොල්ලකෑමකි.",
            keyActionSinhala = "CCTV දර්ශන සුරක්ෂිත කරන්න • සොරාගත් භාණ්ඩවල Serial Numbers / ලක්ෂණ සටහන් කරන්න."
        ),
        LegalReferenceEntry(
            id = "penal_140",
            category = "PENAL",
            sectionCode = "දණ්ඩ නීති සංග්‍රහය • වගන්ති 138-140",
            titleSinhala = "නීති විරෝධී රැස්වීම (Unlawful Assembly)",
            titleEnglish = "Unlawful Assembly (5 or more persons)",
            summarySinhala = "පස්දෙනෙකුට වැඩි පිරිසක් පොදු නීති විරෝධී අරමුණකින් රැස්වීම හා කලහකාරී ලෙස හැසිරීම.",
            keyActionSinhala = "විසිර යන ලෙස නීත්‍යානුකූලව අණ කරන්න • OIC දැනුවත් කර වීඩියෝ සාක්ෂි ලබාගන්න."
        ),
        LegalReferenceEntry(
            id = "mta_123_151",
            category = "TRAFFIC",
            sectionCode = "මෝටර් රථ පනත • වගන්ති 123, 151",
            titleSinhala = "බීමත්ව රිය පැදවීම සහ අපරික්ෂාකාරී රිය පැදවීම",
            titleEnglish = "Drunk Driving & Reckless / Negligent Driving",
            summarySinhala = "මත්පැන් හෝ මත්ද්‍රව්‍ය භාවිතයෙන් රිය පැදවීම (151-1B) සහ අනතුරුදායක ලෙස රිය පැදවීම (151-2).",
            keyActionSinhala = "Breathalyzer පරීක්ෂාව හෝ රජයේ වෛද්‍ය නිලධාරියා වෙත යොමු කිරීම • රියදුරු බලපත්‍රය/රක්ෂණය පරීක්ෂා කරන්න."
        ),
        LegalReferenceEntry(
            id = "mta_161",
            category = "TRAFFIC",
            sectionCode = "මෝටර් රථ පනත • වගන්තිය 161",
            titleSinhala = "රිය අනතුරකදී නොනවත්වා ධාවනය (Hit & Run)",
            titleEnglish = "Duty of Driver to Stop & Report Accident",
            summarySinhala = "අනතුරක් සිදුවූ විට රියදුරු වාහනය නවත්වා තුවාලකරුවන්ට ආධාර කර ළඟම ඇති පොලිස් ස්ථානයට වාර්තා කළ යුතුය.",
            keyActionSinhala = "වාහනයේ සුන්බුන් (Paint/Glass) සහ Tyre සලකුණු ස්ථානය වෙනස් කිරීමට පෙර ඡායාරූප ගන්න."
        ),
        LegalReferenceEntry(
            id = "drugs_narcotics",
            category = "DRUGS_PUBLIC",
            sectionCode = "විෂ, අබිං සහ අන්තරාදායක ඖෂධ පනත",
            titleSinhala = "මත්ද්‍රව්‍ය අත්අඩංගුවට ගැනීම සහ මුද්‍රා තැබීම",
            titleEnglish = "Narcotics Seizure, Weighing & Sealing Protocol",
            summarySinhala = "මත්ද්‍රව්‍ය අත්අඩංගුවට ගැනීමේදී සැකකරු ඉදිරිපිටදීම නිවැරදි බර කිරා, සාක්ෂිකරුවන්ගේ හා සැකකරුගේ අත්සන් සහිතව ලේබල් කර මුද්‍රා තැබිය යුතුය.",
            keyActionSinhala = "රජයේ රස පරීක්ෂක (Government Analyst) වාර්තාව සඳහා මුද්‍රාවේ අත්සන පැහැදිලිව තබන්න."
        )
    )

    data class FieldChecklistGroup(
        val id: String,
        val titleSinhala: String,
        val items: List<Pair<String, String>>
    )

    val checklistGroups: List<FieldChecklistGroup> = listOf(
        FieldChecklistGroup(
            id = "ARREST",
            titleSinhala = "අත්අඩංගුවට ගැනීමේ පිරික්සුම (Arrest Protocol)",
            items = listOf(
                "arr_1" to "නිලධාරී අනන්‍යතාවය හා හේතු සැකකරුට පැහැදිලි කළා",
                "arr_2" to "සැකකරුගේ ඥාතියෙකුට / පවුලේ අයෙකුට දැනුම් දුන්නා",
                "arr_3" to "තුවාල / අසනීප පරීක්ෂා කර අවශ්‍ය නම් JMO යොමු කළා",
                "arr_4" to "පුද්ගලික භාණ්ඩ ලැයිස්තුගත කර IB සටහන යෙදුවා",
                "arr_5" to "පැය 24 අධිකරණ ඉදිරිපත් කිරීමේ කාල සටහන ඇරඹුවා"
            )
        ),
        FieldChecklistGroup(
            id = "ACCIDENT",
            titleSinhala = "රථවාහන අනතුරු ස්ථාන පිරික්සුම",
            items = listOf(
                "acc_1" to "තුවාලකරුවන් වහාම රෝහල්ගත කිරීමට පියවර ගත්තා",
                "acc_2" to "වාහන ඉවත් කිරීමට පෙර ස්ථානයේ ඡායාරූප ගත්තා",
                "acc_3" to "මාර්ග පළල, තිරිංග සලකුණු (Sketch Plan) මැන සටහන් කළා",
                "acc_4" to "රියදුරු බලපත්‍රය, ආදායම් බලපත්‍රය සහ රක්ෂණය පරීක්ෂා කළා",
                "acc_5" to "Breathalyzer / මත්පැන් පරීක්ෂාව සහ සාක්ෂි සටහන් කළා"
            )
        ),
        FieldChecklistGroup(
            id = "SOCO",
            titleSinhala = "අපරාධ ස්ථාන සංරක්ෂණය (Crime Scene / SOCO)",
            items = listOf(
                "soco_1" to "සිද්ධි ස්ථානය පටි යොදා ආරක්ෂිතව වෙන් කළා (Cordon)",
                "soco_2" to "අනවසර පුද්ගලයින් ඇතුළුවීම වැළැක්වූවා",
                "soco_3" to "ඇඟිලි සලකුණු / සාක්ෂි ස්පර්ශ නොවී ආරක්ෂා කළා",
                "soco_4" to "SOCO / නිල සුනඛ / ඉහළ නිලධාරීන් වහාම දැනුම් දුන්නා"
            )
        )
    )

    private const val PREF_NAME = "officer_field_toolkit_prefs"
    private const val KEY_CUSTODY_JSON = "custody_watch_entries_json"
    private const val KEY_CHECKLIST_SET = "completed_checklist_ids"

    fun loadChecklistDoneIds(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_CHECKLIST_SET, emptySet())?.toSet() ?: emptySet()
    }

    fun toggleChecklistItem(context: Context, itemId: String): Set<String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val current = (prefs.getStringSet(KEY_CHECKLIST_SET, emptySet()) ?: emptySet()).toMutableSet()
        if (!current.add(itemId)) {
            current.remove(itemId)
        }
        prefs.edit().putStringSet(KEY_CHECKLIST_SET, current).apply()
        return current
    }

    fun resetChecklistGroup(context: Context, groupId: String): Set<String> {
        val groupIds = checklistGroups.firstOrNull { it.id == groupId }?.items?.map { it.first }?.toSet()
            ?: emptySet()
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val current = (prefs.getStringSet(KEY_CHECKLIST_SET, emptySet()) ?: emptySet()).toMutableSet()
        current.removeAll(groupIds)
        prefs.edit().putStringSet(KEY_CHECKLIST_SET, current).apply()
        return current
    }

    fun loadCustodyEntries(context: Context): List<CustodyWatchEntry> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CUSTODY_JSON, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<CustodyWatchEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    CustodyWatchEntry(
                        id = obj.optString("id"),
                        suspectName = obj.optString("suspectName"),
                        caseOrIbRef = obj.optString("caseOrIbRef"),
                        offence = obj.optString("offence"),
                        arrestedAtMs = obj.optLong("arrestedAtMs")
                    )
                )
            }
            list.sortedBy { it.arrestedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustodyEntries(context: Context, entries: List<CustodyWatchEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("suspectName", e.suspectName)
                    put("caseOrIbRef", e.caseOrIbRef)
                    put("offence", e.offence)
                    put("arrestedAtMs", e.arrestedAtMs)
                }
            )
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTODY_JSON, arr.toString())
            .apply()
    }

    fun setFlashlightEnabled(context: Context, enabled: Boolean): Boolean {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
            val backFlashId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val lens = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && lens == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cm.setTorchMode(backFlashId, enabled)
            true
        } catch (_: Exception) {
            false
        }
    }
}
