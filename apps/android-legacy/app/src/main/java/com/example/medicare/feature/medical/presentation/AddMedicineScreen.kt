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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.medical.PRACTICAL_MEDICINE_UNITS
import com.example.medicare.feature.medical.hasValidDecimalScale
import com.example.medicare.feature.medical.sanitizeDecimalInput
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar

private val BUSINESS_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

@Composable
fun AddMedicineScreen(
    viewModel: MedicineViewModel,
    onBack: () -> Unit,
    onOpenOcrScanner: () -> Unit = {},
) {
    val isActionLoading by viewModel.isActionLoading.collectAsState()
    var name by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("") }
    val practicalUnits = PRACTICAL_MEDICINE_UNITS
    var selectedUnitName by rememberSaveable { mutableStateOf(practicalUnits.first().unit.name) }
    val selectedUnitOption = practicalUnits.firstOrNull { it.unit.name == selectedUnitName }
        ?: practicalUnits.first()
    var expiryDate by rememberSaveable { mutableStateOf("") }
    val selectedExpiryDate = remember(expiryDate) {
        expiryDate.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    val quantityValue = quantity.toDoubleOrNull()
    val isQuantityValid = quantityValue != null &&
        quantityValue.isFinite() &&
        quantityValue > 0.0 &&
        hasValidDecimalScale(quantityValue, 3)
    val canSubmit = name.isNotBlank() &&
        isQuantityValid &&
        selectedExpiryDate != null &&
        !isActionLoading
    val context = LocalContext.current
    val medicineAddSuccessMessage = stringResource(R.string.medicine_add_success)
    val medicineAddErrorTemplate = stringResource(R.string.medicine_add_error)
    val dateFormatter = remember { DateTimeFormatter.ISO_LOCAL_DATE }
    val datePickerDialog = remember(selectedExpiryDate) {
        val initialDate = selectedExpiryDate ?: LocalDate.now(BUSINESS_ZONE)
        val calendar = Calendar.getInstance().apply {
            set(initialDate.year, initialDate.monthValue - 1, initialDate.dayOfMonth)
        }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val date = LocalDate.of(year, month + 1, dayOfMonth)
                expiryDate = date.format(dateFormatter)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH),
        ).apply {
            datePicker.minDate = LocalDate.now(BUSINESS_ZONE)
                .atStartOfDay(BUSINESS_ZONE)
                .toInstant()
                .toEpochMilli()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.ime),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
            }
            Text(
                text = stringResource(R.string.medicine_add_title),
                color = Color(0xFF181C1F),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFF1F5F9))
                    .clickable(onClick = onOpenOcrScanner)
                    .semantics { role = Role.Button }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = PrimaryBlue)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.medicine_scan_auto_title),
                        color = Color(0xFF64748B),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.medicine_scan_auto_description),
                        color = Color(0xFF64748B),
                        fontSize = 12.sp,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.medicine_open_ocr),
                    tint = Color(0xFF94A3B8),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(modifier = Modifier.weight(1f).height(1.dp).background(Color(0xFFBFC7D3)))
                Text(stringResource(R.string.medicine_manual_entry_divider), color = Color(0xFF404751), fontSize = 12.sp)
                Box(modifier = Modifier.weight(1f).height(1.dp).background(Color(0xFFBFC7D3)))
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.medicine_name_required_label)) },
                        placeholder = { Text(stringResource(R.string.medicine_name_placeholder)) },
                        leadingIcon = { Icon(Icons.Default.Medication, contentDescription = null) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = sanitizeDecimalInput(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.medicine_quantity_required_label)) },
                        placeholder = { Text(stringResource(R.string.medicine_quantity_placeholder)) },
                        leadingIcon = { Icon(Icons.Default.FormatListNumbered, contentDescription = null) },
                        singleLine = true,
                        isError = quantity.isNotBlank() && !isQuantityValid,
                        supportingText = {
                            if (quantity.isNotBlank() && !isQuantityValid) {
                                Text(stringResource(R.string.medicine_quantity_invalid))
                            }
                        },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.medicine_unit_label), color = Color(0xFF404751), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            practicalUnits.forEach { item ->
                                val selected = item == selectedUnitOption
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) PrimaryBlue else Color(0xFFE5E8EC))
                                        .clickable { selectedUnitName = item.unit.name }
                                        .semantics { role = Role.Button; this.selected = selected }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = item.label,
                                        color = if (selected) Color.White else Color(0xFF181C1F),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = expiryDate,
                            onValueChange = {},
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.medicine_expiry_required_label)) },
                            placeholder = { Text(stringResource(R.string.medicine_expiry_placeholder)) },
                            leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null) },
                            readOnly = true,
                            singleLine = true,
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(Color.Transparent)
                                .clickable { datePickerDialog.show() }
                        )
                    }
                    Text(
                        text = stringResource(R.string.medicine_expiry_hint),
                        color = Color(0xFF64748B),
                        fontSize = 12.sp,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            Button(
                onClick = {
                    viewModel.addMedicine(
                        name = name.trim(),
                        quantity = quantityValue ?: 0.0,
                        unit = selectedUnitOption.label,
                        inventoryUnit = selectedUnitOption.unit,
                        expiryDate = expiryDate,
                        onSuccess = {
                            Toast.makeText(context, medicineAddSuccessMessage, Toast.LENGTH_SHORT).show()
                            onBack()
                        },
                        onError = { error ->
                            Toast.makeText(context, medicineAddErrorTemplate.format(error), Toast.LENGTH_LONG).show()
                        },
                    )
                },
                enabled = canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryBlue,
                    disabledContainerColor = PrimaryBlue.copy(alpha = 0.5f),
                ),
            ) {
                if (isActionLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.medicine_add_action), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
