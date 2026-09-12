package com.example.medicare.feature.booking.presentation

import android.app.DatePickerDialog
import android.app.TimePickerDialog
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.AppRadius
import com.example.medicare.core.presentation.theme.AppSpacing
import com.example.medicare.core.presentation.theme.CardBackground
import com.example.medicare.core.presentation.theme.MediCareTextStyles
import com.example.medicare.core.presentation.theme.PageBackground
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.core.presentation.theme.TextPrimary
import com.example.medicare.core.presentation.theme.TextSecondary
import com.example.medicare.feature.booking.domain.model.BookingResponse
import com.example.medicare.feature.booking.domain.model.BookingStatus
import com.example.medicare.feature.booking.domain.model.BookingRequestType
import com.example.medicare.feature.booking.domain.validation.BookingScheduleValidation
import com.example.medicare.feature.ekyc.domain.model.DoctorSummary
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun BookingCenterPane(
    viewModel: BookingCenterViewModel,
    currentProfileId: Long?,
    canAccessDoctorWorkspace: Boolean,
    onNavigateToAppointments: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var confirmTarget by remember { mutableStateOf<BookingResponse?>(null) }
    var rejectTarget by remember { mutableStateOf<BookingResponse?>(null) }
    var cancelTarget by remember { mutableStateOf<BookingResponse?>(null) }

    LaunchedEffect(canAccessDoctorWorkspace) {
        viewModel.refresh(canAccessDoctorWorkspace)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardBackground)
    ) {
        if (state.isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
        ) {
            item {
                StatusBanner(
                    error = state.error,
                    message = state.message,
                    loading = state.isSubmitting
                )
            }

            if (canAccessDoctorWorkspace) {
                item {
                    DoctorWorkspaceHeader()
                }
                if (state.doctorBookings.isEmpty() && !state.isLoading) {
                    item {
                        EmptyState(
                            title = stringResource(R.string.booking_center_pending_empty_title),
                            subtitle = stringResource(R.string.booking_center_pending_empty_description)
                        )
                    }
                } else {
                    items(state.doctorBookings, key = { it.id }) { booking ->
                        DoctorBookingCard(
                            booking = booking,
                            onConfirm = { confirmTarget = booking },
                            onReject = { rejectTarget = booking },
                            onCancel = { cancelTarget = booking }
                        )
                    }
                }
            } else {
                item {
                    PatientBookingComposer(
                        doctors = state.doctors,
                        selectedDoctorId = state.selectedDoctorId,
                        currentProfileId = currentProfileId,
                        requestType = state.requestType,
                        preferredSchedule = state.preferredSchedule,
                        patientNote = state.patientNote,
                        isSubmitting = state.isSubmitting,
                        onDoctorSelected = viewModel::selectDoctor,
                        onTypeSelected = viewModel::updateRequestType,
                        onPreferredScheduleChanged = viewModel::updatePreferredSchedule,
                        onPatientNoteChanged = viewModel::updatePatientNote,
                        onSubmit = { viewModel.createBooking(currentProfileId, canAccessDoctorWorkspace) }
                    )
                }

                item {
                    SectionHeader(
                        title = stringResource(R.string.booking_center_title),
                        subtitle = stringResource(R.string.booking_center_subtitle)
                    )
                }

                if (state.patientBookings.isEmpty() && !state.isLoading) {
                    item {
                        EmptyState(
                            title = stringResource(R.string.booking_center_patient_empty_title),
                            subtitle = stringResource(R.string.booking_center_patient_empty_description)
                        )
                    }
                } else {
                    items(state.patientBookings, key = { it.id }) { booking ->
                        PatientBookingCard(
                            booking = booking,
                            onOpenAppointments = onNavigateToAppointments,
                            onCancel = { cancelTarget = booking }
                        )
                    }
                }
            }
        }
    }

    confirmTarget?.let { booking ->
        ConfirmScheduleDialog(
            booking = booking,
            onDismiss = { confirmTarget = null },
            onConfirm = { scheduledAtIso, confirmedLocation, confirmedNote ->
                viewModel.confirmSchedule(
                    bookingId = booking.id,
                    scheduledAtIso = scheduledAtIso,
                    confirmedLocation = confirmedLocation,
                    confirmedNote = confirmedNote,
                    canAccessDoctorWorkspace = canAccessDoctorWorkspace,
                    requestType = booking.requestType
                )
                confirmTarget = null
            }
        )
    }

    rejectTarget?.let { booking ->
        ReasonDialog(
            title = stringResource(R.string.doctor_workspace_reject_title),
            placeholder = stringResource(R.string.doctor_workspace_reject_reason_hint),
            confirmLabel = stringResource(R.string.booking_center_reject),
            onDismiss = { rejectTarget = null },
            onConfirm = { reason ->
                viewModel.rejectBooking(booking.id, reason, canAccessDoctorWorkspace)
                rejectTarget = null
            }
        )
    }

    cancelTarget?.let { booking ->
        ReasonDialog(
            title = stringResource(R.string.booking_center_cancel_dialog_title),
            placeholder = stringResource(R.string.booking_center_cancel_dialog_hint),
            confirmLabel = stringResource(R.string.booking_center_cancel_request),
            requireReason = false,
            onDismiss = { cancelTarget = null },
            onConfirm = { reason ->
                viewModel.cancelBooking(booking.id, reason, canAccessDoctorWorkspace)
                cancelTarget = null
            }
        )
    }
}

