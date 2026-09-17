package com.example.medicare.feature.profile.presentation

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.health.domain.model.GrowthChartPointResponse
import com.example.medicare.feature.health.domain.model.GrowthRecordResponse
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserMedicalScreen(
    profileId: Long,
    viewModel: UserMedicalViewModel,
    onBack: () -> Unit,
    onNavigateToMedicineSchedule: () -> Unit,
    onNavigateToAppointmentList: () -> Unit,
    onNavigateToVaccinationTracker: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val callUnavailableMessage = stringResource(R.string.medical_call_unavailable)
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(profileId) {
        if (profileId > 0L) {
            viewModel.loadProfile(profileId)
            viewModel.loadGrowthData(profileId)
        }
    }

    LaunchedEffect(state.successMessage, state.error) {
        state.successMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearMessages()
        }
        state.error?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearMessages()
        }
    }

    Scaffold(
        containerColor = Color(0xFFF8FAFC),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.medical_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E3A8A)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back), tint = Color(0xFF1E293B))
                    }
                },
                actions = {
                    if (selectedTab == 0 && profileId > 0L) {
                        TextButton(
                            onClick = { viewModel.saveMedicalProfile(profileId) },
                            enabled = !state.isSaving
                        ) {
                            Text(
                                text = if (state.isSaving) stringResource(R.string.common_saving) else stringResource(R.string.common_save),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFFF8FAFC))
            )
        }
    ) { paddingValues ->
        // Guard: user chưa có hồ sơ cá nhân
        if (profileId <= 0L) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MedicalServices,
                        contentDescription = null,
                        tint = PrimaryBlue.copy(alpha = 0.5f),
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.medical_no_profile_title),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        stringResource(R.string.medical_no_profile_description),
                        fontSize = 14.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )
                }
            }
            return@Scaffold
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PrimaryBlue)
            }
        } else if (state.profileData == null && state.profileLoadError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFB91C1C),
                        modifier = Modifier.size(64.dp)
                    )
                    Text(
                        stringResource(R.string.medical_load_error_title),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        state.profileLoadError.orEmpty(),
                        fontSize = 14.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(onClick = { viewModel.loadProfile(profileId) }) {
                        Text(stringResource(R.string.common_retry))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color(0xFFF8FAFC),
                    contentColor = PrimaryBlue,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text(stringResource(R.string.medical_tab_info), fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text(stringResource(R.string.medical_tab_growth), fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text(stringResource(R.string.medical_tab_emergency), fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Text(stringResource(R.string.medical_tab_schedule), fontWeight = FontWeight.Bold) }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                ) {
                    when (selectedTab) {
                        0 -> InfoTabContent(
                            state = state,
                            viewModel = viewModel,
                            profileId = profileId
                        )
                        1 -> GrowthTabContent(
                            state = state,
                            viewModel = viewModel,
                            profileId = profileId
                        )
                        2 -> EmergencyTabContent(
                            state = state,
                            viewModel = viewModel,
                            onDial = { phone ->
                                try {
                                    val intent = Intent(Intent.ACTION_DIAL, "tel:$phone".toUri())
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    Toast.makeText(context, callUnavailableMessage, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        3 -> SchedulesTabContent(
                            onNavigateToMedicineSchedule = onNavigateToMedicineSchedule,
                            onNavigateToAppointmentList = onNavigateToAppointmentList,
                            onNavigateToVaccinationTracker = onNavigateToVaccinationTracker
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoTabContent(
    state: UserMedicalUiState,
    viewModel: UserMedicalViewModel,
    profileId: Long
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val birthdayDisplayFormatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
    val parsedBirthday = remember(state.birthday) {
        state.birthday?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }

    fun showBirthdayPicker() {
        val initialDate = parsedBirthday ?: LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val selectedDate = LocalDate.of(year, month + 1, dayOfMonth)
                viewModel.onBirthdayChange(selectedDate.toString())
            },
            initialDate.year,
            initialDate.monthValue - 1,
            initialDate.dayOfMonth
        ).apply {
            val todayInBusinessZone = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
            val maxEpochMillis = todayInBusinessZone.atStartOfDay(ZoneId.systemDefault()).plusDays(1).toInstant().toEpochMilli() - 1
            datePicker.maxDate = maxEpochMillis
        }.show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Section: Personal Information
        UserMedicalSectionLabel(stringResource(R.string.medical_personal_section))
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                OutlinedTextField(
                    value = state.fullName,
                    onValueChange = { viewModel.onFullNameChange(it) },
                    label = { Text(stringResource(R.string.medical_full_name_label)) },
                    placeholder = { stringResource(R.string.medical_full_name_placeholder) },
                    leadingIcon = { Icon(Icons.Default.PersonOutline, contentDescription = null, tint = PrimaryBlue) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.medical_birthday_label),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF1F5F9))
                        .clickable { showBirthdayPicker() }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = PrimaryBlue)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = parsedBirthday?.format(birthdayDisplayFormatter) ?: stringResource(R.string.medical_birthday_placeholder),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.birthday.isNullOrBlank() || parsedBirthday == null) Color(0xFF94A3B8) else Color(0xFF1E293B)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                var expandedGender by remember { mutableStateOf(false) }
                val genderOptions = listOf(
                    "MALE" to stringResource(R.string.medical_gender_male),
                    "FEMALE" to stringResource(R.string.medical_gender_female),
                    "OTHER" to stringResource(R.string.medical_gender_other)
                )
                val selectedGenderLabel = genderOptions.find { it.first == state.gender }?.second
                    ?: if (state.gender.isNullOrBlank()) stringResource(R.string.medical_gender_placeholder) else state.gender.orEmpty()

                ExposedDropdownMenuBox(
                    expanded = expandedGender,
                    onExpandedChange = { expandedGender = !expandedGender }
                ) {
                    OutlinedTextField(
                        value = selectedGenderLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.medical_gender_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedGender) },
                        leadingIcon = { Icon(Icons.Default.PersonOutline, contentDescription = null, tint = PrimaryBlue) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = expandedGender,
                        onDismissRequest = { expandedGender = false }
                    ) {
                        genderOptions.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.second) },
                                onClick = {
                                    viewModel.onGenderChange(option.first)
                                    expandedGender = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Section: Vitals
        UserMedicalSectionLabel(stringResource(R.string.medical_vitals_section))
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedTextField(
                        value = state.height,
                        onValueChange = { viewModel.onHeightChange(it) },
                        label = { Text(stringResource(R.string.medical_height_label)) },
                        placeholder = { stringResource(R.string.medical_height_placeholder) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                        leadingIcon = { Icon(Icons.Default.Height, contentDescription = null, tint = PrimaryBlue) }
                    )

                    OutlinedTextField(
                        value = state.weight,
                        onValueChange = { viewModel.onWeightChange(it) },
                        label = { Text(stringResource(R.string.medical_weight_label)) },
                        placeholder = { stringResource(R.string.medical_weight_placeholder) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                        leadingIcon = { Icon(Icons.Default.Scale, contentDescription = null, tint = PrimaryBlue) }
                    )
                }
            }
        }

        // Section: Health Information
        UserMedicalSectionLabel(stringResource(R.string.medical_health_section))
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                // Blood Type Selector
                var expandedBloodType by remember { mutableStateOf(false) }
                val bloodTypes = listOf(
                    "A_POSITIVE" to "A+", "A_NEGATIVE" to "A-",
                    "B_POSITIVE" to "B+", "B_NEGATIVE" to "B-",
                    "AB_POSITIVE" to "AB+", "AB_NEGATIVE" to "AB-",
                    "O_POSITIVE" to "O+", "O_NEGATIVE" to "O-",
                    "UNKNOWN" to "Chưa rõ"
                )
                val selectedBloodLabel = bloodTypes.find { it.first == state.bloodType }?.second ?: state.bloodType

                ExposedDropdownMenuBox(
                    expanded = expandedBloodType,
                    onExpandedChange = { expandedBloodType = !expandedBloodType }
                ) {
                    OutlinedTextField(
                        value = selectedBloodLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.medical_blood_type_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedBloodType) },
                        leadingIcon = { Icon(Icons.Default.Bloodtype, contentDescription = null, tint = PrimaryBlue) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = expandedBloodType,
                        onDismissRequest = { expandedBloodType = false }
                    ) {
                        bloodTypes.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.second) },
                                onClick = {
                                    viewModel.onBloodTypeChange(option.first)
                                    expandedBloodType = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Allergies Input
                OutlinedTextField(
                    value = state.allergies,
                    onValueChange = { viewModel.onAllergiesChange(it) },
                    label = { Text(stringResource(R.string.medical_allergies_label)) },
                    placeholder = { stringResource(R.string.medical_allergies_placeholder) },
                    leadingIcon = { Icon(Icons.Default.Warning, contentDescription = null, tint = PrimaryBlue) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Chronic Diseases Input
                OutlinedTextField(
                    value = state.chronicDiseases,
                    onValueChange = { viewModel.onChronicDiseasesChange(it) },
                    label = { Text(stringResource(R.string.medical_chronic_diseases_label)) },
                    placeholder = { stringResource(R.string.medical_chronic_diseases_placeholder) },
                    leadingIcon = { Icon(Icons.Default.MedicalServices, contentDescription = null, tint = PrimaryBlue) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }

        // Section: Emergency Contact Edit
        UserMedicalSectionLabel(stringResource(R.string.medical_emergency_section))
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                OutlinedTextField(
                    value = state.emergencyName,
                    onValueChange = { viewModel.onEmergencyNameChange(it) },
                    label = { Text(stringResource(R.string.medical_emergency_name_label)) },
                    placeholder = { stringResource(R.string.medical_emergency_name_placeholder) },
                    leadingIcon = { Icon(Icons.Default.PersonOutline, contentDescription = null, tint = PrimaryBlue) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = state.emergencyPhone,
                    onValueChange = { viewModel.onEmergencyPhoneChange(it) },
                    label = { Text(stringResource(R.string.medical_emergency_phone_label)) },
                    placeholder = { stringResource(R.string.medical_emergency_phone_placeholder) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = PrimaryBlue) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }

        Button(
            onClick = { viewModel.saveMedicalProfile(profileId) },
            enabled = !state.isSaving,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
            } else {
                Text(stringResource(R.string.medical_save_profile), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GrowthTabContent(
    state: UserMedicalUiState,
    viewModel: UserMedicalViewModel,
    profileId: Long
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val displayFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    fun showDatePicker() {
        val currentDate = parseIsoDateToDate(state.growthRecordDate) ?: Date()
        val calendar = Calendar.getInstance().apply { time = currentDate }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val selectedCalendar = Calendar.getInstance()
                selectedCalendar.set(year, month, dayOfMonth)
                viewModel.onGrowthRecordDateChange(selectedCalendar.time.toIsoDateString())
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.maxDate = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).toDateAtStartOfDay().time
        }.show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        UserMedicalSectionLabel(stringResource(R.string.growth_new_record_section))
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.growth_date_label),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF1F5F9))
                        .clickable { showDatePicker() }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = PrimaryBlue)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = parseIsoDateToDate(state.growthRecordDate)?.let(displayFormat::format) ?: stringResource(R.string.growth_date_placeholder),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1E293B)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = state.growthWeight,
                        onValueChange = { viewModel.onGrowthWeightChange(it) },
                        label = { Text(stringResource(R.string.medical_weight_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        leadingIcon = { Icon(Icons.Default.Scale, contentDescription = null, tint = PrimaryBlue) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = state.growthHeight,
                        onValueChange = { viewModel.onGrowthHeightChange(it) },
                        label = { Text(stringResource(R.string.medical_height_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        leadingIcon = { Icon(Icons.Default.Height, contentDescription = null, tint = PrimaryBlue) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = state.growthHeadCircumference,
                    onValueChange = { viewModel.onGrowthHeadCircumferenceChange(it) },
                    label = { Text(stringResource(R.string.growth_head_circumference_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    leadingIcon = { Icon(Icons.Default.MonitorHeart, contentDescription = null, tint = PrimaryBlue) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = state.growthNotes,
                    onValueChange = { viewModel.onGrowthNotesChange(it) },
                    label = { Text(stringResource(R.string.growth_notes_label)) },
                    placeholder = { stringResource(R.string.growth_notes_placeholder) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null, tint = PrimaryBlue) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 2
                )

                if (state.growthError != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = state.growthError,
                        color = Color(0xFFB91C1C),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = { viewModel.saveGrowthRecord(profileId) },
                    enabled = !state.isGrowthSaving,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    if (state.isGrowthSaving) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                    } else {
                        Icon(Icons.Default.Save, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.growth_save_action), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        UserMedicalSectionLabel(stringResource(R.string.growth_tracking_section))
        when {
            state.isGrowthLoading -> {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryBlue)
                }
            }
            state.growthRecords.isEmpty() -> {
                GrowthEmptyState(
                    error = state.growthError,
                    onRetry = { viewModel.loadGrowthData(profileId) }
                )
            }
            else -> {
                GrowthTrendPanel(points = state.growthChart)
                Spacer(modifier = Modifier.height(12.dp))
                state.growthRecords.forEach { record ->
                    GrowthRecordCard(record)
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun GrowthEmptyState(
    error: String?,
    onRetry: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = if (error == null) Icons.AutoMirrored.Filled.TrendingUp else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = if (error == null) PrimaryBlue else Color(0xFFB91C1C),
                modifier = Modifier.size(42.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = error ?: stringResource(R.string.growth_empty_title),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (error == null) Color(0xFF1E293B) else Color(0xFFB91C1C),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (error == null) {
                    stringResource(R.string.growth_empty_description)
                } else {
                    stringResource(R.string.growth_error_description)
                },
                fontSize = 13.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center
            )
            if (error != null) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(14.dp)) {
                    Text(stringResource(R.string.common_retry), fontWeight = FontWeight.Bold, color = PrimaryBlue)
                }
            }
        }
    }
}

@Composable
private fun GrowthTrendPanel(points: List<GrowthChartPointResponse>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = PrimaryBlue)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.growth_trend_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E3A8A))
            }
            Spacer(modifier = Modifier.height(12.dp))

            if (points.size < 2) {
                Text(
                    stringResource(R.string.growth_minimum_points),
                    fontSize = 13.sp,
                    color = Color(0xFF475569)
                )
                return@Column
            }

            val first = points.first()
            val latest = points.last()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GrowthDeltaTile(
                    label = stringResource(R.string.medical_weight_short_label),
                    value = stringResource(R.string.growth_weight_delta, formatSigned(latest.weightKg - first.weightKg))
                )
                GrowthDeltaTile(
                    label = stringResource(R.string.medical_height_short_label),
                    value = stringResource(R.string.growth_height_delta, formatSigned(latest.heightCm - first.heightCm))
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                stringResource(
                    R.string.growth_date_range,
                    formatDateForDisplay(first.recordDate),
                    formatDateForDisplay(latest.recordDate),
                ),
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )
        }
    }
}

@Composable
private fun RowScope.GrowthDeltaTile(label: String, value: String) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .padding(14.dp)
    ) {
        Text(label, fontSize = 12.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, fontSize = 18.sp, color = Color(0xFF1E293B), fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun GrowthRecordCard(record: GrowthRecordResponse) {
    val alertColor = if (record.isAnomalous == true) Color(0xFFDC2626) else Color(0xFF16A34A)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(alertColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (record.isAnomalous == true) Icons.Default.Warning else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = alertColor
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        formatDateForDisplay(record.recordDate),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                    Text(
                        if (record.isAnomalous == true) {
                            stringResource(R.string.growth_needs_follow_up)
                        } else {
                            stringResource(R.string.growth_stable_range)
                        },
                        fontSize = 12.sp,
                        color = alertColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GrowthMetric(stringResource(R.string.medical_weight_short_label), stringResource(R.string.growth_weight_value, record.weightKg.formatOne()))
                GrowthMetric(stringResource(R.string.medical_height_short_label), stringResource(R.string.growth_height_value, record.heightCm.formatOne()))
                GrowthMetric(stringResource(R.string.medical_bmi_label), record.bmi?.formatOne() ?: "--")
            }

            if (record.weightPercentile != null || record.heightPercentile != null || record.notes != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    listOfNotNull(
                        record.weightPercentile?.let { stringResource(R.string.growth_weight_bmi_percentile, it.formatOne()) },
                        record.heightPercentile?.let { stringResource(R.string.growth_height_percentile, it.formatOne()) },
                        record.notes?.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
            }
        }
    }
}

@Composable
private fun RowScope.GrowthMetric(label: String, value: String) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF8FAFC))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontSize = 11.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, fontSize = 14.sp, color = Color(0xFF1E293B), fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun EmergencyTabContent(
    state: UserMedicalUiState,
    viewModel: UserMedicalViewModel,
    onDial: (String) -> Unit
) {
    val scrollState = rememberScrollState()
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.emergency_help_title),
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFFEF4444),
            letterSpacing = 1.2.sp,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        // Pulsing SOS button calling "115"
        Box(
            modifier = Modifier
                .size(180.dp)
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            // Pulse circle background
            Box(
                modifier = Modifier
                    .size((130 * scale).dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444).copy(alpha = 0.2f))
            )
            // Core button
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
                    .clickable(role = Role.Button) { onDial("115") },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "SOS",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Text(
                        stringResource(R.string.emergency_call_115),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        // SOS Summary Cards
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    stringResource(R.string.medical_emergency_info_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF991B1B),
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(stringResource(R.string.medical_blood_prefix), fontWeight = FontWeight.Bold, color = Color(0xFF7F1D1D), fontSize = 14.sp)
                    val bloodTypes = listOf(
                        "A_POSITIVE" to "A+", "A_NEGATIVE" to "A-",
                        "B_POSITIVE" to "B+", "B_NEGATIVE" to "B-",
                        "AB_POSITIVE" to "AB+", "AB_NEGATIVE" to "AB-",
                        "O_POSITIVE" to "O+", "O_NEGATIVE" to "O-",
                        "UNKNOWN" to stringResource(R.string.profile_blood_unknown)
                    )
                    val bloodText = bloodTypes.find { it.first == state.bloodType }?.second
                        ?: stringResource(R.string.profile_blood_unknown)
                    Text(bloodText, color = Color(0xFF7F1D1D), fontSize = 14.sp)
                }

                Row(modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(stringResource(R.string.medical_allergy_prefix), fontWeight = FontWeight.Bold, color = Color(0xFF7F1D1D), fontSize = 14.sp)
                    Text(state.allergies.ifBlank { stringResource(R.string.medical_no_allergies_short) }, color = Color(0xFF7F1D1D), fontSize = 14.sp)
                }

                Row {
                    Text(stringResource(R.string.medical_history_prefix), fontWeight = FontWeight.Bold, color = Color(0xFF7F1D1D), fontSize = 14.sp)
                    Text(state.chronicDiseases.ifBlank { stringResource(R.string.medical_no_history_short) }, color = Color(0xFF7F1D1D), fontSize = 14.sp)
                }
            }
        }

        // Primary emergency contact with a dial button
        if (!state.emergencyPhone.isBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEFF6FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.ContactPhone, contentDescription = null, tint = PrimaryBlue)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.emergencyName.ifBlank { stringResource(R.string.medical_emergency_contact_fallback) },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B)
                        )
                        Text(
                            text = state.emergencyPhone,
                            fontSize = 13.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    IconButton(
                        onClick = { onDial(state.emergencyPhone) },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(PrimaryBlue)
                            .size(40.dp)
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = stringResource(R.string.medical_call_action), tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SchedulesTabContent(
    onNavigateToMedicineSchedule: () -> Unit,
    onNavigateToAppointmentList: () -> Unit,
    onNavigateToVaccinationTracker: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.medical_schedule_shortcuts),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF64748B),
            letterSpacing = 1.2.sp,
            modifier = Modifier.padding(bottom = 4.dp)
        )

        ShortcutOption(
            icon = Icons.Default.MedicalServices,
            title = stringResource(R.string.medicine_schedule_title),
            description = stringResource(R.string.medical_schedule_medicine_description),
            color = Color(0xFF0EA5E9),
            bg = Color(0xFFE0F2FE),
            onClick = onNavigateToMedicineSchedule
        )

        ShortcutOption(
            icon = Icons.Default.CalendarMonth,
            title = stringResource(R.string.appointment_list_title),
            description = stringResource(R.string.medical_schedule_appointment_description),
            color = Color(0xFFA855F7),
            bg = Color(0xFFF3E8FF),
            onClick = onNavigateToAppointmentList
        )

        ShortcutOption(
            icon = Icons.Default.Vaccines,
            title = stringResource(R.string.vaccination_title),
            description = stringResource(R.string.medical_schedule_vaccination_description),
            color = Color(0xFF0097A7),
            bg = Color(0xFFE0F7FA),
            onClick = onNavigateToVaccinationTracker
        )
    }
}

@Composable
private fun ShortcutOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    color: Color,
    bg: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = color, modifier = Modifier.size(26.dp))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                Text(
                    text = description,
                    fontSize = 13.sp,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8))
        }
    }
}

@Composable
private fun UserMedicalSectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF64748B),
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
    )
}

private fun parseIsoDateToDate(value: String?): Date? =
    value?.let { runCatching { LocalDate.parse(it).toDateAtStartOfDay() }.getOrNull() }

private fun Date.toIsoDateString(): String =
    toInstant().atZone(ZoneId.systemDefault()).toLocalDate().toString()

private fun LocalDate.toDateAtStartOfDay(): Date =
    Date.from(atStartOfDay(ZoneId.systemDefault()).toInstant())

private fun formatDateForDisplay(value: String): String =
    runCatching {
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(LocalDate.parse(value).toDateAtStartOfDay())
    }.getOrDefault(value)

private fun Double.formatOne(): String = String.format(Locale.getDefault(), "%.1f", this)

private fun formatSigned(value: Double): String =
    "${if (value >= 0) "+" else ""}${value.formatOne()}"
