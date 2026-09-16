package com.example.medicare.feature.appointment.presentation

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.example.medicare.R
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.medicare.MediCareApplication
import com.example.medicare.core.presentation.theme.PrimaryBlue
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
internal fun appointmentInstantForSelection(selection: LocalDateTime, zone: ZoneId): Instant =
    selection.atZone(zone).toInstant()

private fun defaultAppointmentSelection(): LocalDateTime = LocalDateTime.now()
    .plusHours(1)
    .withMinute(0)
    .withSecond(0)
    .withNano(0)

private val appointmentDateTimeSaver = Saver<MutableState<LocalDateTime>, String>(
    save = { it.value.toString() },
    restore = { value ->
        mutableStateOf(runCatching { LocalDateTime.parse(value) }.getOrElse { defaultAppointmentSelection() })
    }
)

@Composable
fun AddAppointmentScreen(
    onBack: () -> Unit,
    profileId: Long = 0L,
    viewModel: AppointmentViewModel? = null
) {
    val context = LocalContext.current
    val appointmentSaveSuccessMessage = stringResource(R.string.appointment_save_success)
    val application = context.applicationContext as MediCareApplication

    val vm: AppointmentViewModel = viewModel ?: viewModel(
        factory = AppointmentViewModelFactory(application.appointmentApi)
    )

    val isActionLoading by vm.isActionLoading.collectAsState()

    var facility by rememberSaveable(profileId) { mutableStateOf("") }
    var doctor by rememberSaveable(profileId) { mutableStateOf("") }
    var address by rememberSaveable(profileId) { mutableStateOf("") }
    val appointmentZone = remember { ZoneId.systemDefault() }
    var notes by rememberSaveable(profileId) { mutableStateOf("") }
    var selectedDateTime by rememberSaveable(profileId, saver = appointmentDateTimeSaver) {
        mutableStateOf(defaultAppointmentSelection())
    }

    val activeProfileId: Long? = remember(profileId) {
        if (profileId > 0L) profileId else null
    }
    val hasActiveProfile = activeProfileId != null && activeProfileId > 0L
    val isFutureSchedule = appointmentInstantForSelection(selectedDateTime, appointmentZone).isAfter(Instant.now())
    val canSubmit = facility.isNotBlank() &&
        doctor.isNotBlank() &&
        hasActiveProfile &&
        isFutureSchedule &&
        !isActionLoading

    val datePickerDialog = DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            selectedDateTime = selectedDateTime
                .withYear(year)
                .withMonth(month + 1)
                .withDayOfMonth(dayOfMonth)
        },
        selectedDateTime.year,
        selectedDateTime.monthValue - 1,
        selectedDateTime.dayOfMonth
    )

    val timePickerDialog = TimePickerDialog(
        context,
        { _, hourOfDay, minute ->
            selectedDateTime = selectedDateTime
                .withHour(hourOfDay)
                .withMinute(minute)
        },
        selectedDateTime.hour,
        selectedDateTime.minute,
        true
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                    tint = PrimaryBlue
                )
            }
            Text(
                text = stringResource(R.string.appointment_create_title),
                color = Color(0xFF0F172A),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        if (!hasActiveProfile) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalHospital,
                        contentDescription = null,
                        modifier = Modifier.size(80.dp),
                        tint = Color(0xFF94A3B8)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.appointment_missing_profile_message),
                        fontSize = 16.sp,
                        color = Color(0xFF475569),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(stringResource(R.string.common_back), color = Color.White)
                    }
                }
            }
        } else {
            ScrollViewContent(
                facility = facility,
                onFacilityChange = { facility = it },
                doctor = doctor,
                onDoctorChange = { doctor = it },
                address = address,
                onAddressChange = { address = it },
                notes = notes,
                onNotesChange = { notes = it },
                selectedDateTime = selectedDateTime,
                onDateClick = { datePickerDialog.show() },
                onTimeClick = { timePickerDialog.show() },
                canSubmit = canSubmit,
                hasActiveProfile = true,
                isFutureSchedule = isFutureSchedule,
                isActionLoading = isActionLoading,
                onSubmit = {
                    val targetProfileId: Long = activeProfileId
                    val isoDate = appointmentInstantForSelection(selectedDateTime, appointmentZone).toString()
                    vm.createAppointment(
                        profileId = targetProfileId,
                        hospitalName = facility,
                        doctorName = doctor,
                        isoDate = isoDate,
                        address = address.takeIf { it.isNotBlank() },
                        notes = notes.takeIf { it.isNotBlank() },
                        onSuccess = {
                            android.widget.Toast.makeText(context, appointmentSaveSuccessMessage, android.widget.Toast.LENGTH_SHORT).show()
                            onBack()
                        },
                        onError = { message ->
                            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                        }
                    )
                }
            )
        }
    }
}

