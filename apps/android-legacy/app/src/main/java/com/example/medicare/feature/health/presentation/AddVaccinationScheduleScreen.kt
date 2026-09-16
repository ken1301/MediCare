package com.example.medicare.feature.health.presentation

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.health.domain.model.AdministerDoseRequest
import com.example.medicare.feature.health.domain.model.CreateVaccinationRequest
import com.example.medicare.feature.health.domain.model.UpdateScheduledDoseRequest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.time.LocalDate
import java.time.ZoneId

private val BUSINESS_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

private const val MAX_VACCINE_NAME_LENGTH = 200
private const val MAX_VACCINE_LOCATION_LENGTH = 200
private const val MAX_VACCINE_NOTES_LENGTH = 2000

private val vaccinationDateSaver = Saver<MutableState<Date>, Long>(
    save = { it.value.time },
    restore = { mutableStateOf(Date(it)) }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddVaccinationScheduleScreen(
    profileId: Long,
    vaccineId: Long?,
    doseId: Long?,
    viewModel: VaccinationViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val updateSuccessMessage = stringResource(R.string.vaccination_update_success)
    val saveSuccessMessage = stringResource(R.string.vaccination_save_success)
    val nameRequiredMessage = stringResource(R.string.vaccination_name_required)
    val completedDateFutureMessage = stringResource(R.string.vaccination_completed_date_future)
    val plannedDatePastMessage = stringResource(R.string.vaccination_planned_date_past)
    val vaccineNameAccessibilityLabel = stringResource(R.string.vaccination_name_label)
    val clinicAccessibilityLabel = stringResource(R.string.vaccination_location_label)
    val notesAccessibilityLabel = stringResource(R.string.vaccination_notes_label)

    var vaccineName by rememberSaveable(profileId, doseId) { mutableStateOf("") }
    var selectedDose by rememberSaveable(profileId, doseId) { mutableIntStateOf(1) }
    var isCompleted by rememberSaveable(profileId, doseId) { mutableStateOf(true) }
    var selectedDate by rememberSaveable(profileId, doseId, saver = vaccinationDateSaver) {
        mutableStateOf(Date())
    }
    var clinicName by rememberSaveable(profileId, doseId) { mutableStateOf("") }
    var notes by rememberSaveable(profileId, doseId) { mutableStateOf("") }
    val dateAccessibilityLabel = stringResource(if (isCompleted) R.string.vaccination_completed_date_label else R.string.vaccination_planned_date_label)

    val dateFormat = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
            timeZone = java.util.TimeZone.getTimeZone(BUSINESS_ZONE)
        }
    }
    val displayFormat = remember {
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply {
            timeZone = java.util.TimeZone.getTimeZone(BUSINESS_ZONE)
        }
    }

    val isEdit = doseId != null
    var hasPrefilledEdit by rememberSaveable(profileId, doseId) { mutableStateOf(false) }
    var hasAttemptedLoad by remember(profileId, doseId) { mutableStateOf(false) }
    val editingDose = remember(uiState.vaccinationGroups, uiState.profileId, profileId, vaccineId, doseId) {
        if (uiState.profileId != profileId) {
            null
        } else {
            uiState.vaccinationGroups
                .flatMap { it.vaccinations }
                .firstOrNull { dose -> dose.doseId == doseId && (vaccineId == null || dose.recordId == vaccineId) }
        }
    }
    val editingGroup = remember(uiState.vaccinationGroups, editingDose) {
        if (editingDose == null) null
        else uiState.vaccinationGroups.firstOrNull { group ->
            group.vaccinations.any { dose -> dose.doseId == editingDose.doseId }
        }
    }
    val isCompletedDoseEdit = isEdit && editingDose?.status?.equals("COMPLETED", ignoreCase = true) == true
    val canSubmit = !uiState.isSubmitting && if (isEdit) {
        editingDose != null && editingGroup != null
    } else {
        vaccineName.isNotBlank()
    }

    LaunchedEffect(isEdit, profileId, doseId, uiState.profileId, editingDose, uiState.isLoading) {
        if (isEdit && !uiState.isLoading) {
            if (uiState.profileId != profileId || (editingDose == null && !hasAttemptedLoad)) {
                hasAttemptedLoad = true
                viewModel.loadVaccinations(profileId)
            }
        }
    }

    LaunchedEffect(editingDose?.doseId) {
        if (isEdit && editingDose != null && !hasPrefilledEdit) {
            selectedDose = editingDose.doseNumber
            isCompleted = editingDose.status.equals("COMPLETED", ignoreCase = true)
            clinicName = editingDose.clinicName.orEmpty()
            notes = editingDose.notes.orEmpty()
            selectedDate = parseIsoDate(editingDose.dateGiven ?: editingDose.plannedDate) ?: Date()
            hasPrefilledEdit = true
        }
    }
    
    // Listen for submission success
    LaunchedEffect(uiState.submitSuccess) {
        if (uiState.submitSuccess) {
            Toast.makeText(context, if (isEdit) updateSuccessMessage else saveSuccessMessage, Toast.LENGTH_SHORT).show()
            viewModel.resetSubmitState()
            onNavigateBack()
        }
    }
    
    LaunchedEffect(uiState.error) {
        if (uiState.error != null) {
            Toast.makeText(context, uiState.error, Toast.LENGTH_SHORT).show()
            viewModel.resetSubmitState()
        }
    }

    fun showDatePicker() {
        val businessTimeZone = java.util.TimeZone.getTimeZone(BUSINESS_ZONE)
        val calendar = Calendar.getInstance(businessTimeZone).apply { time = selectedDate }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val newCalendar = Calendar.getInstance(businessTimeZone).apply {
                    set(year, month, dayOfMonth, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                selectedDate = newCalendar.time
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).apply {
            val todayMillis = LocalDate.now(BUSINESS_ZONE).toDateAtStartOfDay().time
            if (isCompleted) {
                datePicker.maxDate = todayMillis
            } else {
                datePicker.minDate = todayMillis
            }
        }.show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (isEdit) R.string.vaccination_edit_title else R.string.vaccination_create_title),
                        fontWeight = FontWeight.ExtraBold,
                        color = PrimaryBlue,
                        fontSize = 20.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back), tint = PrimaryBlue)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFFF0F7FF)
                )
            )
        },
        bottomBar = {
            Box(modifier = Modifier.padding(24.dp)) {
                Button(
                    onClick = {
                        if (isEdit) {
                            if (editingDose == null || editingGroup == null) {
                                return@Button
                            }
                        } else {
                            if (vaccineName.isBlank()) {
                                Toast.makeText(context, nameRequiredMessage, Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                        }
                        val selectedLocalDate = selectedDate.toLocalDate()
                        val today = LocalDate.now(BUSINESS_ZONE)
                        if (isCompleted && selectedLocalDate.isAfter(today)) {
                            Toast.makeText(context, completedDateFutureMessage, Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (!isCompleted && selectedLocalDate.isBefore(today)) {
                            Toast.makeText(context, plannedDatePastMessage, Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val dateStr = dateFormat.format(selectedDate)
                        val trimmedClinicName = clinicName.trim().ifBlank { null }
                        val trimmedNotes = notes.trim().ifBlank { null }
                        
                        if (isEdit) {
                            val currentDoseId = editingDose?.doseId ?: return@Button

                            if (isCompleted) {
                                viewModel.administerDose(
                                    doseId = currentDoseId,
                                    request = AdministerDoseRequest(
                                        dateAdministered = dateStr,
                                        location = trimmedClinicName,
                                        notes = trimmedNotes
                                    ),
                                    onSuccess = {}
                                )
                            } else {
                                viewModel.updateScheduledDose(
                                    doseId = currentDoseId,
                                    request = UpdateScheduledDoseRequest(
                                        scheduledDate = dateStr,
                                        location = trimmedClinicName,
                                        notes = trimmedNotes
                                    ),
                                    onSuccess = {}
                                )
                            }
                        } else {
                            viewModel.createVaccinationPlan(
                                profileId = profileId,
                                request = CreateVaccinationRequest(
                                    vaccineName = vaccineName.trim(),
                                    doseNumber = selectedDose,
                                    status = if (isCompleted) "COMPLETED" else "PENDING",
                                    date = dateStr,
                                    location = trimmedClinicName,
                                    notes = trimmedNotes
                                ),
                                onSuccess = {}
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    enabled = canSubmit
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(if (isEdit) R.string.vaccination_update_dose else R.string.vaccination_save_dose),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        },
        containerColor = Color(0xFFF0F7FF)
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            Text(
                if (isEdit) stringResource(R.string.vaccination_edit_description)
                else stringResource(R.string.vaccination_create_description),
                color = Color(0xFF64748B),
                fontSize = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(vertical = 16.dp).fillMaxWidth()
            )

            // Vắc xin Card
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp).shadow(2.dp, RoundedCornerShape(24.dp)),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.vaccination_info_title), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E293B), modifier = Modifier.padding(bottom = 20.dp))
                    
                    if (!isEdit) {
                        Text(stringResource(R.string.vaccination_name_label), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFF64748B), modifier = Modifier.padding(bottom = 10.dp))
                        OutlinedTextField(
                            value = vaccineName,
                            onValueChange = { vaccineName = it.take(MAX_VACCINE_NAME_LENGTH) },
                            modifier = Modifier.fillMaxWidth().height(56.dp).semantics {
                                contentDescription = vaccineNameAccessibilityLabel
                            },
                            shape = RoundedCornerShape(16.dp),
                            placeholder = { Text(stringResource(R.string.vaccination_name_placeholder), color = Color(0xFF94A3B8)) },
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = Color(0xFFF1F5F9),
                                focusedContainerColor = Color(0xFFF1F5F9),
                                unfocusedBorderColor = Color.Transparent,
                                focusedBorderColor = PrimaryBlue
                            )
                        )
                        
                        Text(stringResource(R.string.vaccination_dose_number_label), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFF64748B), modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1 to stringResource(R.string.vaccination_dose_one), 2 to stringResource(R.string.vaccination_dose_two), 3 to stringResource(R.string.vaccination_dose_three), 4 to stringResource(R.string.vaccination_dose_four), 99 to stringResource(R.string.vaccination_dose_repeat)).forEach { (value, label) ->
                                val isSelected = selectedDose == value
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(if (isSelected) PrimaryBlue else Color(0xFFF1F5F9))
                                        .border(1.dp, if (isSelected) PrimaryBlue else Color(0xFFE2E8F0), RoundedCornerShape(20.dp))
                                        .selectable(selected = isSelected, role = Role.RadioButton) { selectedDose = value }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, color = if (isSelected) Color.White else Color(0xFF475569), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    Text(stringResource(R.string.vaccination_status_label), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFF64748B), modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
                    if (isCompletedDoseEdit) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(16.dp)).background(PrimaryBlue),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.vaccination_mark_completed), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(if (isCompleted) PrimaryBlue else Color(0xFFF1F5F9)).selectable(selected = isCompleted, role = Role.RadioButton) { isCompleted = true },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = if (isCompleted) Color.White else Color(0xFF64748B), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.vaccination_status_completed), color = if (isCompleted) Color.White else Color(0xFF475569), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }

                            Row(
                                modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(if (!isCompleted) PrimaryBlue else Color(0xFFF1F5F9)).selectable(selected = !isCompleted, role = Role.RadioButton) { isCompleted = false },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.DateRange, contentDescription = null, tint = if (!isCompleted) Color.White else Color(0xFF64748B), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.vaccination_planned_schedule), color = if (!isCompleted) Color.White else Color(0xFF475569), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            
            // Chi tiết mũi tiêm Card
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp).shadow(2.dp, RoundedCornerShape(24.dp)),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.vaccination_detail_title), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color(0xFF1E293B), modifier = Modifier.padding(bottom = 20.dp))
                    
                    Text(stringResource(if (isCompleted) R.string.vaccination_completed_date_label else R.string.vaccination_planned_date_label), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFF64748B), modifier = Modifier.padding(bottom = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFF1F5F9))
                            .clickable { showDatePicker() }
                            .semantics {
                                contentDescription = dateAccessibilityLabel
                                role = Role.Button
                            }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.DateRange, contentDescription = null, tint = Color(0xFF64748B))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(displayFormat.format(selectedDate), color = Color(0xFF1E293B), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }

                    Text(stringResource(R.string.vaccination_location_label), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFF64748B), modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
                    OutlinedTextField(
                        value = clinicName,
                        onValueChange = { clinicName = it.take(MAX_VACCINE_LOCATION_LENGTH) },
                        modifier = Modifier.fillMaxWidth().height(56.dp).semantics {
                            contentDescription = clinicAccessibilityLabel
                        },
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text(stringResource(R.string.vaccination_location_placeholder), color = Color(0xFF94A3B8)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = Color(0xFFF1F5F9),
                            focusedContainerColor = Color(0xFFF1F5F9),
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = PrimaryBlue
                        )
                    )

                    Text(stringResource(R.string.vaccination_notes_label), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFF64748B), modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it.take(MAX_VACCINE_NOTES_LENGTH) },
                        modifier = Modifier.fillMaxWidth().height(120.dp).semantics {
                            contentDescription = notesAccessibilityLabel
                        },
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text(stringResource(R.string.vaccination_notes_placeholder), color = Color(0xFF94A3B8)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = Color(0xFFF1F5F9),
                            focusedContainerColor = Color(0xFFF1F5F9),
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = PrimaryBlue
                        ),
                        maxLines = 4
                    )
                }
            }
            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}

private fun Date.toLocalDate(): LocalDate =
    toInstant().atZone(BUSINESS_ZONE).toLocalDate()

private fun LocalDate.toDateAtStartOfDay(): Date =
    Date.from(atStartOfDay(BUSINESS_ZONE).toInstant())

private fun parseIsoDate(value: String?): Date? =
    value?.let { runCatching { LocalDate.parse(it).toDateAtStartOfDay() }.getOrNull() }