@Composable
private fun DoctorWorkspaceHeader() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(AppRadius.lg)
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = stringResource(R.string.booking_center_header_title),
                style = MediCareTextStyles.titleMd,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = stringResource(R.string.booking_center_header_description),
                style = MediCareTextStyles.bodyMd,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun PatientBookingComposer(
    doctors: List<DoctorSummary>,
    selectedDoctorId: Long?,
    currentProfileId: Long?,
    requestType: BookingRequestType,
    preferredSchedule: String,
    patientNote: String,
    isSubmitting: Boolean,
    onDoctorSelected: (Long) -> Unit,
    onTypeSelected: (BookingRequestType) -> Unit,
    onPreferredScheduleChanged: (String) -> Unit,
    onPatientNoteChanged: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val canSubmit = !isSubmitting &&
        currentProfileId != null &&
        selectedDoctorId != null &&
        patientNote.isNotBlank()

    Card(
        colors = CardDefaults.cardColors(containerColor = PageBackground),
        shape = RoundedCornerShape(AppRadius.lg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            SectionHeader(
                title = stringResource(R.string.booking_center_patient_composer_title),
                subtitle = if (currentProfileId != null) {
                    stringResource(R.string.booking_center_profile_active_hint, currentProfileId)
                } else {
                    stringResource(R.string.booking_center_profile_missing_hint)
                }
            )

            Text(
                text = stringResource(R.string.booking_center_select_doctor),
                style = MediCareTextStyles.labelMd,
                color = TextPrimary
            )
            if (doctors.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.booking_center_no_doctor_title),
                    subtitle = stringResource(R.string.booking_center_no_doctor_description)
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    items(doctors, key = { it.id }) { doctor ->
                        DoctorChipCard(
                            doctor = doctor,
                            selected = doctor.id == selectedDoctorId,
                            onClick = { onDoctorSelected(doctor.id) }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                FilterChip(
                    selected = requestType == BookingRequestType.OFFLINE_CLINIC,
                    onClick = { onTypeSelected(BookingRequestType.OFFLINE_CLINIC) },
                    label = { Text(stringResource(R.string.booking_center_in_person_visit)) }
                )
                FilterChip(
                    selected = requestType == BookingRequestType.ONLINE_CHAT,
                    onClick = { onTypeSelected(BookingRequestType.ONLINE_CHAT) },
                    label = { Text(stringResource(R.string.booking_center_online_consultation)) }
                )
            }

            OutlinedTextField(
                value = preferredSchedule,
                onValueChange = onPreferredScheduleChanged,
                label = { Text(stringResource(R.string.booking_center_preferred_schedule_label)) },
                placeholder = { Text(stringResource(R.string.booking_center_preferred_schedule_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )

            OutlinedTextField(
                value = patientNote,
                onValueChange = onPatientNoteChanged,
                label = { Text(stringResource(R.string.booking_center_patient_need_label)) },
                placeholder = { Text(stringResource(R.string.booking_center_patient_need_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3
            )
            if (patientNote.isBlank()) {
                Text(
                    text = stringResource(R.string.booking_center_patient_need_required),
                    style = MediCareTextStyles.bodySm,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = onSubmit,
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.width(18.dp).height(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(stringResource(R.string.booking_center_submit_request))
                }
            }
        }
    }
}

@Composable
private fun DoctorChipCard(
    doctor: DoctorSummary,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(220.dp)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(AppRadius.lg)
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = doctor.fullName,
                style = MediCareTextStyles.labelMd,
                color = TextPrimary
            )
            Text(
                text = doctor.specialty ?: stringResource(R.string.booking_center_specialty_unknown),
                style = MediCareTextStyles.bodySm,
                color = TextSecondary
            )
            Text(
                text = doctor.hospitalName ?: stringResource(R.string.booking_center_facility_unknown),
                style = MediCareTextStyles.bodySm,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun PatientBookingCard(
    booking: BookingResponse,
    onOpenAppointments: (Long) -> Unit,
    onCancel: () -> Unit
) {
    BookingCardShell(booking = booking) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (booking.status == BookingStatus.APPROVED && booking.appointmentId != null) {
                val targetProfileId = booking.healthProfileId?.takeIf { it > 0L }
                Button(
                    onClick = { targetProfileId?.let(onOpenAppointments) },
                    modifier = Modifier.weight(1f),
                    enabled = targetProfileId != null
                ) {
                    Text(stringResource(R.string.booking_center_open_appointments))
                }
            }
            if (booking.status == BookingStatus.PENDING || booking.status == BookingStatus.APPROVED) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.booking_center_cancel_request))
                }
            }
        }
    }
}

@Composable
private fun DoctorBookingCard(
    booking: BookingResponse,
    onConfirm: () -> Unit,
    onReject: () -> Unit,
    onCancel: () -> Unit
) {
    BookingCardShell(booking = booking) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            if (booking.status == BookingStatus.PENDING || booking.status == BookingStatus.APPROVED) {
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        stringResource(
                            if (booking.status == BookingStatus.APPROVED) {
                                R.string.booking_center_update_schedule
                            } else {
                                R.string.booking_center_confirm_schedule
                            }
                        )
                    )
                }
            }
            if (booking.status == BookingStatus.PENDING) {
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.booking_center_reject))
                }
            }
            if (booking.status == BookingStatus.APPROVED) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.booking_center_cancel_schedule))
                }
            }
        }
    }
}

