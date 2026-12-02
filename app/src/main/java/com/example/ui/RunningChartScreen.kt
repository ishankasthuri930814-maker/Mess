package com.example.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Image
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.util.ProfilePhotoUtils
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.RunningChartRecord
import com.example.ui.theme.BadgeGold
import com.example.ui.theme.DutyActiveGreen
import com.example.ui.theme.DutyActiveGreenBright
import com.example.ui.theme.DutyOffOrange
import com.example.ui.theme.PoliceNavyDark
import com.example.ui.theme.PoliceThemeColors
import com.example.util.DateTimeUtils
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.max

@Composable
fun RunningChartScreen(
    viewModel: PoliceViewModel
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("ගණකය", "ඉතිහාසය", "සාරාංශය")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PoliceNavyDark)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(DutyActiveGreen.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DirectionsCar,
                        contentDescription = null,
                        tint = DutyActiveGreenBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "දිනපතා ගමන් සටහන් (Running Chart)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "දිනපතා වියදම් සහ ගමන් සටහන්",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Navigation Tabs (ගණකය, ඉතිහාසය, සාරාංශය)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                tabs.forEachIndexed { index, title ->
                    val isSelected = selectedTab == index
                    val tabIcon = when (index) {
                        0 -> Icons.Default.Calculate
                        1 -> Icons.Default.History
                        else -> Icons.AutoMirrored.Filled.TrendingUp
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) DutyActiveGreen else Color.Transparent
                            )
                            .clickable { selectedTab = index }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = tabIcon,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }

        // Tab Content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            when (selectedTab) {
                0 -> RunningChartCalculatorTab(
                    viewModel = viewModel,
                    onSaved = { selectedTab = 1 }
                )
                1 -> RunningChartHistoryTab(viewModel = viewModel)
                2 -> RunningChartSummaryTab(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun RunningChartCalculatorTab(
    viewModel: PoliceViewModel,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var dateStr by remember { mutableStateOf(DateTimeUtils.getTodayKey()) }
    var vehicleNumber by remember { mutableStateOf("") }

    var startMeterStr by remember { mutableStateOf("") }
    var endMeterStr by remember { mutableStateOf("") }
    var distanceDrivenStr by remember { mutableStateOf("") }
    var consumedFuelInputStr by remember { mutableStateOf("") }

    var kmPerLiterStr by remember { mutableStateOf("") }
    var startFuelStr by remember { mutableStateOf("") }
    var addedFuelStr by remember { mutableStateOf("") }
    var customRemainingFuelStr by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    var isConfirmDialogOpen by remember { mutableStateOf(false) }

    val distinctVehicles by viewModel.distinctVehicles.collectAsStateWithLifecycle()
    val stationVehicles by viewModel.stationVehicles.collectAsStateWithLifecycle()
    val stationVehiclePhotos by viewModel.stationVehiclePhotos.collectAsStateWithLifecycle()
    val allVehicles = remember(distinctVehicles, stationVehicles) {
        (stationVehicles + distinctVehicles).distinct()
    }

    // DatePicker
    val calendar = Calendar.getInstance()
    val datePickerDialog = DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val m = (month + 1).toString().padStart(2, '0')
            val d = dayOfMonth.toString().padStart(2, '0')
            dateStr = "$year-$m-$d"
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    )

    // Auto-fetch latest meter and fuel when vehicle is entered
    fun checkAutoFill(veh: String) {
        if (veh.isBlank()) return
        coroutineScope.launch {
            val latest = viewModel.getLatestRecordForVehicle(veh)
            if (latest != null) {
                if (startMeterStr.isBlank()) {
                    startMeterStr = "%.1f".format(latest.endMeter)
                }
                if (startFuelStr.isBlank()) {
                    startFuelStr = "%.1f".format(latest.remainingFuel)
                }
                if (kmPerLiterStr.isBlank()) {
                    kmPerLiterStr = "%.1f".format(latest.kmPerLiter)
                }
            }
        }
    }

    // Bi-directional Auto Calculation Handlers
    fun onStartMeterChanged(newValue: String) {
        startMeterStr = newValue
        val startM = newValue.toDoubleOrNull() ?: 0.0
        val dist = distanceDrivenStr.toDoubleOrNull() ?: 0.0
        val endM = endMeterStr.toDoubleOrNull() ?: 0.0

        if (dist > 0.0) {
            endMeterStr = "%.1f".format(startM + dist)
        } else if (endM > startM) {
            distanceDrivenStr = "%.1f".format(endM - startM)
        }
    }

    fun onDistanceDrivenChanged(newValue: String) {
        distanceDrivenStr = newValue
        val dist = newValue.toDoubleOrNull() ?: 0.0
        val startM = startMeterStr.toDoubleOrNull() ?: 0.0
        val kmL = kmPerLiterStr.toDoubleOrNull() ?: 7.0
        if (dist >= 0.0) {
            endMeterStr = "%.1f".format(startM + dist)
            consumedFuelInputStr = "%.1f".format(if (kmL > 0) dist / kmL else 0.0)
        }
    }

    fun onEndMeterChanged(newValue: String) {
        endMeterStr = newValue
        val endM = newValue.toDoubleOrNull() ?: 0.0
        val startM = startMeterStr.toDoubleOrNull() ?: 0.0
        val kmL = kmPerLiterStr.toDoubleOrNull() ?: 7.0
        if (endM >= startM) {
            val dist = endM - startM
            distanceDrivenStr = "%.1f".format(dist)
            consumedFuelInputStr = "%.1f".format(if (kmL > 0) dist / kmL else 0.0)
        }
    }

    fun onConsumedFuelChanged(newValue: String) {
        consumedFuelInputStr = newValue
        val cFuel = newValue.toDoubleOrNull() ?: 0.0
        val kmL = kmPerLiterStr.toDoubleOrNull() ?: 7.0
        val startM = startMeterStr.toDoubleOrNull() ?: 0.0
        if (cFuel >= 0.0 && kmL > 0.0) {
            val dist = cFuel * kmL
            distanceDrivenStr = "%.1f".format(dist)
            endMeterStr = "%.1f".format(startM + dist)
        }
    }

    // Calculations
    val startMeter = startMeterStr.toDoubleOrNull() ?: 0.0
    val distanceDriven = distanceDrivenStr.toDoubleOrNull() ?: 0.0
    val endMeter = endMeterStr.toDoubleOrNull() ?: (startMeter + distanceDriven)
    val distanceKm = max(0.0, endMeter - startMeter)

    val kmPerLiter = kmPerLiterStr.toDoubleOrNull() ?: 7.0
    val directConsumed = consumedFuelInputStr.toDoubleOrNull()
    val consumedFuel = if (directConsumed != null && directConsumed > 0.0) directConsumed else (if (kmPerLiter > 0) distanceKm / kmPerLiter else 0.0)
    
    val startFuel = startFuelStr.toDoubleOrNull() ?: 0.0
    val addedFuel = addedFuelStr.toDoubleOrNull() ?: 0.0
    val autoRemainingFuel = max(0.0, startFuel + addedFuel - consumedFuel)
    val customRemainingFuel = customRemainingFuelStr.toDoubleOrNull()
    val remainingFuel = customRemainingFuel ?: autoRemainingFuel

    fun resetCalculatorFields() {
        vehicleNumber = ""
        startMeterStr = ""
        endMeterStr = ""
        distanceDrivenStr = ""
        consumedFuelInputStr = ""
        kmPerLiterStr = ""
        startFuelStr = ""
        addedFuelStr = ""
        customRemainingFuelStr = ""
        notes = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Date Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { datePickerDialog.show() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "දිනය (YYYY-MM-DD)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = dateStr,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                IconButton(onClick = { dateStr = DateTimeUtils.getTodayKey() }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reset Date",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Vehicle Plate input
        Column {
            OutlinedTextField(
                value = vehicleNumber,
                onValueChange = {
                    vehicleNumber = it
                    checkAutoFill(it)
                },
                label = { Text("වාහනයේ නම / අංකය (Vehicle Plate No)") },
                placeholder = { Text("e.g. KX 1493") },
                leadingIcon = {
                    Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = PoliceThemeColors.greenText)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vehicle_number_input")
            )

            if (allVehicles.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allVehicles) { veh ->
                        FilterChip(
                            selected = vehicleNumber.equals(veh, ignoreCase = true),
                            onClick = {
                                vehicleNumber = veh
                                checkAutoFill(veh)
                            },
                            label = { Text(veh, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }
            }
            val selectedVehPhoto = remember(vehicleNumber, stationVehiclePhotos) {
                stationVehiclePhotos.firstOrNull {
                    it.vehicleNumber.equals(vehicleNumber.trim(), ignoreCase = true) && it.photoBase64.isNotBlank()
                }
            }
            val selectedVehBmp = remember(selectedVehPhoto?.photoBase64) {
                selectedVehPhoto?.photoBase64?.let { ProfilePhotoUtils.decodeBase64ToBitmap(it) }
            }
            if (selectedVehBmp != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Image(
                        bitmap = selectedVehBmp.asImageBitmap(),
                        contentDescription = vehicleNumber,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "$vehicleNumber වාහන ඡායාරූපය",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PoliceThemeColors.greenText
                    )
                }
            }
        }

        // Row 1: Start Meter & Distance Driven (km)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = startMeterStr,
                onValueChange = { onStartMeterChanged(it) },
                label = { Text("ආරම්භක මීටරය (km)") },
                placeholder = { Text("e.g. 123456") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("start_meter_input")
            )

            OutlinedTextField(
                value = distanceDrivenStr,
                onValueChange = { onDistanceDrivenChanged(it) },
                label = { Text("ධාවනය කළ දුර (km)") },
                placeholder = { Text("e.g. 70") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("distance_driven_input")
            )
        }

        // Row 2: Ending Meter & Consumed Fuel
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = endMeterStr,
                onValueChange = { onEndMeterChanged(it) },
                label = { Text("අවසාන මීටරය (km)") },
                placeholder = { Text("Auto calculated") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("end_meter_input")
            )

            OutlinedTextField(
                value = consumedFuelInputStr,
                onValueChange = { onConsumedFuelChanged(it) },
                label = { Text("භාවිත කළ ඉන්ධන (L)") },
                placeholder = { Text("e.g. 10") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("consumed_fuel_input")
            )
        }

        // Row 3: Starting Fuel & Added Fuel
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = startFuelStr,
                onValueChange = { startFuelStr = it },
                label = { Text("ආරම්භක ඉන්ධන (L)") },
                placeholder = { Text("e.g. 45.0") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("start_fuel_input")
            )

            OutlinedTextField(
                value = addedFuelStr,
                onValueChange = { addedFuelStr = it },
                label = { Text("ලබාගත් ඉන්ධන (L)") },
                placeholder = { Text("e.g. 14.0") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("added_fuel_input")
            )
        }

        // Row 4: Km/L & Custom Tank Remaining Fuel Override
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = kmPerLiterStr,
                onValueChange = { kmPerLiterStr = it },
                label = { Text("ලීටරයකින් (km/L)") },
                placeholder = { Text("e.g. 7.0") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("km_per_liter_input")
            )

            OutlinedTextField(
                value = customRemainingFuelStr,
                onValueChange = { customRemainingFuelStr = it },
                label = { Text("ඉතිරි ඉන්ධන වෙනස් කිරීමට (L)") },
                placeholder = { Text("e.g. %.1f".format(autoRemainingFuel)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("custom_remaining_fuel_input")
            )
        }

        // Calculated Result Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Consumed Fuel Card
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DutyOffOrange))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalGasStation,
                        contentDescription = null,
                        tint = PoliceThemeColors.orangeText,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "භාවිත කල ඉන්ධන",
                        fontSize = 11.sp,
                        color = PoliceThemeColors.orangeText,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "%.1f L".format(consumedFuel),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = PoliceThemeColors.orangeText
                    )
                }
            }

            // Driven Distance Card
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DutyActiveGreen))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = PoliceThemeColors.greenText,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "ධාවනය කළ දුර",
                        fontSize = 11.sp,
                        color = PoliceThemeColors.greenText,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "%.1f km".format(distanceKm),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = PoliceThemeColors.greenText
                    )
                }
            }
        }

        // Remaining Fuel Banner
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ටැංකියේ ඉතිරි ඉන්ධන ප්‍රමාණය:",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (customRemainingFuel != null) {
                        Text(
                            text = "(පරිශීලකයා විසින් වෙනස් කරන ලදී)",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "%.1f Liters".format(remainingFuel),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Action Buttons: Clear & Verify / Next
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { resetCalculatorFields() },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(0.9f)
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("හිස් කරන්න", textAlign = TextAlign.Center)
            }

            Button(
                onClick = {
                    if (vehicleNumber.isBlank()) return@Button
                    isConfirmDialogOpen = true
                },
                enabled = vehicleNumber.isNotBlank() && (endMeter >= startMeter || distanceKm > 0),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DutyActiveGreen,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .heightIn(min = 48.dp)
                    .testTag("save_running_chart_btn")
            ) {
                Text(
                    text = "ඊළඟ (Next / සත්‍යාපනය)",
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }

    // Verification & Confirmation Dialog
    if (isConfirmDialogOpen) {
        ConfirmRunningChartDialog(
            date = dateStr,
            vehicleNumber = vehicleNumber,
            startMeter = startMeter,
            endMeter = endMeter,
            distanceKm = distanceKm,
            kmPerLiter = kmPerLiter,
            startFuel = startFuel,
            addedFuel = addedFuel,
            consumedFuel = consumedFuel,
            remainingFuel = remainingFuel,
            onDismiss = { isConfirmDialogOpen = false },
            onConfirm = {
                viewModel.saveRunningChartRecord(
                    date = dateStr,
                    vehicleNumber = vehicleNumber,
                    startMeter = startMeter,
                    endMeter = endMeter,
                    kmPerLiter = kmPerLiter,
                    startFuel = startFuel,
                    addedFuel = addedFuel,
                    notes = notes,
                    customRemainingFuel = customRemainingFuel,
                    onSuccess = {
                        isConfirmDialogOpen = false
                        resetCalculatorFields()
                        onSaved()
                    }
                )
            }
        )
    }
}