@Composable
private fun ColumnScope.ScrollViewContent(
    facility: String,
    onFacilityChange: (String) -> Unit,
    doctor: String,
    onDoctorChange: (String) -> Unit,
    address: String,
    onAddressChange: (String) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    selectedDateTime: LocalDateTime,
    onDateClick: () -> Unit,
    onTimeClick: () -> Unit,
    canSubmit: Boolean,
    hasActiveProfile: Boolean,
    isFutureSchedule: Boolean,
    isActionLoading: Boolean,
    onSubmit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Column {
            Text(
                stringResource(R.string.appointment_section_label),
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = PrimaryBlue,
                letterSpacing = 1.sp
            )
            Text(
                stringResource(R.string.appointment_create_heading),
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF0F172A),
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                stringResource(R.string.appointment_create_description),
                fontSize = 13.sp,
                color = Color(0xFF64748B),
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.appointment_facility_label), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF475569))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x66E2E8F0))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.LocalHospital, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                OutlinedTextField(
                    value = facility,
                    onValueChange = onFacilityChange,
                    placeholder = { Text(stringResource(R.string.appointment_facility_placeholder), color = Color(0xFF94A3B8)) },
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent
                    ),
                    singleLine = true
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(stringResource(R.string.appointment_doctor_label), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF475569))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x66E2E8F0))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.MedicalServices, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                OutlinedTextField(
                    value = doctor,
                    onValueChange = onDoctorChange,
                    placeholder = { Text(stringResource(R.string.appointment_doctor_placeholder), color = Color(0xFF94A3B8)) },
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent
                    ),
                    singleLine = true
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.appointment_date_label), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF475569))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x66E2E8F0))
                        .clickable(role = Role.Button, onClick = onDateClick)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        selectedDateTime.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                        color = Color(0xFF1E293B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.appointment_time_label), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF475569))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x66E2E8F0))
                        .clickable(role = Role.Button, onClick = onTimeClick)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        selectedDateTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                        color = Color(0xFF1E293B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.appointment_address_label), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF475569))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x66E2E8F0))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = onAddressChange,
                    placeholder = { Text(stringResource(R.string.appointment_address_placeholder), color = Color(0xFF94A3B8)) },
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent
                    ),
                    singleLine = true
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.appointment_notes_label), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF475569))
            OutlinedTextField(
                value = notes,
                onValueChange = onNotesChange,
                placeholder = { Text(stringResource(R.string.appointment_notes_placeholder), color = Color(0xFF94A3B8)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = Color(0x66E2E8F0),
                    focusedContainerColor = Color(0x66E2E8F0),
                    unfocusedBorderColor = Color(0xFFCBD5E1),
                    focusedBorderColor = PrimaryBlue
                ),
                maxLines = 4
            )
        }

        if (!hasActiveProfile) {
            Text(
                text = stringResource(R.string.appointment_profile_required),
                color = Color(0xFFC62828),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        } else if (!isFutureSchedule) {
            Text(
                text = stringResource(R.string.appointment_future_required),
                color = Color(0xFFC62828),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Button(
            onClick = onSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF3498DB),
                disabledContainerColor = Color(0xFF3498DB).copy(alpha = 0.5f)
            ),
            enabled = canSubmit
        ) {
            if (isActionLoading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.appointment_save_action), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}