@Composable
private fun BookingCardShell(
    booking: BookingResponse,
    footer: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = PageBackground),
        shape = RoundedCornerShape(AppRadius.lg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = booking.patientFullName,
                        style = MediCareTextStyles.titleMd,
                        color = TextPrimary
                    )
                    Text(
                        text = booking.doctorFullName
                            ?.takeIf { it.isNotBlank() }
                            ?.let { stringResource(R.string.booking_center_doctor_prefix, it) }
                            ?: stringResource(R.string.booking_center_doctor_pending),
                        style = MediCareTextStyles.bodyMd,
                        color = TextSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .background(Color(0xFFEFF6FF), RoundedCornerShape(AppRadius.sm))
                        .padding(horizontal = AppSpacing.sm, vertical = 6.dp)
                ) {
                    Text(
                        text = statusLabel(booking.status),
                        style = MediCareTextStyles.labelSm,
                        color = PrimaryBlue
                    )
                }
            }

            booking.healthProfileName?.takeIf { it.isNotBlank() }?.let { MetaRow(stringResource(R.string.booking_center_profile), it) }
            MetaRow(
                stringResource(R.string.booking_center_type),
                stringResource(
                    if (booking.requestType == BookingRequestType.ONLINE_CHAT) {
                        R.string.booking_center_online_consultation
                    } else {
                        R.string.booking_center_in_person_visit
                    }
                )
            )
            booking.doctorSpecialty?.takeIf { it.isNotBlank() }?.let { MetaRow(stringResource(R.string.booking_center_specialty), it) }
            booking.doctorHospitalName?.takeIf { it.isNotBlank() }?.let { MetaRow(stringResource(R.string.booking_center_facility), it) }
            booking.preferredTimeNote?.takeIf { it.isNotBlank() }?.let { MetaRow(stringResource(R.string.booking_center_preferred_time), it) }
            booking.note.takeIf { it.isNotBlank() }?.let { MetaRow(stringResource(R.string.booking_center_request), it) }
            booking.scheduledAt?.let { MetaRow(stringResource(R.string.booking_center_confirmed_schedule), formatSchedule(it)) }
            booking.confirmedLocation?.takeIf { it.isNotBlank() }?.let { MetaRow(stringResource(R.string.booking_center_location), it) }
            booking.confirmedNote?.takeIf { it.isNotBlank() }?.let { MetaRow(stringResource(R.string.booking_center_doctor_note), it) }
            booking.rejectReason?.takeIf { it.isNotBlank() }?.let { MetaRow(stringResource(R.string.booking_center_rejection_reason), it) }
            booking.cancellationReason?.takeIf { it.isNotBlank() }?.let { MetaRow(stringResource(R.string.booking_center_cancellation_reason), it) }
            if (booking.appointmentId != null && booking.status == BookingStatus.APPROVED) {
                MetaRow(
                    stringResource(R.string.booking_center_schedule_sync),
                    stringResource(R.string.booking_center_schedule_synced, booking.appointmentId)
                )
            }

            footer()
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MediCareTextStyles.labelSm,
            color = TextSecondary
        )
        Text(
            text = value,
            style = MediCareTextStyles.bodyMd,
            color = TextPrimary
        )
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MediCareTextStyles.titleMd,
            color = TextPrimary
        )
        Text(
            text = subtitle,
            style = MediCareTextStyles.bodyMd,
            color = TextSecondary
        )
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(AppRadius.lg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = title,
                style = MediCareTextStyles.titleMd,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MediCareTextStyles.bodyMd,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun StatusBanner(
    error: String?,
    message: String?,
    loading: Boolean
) {
    when {
        loading -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(AppRadius.lg)
            ) {
                Text(
                    text = stringResource(R.string.booking_center_updating_schedule),
                    modifier = Modifier.padding(AppSpacing.md),
                    style = MediCareTextStyles.bodyMd,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        error != null -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(AppRadius.lg)
            ) {
                Text(
                    text = error,
                    modifier = Modifier.padding(AppSpacing.md),
                    style = MediCareTextStyles.bodyMd,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        message != null -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(AppRadius.lg)
            ) {
                Text(
                    text = message,
                    modifier = Modifier.padding(AppSpacing.md),
                    style = MediCareTextStyles.bodyMd,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun ConfirmScheduleDialog(
    booking: BookingResponse,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    val context = LocalContext.current
    val zoneId = remember { ZoneId.systemDefault() }
    val initialDateTime = remember(booking.scheduledAt) {
        booking.scheduledAt?.let {
            runCatching { Instant.parse(it).atZone(zoneId).toLocalDateTime() }.getOrNull()
        } ?: LocalDateTime.now().plusDays(1)
    }
    var selectedDate by remember(booking.id) { mutableStateOf(initialDateTime.toLocalDate()) }
    var selectedTime by remember(booking.id) { mutableStateOf(initialDateTime.toLocalTime().withSecond(0).withNano(0)) }
    var confirmedLocation by remember(booking.id) { mutableStateOf(booking.confirmedLocation.orEmpty()) }
    var confirmedNote by remember(booking.id) { mutableStateOf(booking.confirmedNote.orEmpty()) }
    val scheduledAtLocal = LocalDateTime.of(selectedDate, selectedTime)
    val scheduledAt = scheduledAtLocal.atZone(zoneId).toInstant()
    val validationError = BookingScheduleValidation.validate(
        scheduledAtIso = scheduledAt.toString(),
        requestType = booking.requestType,
        confirmedLocation = confirmedLocation,
        confirmedNote = confirmedNote
    )

    val datePickerDialog = remember(selectedDate) {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                selectedDate = LocalDate.of(year, month + 1, dayOfMonth)
            },
            selectedDate.year,
            selectedDate.monthValue - 1,
            selectedDate.dayOfMonth
        ).apply {
            datePicker.minDate = LocalDate.now().atStartOfDay(zoneId).toInstant().toEpochMilli()
        }
    }

    val timePickerDialog = remember(selectedTime) {
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                selectedTime = LocalTime.of(hourOfDay, minute)
            },
            selectedTime.hour,
            selectedTime.minute,
            true
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(scheduledAt.toString(), confirmedLocation, confirmedNote)
                },
                enabled = validationError == null
            ) {
                Text(stringResource(R.string.doctor_workspace_save_schedule))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.doctor_workspace_close))
            }
        },
        title = {
            Text(
                stringResource(
                    if (booking.status == BookingStatus.APPROVED) {
                        R.string.doctor_workspace_update_schedule_title
                    } else {
                        R.string.doctor_workspace_confirm_schedule_title
                    }
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                OutlinedTextField(
                    value = selectedDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                    onValueChange = {},
                    label = { Text(stringResource(R.string.doctor_workspace_date_label)) },
                    readOnly = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { datePickerDialog.show() }
                )
                OutlinedTextField(
                    value = selectedTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                    onValueChange = {},
                    label = { Text(stringResource(R.string.doctor_workspace_time_label)) },
                    readOnly = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { timePickerDialog.show() }
                )
                OutlinedTextField(
                    value = confirmedLocation,
                    onValueChange = { confirmedLocation = it },
                    label = {
                        Text(
                            stringResource(
                                if (booking.requestType == BookingRequestType.ONLINE_CHAT) {
                                    R.string.doctor_workspace_online_location_label
                                } else {
                                    R.string.doctor_workspace_offline_location_label
                                }
                            )
                        )
                    },
                    placeholder = {
                        Text(
                            stringResource(
                                if (booking.requestType == BookingRequestType.ONLINE_CHAT) {
                                    R.string.booking_center_confirmed_location_online_hint
                                } else {
                                    R.string.doctor_workspace_offline_location_hint
                                }
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (booking.requestType == BookingRequestType.OFFLINE_CLINIC && confirmedLocation.isBlank()) {
                    Text(BookingScheduleValidation.LOCATION_REQUIRED_MESSAGE, color = MaterialTheme.colorScheme.error)
                }
                OutlinedTextField(
                    value = confirmedNote,
                    onValueChange = { confirmedNote = it },
                    label = { Text(stringResource(R.string.doctor_workspace_extra_guidance_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                if (validationError == BookingScheduleValidation.PAST_TIME_MESSAGE) {
                    Text(BookingScheduleValidation.PAST_TIME_MESSAGE, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}

@Composable
private fun ReasonDialog(
    title: String,
    placeholder: String,
    confirmLabel: String,
    requireReason: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onConfirm(reason) },
                enabled = !requireReason || reason.isNotBlank()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.doctor_workspace_close))
            }
        },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text(placeholder) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3
            )
        }
    )
}

@Composable
private fun statusLabel(status: BookingStatus): String = stringResource(
    when (status) {
        BookingStatus.PENDING -> R.string.booking_center_status_pending
        BookingStatus.APPROVED -> R.string.booking_center_status_approved
        BookingStatus.REJECTED -> R.string.booking_center_status_rejected
        BookingStatus.CANCELLED -> R.string.booking_center_status_cancelled
        BookingStatus.ACTIVE -> R.string.booking_center_status_active
        BookingStatus.COMPLETED -> R.string.booking_center_status_completed
        BookingStatus.RESTRICTED -> R.string.booking_center_status_restricted
    }
)

private fun formatSchedule(iso: String): String {
    return try {
        val instant = Instant.parse(iso)
        val formatter = DateTimeFormatter.ofPattern("HH:mm - dd/MM/yyyy", Locale.forLanguageTag("vi-VN"))
        instant.atZone(ZoneId.systemDefault()).format(formatter)
    } catch (_: Exception) {
        iso
    }
}
