package com.example.medicare.feature.medical.presentation

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.dashboard.presentation.DashboardState
import com.example.medicare.feature.dashboard.domain.model.Member
import com.example.medicare.feature.dashboard.presentation.DashboardViewModel
import com.example.medicare.feature.medical.PRACTICAL_MEDICINE_UNITS
import com.example.medicare.feature.medical.data.remote.MedicineUnit
import com.example.medicare.feature.medical.formatQuantity
import com.example.medicare.feature.medical.getDisplayName
import com.example.medicare.feature.medical.hasValidDecimalScale
import com.example.medicare.feature.medical.parseMedicineUnit
import com.example.medicare.feature.medical.sanitizeDecimalInput
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun resolveMedicationProfileId(member: Member): Long? = member.profileId?.takeIf { it > 0L }

private val medicineUnitStateSaver = Saver<MutableState<MedicineUnit>, String>(
    save = { it.value.name },
    restore = { value ->
        mutableStateOf(runCatching { MedicineUnit.valueOf(value) }.getOrDefault(MedicineUnit.TABLET))
    }
)

@Composable
fun AddMedicineScheduleScreen(
    dashboardViewModel: DashboardViewModel,
    medicineViewModel: MedicineViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val selectMemberMedicineMessage = stringResource(R.string.medicine_schedule_select_member_medicine)
    val saveSuccessMessage = stringResource(R.string.medicine_schedule_save_success)
    val dashboardState by dashboardViewModel.dashboardState.collectAsState()
    val cabinetState by medicineViewModel.cabinetState.collectAsState()
    val isActionLoading by medicineViewModel.isActionLoading.collectAsState()

    val members = remember(dashboardState) {
        (dashboardState as? DashboardState.Success)?.data?.members.orEmpty()
            .filter { resolveMedicationProfileId(it) != null }
    }
    val medicines = remember(cabinetState) {
        (cabinetState as? CabinetState.Success)?.medicines.orEmpty()
    }

    var selectedMemberId by rememberSaveable { mutableStateOf(members.firstOrNull()?.profileId?.toString() ?: "") }
    var selectedMedicineId by rememberSaveable { mutableLongStateOf(medicines.firstOrNull()?.id ?: -1L) }
    var doseQuantity by rememberSaveable { mutableStateOf("1") }
    var selectedDoseUnit by rememberSaveable(saver = medicineUnitStateSaver) {
        val initialMed = medicines.firstOrNull()
        mutableStateOf(initialMed?.inventoryUnit ?: parseMedicineUnit(initialMed?.unit) ?: MedicineUnit.TABLET)
    }

    LaunchedEffect(members) {
        if (members.none { it.profileId?.toString() == selectedMemberId }) {
            selectedMemberId = members.firstOrNull()?.profileId?.toString() ?: ""
        }
    }

    LaunchedEffect(medicines) {
        val currentMed = medicines.find { it.id == selectedMedicineId }
        if (currentMed == null) {
            val fallbackMed = medicines.firstOrNull()
            selectedMedicineId = fallbackMed?.id ?: -1L
            if (fallbackMed != null) {
                selectedDoseUnit = fallbackMed.inventoryUnit
                    ?: parseMedicineUnit(fallbackMed.unit)
                    ?: MedicineUnit.TABLET
            }
        }
    }
    var dosage by rememberSaveable { mutableStateOf("") }
    var frequency by rememberSaveable { mutableStateOf("2") }
    var startDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var endDate by rememberSaveable { mutableStateOf(LocalDate.now().plusDays(6).toString()) }
    var notes by rememberSaveable { mutableStateOf("") }

    val parsedDoseQuantity = doseQuantity.toDoubleOrNull()
    val parsedFrequency = frequency.toIntOrNull()
    val parsedStartDate = remember(startDate) { runCatching { LocalDate.parse(startDate) }.getOrNull() }
    val parsedEndDate = remember(endDate) { runCatching { LocalDate.parse(endDate) }.getOrNull() }
    val validationError = validateMedicationScheduleInput(
        selectedMemberId = selectedMemberId,
        selectedMedicineId = selectedMedicineId,
        doseQuantity = parsedDoseQuantity,
        doseUnit = selectedDoseUnit,
        dosage = dosage,
        frequencyValue = parsedFrequency,
        startDate = parsedStartDate,
        endDate = parsedEndDate,
    )
    val canSubmit = validationError == null && !isActionLoading

    val showDatePicker: (String, LocalDate?, (String) -> Unit) -> Unit = { initialDateStr, minDate, onDateSelected ->
        val formatter = DateTimeFormatter.ISO_LOCAL_DATE
        val initialDate = runCatching { LocalDate.parse(initialDateStr, formatter) }
            .getOrElse { minDate ?: LocalDate.now() }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val selected = LocalDate.of(year, month + 1, dayOfMonth)
                onDateSelected(selected.format(formatter))
            },
            initialDate.year,
            initialDate.monthValue - 1,
            initialDate.dayOfMonth,
        ).apply {
            val minimumDate = minDate ?: LocalDate.now()
            datePicker.minDate = minimumDate
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.ime),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.offset(x = (-8).dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        tint = PrimaryBlue,
                    )
                }
                Text(
                    text = stringResource(R.string.medicine_schedule_manage_section),
                    color = PrimaryBlue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                )
            }
            Text(
                text = stringResource(R.string.medicine_schedule_create_title),
                color = Color(0xFF0F172A),
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = stringResource(R.string.medicine_schedule_create_description),
                color = Color(0xFF64748B),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.medicine_schedule_family_members), color = Color(0xFF475569), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                if (members.isEmpty()) {
                    Text(stringResource(R.string.medicine_schedule_loading_members), color = Color(0xFF64748B), fontSize = 13.sp)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(members) { member ->
                            val safeId = member.profileId?.toString() ?: return@items
                            val selected = safeId == selectedMemberId
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (selected) Color.White else Color(0xFFEDF2F7))
                                    .selectable(selected = selected, role = Role.RadioButton) { selectedMemberId = safeId }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFDBEAFE)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        member.name.take(1),
                                        color = PrimaryBlue,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Black,
                                    )
                                }
                                Text(
                                    text = member.name,
                                    color = if (selected) PrimaryBlue else Color(0xFF64748B),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.medicine_schedule_select_medicine), color = Color(0xFF475569), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (medicines.isEmpty()) {
                            Text(
                                stringResource(R.string.medicine_schedule_empty_medicines),
                                color = Color(0xFF64748B),
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 10.dp),
                            )
                        } else {
                            medicines.forEach { medicine ->
                                val safeMedId = medicine.id
                                val selected = safeMedId == selectedMedicineId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (selected) Color(0xFFEFF6FF) else Color.Transparent)
                                        .selectable(selected = selected, role = Role.RadioButton) {
                                            selectedMedicineId = safeMedId
                                            val unit = medicine.inventoryUnit ?: parseMedicineUnit(medicine.unit)
                                            if (unit != null) {
                                                selectedDoseUnit = unit
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFE8F1FF)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Default.Medication,
                                            contentDescription = null,
                                            tint = PrimaryBlue,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.padding(start = 12.dp)) {
                                        Text(
                                            medicine.medicineName,
                                            color = Color(0xFF0F172A),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        val formattedQty = formatQuantity(medicine.quantity)
                                        val displayUnit = medicine.inventoryUnit?.getDisplayName() ?: medicine.unit
                                        Text(
                                            "$formattedQty $displayUnit",
                                            color = Color(0xFF64748B),
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ScheduleInput(
                        label = stringResource(R.string.medicine_schedule_dose_per_time),
                        value = doseQuantity,
                        onValueChange = { doseQuantity = sanitizeDecimalInput(it) },
                        placeholder = stringResource(R.string.medicine_schedule_dose_per_time_hint),
                        leadingIcon = Icons.Default.Medication,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.medicine_schedule_dose_unit), color = PrimaryBlue, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PRACTICAL_MEDICINE_UNITS.forEach { item ->
                                val selected = item.unit == selectedDoseUnit
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) PrimaryBlue else Color(0xFFEDF2F7))
                                        .selectable(selected = selected, role = Role.RadioButton) { selectedDoseUnit = item.unit }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = item.label,
                                        color = if (selected) Color.White else Color(0xFF0F172A),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                    ScheduleInput(
                        label = stringResource(R.string.medicine_schedule_dosage_label),
                        value = dosage,
                        onValueChange = { dosage = it },
                        placeholder = stringResource(R.string.medicine_schedule_dosage_hint),
                    )
                    ScheduleInput(
                        label = stringResource(R.string.medicine_schedule_frequency_label),
                        value = frequency,
                        onValueChange = { frequency = it.filter(Char::isDigit) },
                        leadingIcon = Icons.Default.Person,
                    )
                    ScheduleInput(
                        label = stringResource(R.string.medicine_schedule_start_date_label),
                        value = startDate,
                        onValueChange = { startDate = it },
                        leadingIcon = Icons.Default.CalendarToday,
                        onClick = {
                            showDatePicker(startDate, LocalDate.now()) { selected ->
                                startDate = selected
                                val selectedDate = LocalDate.parse(selected)
                                if (parsedEndDate != null && parsedEndDate.isBefore(selectedDate)) {
                                    endDate = selected
                                }
                            }
                        },
                    )
                    ScheduleInput(
                        label = stringResource(R.string.medicine_schedule_end_date_label),
                        value = endDate,
                        onValueChange = { endDate = it },
                        leadingIcon = Icons.Default.AccessTime,
                        onClick = {
                            showDatePicker(endDate, parsedStartDate ?: LocalDate.now()) { selected ->
                                endDate = selected
                            }
                        },
                    )
                    ScheduleInput(
                        label = stringResource(R.string.medicine_schedule_notes_label),
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = stringResource(R.string.medicine_schedule_notes_hint),
                        leadingIcon = Icons.Default.LocalHospital,
                    )
                }
            }

            validationError?.let { message ->
                Text(
                    text = message,
                    color = Color(0xFFC62828),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        Button(
            onClick = {
                val chosenMemberId = selectedMemberId.toLongOrNull()
                val chosenMedicine = medicines.find { it.id == selectedMedicineId }
                if (validationError != null) {
                    Toast.makeText(context, validationError, Toast.LENGTH_SHORT).show()
                    return@Button
                }
                if (chosenMemberId == null || chosenMedicine == null) {
                    Toast.makeText(context, selectMemberMedicineMessage, Toast.LENGTH_SHORT).show()
                    return@Button
                }
                medicineViewModel.createSchedule(
                    profileId = chosenMemberId,
                    medicineName = chosenMedicine.medicineName,
                    dosage = dosage.ifBlank { "1 viên" },
                    doseQuantity = parsedDoseQuantity,
                    doseUnit = selectedDoseUnit,
                    timesPerDay = parsedFrequency ?: 1,
                    startDate = startDate,
                    endDate = endDate,
                    notes = notes,
                    onSuccess = {
                        Toast.makeText(context, saveSuccessMessage, Toast.LENGTH_SHORT).show()
                        onBack()
                    },
                    onError = { error ->
                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    },
                )
            },
            enabled = canSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .height(56.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
        ) {
            if (isActionLoading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.medicine_schedule_save), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

internal fun validateMedicationScheduleInput(
    selectedMemberId: String,
    selectedMedicineId: Long,
    doseQuantity: Double?,
    doseUnit: MedicineUnit?,
    dosage: String,
    frequencyValue: Int?,
    startDate: LocalDate?,
    endDate: LocalDate?,
    today: LocalDate = LocalDate.now(),
): String? {
    if (selectedMemberId.toLongOrNull() == null) {
        return "Vui lòng chọn thành viên cần uống thuốc."
    }
    if (selectedMedicineId <= 0L) {
        return "Vui lòng chọn thuốc từ tủ thuốc."
    }
    if (doseQuantity == null || !doseQuantity.isFinite() || doseQuantity <= 0.0) {
        return "Liều lượng phải lớn hơn 0."
    }
    if (!hasValidDecimalScale(doseQuantity, 3)) {
        return "Liều lượng chỉ cho phép tối đa 3 chữ số thập phân."
    }
    if (doseUnit == null) {
        return "Vui lòng chọn đơn vị liều dùng."
    }
    if (dosage.isBlank()) {
        return "Vui lòng nhập liều dùng."
    }
    if (frequencyValue == null || frequencyValue !in 1..3) {
        return "Số lần uống mỗi ngày chỉ hỗ trợ từ 1 đến 3 lần."
    }
    if (startDate == null || endDate == null) {
        return "Ngày bắt đầu và kết thúc phải đúng định dạng."
    }
    if (startDate.isBefore(today)) {
        return "Ngày bắt đầu không được nằm trong quá khứ."
    }
    if (endDate.isBefore(startDate)) {
        return "Ngày kết thúc không được trước ngày bắt đầu."
    }
    return null
}

@Composable
private fun ScheduleInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = PrimaryBlue, fontSize = 10.sp, fontWeight = FontWeight.Black)
        Box(
            modifier = if (onClick != null) {
                Modifier
                    .clickable(role = Role.Button) { onClick() }
                    .semantics { contentDescription = label }
            } else Modifier,
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { if (placeholder.isNotBlank()) Text(placeholder) },
                leadingIcon = if (leadingIcon != null) {
                    {
                        Icon(
                            leadingIcon,
                            contentDescription = null,
                            tint = Color(0xFFCBD5E1),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                enabled = onClick == null,
                readOnly = onClick != null,
                colors = if (onClick != null) {
                    OutlinedTextFieldDefaults.colors(
                        disabledTextColor = Color(0xFF0F172A),
                        disabledBorderColor = Color(0xFFCBD5E1),
                        disabledLeadingIconColor = Color(0xFFCBD5E1),
                    )
                } else {
                    OutlinedTextFieldDefaults.colors()
                },
            )
        }
    }
}
