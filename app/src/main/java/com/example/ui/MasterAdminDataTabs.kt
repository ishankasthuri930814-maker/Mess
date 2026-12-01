package com.example.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.*
import com.example.ui.theme.*
import com.example.util.DateTimeUtils
import com.example.util.ExportDownloadResult
import com.example.util.MasterExportHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterStationsVehiclesTab(
    users: List<AppUser>,
    stationVehicles: Map<String, List<String>>,
    dutiesCountByStation: Map<String, Int>,
    selectedStationFilter: String,
    onSaveStationVehicles: (stationCode: String, vehicles: List<String>) -> Unit
) {
    var targetStationInput by remember { mutableStateOf(selectedStationFilter.takeIf { it != "ALL" }.orEmpty()) }
    var newVehicleInput by remember { mutableStateOf("") }

    val allStationCodes = remember(users, stationVehicles) {
        (users.mapNotNull { it.oicStationCode?.trim()?.uppercase() } + stationVehicles.keys.map { it.trim().uppercase() })
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
            .let { list ->
                if (selectedStationFilter == "ALL") list else list.filter { it.equals(selectedStationFilter, ignoreCase = true) }
            }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "master_add_vehicle_card") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.2.dp, MasterGoldBorder.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ඕනෑම පොලිස් ස්ථානයකට වාහනයක් එක් කරන්න",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = PoliceThemeColors.goldText
                    )
                    OutlinedTextField(
                        value = targetStationInput,
                        onValueChange = { targetStationInput = it.uppercase() },
                        label = { Text("OIC Station Code (උදා: OIC-CMB-102)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("master_vehicle_station_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newVehicleInput,
                            onValueChange = { newVehicleInput = it.uppercase() },
                            label = { Text("වාහන අංකය (WP-CAB-1234)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("master_vehicle_number_input")
                        )
                        Button(
                            onClick = {
                                val st = targetStationInput.trim().uppercase()
                                val veh = newVehicleInput.trim().uppercase()
                                if (st.isNotBlank() && veh.isNotBlank()) {
                                    val existing = stationVehicles[st].orEmpty()
                                    val updated = (existing + veh).distinct()
                                    onSaveStationVehicles(st, updated)
                                    newVehicleInput = ""
                                }
                            },
                            enabled = targetStationInput.isNotBlank() && newVehicleInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BadgeGoldBright,
                                contentColor = PoliceNavyDark
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("master_add_vehicle_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("එකතු", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        if (allStationCodes.isEmpty()) {
            item {
                MasterEmptyStateCard("ලියාපදිංචි පොලිස් ස්ථාන කිසිවක් හමු නොවීය.")
            }
        } else {
            items(allStationCodes, key = { "st_$it" }) { stationCode ->
                val stUsers = users.filter { it.oicStationCode.equals(stationCode, ignoreCase = true) }
                val oicUser = stUsers.firstOrNull { it.role == "OIC" }
                val vehicles = stationVehicles[stationCode].orEmpty()
                val dutiesCount = dutiesCountByStation[stationCode] ?: 0

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$stationCode • ${oicUser?.stationName?.ifBlank { "Police Station" } ?: "Station"}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.5.sp,
                                    color = PoliceThemeColors.navyText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "OIC: ${oicUser?.displayName ?: "නොමැත"} • නිලධාරීන් ${stUsers.size} • රාජකාරි සටහන් $dutiesCount",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { targetStationInput = stationCode }) {
                                Text("තෝරන්න", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (vehicles.isEmpty()) {
                            Text(
                                text = "වාහන ඇතුළත් කර නොමැත",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                vehicles.forEach { veh ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = PoliceThemeColors.greenText, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(veh, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            IconButton(
                                                onClick = {
                                                    onSaveStationVehicles(stationCode, vehicles.filterNot { it == veh })
                                                },
                                                modifier = Modifier.size(22.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Remove vehicle",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterAllDataTab(
    usersByUid: Map<String, AppUser>,
    duties: List<PoliceRepository.MasterDoc<DutyRecord>>,
    mess: List<PoliceRepository.MasterDoc<MessRecord>>,
    charts: List<PoliceRepository.MasterDoc<RunningChartRecord>>,
    assignments: List<DutyAssignment>,
    bulletins: List<StationBulletin>,
    notices: List<AppNotification>,
    chats: List<StationChatMessage>,
    alerts: List<EmergencyAlert>,
    locations: List<LocationHistoryPoint>,
    onDeleteDoc: (collection: String, docId: String, label: String) -> Unit,
    onDeleteBulletin: (StationBulletin) -> Unit,
    onToggleWarrant: (bulletinId: String, newStatus: String) -> Unit,
    onResolveSos: (alertId: String) -> Unit
) {
    val streams = listOf(
        "DUTIES" to "රාජකාරි (${duties.size})",
        "MESS" to "මෙස් (${mess.size})",
        "CHARTS" to "ගමන් සටහන් (${charts.size})",
        "ASSIGNMENTS" to "පැවරීම් (${assignments.size})",
        "BULLETINS" to "වරෙන්තු/පුවරු (${bulletins.size})",
        "NOTICES" to "දැනුම්දීම් (${notices.size})",
        "CHATS" to "සංවාද (${chats.size})",
        "SOS" to "SOS (${alerts.size})",
        "GPS" to "GPS (${locations.size})"
    )
    var selectedStream by remember { mutableStateOf("DUTIES") }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(streams) { (key, label) ->
                FilterChip(
                    selected = selectedStream == key,
                    onClick = { selectedStream = key },
                    label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (selectedStream) {
                "DUTIES" -> {
                    if (duties.isEmpty()) item { MasterEmptyStateCard("රාජකාරි සටහන් නොමැත") }
                    items(duties.take(150), key = { it.docId }) { item ->
                        val d = item.data
                        val u = usersByUid[d.officerId]
                        MasterDataItemCard(
                            title = "${u?.displayName ?: d.officerId} • ${d.type}",
                            subtitle = "${d.dutyNature.ifBlank { "-" }} | IB: ${d.ibPage}/${d.ibParagraph} | වාහනය: ${d.vehicleNumber.ifBlank { "-" }}",
                            meta = "${d.oicStationCode} • ${DateTimeUtils.formatFullDateTime(d.timestamp)}",
                            onDelete = { onDeleteDoc("duty_records", item.docId, "රාජකාරි සටහන") }
                        )
                    }
                }
                "MESS" -> {
                    if (mess.isEmpty()) item { MasterEmptyStateCard("මෙස් ආහාර සටහන් නොමැත") }
                    items(mess.take(150), key = { it.docId }) { item ->
                        val m = item.data
                        val u = usersByUid[m.officerId]
                        MasterDataItemCard(
                            title = "${u?.displayName ?: m.officerId} • ${m.date} (${m.mealType})",
                            subtitle = "ලබාගත්තා: ${if (m.isTaken) "ඔව්" else "නැත"} | මිල: LKR ${m.price} | ${m.mealNotes}",
                            meta = m.oicStationCode,
                            onDelete = { onDeleteDoc("mess_records", item.docId, "මෙස් සටහන") }
                        )
                    }
                }
                "CHARTS" -> {
                    if (charts.isEmpty()) item { MasterEmptyStateCard("ධාවන සටහන් නොමැත") }
                    items(charts.take(150), key = { it.docId }) { item ->
                        val c = item.data
                        val u = usersByUid[c.officerId]
                        MasterDataItemCard(
                            title = "${c.vehicleNumber} • ${u?.displayName ?: c.officerId}",
                            subtitle = "මීටරය: ${c.startMeter} → ${c.endMeter} (${c.distanceKm} km) | ඉතිරි ඉන්ධන: ${c.remainingFuel} L",
                            meta = "${c.date} • ${c.oicStationCode}",
                            onDelete = { onDeleteDoc("running_chart_records", item.docId, "ධාවන සටහන") }
                        )
                    }
                }
                "ASSIGNMENTS" -> {
                    if (assignments.isEmpty()) item { MasterEmptyStateCard("පැවරීම් නොමැත") }
                    items(assignments.take(150), key = { it.id }) { a ->
                        MasterDataItemCard(
                            title = "${a.officerName} • ${a.dutyNature}",
                            subtitle = "මුරය: ${a.shift} | තත්ත්වය: ${a.status} | ${a.remarks}",
                            meta = "${a.dateKey} • ${a.oicStationCode}",
                            onDelete = { onDeleteDoc("duty_assignments", a.id, "රාජකාරි පැවරීම") }
                        )
                    }
                }
                "BULLETINS" -> {
                    if (bulletins.isEmpty()) item { MasterEmptyStateCard("වරෙන්තු හෝ දැන්වීම් නොමැත") }
                    items(bulletins.take(120), key = { it.id }) { b ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${b.category}: ${b.title}", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                Text(b.description.ifBlank { "-" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AssistChip(
                                        onClick = {
                                            val next = if (b.warrantStatus == "EXECUTED") "ACTIVE" else "EXECUTED"
                                            onToggleWarrant(b.id, next)
                                        },
                                        label = { Text("තත්ත්වය: ${b.warrantStatus}", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                    )
                                    TextButton(
                                        onClick = { onDeleteBulletin(b) },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("මකන්න", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
                "NOTICES" -> {
                    if (notices.isEmpty()) item { MasterEmptyStateCard("දැනුම්දීම් නොමැත") }
                    items(notices.take(150), key = { it.id }) { n ->
                        MasterDataItemCard(
                            title = "[${n.priority}] ${n.title}",
                            subtitle = "${n.message}\nයැවූ: ${n.senderName} (${n.targetType}: ${n.targetStationCode.ifBlank { n.targetUid }})",
                            meta = DateTimeUtils.formatFullDateTime(n.createdAt?.toDate()?.time ?: n.createdAtMs),
                            onDelete = { onDeleteDoc("notifications", n.id, "දැනුම්දීම") }
                        )
                    }
                }
                "CHATS" -> {
                    if (chats.isEmpty()) item { MasterEmptyStateCard("සංවාද පණිවුඩ නොමැත") }
                    items(chats.take(150), key = { it.id }) { c ->
                        MasterDataItemCard(
                            title = "${c.senderName} (${c.oicStationCode})",
                            subtitle = c.message.ifBlank { "[Attachment: ${c.attachmentName}]" },
                            meta = DateTimeUtils.formatFullDateTime(c.effectiveTimestampMs()),
                            onDelete = { onDeleteDoc("station_chats", c.id, "පණිවුඩය") }
                        )
                    }
                }
                "SOS" -> {
                    if (alerts.isEmpty()) item { MasterEmptyStateCard("හදිසි SOS ඇඟවීම් නොමැත") }
                    items(alerts.take(120), key = { it.id }) { a ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (a.status == "ACTIVE") MasterCrimson.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, if (a.status == "ACTIVE") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("🚨 ${a.senderName} (${a.oicStationCode}) • ${a.status}", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                Text(a.message.ifBlank { "Emergency SOS" }, fontSize = 12.sp)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (a.status == "ACTIVE") {
                                        Button(
                                            onClick = { onResolveSos(a.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = DutyActiveGreen),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("විසඳන්න (Resolve)", fontSize = 11.5.sp, color = Color.White, maxLines = 1, softWrap = false)
                                        }
                                    }
                                    TextButton(
                                        onClick = { onDeleteDoc("emergency_alerts", a.id, "SOS ඇඟවීම") },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Text("මකන්න", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
                "GPS" -> {
                    if (locations.isEmpty()) item { MasterEmptyStateCard("GPS ගමන් මග සටහන් නොමැත") }
                    items(locations.take(150), key = { it.id }) { p ->
                        MasterDataItemCard(
                            title = "${p.officerName} • ${p.oicStationCode}",
                            subtitle = "Lat: ${"%.5f".format(p.lat)}, Lng: ${"%.5f".format(p.lng)} • ${p.dutyType}",
                            meta = "${p.dateKey} • ${DateTimeUtils.formatTime(p.timestamp)}",
                            onDelete = { onDeleteDoc("location_history", p.id, "GPS ලක්ෂ්‍යය") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MasterDataItemCard(
    title: String,
    subtitle: String,
    meta: String,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(meta, fontSize = 10.5.sp, color = PoliceThemeColors.goldText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterCommandControlsTab(
    users: List<AppUser>,
    pendingCount: Int,
    activeSosCount: Int,
    onSendMasterNotice: (title: String, message: String, targetType: String, stationCode: String, targetUid: String, urgent: Boolean, onDone: () -> Unit) -> Unit,
    onApproveAllPending: () -> Unit,
    onResolveAllSos: () -> Unit
) {
    var noticeTitle by remember { mutableStateOf("") }
    var noticeMessage by remember { mutableStateOf("") }
    var targetType by remember { mutableStateOf("ALL") }
    var targetStation by remember { mutableStateOf("") }
    var targetUid by remember { mutableStateOf("") }
    var isUrgent by remember { mutableStateOf(false) }

    val distinctStations = remember(users) {
        users.mapNotNull { it.oicStationCode?.trim()?.uppercase() }.filter { it.isNotBlank() }.distinct().sorted()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, MasterGoldBorder.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("විධායක ක්ෂණික පාලන (Bulk Commands)", fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, color = PoliceThemeColors.goldText)
                Button(
                    onClick = onApproveAllPending,
                    enabled = pendingCount > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = DutyActiveGreen, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("master_approve_all_btn")
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("සියලු Pending ගිණුම් අනුමත කරන්න ($pendingCount)", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onResolveAllSos,
                    enabled = activeSosCount > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = MasterCrimson, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("master_resolve_all_sos_btn")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("සියලු සක්‍රීය SOS ඇඟවීම් විසඳන්න ($activeSosCount)", fontWeight = FontWeight.Bold)
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ප්‍රධාන පාලක විශේෂ දැනුම්දීමක් යවන්න", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = targetType == "ALL", onClick = { targetType = "ALL" }, label = { Text("සියලු ස්ථාන/නිලධාරීන්", maxLines = 1, softWrap = false) })
                    FilterChip(selected = targetType == "STATION", onClick = { targetType = "STATION" }, label = { Text("එක් ස්ථානයකට", maxLines = 1, softWrap = false) })
                    FilterChip(selected = targetType == "USER", onClick = { targetType = "USER" }, label = { Text("එක් පුද්ගලයෙකුට", maxLines = 1, softWrap = false) })
                }

                AnimatedVisibility(visible = targetType == "STATION") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = targetStation,
                            onValueChange = { targetStation = it.uppercase() },
                            label = { Text("OIC Station Code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (distinctStations.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(distinctStations) { st ->
                                    AssistChip(onClick = { targetStation = st }, label = { Text(st, fontSize = 11.sp) })
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = targetType == "USER") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = targetUid,
                            onValueChange = { targetUid = it },
                            label = { Text("පරිශීලක UID (පහතින් තෝරන්න)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(users.take(40)) { u ->
                                AssistChip(
                                    onClick = { targetUid = u.uid },
                                    label = { Text("${u.displayName} (${u.role})", fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = noticeTitle,
                    onValueChange = { noticeTitle = it },
                    label = { Text("දැනුම්දීමේ මාතෘකාව") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("master_notice_title_input")
                )
                OutlinedTextField(
                    value = noticeMessage,
                    onValueChange = { noticeMessage = it },
                    label = { Text("පණිවුඩය") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("master_notice_msg_input")
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("හදිසි ප්‍රමුඛතාවය (URGENT)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Switch(checked = isUrgent, onCheckedChange = { isUrgent = it })
                }

                Button(
                    onClick = {
                        onSendMasterNotice(noticeTitle, noticeMessage, targetType, targetStation, targetUid, isUrgent) {
                            noticeTitle = ""
                            noticeMessage = ""
                        }
                    },
                    enabled = noticeTitle.isNotBlank() && noticeMessage.isNotBlank() &&
                        (targetType == "ALL" || (targetType == "STATION" && targetStation.isNotBlank()) || (targetType == "USER" && targetUid.isNotBlank())),
                    colors = ButtonDefaults.buttonColors(containerColor = BadgeGoldBright, contentColor = PoliceNavyDark),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("master_send_notice_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("දැනුම්දීම යවන්න (Broadcast)", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
fun MasterDownloadsTab(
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
    locations: List<LocationHistoryPoint>,
    onExported: (ExportDownloadResult) -> Unit
) {
    val userMap = remember(users) { users.associateBy { it.uid } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = BadgeGoldBright.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, MasterGoldBorder.copy(alpha = 0.6f))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.DownloadForOffline, contentDescription = null, tint = PoliceThemeColors.goldText, modifier = Modifier.size(26.dp))
                    Column {
                        Text("බාගත කිරීමේ මධ්‍යස්ථානය (Download Center)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Text("සියලු ගොනු දුරකථනයේ Downloads/AllInOnePolice තුළ සුරැකී විවෘත කළ හැකිය.", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item {
            MasterDownloadActionCard(
                title = "1. සම්පූර්ණ ගෝලීය වාර්තාව (Global PDF)",
                subtitle = "සියලු OIC, Admin, නිලධාරීන් සහ සංඛ්‍යාලේඛන (${users.size} Users)",
                icon = Icons.Default.PictureAsPdf,
                accentColor = MasterCrimson,
                buttonLabel = "PDF බාගන්න",
                testTag = "master_dl_global_pdf_btn"
            ) {
                onExported(MasterExportHelper.exportGlobalSummaryPdf(context, users, duties, mess, charts, stationVehicles, alerts, bulletins))
            }
        }

        item {
            MasterDownloadActionCard(
                title = "2. සියලු පරිශීලක විස්තර (Users CSV)",
                subtitle = "OIC / Admin Branch / Officers සියලු දත්ත (${users.size})",
                icon = Icons.Default.People,
                accentColor = PoliceThemeColors.indigoAccent,
                buttonLabel = "CSV බාගන්න",
                testTag = "master_dl_users_csv_btn"
            ) {
                onExported(MasterExportHelper.exportUsersCsv(context, users))
            }
        }

        item {
            MasterDownloadActionCard(
                title = "3. රාජකාරි වාර්තා (Duty Records CSV)",
                subtitle = "සියලු නිලධාරීන්ගේ IB පිටු, වාහන සහ කාලයන් (${duties.size})",
                icon = Icons.Default.MenuBook,
                accentColor = PoliceThemeColors.greenText,
                buttonLabel = "CSV බාගන්න"
            ) {
                onExported(MasterExportHelper.exportDutyRecordsCsv(context, duties, userMap))
            }
        }

        item {
            MasterDownloadActionCard(
                title = "4. මෙස් ආහාර වාර්තා (Mess CSV)",
                subtitle = "සියලු මෙස් ආහාර සහ වියදම් සටහන් (${mess.size})",
                icon = Icons.Default.Restaurant,
                accentColor = PoliceThemeColors.amberAccent,
                buttonLabel = "CSV බාගන්න"
            ) {
                onExported(MasterExportHelper.exportMessRecordsCsv(context, mess, userMap))
            }
        }

        item {
            MasterDownloadActionCard(
                title = "5. ධාවන සටහන් (Running Charts CSV)",
                subtitle = "වාහන මීටර්, දුර සහ ඉන්ධන වාර්තා (${charts.size})",
                icon = Icons.Default.DirectionsCar,
                accentColor = PoliceThemeColors.tealAccent,
                buttonLabel = "CSV බාගන්න"
            ) {
                onExported(MasterExportHelper.exportRunningChartsCsv(context, charts, userMap))
            }
        }

        item {
            MasterDownloadActionCard(
                title = "6. පැවරීම්, වරෙන්තු සහ දැනුම්දීම් (CSV)",
                subtitle = "Assignments (${assignments.size}) • Bulletins (${bulletins.size}) • Notices (${notices.size})",
                icon = Icons.Default.Gavel,
                accentColor = PoliceThemeColors.purpleAccent,
                buttonLabel = "CSV බාගන්න"
            ) {
                onExported(MasterExportHelper.exportAssignmentsAndBulletinsCsv(context, assignments, bulletins, notices))
            }
        }

        item {
            MasterDownloadActionCard(
                title = "7. සංවාද, SOS සහ GPS මාර්ග (CSV)",
                subtitle = "Chats (${chats.size}) • SOS (${alerts.size}) • GPS (${locations.size})",
                icon = Icons.Default.LocationOn,
                accentColor = PoliceThemeColors.coralAccent,
                buttonLabel = "CSV බාගන්න"
            ) {
                onExported(MasterExportHelper.exportChatsSosAndGpsCsv(context, chats, alerts, locations))
            }
        }

        item {
            MasterDownloadActionCard(
                title = "8. සම්පූර්ණ පද්ධති Backup (Full JSON)",
                subtitle = "යෙදුමේ සියලු දත්ත එක් JSON ගොනුවකින් බාගන්න",
                icon = Icons.Default.DataObject,
                accentColor = PoliceThemeColors.goldText,
                buttonLabel = "JSON බාගන්න",
                testTag = "master_dl_full_json_btn"
            ) {
                onExported(
                    MasterExportHelper.exportFullBackupJson(
                        context = context,
                        users = users,
                        stationVehicles = stationVehicles,
                        duties = duties,
                        mess = mess,
                        charts = charts,
                        assignments = assignments,
                        notices = notices,
                        bulletins = bulletins,
                        chats = chats,
                        alerts = alerts,
                        locations = locations
                    )
                )
            }
        }
    }
}

@Composable
private fun MasterDownloadActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    buttonLabel: String,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(accentColor.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = (testTag?.let { Modifier.testTag(it) } ?: Modifier).heightIn(min = 44.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(buttonLabel, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
fun MasterPersonalStealthTab(
    currentUser: AppUser?,
    isDarkTheme: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onUpdateStealthFlags: (hideList: Boolean, hideMap: Boolean, pauseGps: Boolean, hideDuty: Boolean) -> Unit,
    onLockAndExit: () -> Unit
) {
    var hideList by remember(currentUser) { mutableStateOf(currentUser?.hiddenFromStationLists == true) }
    var hideMap by remember(currentUser) { mutableStateOf(currentUser?.hiddenOnMap == true) }
    var pauseGps by remember(currentUser) { mutableStateOf(currentUser?.pauseLocationLogging == true) }
    var hideDuty by remember(currentUser) { mutableStateOf(currentUser?.hideDutyStatus == true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("වර්ණ තේමාව (Theme Appearance)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isDarkTheme) "රාත්‍රී තේමාව (Dark Mode)" else "දිවා තේමාව (Light Mode)", fontSize = 13.sp)
                    Switch(checked = isDarkTheme, onCheckedChange = onToggleDarkMode)
                }
            }
        }

        if (currentUser != null) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.2.dp, MasterGoldBorder.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("මගේ පෞද්ගලික Stealth පාලන (${currentUser.displayName})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PoliceThemeColors.goldText)
                    StealthToggleRow("ස්ථාන ලැයිස්තු වලින් සඟවන්න (Hide from Lists)", hideList) {
                        hideList = it; onUpdateStealthFlags(hideList, hideMap, pauseGps, hideDuty)
                    }
                    StealthToggleRow("සිතියමේ සඟවන්න (Hide on Map)", hideMap) {
                        hideMap = it; onUpdateStealthFlags(hideList, hideMap, pauseGps, hideDuty)
                    }
                    StealthToggleRow("GPS සටහන් නවත්වන්න (Pause GPS Logging)", pauseGps) {
                        pauseGps = it; onUpdateStealthFlags(hideList, hideMap, pauseGps, hideDuty)
                    }
                    StealthToggleRow("රාජකාරි තත්ත්වය සඟවන්න (Hide Duty Status)", hideDuty) {
                        hideDuty = it; onUpdateStealthFlags(hideList, hideMap, pauseGps, hideDuty)
                    }
                }
            }
        }

        Button(
            onClick = onLockAndExit,
            colors = ButtonDefaults.buttonColors(containerColor = MasterCrimson, contentColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("master_lock_exit_btn")
        ) {
            Icon(Icons.Default.Lock, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("ප්‍රධාන පාලක පුවරුව අගුළු දමා පිටවන්න (Lock & Exit)", fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
fun StealthToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun MasterEmptyStateCard(message: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_duty_crest),
                contentDescription = message,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .height(110.dp)
                    .width(150.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Text(
                text = message,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