@Composable
fun ConfirmRunningChartDialog(
    date: String,
    vehicleNumber: String,
    startMeter: Double,
    endMeter: Double,
    distanceKm: Double,
    kmPerLiter: Double,
    startFuel: Double,
    addedFuel: Double,
    consumedFuel: Double,
    remainingFuel: Double,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 480.dp)
                    .clip(RoundedCornerShape(20.dp)),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(DutyActiveGreen.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = PoliceThemeColors.greenText,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ගමන් සටහන සත්‍යාපනය (Verify)",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "ඇතුළත් කළ තොරතුරු නිවැරදිදැයි පරීක්ෂා කරන්න",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(20.dp))
                        }
                    }

                    // Vehicle & Date Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = vehicleNumber, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(text = date, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    // Meter Summary Box
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = "මීටර් ගණනය (Meter Calculation):", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.greenText)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(text = "ආරම්භක මීටරය:", fontSize = 12.sp)
                                Text(text = "%.1f km".format(startMeter), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(text = "ධාවනය කළ දුර:", fontSize = 12.sp)
                                Text(text = "%.1f km".format(distanceKm), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.greenText)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(text = "අවසාන මීටරය:", fontSize = 12.sp)
                                Text(text = "%.1f km".format(endMeter), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Fuel Summary Box
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = "ඉන්ධන ගණනය (Fuel Calculation):", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.goldText)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(text = "ආරම්භක ඉන්ධන:", fontSize = 12.sp)
                                Text(text = "%.1f L".format(startFuel), fontSize = 12.sp)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(text = "ලබාගත් ඉන්ධන:", fontSize = 12.sp)
                                Text(text = "+%.1f L".format(addedFuel), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.greenText)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(text = "දැවුණු ඉන්ධන (1L = ${kmPerLiter}km):", fontSize = 12.sp)
                                Text(text = "-%.1f L".format(consumedFuel), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.orangeText)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(text = "ටැංකියේ ඉතිරි ඉන්ධන:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(text = "%.1f L".format(remainingFuel), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.goldText)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("වෙනස් කරන්න (Edit)", textAlign = TextAlign.Center)
                        }

                        Button(
                            onClick = onConfirm,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DutyActiveGreen,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "තහවුරු කර සුරකින්න",
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RunningChartHistoryTab(
    viewModel: PoliceViewModel
) {
    val records by viewModel.runningChartRecords.collectAsStateWithLifecycle()
    val distinctVehicles by viewModel.distinctVehicles.collectAsStateWithLifecycle()
    val stationVehicles by viewModel.stationVehicles.collectAsStateWithLifecycle()
    val vehicles = remember(distinctVehicles, stationVehicles) {
        (stationVehicles + distinctVehicles).distinct()
    }
    val selectedFilter by viewModel.selectedVehicleFilter.collectAsStateWithLifecycle()
    val stationVehiclePhotos by viewModel.stationVehiclePhotos.collectAsStateWithLifecycle()

    var recordToDelete by remember { mutableStateOf<RunningChartRecord?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp)
    ) {
        // Vehicle Filter Chips
        Text(
            text = "වාහනය අනුව පෙරන්න (Filter by Vehicle)",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = selectedFilter == "ALL",
                    onClick = { viewModel.setVehicleFilter("ALL") },
                    label = { Text("සියල්ල") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
            items(vehicles) { veh ->
                FilterChip(
                    selected = selectedFilter == veh,
                    onClick = { viewModel.setVehicleFilter(veh) },
                    label = { Text(veh) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }
        val filteredVehBmp = remember(selectedFilter, stationVehiclePhotos) {
            if (selectedFilter == "ALL") null
            else stationVehiclePhotos.firstOrNull {
                it.vehicleNumber.equals(selectedFilter, ignoreCase = true) && it.photoBase64.isNotBlank()
            }?.photoBase64?.let { ProfilePhotoUtils.decodeBase64ToBitmap(it) }
        }
        if (filteredVehBmp != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    bitmap = filteredVehBmp.asImageBitmap(),
                    contentDescription = selectedFilter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$selectedFilter ඡායාරූපය",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = PoliceThemeColors.navyText
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (records.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ගමන් සටහන් කිසිවක් නැත",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(records, key = { it.id }) { record ->
                    RunningChartHistoryCard(
                        record = record,
                        onDelete = { recordToDelete = record }
                    )
                }
            }
        }
    }

    if (recordToDelete != null) {
        val record = recordToDelete!!
        AlertDialog(
            onDismissRequest = { recordToDelete = null },
            title = { Text("ගමන් සටහන ඉවත් කිරීම") },
            text = { Text("${record.vehicleNumber} (${record.date}) ගමන් සටහන ඉවත් කිරීමට ඔබට විශ්වාසද?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteRunningChartRecord(record)
                        recordToDelete = null
                    }
                ) {
                    Text("මකන්න", color = PoliceThemeColors.errorText, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { recordToDelete = null }) {
                    Text("අවලංගු කරන්න")
                }
            }
        )
    }
}

@Composable
fun RunningChartHistoryCard(
    record: RunningChartRecord,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header: Vehicle Plate & Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.DirectionsCar,
                        contentDescription = null,
                        tint = PoliceThemeColors.goldText,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = record.vehicleNumber,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = record.date,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PoliceThemeColors.goldText
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Meter details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(text = "ආරම්භක මීටරය", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = "%.1f km".format(record.startMeter), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text(text = "අවසාන මීටරය", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = "%.1f km".format(record.endMeter), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(text = "ධාවනය කළ දුර", fontSize = 11.sp, color = PoliceThemeColors.greenText)
                    Text(
                        text = "%.1f km".format(record.distanceKm),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = PoliceThemeColors.greenText
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Fuel details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(text = "ආරම්භක", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = "%.1f L".format(record.startFuel), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text(text = "ලබාගත්", fontSize = 11.sp, color = PoliceThemeColors.greenText)
                    Text(text = "+%.1f L".format(record.addedFuel), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.greenText)
                }
                Column {
                    Text(text = "දැවුණු", fontSize = 11.sp, color = PoliceThemeColors.orangeText)
                    Text(text = "-%.1f L".format(record.consumedFuel), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.orangeText)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(text = "ඉතිරි ඉන්ධන", fontSize = 11.sp, color = PoliceThemeColors.goldText)
                    Text(text = "%.1f L".format(record.remainingFuel), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PoliceThemeColors.goldText)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Delete action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun RunningChartSummaryTab(
    viewModel: PoliceViewModel
) {
    val records by viewModel.runningChartRecords.collectAsStateWithLifecycle()
    val vehicles by viewModel.distinctVehicles.collectAsStateWithLifecycle()
    var selectedVehicle by remember { mutableStateOf(vehicles.firstOrNull() ?: "") }

    LaunchedEffect(vehicles) {
        if (selectedVehicle.isBlank() && vehicles.isNotEmpty()) {
            selectedVehicle = vehicles.first()
        }
    }

    val vehicleRecords = records.filter {
        selectedVehicle.isBlank() || it.vehicleNumber.equals(selectedVehicle, ignoreCase = true)
    }

    val totalKm = vehicleRecords.sumOf { it.distanceKm }
    val totalAdded = vehicleRecords.sumOf { it.addedFuel }
    val totalConsumed = vehicleRecords.sumOf { it.consumedFuel }
    val latestRecord = vehicleRecords.maxByOrNull { it.timestamp }
    val remainingFuel = latestRecord?.remainingFuel ?: 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "වාහනය තෝරන්න (Select Vehicle)",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vehicles) { veh ->
                FilterChip(
                    selected = selectedVehicle.equals(veh, ignoreCase = true),
                    onClick = { selectedVehicle = veh },
                    label = { Text(veh) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }

        // Summary Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = DateTimeUtils.getCurrentMonthYear() + if (selectedVehicle.isNotBlank()) " ($selectedVehicle)" else "",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(4.dp))

                SummaryRowItem(
                    index = "1.",
                    label = "පසුගිය මාසයේ ඉතිරි ඉන්ධන ප්‍රමාණය",
                    value = "%.1f Liters".format(0.0),
                    icon = Icons.Default.LocalGasStation,
                    color = MaterialTheme.colorScheme.onSurface
                )

                SummaryRowItem(
                    index = "2.",
                    label = "මෙම මාසයේ ලබාගත් ඉන්ධන ප්‍රමාණය",
                    value = "+%.1f Liters".format(totalAdded),
                    icon = Icons.Default.LocalGasStation,
                    color = PoliceThemeColors.greenText
                )

                SummaryRowItem(
                    index = "3.",
                    label = "මෙම මාසයේ දැවුණු ඉන්ධන ප්‍රමාණය",
                    value = "-%.1f Liters".format(totalConsumed),
                    icon = Icons.Default.LocalGasStation,
                    color = PoliceThemeColors.orangeText
                )

                SummaryRowItem(
                    index = "4.",
                    label = "මෙම මාසයේ ධාවනය කළ කිලෝමීටර ගණන",
                    value = "%.1f km".format(totalKm),
                    icon = Icons.Default.Speed,
                    color = MaterialTheme.colorScheme.primary
                )

                SummaryRowItem(
                    index = "5.",
                    label = "මෙම මාසයේ ඉතිරි ඉන්ධන ප්‍රමාණය",
                    value = "%.1f Liters".format(remainingFuel),
                    icon = Icons.Default.LocalGasStation,
                    color = PoliceThemeColors.goldText
                )
            }
        }
    }
}

@Composable
fun SummaryRowItem(
    index: String,
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = index, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
