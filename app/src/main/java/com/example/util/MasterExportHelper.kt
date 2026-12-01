package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.AppNotification
import com.example.data.AppUser
import com.example.data.DutyAssignment
import com.example.data.DutyRecord
import com.example.data.EmergencyAlert
import com.example.data.LocationHistoryPoint
import com.example.data.MessRecord
import com.example.data.RunningChartRecord
import com.example.data.StationBulletin
import com.example.data.StationChatMessage
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportDownloadResult(
    val fileName: String,
    val mimeType: String,
    val cacheFile: File,
    val savedToDownloads: Boolean,
    val locationLabel: String
)

object MasterExportHelper {

    private fun timestampSlug(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    private fun fmtTime(ms: Long): String =
        if (ms <= 0L) "-" else SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))

    private fun csvCell(raw: Any?): String {
        val str = (raw?.toString() ?: "").replace("\r\n", " ").replace("\n", " ")
        val escaped = str.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun utf8CsvBytes(builder: StringBuilder): ByteArray {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        return bom + builder.toString().toByteArray(Charsets.UTF_8)
    }

    fun saveAndCache(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): ExportDownloadResult {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val cacheFile = File(exportDir, fileName)
        FileOutputStream(cacheFile).use { it.write(bytes) }

        var savedToDownloads = false
        var label = cacheFile.absolutePath

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AllInOnePolice")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    savedToDownloads = true
                    label = "Downloads/AllInOnePolice/$fileName"
                }
            } catch (_: Exception) {
                savedToDownloads = false
            }
        } else {
            try {
                val extDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "AllInOnePolice")
                extDir.mkdirs()
                val outFile = File(extDir, fileName)
                FileOutputStream(outFile).use { it.write(bytes) }
                savedToDownloads = true
                label = outFile.absolutePath
            } catch (_: Exception) {
                savedToDownloads = false
            }
        }

        return ExportDownloadResult(
            fileName = fileName,
            mimeType = mimeType,
            cacheFile = cacheFile,
            savedToDownloads = savedToDownloads,
            locationLabel = label
        )
    }

    fun openFile(context: Context, result: ExportDownloadResult) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.cacheFile
        )
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, result.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(viewIntent, "ගොනුව විවෘත කරන්න (Open File)"))
        } catch (_: Exception) {
            shareFile(context, result)
        }
    }

    fun shareFile(context: Context, result: ExportDownloadResult) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.cacheFile
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, result.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, "ගොනුව බෙදාගන්න (Share Export)"))
    }

    fun exportUsersCsv(context: Context, users: List<AppUser>): ExportDownloadResult {
        val sb = StringBuilder()
        sb.appendLine("UID,Display Name,Role,Status,Station Code,Station Name,Rank,Badge Number,Phone,Email,Address,On Duty,Hidden On Map,Hidden Lists,Pause GPS,Hide Duty Status")
        users.forEach { u ->
            sb.appendLine(
                listOf(
                    csvCell(u.uid),
                    csvCell(u.displayName),
                    csvCell(u.role),
                    csvCell(u.status),
                    csvCell(u.oicStationCode ?: ""),
                    csvCell(u.stationName),
                    csvCell(u.rank),
                    csvCell(u.badgeNumber),
                    csvCell(u.phoneNumber),
                    csvCell(u.email),
                    csvCell(u.address),
                    csvCell(u.isOnDuty),
                    csvCell(u.hiddenOnMap),
                    csvCell(u.hiddenFromStationLists),
                    csvCell(u.pauseLocationLogging),
                    csvCell(u.hideDutyStatus)
                ).joinToString(",")
            )
        }
        return saveAndCache(
            context = context,
            fileName = "Master_Users_${timestampSlug()}.csv",
            mimeType = "text/csv",
            bytes = utf8CsvBytes(sb)
        )
    }

    fun exportDutyRecordsCsv(
        context: Context,
        duties: List<DutyRecord>,
        userMap: Map<String, AppUser>
    ): ExportDownloadResult {
        val sb = StringBuilder()
        sb.appendLine("Officer ID,Officer Name,Badge,Station Code,Type,Date Time,IB Page,IB Paragraph,Duty Nature,Vehicle Number,Duration Minutes,Remarks")
        duties.sortedByDescending { it.timestamp }.forEach { d ->
            val u = userMap[d.officerId]
            sb.appendLine(
                listOf(
                    csvCell(d.officerId),
                    csvCell(u?.displayName ?: "-"),
                    csvCell(u?.badgeNumber ?: "-"),
                    csvCell(d.oicStationCode.ifBlank { u?.oicStationCode ?: "" }),
                    csvCell(d.type),
                    csvCell(fmtTime(d.timestamp)),
                    csvCell(d.ibPage),
                    csvCell(d.ibParagraph),
                    csvCell(d.dutyNature),
                    csvCell(d.vehicleNumber),
                    csvCell(d.dutyDurationMinutes),
                    csvCell(d.remarks)
                ).joinToString(",")
            )
        }
        return saveAndCache(
            context = context,
            fileName = "Master_Duty_Records_${timestampSlug()}.csv",
            mimeType = "text/csv",
            bytes = utf8CsvBytes(sb)
        )
    }

    fun exportMessRecordsCsv(
        context: Context,
        mess: List<MessRecord>,
        userMap: Map<String, AppUser>
    ): ExportDownloadResult {
        val sb = StringBuilder()
        sb.appendLine("Officer ID,Officer Name,Badge,Station Code,Date,Meal Type,Taken,Price LKR,Notes,Timestamp")
        mess.sortedByDescending { it.timestamp }.forEach { m ->
            val u = userMap[m.officerId]
            sb.appendLine(
                listOf(
                    csvCell(m.officerId),
                    csvCell(u?.displayName ?: "-"),
                    csvCell(u?.badgeNumber ?: "-"),
                    csvCell(m.oicStationCode.ifBlank { u?.oicStationCode ?: "" }),
                    csvCell(m.date),
                    csvCell(m.mealType),
                    csvCell(m.isTaken),
                    csvCell(m.price),
                    csvCell(m.mealNotes),
                    csvCell(fmtTime(m.timestamp))
                ).joinToString(",")
            )
        }
        return saveAndCache(
            context = context,
            fileName = "Master_Mess_Records_${timestampSlug()}.csv",
            mimeType = "text/csv",
            bytes = utf8CsvBytes(sb)
        )
    }

    fun exportRunningChartsCsv(
        context: Context,
        charts: List<RunningChartRecord>,
        userMap: Map<String, AppUser>
    ): ExportDownloadResult {
        val sb = StringBuilder()
        sb.appendLine("Officer ID,Officer Name,Station Code,Date,Vehicle Number,Start Meter,End Meter,Distance Km,Km Per Liter,Start Fuel,Added Fuel,Consumed Fuel,Remaining Fuel,Notes,Timestamp")
        charts.sortedByDescending { it.timestamp }.forEach { r ->
            val u = userMap[r.officerId]
            sb.appendLine(
                listOf(
                    csvCell(r.officerId),
                    csvCell(u?.displayName ?: "-"),
                    csvCell(r.oicStationCode.ifBlank { u?.oicStationCode ?: "" }),
                    csvCell(r.date),
                    csvCell(r.vehicleNumber),
                    csvCell(r.startMeter),
                    csvCell(r.endMeter),
                    csvCell(r.distanceKm),
                    csvCell(r.kmPerLiter),
                    csvCell(r.startFuel),
                    csvCell(r.addedFuel),
                    csvCell(r.consumedFuel),
                    csvCell(r.remainingFuel),
                    csvCell(r.notes),
                    csvCell(fmtTime(r.timestamp))
                ).joinToString(",")
            )
        }
        return saveAndCache(
            context = context,
            fileName = "Master_Running_Charts_${timestampSlug()}.csv",
            mimeType = "text/csv",
            bytes = utf8CsvBytes(sb)
        )
    }

    fun exportAssignmentsAndBulletinsCsv(
        context: Context,
        assignments: List<DutyAssignment>,
        bulletins: List<StationBulletin>,
        notices: List<AppNotification>
    ): ExportDownloadResult {
        val sb = StringBuilder()
        sb.appendLine("Record Type,ID,Station Code,Title/Nature,Details/Remarks,Officer/Sender,Priority/Shift,Status,Date/Time")
        assignments.forEach { a ->
            sb.appendLine(
                listOf(
                    csvCell("DUTY_ASSIGNMENT"),
                    csvCell(a.id),
                    csvCell(a.oicStationCode),
                    csvCell(a.dutyNature),
                    csvCell(a.remarks),
                    csvCell("${a.officerName} (${a.officerBadge})"),
                    csvCell(a.shift),
                    csvCell(a.status),
                    csvCell(a.dateKey)
                ).joinToString(",")
            )
        }
        bulletins.forEach { b ->
            sb.appendLine(
                listOf(
                    csvCell("BULLETIN_${b.category}"),
                    csvCell(b.id),
                    csvCell(b.oicStationCode),
                    csvCell("${b.title} [${b.referenceNumber}]"),
                    csvCell(b.description),
                    csvCell("${b.senderName} (${b.senderRole})"),
                    csvCell(b.priority),
                    csvCell(b.warrantStatus),
                    csvCell(fmtTime(b.effectiveTimestampMs()))
                ).joinToString(",")
            )
        }
        notices.forEach { n ->
            sb.appendLine(
                listOf(
                    csvCell("NOTICE_${n.targetType}"),
                    csvCell(n.id),
                    csvCell(n.targetStationCode),
                    csvCell(n.title),
                    csvCell(n.message),
                    csvCell("${n.senderName} (${n.senderRole})"),
                    csvCell(n.priority),
                    csvCell(n.targetUid),
                    csvCell(fmtTime(n.createdAtMs))
                ).joinToString(",")
            )
        }
        return saveAndCache(
            context = context,
            fileName = "Master_Notices_Bulletins_Assignments_${timestampSlug()}.csv",
            mimeType = "text/csv",
            bytes = utf8CsvBytes(sb)
        )
    }

    fun exportChatsSosAndGpsCsv(
        context: Context,
        chats: List<StationChatMessage>,
        alerts: List<EmergencyAlert>,
        locations: List<LocationHistoryPoint>
    ): ExportDownloadResult {
        val sb = StringBuilder()
        sb.appendLine("Stream,ID,Station Code,Sender/Officer,Role,Message/Coordinates,Status/Type,Date/Time")
        alerts.forEach { a ->
            sb.appendLine(
                listOf(
                    csvCell("EMERGENCY_SOS"),
                    csvCell(a.id),
                    csvCell(a.oicStationCode),
                    csvCell("${a.senderName} (${a.senderBadge})"),
                    csvCell(a.senderRole),
                    csvCell("${a.message} | Lat=${a.lat}, Lng=${a.lng}"),
                    csvCell(a.status),
                    csvCell(fmtTime(a.createdAtMs))
                ).joinToString(",")
            )
        }
        chats.forEach { c ->
            sb.appendLine(
                listOf(
                    csvCell("STATION_CHAT"),
                    csvCell(c.id),
                    csvCell(c.oicStationCode),
                    csvCell("${c.senderName} (${c.senderBadge})"),
                    csvCell(c.senderRole),
                    csvCell("${c.message} ${if (c.attachmentName.isNotBlank()) "[File: ${c.attachmentName}]" else ""}".trim()),
                    csvCell(c.messageType),
                    csvCell(fmtTime(c.effectiveTimestampMs()))
                ).joinToString(",")
            )
        }
        locations.forEach { p ->
            sb.appendLine(
                listOf(
                    csvCell("GPS_BREADCRUMB"),
                    csvCell(p.id),
                    csvCell(p.oicStationCode),
                    csvCell("${p.officerName} (${p.officerId})"),
                    csvCell(p.dutyType),
                    csvCell("Lat=${p.lat}, Lng=${p.lng}, Acc=${p.accuracy}m"),
                    csvCell(p.dateKey),
                    csvCell(fmtTime(p.timestamp))
                ).joinToString(",")
            )
        }
        return saveAndCache(
            context = context,
            fileName = "Master_Chats_SOS_GPS_${timestampSlug()}.csv",
            mimeType = "text/csv",
            bytes = utf8CsvBytes(sb)
        )
    }

    fun exportFullBackupJson(
        context: Context,
        users: List<AppUser>,
        stationVehicles: Map<String, List<String>>,
        duties: List<DutyRecord>,
        mess: List<MessRecord>,
        charts: List<RunningChartRecord>,
        assignments: List<DutyAssignment>,
        notices: List<AppNotification>,
        bulletins: List<StationBulletin>,
        chats: List<StationChatMessage>,
        alerts: List<EmergencyAlert>,
        locations: List<LocationHistoryPoint>
    ): ExportDownloadResult {
        val root = JSONObject()
        root.put("exportedAt", fmtTime(System.currentTimeMillis()))
        root.put("app", "All In One Police - Master Backup")

        root.put("users", JSONArray().apply {
            users.forEach { u ->
                put(JSONObject().apply {
                    put("uid", u.uid)
                    put("displayName", u.displayName)
                    put("role", u.role)
                    put("status", u.status)
                    put("oicStationCode", u.oicStationCode ?: "")
                    put("stationName", u.stationName)
                    put("rank", u.rank)
                    put("badgeNumber", u.badgeNumber)
                    put("phoneNumber", u.phoneNumber)
                    put("email", u.email)
                    put("address", u.address)
                    put("isOnDuty", u.isOnDuty)
                    put("hiddenFromStationLists", u.hiddenFromStationLists)
                    put("hiddenOnMap", u.hiddenOnMap)
                    put("pauseLocationLogging", u.pauseLocationLogging)
                    put("hideDutyStatus", u.hideDutyStatus)
                })
            }
        })

        root.put("stationVehicles", JSONObject().apply {
            stationVehicles.forEach { (station, list) ->
                put(station, JSONArray(list))
            }
        })

        root.put("dutyRecords", JSONArray().apply {
            duties.forEach { d ->
                put(JSONObject().apply {
                    put("officerId", d.officerId)
                    put("oicStationCode", d.oicStationCode)
                    put("type", d.type)
                    put("timestamp", d.timestamp)
                    put("ibPage", d.ibPage)
                    put("ibParagraph", d.ibParagraph)
                    put("dutyNature", d.dutyNature)
                    put("vehicleNumber", d.vehicleNumber)
                    put("dutyDurationMinutes", d.dutyDurationMinutes)
                    put("remarks", d.remarks)
                })
            }
        })

        root.put("messRecords", JSONArray().apply {
            mess.forEach { m ->
                put(JSONObject().apply {
                    put("officerId", m.officerId)
                    put("oicStationCode", m.oicStationCode)
                    put("date", m.date)
                    put("mealType", m.mealType)
                    put("isTaken", m.isTaken)
                    put("price", m.price)
                    put("mealNotes", m.mealNotes)
                })
            }
        })

        root.put("runningCharts", JSONArray().apply {
            charts.forEach { r ->
                put(JSONObject().apply {
                    put("officerId", r.officerId)
                    put("oicStationCode", r.oicStationCode)
                    put("date", r.date)
                    put("vehicleNumber", r.vehicleNumber)
                    put("startMeter", r.startMeter)
                    put("endMeter", r.endMeter)
                    put("distanceKm", r.distanceKm)
                    put("consumedFuel", r.consumedFuel)
                    put("remainingFuel", r.remainingFuel)
                    put("notes", r.notes)
                })
            }
        })

        root.put("dutyAssignments", JSONArray().apply {
            assignments.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("officerId", a.officerId)
                    put("officerName", a.officerName)
                    put("oicStationCode", a.oicStationCode)
                    put("dateKey", a.dateKey)
                    put("dutyNature", a.dutyNature)
                    put("shift", a.shift)
                    put("status", a.status)
                })
            }
        })

        root.put("notifications", JSONArray().apply {
            notices.forEach { n ->
                put(JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("message", n.message)
                    put("senderName", n.senderName)
                    put("targetType", n.targetType)
                    put("targetStationCode", n.targetStationCode)
                    put("priority", n.priority)
                })
            }
        })

        root.put("stationBulletins", JSONArray().apply {
            bulletins.forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id)
                    put("oicStationCode", b.oicStationCode)
                    put("category", b.category)
                    put("title", b.title)
                    put("referenceNumber", b.referenceNumber)
                    put("warrantStatus", b.warrantStatus)
                    put("senderName", b.senderName)
                })
            }
        })

        root.put("stationChats", JSONArray().apply {
            chats.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("oicStationCode", c.oicStationCode)
                    put("senderName", c.senderName)
                    put("message", c.message)
                    put("messageType", c.messageType)
                    put("createdAtMs", c.effectiveTimestampMs())
                })
            }
        })

        root.put("emergencyAlerts", JSONArray().apply {
            alerts.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("oicStationCode", a.oicStationCode)
                    put("senderName", a.senderName)
                    put("message", a.message)
                    put("lat", a.lat)
                    put("lng", a.lng)
                    put("status", a.status)
                })
            }
        })

        root.put("locationHistoryCount", locations.size)

        return saveAndCache(
            context = context,
            fileName = "Master_Full_Backup_${timestampSlug()}.json",
            mimeType = "application/json",
            bytes = root.toString(2).toByteArray(Charsets.UTF_8)
        )
    }

    fun exportUserDossierPdf(
        context: Context,
        user: AppUser,
        duties: List<DutyRecord>,
        mess: List<MessRecord>,
        charts: List<RunningChartRecord>,
        assignments: List<DutyAssignment>
    ): ExportDownloadResult {
        val pdf = PdfDocument()
        val pageW = 595
        val pageH = 842
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas
        val paint = Paint().apply { isAntiAlias = true }
        var y = 40f

        fun nextPageIfNeeded(req: Float) {
            if (y + req > pageH - 45f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                y = 40f
            }
        }

        // Header
        paint.color = Color.parseColor("#0B1933")
        canvas.drawRoundRect(24f, 24f, pageW - 24f, 102f, 10f, 10f, paint)
        paint.color = Color.parseColor("#FACC15")
        paint.textSize = 15f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("SRI LANKA POLICE - MASTER USER DOSSIER", 38f, 52f, paint)
        paint.color = Color.WHITE
        paint.textSize = 11f
        canvas.drawText("${user.displayName}  |  Role: ${user.role}  |  Status: ${user.status}", 38f, 72f, paint)
        paint.color = Color.parseColor("#CBD5E1")
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("Station: ${user.oicStationCode ?: "-"} (${user.stationName.ifBlank { "-" }})  |  Badge: ${user.badgeNumber.ifBlank { "-" }}  |  Phone: ${user.phoneNumber.ifBlank { "-" }}", 38f, 90f, paint)

        y = 124f

        fun drawSectionTitle(title: String) {
            nextPageIfNeeded(35f)
            paint.color = Color.parseColor("#1E3A8A")
            paint.textSize = 12.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(title, 28f, y, paint)
            canvas.drawLine(28f, y + 4f, pageW - 28f, y + 4f, paint)
            y += 20f
        }

        drawSectionTitle("1. PROFILE & ACCESS DETAILS")
        val lines = listOf(
            "UID: ${user.uid}",
            "Email: ${user.email.ifBlank { "-" }}   |   Rank: ${user.rank.ifBlank { "-" }}",
            "Address: ${user.address.ifBlank { "-" }}",
            "On Duty: ${user.isOnDuty}   |   Stealth Flags -> MapHidden:${user.hiddenOnMap}, ListHidden:${user.hiddenFromStationLists}, PauseGPS:${user.pauseLocationLogging}"
        )
        paint.color = Color.parseColor("#0F172A")
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        lines.forEach {
            nextPageIfNeeded(16f)
            canvas.drawText(it.take(96), 30f, y, paint)
            y += 15f
        }
        y += 8f

        drawSectionTitle("2. DUTY RECORDS (${duties.size})")
        if (duties.isEmpty()) {
            canvas.drawText("No duty records found.", 30f, y, paint); y += 16f
        } else {
            duties.sortedByDescending { it.timestamp }.take(40).forEach { d ->
                nextPageIfNeeded(16f)
                val line = "${fmtTime(d.timestamp)} | ${d.type} | IB:${d.ibPage}/${d.ibParagraph} | Veh:${d.vehicleNumber.ifBlank { "-" }} | ${d.dutyNature}"
                canvas.drawText(line.take(96), 30f, y, paint)
                y += 14f
            }
        }
        y += 8f

        drawSectionTitle("3. MESS RECORDS (${mess.size})")
        val takenMess = mess.filter { it.isTaken }
        canvas.drawText("Taken Meals: ${takenMess.size} | Total LKR: ${"%.2f".format(takenMess.sumOf { it.price })}", 30f, y, paint)
        y += 16f
        mess.sortedByDescending { it.timestamp }.take(25).forEach { m ->
            nextPageIfNeeded(15f)
            canvas.drawText("${m.date} | ${m.mealType} | Taken=${m.isTaken} | LKR ${m.price} | ${m.mealNotes}".take(96), 30f, y, paint)
            y += 14f
        }
        y += 8f

        drawSectionTitle("4. RUNNING CHARTS (${charts.size}) & ASSIGNMENTS (${assignments.size})")
        charts.sortedByDescending { it.timestamp }.take(20).forEach { c ->
            nextPageIfNeeded(15f)
            canvas.drawText("${c.date} | ${c.vehicleNumber} | ${c.startMeter}->${c.endMeter} (${c.distanceKm} km) | Fuel Rem: ${c.remainingFuel}L".take(96), 30f, y, paint)
            y += 14f
        }
        assignments.take(15).forEach { a ->
            nextPageIfNeeded(15f)
            canvas.drawText("Assigned: ${a.dateKey} | ${a.dutyNature} | ${a.shift} | ${a.status}".take(96), 30f, y, paint)
            y += 14f
        }

        pdf.finishPage(page)
        val out = ByteArrayOutputStream()
        pdf.writeTo(out)
        pdf.close()

        val safeName = user.displayName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24).ifBlank { "Officer" }
        return saveAndCache(
            context = context,
            fileName = "Dossier_${safeName}_${timestampSlug()}.pdf",
            mimeType = "application/pdf",
            bytes = out.toByteArray()
        )
    }

    fun exportGlobalSummaryPdf(
        context: Context,
        users: List<AppUser>,
        duties: List<DutyRecord>,
        mess: List<MessRecord>,
        charts: List<RunningChartRecord>,
        stationVehicles: Map<String, List<String>>,
        alerts: List<EmergencyAlert>,
        bulletins: List<StationBulletin>
    ): ExportDownloadResult {
        val pdf = PdfDocument()
        val pageW = 595
        val pageH = 842
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas
        val paint = Paint().apply { isAntiAlias = true }
        var y = 40f

        fun nextPageIfNeeded(req: Float) {
            if (y + req > pageH - 45f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                y = 40f
            }
        }

        paint.color = Color.parseColor("#0B1933")
        canvas.drawRoundRect(24f, 24f, pageW - 24f, 96f, 10f, 10f, paint)
        paint.color = Color.parseColor("#FACC15")
        paint.textSize = 15f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("ALL IN ONE POLICE - GLOBAL MASTER REPORT", 38f, 52f, paint)
        paint.color = Color.WHITE
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("Generated: ${fmtTime(System.currentTimeMillis())} | Users: ${users.size} | Stations: ${users.mapNotNull { it.oicStationCode }.filter { it.isNotBlank() }.distinct().size}", 38f, 74f, paint)
        y = 118f

        paint.color = Color.parseColor("#1E3A8A")
        paint.textSize = 12f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("SYSTEM COUNTS SUMMARY", 28f, y, paint); y += 18f
        paint.color = Color.parseColor("#0F172A")
        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        val summaryLines = listOf(
            "OICs: ${users.count { it.role == "OIC" }} | Admin Branch: ${users.count { it.role == "ADMIN_BRANCH" }} | Officers: ${users.count { it.role == "OFFICER" }}",
            "Approved: ${users.count { it.status == "APPROVED" }} | Pending: ${users.count { it.status == "PENDING" }} | Currently On Duty: ${users.count { it.isOnDuty }}",
            "Duty Logs: ${duties.size} | Mess Logs: ${mess.size} | Running Charts: ${charts.size} | Station Vehicles: ${stationVehicles.values.sumOf { it.size }}",
            "Bulletins/Warrants: ${bulletins.size} | Emergency SOS: ${alerts.size} (Active: ${alerts.count { it.status == "ACTIVE" }})"
        )
        summaryLines.forEach {
            canvas.drawText(it, 30f, y, paint); y += 15f
        }
        y += 10f

        paint.color = Color.parseColor("#1E3A8A")
        paint.textSize = 12f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("REGISTERED USERS DIRECTORY (${users.size})", 28f, y, paint); y += 18f
        paint.color = Color.parseColor("#0F172A")
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        users.sortedWith(compareBy({ it.oicStationCode ?: "" }, { it.role }, { it.displayName })).forEach { u ->
            nextPageIfNeeded(15f)
            val line = "[${u.role}] ${u.displayName} | ${u.oicStationCode ?: "-"} | ${u.status} | Badge:${u.badgeNumber.ifBlank { "-" }} | ${u.phoneNumber.ifBlank { "-" }}"
            canvas.drawText(line.take(98), 28f, y, paint)
            y += 14f
        }

        pdf.finishPage(page)
        val out = ByteArrayOutputStream()
        pdf.writeTo(out)
        pdf.close()

        return saveAndCache(
            context = context,
            fileName = "Master_Global_Report_${timestampSlug()}.pdf",
            mimeType = "application/pdf",
            bytes = out.toByteArray()
        )
    }
}
