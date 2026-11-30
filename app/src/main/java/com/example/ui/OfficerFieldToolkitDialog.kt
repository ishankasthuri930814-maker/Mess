package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BadgeGoldBright
import com.example.ui.theme.DutyActiveGreen
import com.example.ui.theme.DutyOffOrange
import com.example.ui.theme.PoliceNavyDark
import com.example.ui.theme.PoliceNavyPrimary
import com.example.ui.theme.PoliceThemeColors
import com.example.util.CustodyWatchEntry
import com.example.util.DateTimeUtils
import com.example.util.DutyHoursCalculator
import com.example.util.LegalReferenceEntry
import com.example.util.OfficerFieldToolkitData
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.UUID

@Composable
fun OfficerFieldToolkitDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var legalSearchQuery by remember { mutableStateOf("") }
    var selectedLegalCat by remember { mutableStateOf("ALL") }

    var doneChecklistIds by remember { mutableStateOf(OfficerFieldToolkitData.loadChecklistDoneIds(context)) }
    var isTorchOn by remember { mutableStateOf(false) }

    var custodyEntries by remember { mutableStateOf(OfficerFieldToolkitData.loadCustodyEntries(context)) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isAddCustodyOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (isActive) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val filteredLegal = remember(legalSearchQuery, selectedLegalCat) {
        val q = legalSearchQuery.trim().lowercase()
        OfficerFieldToolkitData.legalReferences.filter { entry ->
            val catMatch = selectedLegalCat == "ALL" || entry.category == selectedLegalCat
            val qMatch = q.isBlank() ||
                entry.sectionCode.lowercase().contains(q) ||
                entry.titleSinhala.lowercase().contains(q) ||
                entry.titleEnglish.lowercase().contains(q) ||
                entry.summarySinhala.lowercase().contains(q) ||
                entry.keyActionSinhala.lowercase().contains(q)
            catMatch && qMatch
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PoliceNavyDark)
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(BadgeGoldBright.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Handyman,
                            contentDescription = null,
                            tint = BadgeGoldBright,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "පොලිස් ක්ෂේත්‍ර මෙවලම් (Field Toolkit)",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "නීති මාර්ගෝපදේශ • පිරික්සුම් • පැය 24 අධිකරණ කාල ගණකය",
                            color = BadgeGoldBright,
                            fontSize = 10.5.sp
                        )
                    }
                    IconButton(
                        onClick = {
                            val next = !isTorchOn
                            if (OfficerFieldToolkitData.setFlashlightEnabled(context, next)) {
                                isTorchOn = next
                            } else {
                                Toast.makeText(context, "මෙම දුරකථනයේ Torch පහසුකම නොමැත.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.testTag("toolkit_flashlight_top_btn")
                    ) {
                        Icon(
                            imageVector = if (isTorchOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                            contentDescription = "Patrol Flashlight",
                            tint = if (isTorchOn) BadgeGoldBright else Color.White
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_toolkit_dialog_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("නීති මාර්ගෝපදේශ", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("ක්ෂේත්‍ර පිරික්සුම්", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("පැය 24 ගණකය (${custodyEntries.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    when (selectedTab) {
                        0 -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = legalSearchQuery,
                                        onValueChange = { legalSearchQuery = it },
                                        placeholder = { Text("වගන්තිය, වරද හෝ ක්‍රියාපටිපාටිය සොයන්න...", fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        trailingIcon = {
                                            if (legalSearchQuery.isNotEmpty()) {
                                                IconButton(onClick = { legalSearchQuery = "" }) {
                                                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            "ALL" to "සියල්ල",
                                            "CPC_BAIL" to "අපරාධ නඩු / B-වාර්තා",
                                            "PENAL" to "දණ්ඩ නීති",
                                            "TRAFFIC" to "රථවාහන පනත",
                                            "DRUGS_PUBLIC" to "මත්ද්‍රව්‍ය"
                                        ).forEach { (key, label) ->
                                            FilterChip(
                                                selected = selectedLegalCat == key,
                                                onClick = { selectedLegalCat = key },
                                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                            )
                                        }
                                    }
                                }

                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(filteredLegal, key = { it.id }) { entry ->
                                        LegalReferenceCard(entry)
                                    }
                                }
                            }
                        }

                        1 -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item(key = "flashlight_card") {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isTorchOn) BadgeGoldBright.copy(alpha = 0.2f)
                                            else MaterialTheme.colorScheme.surface
                                        ),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isTorchOn) BadgeGoldBright else MaterialTheme.colorScheme.outlineVariant
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = if (isTorchOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                                                    contentDescription = null,
                                                    tint = if (isTorchOn) PoliceThemeColors.goldText else PoliceThemeColors.navyText,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column {
                                                    Text(
                                                        text = "රාත්‍රී මුරසංචාර විදුලි පන්දම (Patrol Torch)",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = if (isTorchOn) "දැල්වී ඇත (ON)" else "නිවා ඇත (OFF)",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Switch(
                                                checked = isTorchOn,
                                                onCheckedChange = { next ->
                                                    if (OfficerFieldToolkitData.setFlashlightEnabled(context, next)) {
                                                        isTorchOn = next
                                                    } else {
                                                        Toast.makeText(context, "Torch ක්‍රියාත්මක කළ නොහැක.", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }

                                items(OfficerFieldToolkitData.checklistGroups, key = { it.id }) { group ->
                                    val doneCount = group.items.count { it.first in doneChecklistIds }
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = group.titleSinhala,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = PoliceThemeColors.navyText
                                                    )
                                                    Text(
                                                        text = "$doneCount / ${group.items.size} සම්පූර්ණයි",
                                                        fontSize = 11.sp,
                                                        color = if (doneCount == group.items.size) PoliceThemeColors.greenText else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                TextButton(
                                                    onClick = {
                                                        doneChecklistIds = OfficerFieldToolkitData.resetChecklistGroup(context, group.id)
                                                    }
                                                ) {
                                                    Text("නැවත සකසන්න", fontSize = 11.sp)
                                                }
                                            }

                                            LinearProgressIndicator(
                                                progress = {
                                                    if (group.items.isEmpty()) 0f else doneCount.toFloat() / group.items.size
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Spacer(modifier = Modifier.height(2.dp))

                                            group.items.forEach { (itemId, label) ->
                                                val checked = itemId in doneChecklistIds
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable {
                                                            doneChecklistIds = OfficerFieldToolkitData.toggleChecklistItem(context, itemId)
                                                        }
                                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = checked,
                                                        onCheckedChange = {
                                                            doneChecklistIds = OfficerFieldToolkitData.toggleChecklistItem(context, itemId)
                                                        }
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = label,
                                                        fontSize = 12.5.sp,
                                                        color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                                        fontWeight = if (checked) FontWeight.Normal else FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "CPC වගන්ති 36-37 • පැය 24 අධිකරණ සීමාව",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = PoliceThemeColors.navyText
                                            )
                                            Text(
                                                text = "අත්අඩංගුවට ගත් සැකකරුවන් ඉදිරිපත් කිරීමට ඉතිරි කාලය සජීවීව",
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Button(
                                            onClick = { isAddCustodyOpen = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = PoliceNavyPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .testTag("add_custody_watch_btn")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                "එක් කරන්න",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                if (custodyEntries.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                imageVector = Icons.Default.Timer,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                                modifier = Modifier.size(56.dp)
                                            )
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(
                                                text = "අත්අඩංගුවේ පසුවන සැකකරුවන් සටහන් කර නොමැත",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "සැකකරුවෙකු අත්අඩංගුවට ගත් වේලාව ඇතුළත් කළ විට පැය 24 අවසන් වීමට ඉතිරි කාලය තත්පරයෙන් තත්පරය ගණනය වේ.",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(custodyEntries, key = { it.id }) { entry ->
                                            CustodyWatchCard(
                                                entry = entry,
                                                nowMs = nowMs,
                                                onDelete = {
                                                    val updated = custodyEntries.filterNot { it.id == entry.id }
                                                    custodyEntries = updated
                                                    OfficerFieldToolkitData.saveCustodyEntries(context, updated)
                                                }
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

    if (isAddCustodyOpen) {
        AddCustodyWatchDialog(
            onDismiss = { isAddCustodyOpen = false },
            onAdd = { suspect, refNo, offence, hoursAgo, minsAgo ->
                val offsetMs = (hoursAgo * 60L + minsAgo) * 60_000L
                val entry = CustodyWatchEntry(
                    id = UUID.randomUUID().toString(),
                    suspectName = suspect.trim(),
                    caseOrIbRef = refNo.trim(),
                    offence = offence.trim(),
                    arrestedAtMs = System.currentTimeMillis() - offsetMs
                )
                val updated = (custodyEntries + entry).sortedBy { it.arrestedAtMs }
                custodyEntries = updated
                OfficerFieldToolkitData.saveCustodyEntries(context, updated)
                isAddCustodyOpen = false
            }
        )
    }
}

@Composable
private fun LegalReferenceCard(entry: LegalReferenceEntry) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = PoliceNavyPrimary.copy(alpha = 0.12f)
            ) {
                Text(
                    text = entry.sectionCode,
                    color = PoliceThemeColors.navyText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = entry.titleSinhala,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = entry.titleEnglish,
                fontSize = 11.sp,
                color = PoliceThemeColors.navyText,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = entry.summarySinhala,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = DutyActiveGreen.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = PoliceThemeColors.greenText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = entry.keyActionSinhala,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PoliceThemeColors.greenText,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CustodyWatchCard(
    entry: CustodyWatchEntry,
    nowMs: Long,
    onDelete: () -> Unit
) {
    val remainingMs = entry.remainingMillis(nowMs)
    val isOverdue = remainingMs <= 0L
    val isCritical = remainingMs in 1L..(2L * 60L * 60L * 1000L)
    val isWarning = remainingMs in (2L * 60L * 60L * 1000L + 1L)..(6L * 60L * 60L * 1000L)

    val statusColor = when {
        isOverdue || isCritical -> Color(0xFFDC2626)
        isWarning -> DutyOffOrange
        else -> DutyActiveGreen
    }
    val deadlineMs = entry.arrestedAtMs + CustodyWatchEntry.MAX_CUSTODY_MS

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, statusColor.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.suspectName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val meta = listOfNotNull(
                        entry.caseOrIbRef.takeIf { it.isNotBlank() }?.let { "IB/Ref: $it" },
                        entry.offence.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Remove custody entry",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusColor.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isOverdue -> "🚨 පැය 24 ඉක්මවා ඇත!"
                            isCritical -> "⚠️ වහාම අධිකරණයට ඉදිරිපත් කරන්න"
                            else -> "⏱️ ඉතිරි කාලය:"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                    Text(
                        text = if (isOverdue) {
                            "+${DutyHoursCalculator.formatLiveStopwatchHms(-remainingMs)}"
                        } else {
                            DutyHoursCalculator.formatLiveStopwatchHms(remainingMs)
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = statusColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "අත්අඩංගුවට ගත්: ${DateTimeUtils.formatDate(entry.arrestedAtMs)} ${DateTimeUtils.formatTime(entry.arrestedAtMs)}",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "අවසන් සීමාව: ${DateTimeUtils.formatDate(deadlineMs)} ${DateTimeUtils.formatTime(deadlineMs)}",
                    fontSize = 10.5.sp,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun AddCustodyWatchDialog(
    onDismiss: () -> Unit,
    onAdd: (suspect: String, refNo: String, offence: String, hoursAgo: Long, minsAgo: Long) -> Unit
) {
    var suspectName by remember { mutableStateOf("") }
    var refNo by remember { mutableStateOf("") }
    var offence by remember { mutableStateOf("") }
    var hoursAgo by remember { mutableLongStateOf(0L) }
    var minsAgo by remember { mutableLongStateOf(0L) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "පැය 24 අධිකරණ කාල සටහනට එක් කරන්න",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = PoliceThemeColors.navyText
                )

                OutlinedTextField(
                    value = suspectName,
                    onValueChange = { suspectName = it },
                    label = { Text("සැකකරුගේ නම *") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = refNo,
                    onValueChange = { refNo = it },
                    label = { Text("IB පිටු / පැමිණිලි අංකය") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = offence,
                    onValueChange = { offence = it },
                    label = { Text("වරද / හේතුව") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "අත්අඩංගුවට ගත්තේ කොපමණ වේලාවකට පෙරද?",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0L to "දැන්", 1L to "පැය 1", 3L to "පැය 3", 6L to "පැය 6", 12L to "පැය 12", 18L to "පැය 18").forEach { (h, lbl) ->
                        FilterChip(
                            selected = hoursAgo == h && minsAgo == 0L,
                            onClick = {
                                hoursAgo = h
                                minsAgo = 0L
                            },
                            label = { Text(lbl, fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 44.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("අවලංගු", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = { onAdd(suspectName, refNo, offence, hoursAgo, minsAgo) },
                        enabled = suspectName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = PoliceNavyPrimary),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text("ආරම්භ කරන්න", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
