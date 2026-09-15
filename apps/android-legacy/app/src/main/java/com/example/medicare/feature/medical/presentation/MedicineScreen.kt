package com.example.medicare.feature.medical.presentation

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.medical.data.remote.CabinetMedicineResponse
import com.example.medicare.feature.medical.formatQuantity
import com.example.medicare.feature.medical.getDisplayName
import com.example.medicare.feature.medical.sanitizeDecimalInput

private enum class CabinetFilter(val labelResId: Int) {
    ALL(R.string.medicine_filter_all),
    EXPIRED(R.string.medicine_filter_expired),
    EXPIRING(R.string.medicine_filter_expiring),
    LOW_STOCK(R.string.medicine_filter_low_stock),
    OUT_OF_STOCK(R.string.medicine_filter_out_of_stock),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicineScreen(
    viewModel: MedicineViewModel,
    refreshTrigger: Int = 0,
    onAddMedicineClick: () -> Unit = {},
    onScheduleClick: () -> Unit = {},
    onAddScheduleClick: () -> Unit = {},
    onOcrClick: () -> Unit = {},
) {
    val cabinetState by viewModel.cabinetState.collectAsState()
    val isActionLoading by viewModel.isActionLoading.collectAsState()
    val actionMessage by viewModel.actionMessage.collectAsState()
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf(CabinetFilter.ALL) }
    var selectedMedicine by remember { mutableStateOf<CabinetMedicineResponse?>(null) }
    var sheetVisible by remember { mutableStateOf(false) }
    var isEditingQuantity by remember { mutableStateOf(false) }
    var quantityDraft by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(refreshTrigger) {
        viewModel.fetchCabinet()
    }

    LaunchedEffect(actionMessage) {
        actionMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.clearActionMessage()
        }
    }

    val filteredMedicines = remember(cabinetState, selectedFilter) {
        val all = (cabinetState as? CabinetState.Success)?.medicines ?: emptyList()
        when (selectedFilter) {
            CabinetFilter.ALL -> all
            CabinetFilter.EXPIRED -> all.filter { it.isExpired }
            CabinetFilter.EXPIRING -> all.filter { it.isExpiring }
            CabinetFilter.OUT_OF_STOCK -> all.filter { it.quantity <= 0.0 }
            CabinetFilter.LOW_STOCK -> all.filter { !it.isExpired && (it.isLowStock || (it.quantity > 0.0 && it.quantity <= 3.0)) }
        }
    }

    val alertCount = remember(cabinetState) {
        val all = (cabinetState as? CabinetState.Success)?.medicines ?: emptyList()
        all.count { it.isExpired || it.isExpiring }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { MedicineHeader(alertCount = alertCount) }

            if (alertCount > 0) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFFFDAD6))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFF93000A))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = pluralStringResource(R.plurals.medicine_alert_count, alertCount, alertCount),
                            color = Color(0xFF93000A),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFF1F5F9))
                        .clickable(onClick = onOcrClick)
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
                            text = stringResource(R.string.medicine_scan_title),
                            color = Color(0xFF64748B),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.medicine_scan_description),
                            color = Color(0xFF64748B),
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.medicine_open_ocr),
                        tint = Color(0xFFBFC7D3),
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickMedicalAction(
                        title = stringResource(R.string.medicine_schedule),
                        icon = Icons.Default.CalendarToday,
                        modifier = Modifier.weight(1f),
                        onClick = onScheduleClick,
                    )
                    QuickMedicalAction(
                        title = stringResource(R.string.medicine_add_schedule),
                        icon = Icons.Default.Notifications,
                        modifier = Modifier.weight(1f),
                        onClick = onAddScheduleClick,
                    )
                }
            }

            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(CabinetFilter.entries, key = { it.name }) { filter ->
                        val selected = selectedFilter == filter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) PrimaryBlue else Color(0xFFE5E8EC))
                                .clickable { selectedFilter = filter }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(filter.labelResId),
                                color = if (selected) Color.White else Color(0xFF181C1F),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            when (val state = cabinetState) {
                is CabinetState.Loading -> item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = PrimaryBlue)
                    }
                }

                is CabinetState.Error -> item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7F7)),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = state.message,
                                color = Color(0xFFC62828),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Button(
                                onClick = viewModel::fetchCabinet,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            ) {
                                Text(stringResource(R.string.common_retry), color = Color.White)
                            }
                        }
                    }
                }

                is CabinetState.Success -> {
                    state.refreshError?.let { message ->
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7F7)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(text = message, color = Color(0xFFC62828), fontSize = 14.sp)
                                    Button(
                                        onClick = viewModel::fetchCabinet,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                    ) {
                                        Text(stringResource(R.string.common_retry), color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text(text = pluralStringResource(R.plurals.medicine_count, filteredMedicines.size, filteredMedicines.size), color = Color(0xFF404751), fontSize = 12.sp)
                    }
                    if (filteredMedicines.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = if (selectedFilter == CabinetFilter.ALL) {
                                            stringResource(R.string.medicine_empty_cabinet)
                                        } else {
                                            stringResource(R.string.medicine_no_filter_match)
                                        },
                                        color = Color(0xFF404751),
                                        fontSize = 14.sp,
                                        fontStyle = FontStyle.Italic,
                                    )
                                    if (selectedFilter == CabinetFilter.ALL) {
                                        Button(
                                            onClick = onAddMedicineClick,
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                        ) {
                                            Text(stringResource(R.string.medicine_add_first), color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredMedicines, key = { it.id }) { medicine ->
                            MedicineCabinetRow(
                                medicine = medicine,
                                onClick = {
                                    selectedMedicine = medicine
                                    quantityDraft = formatQuantity(medicine.quantity)
                                    isEditingQuantity = false
                                    sheetVisible = true
                                },
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { if (!isActionLoading) onAddMedicineClick() },
            containerColor = PrimaryBlue,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 20.dp),
        ) {
            if (isActionLoading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.medicine_add), modifier = Modifier.size(28.dp))
            }
        }
    }

    if (sheetVisible && selectedMedicine != null) {
        ModalBottomSheet(
            onDismissRequest = { sheetVisible = false },
            sheetState = sheetState,
            containerColor = Color.White,
        ) {
            val medicine = selectedMedicine ?: return@ModalBottomSheet
            val displayUnit = medicine.inventoryUnit?.getDisplayName() ?: medicine.unit
            val formattedQty = formatQuantity(medicine.quantity)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.ime)
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = medicine.medicineName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF181C1F),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.medicine_unit_quantity, displayUnit, formattedQty),
                    color = Color(0xFF404751),
                    fontSize = 13.sp,
                )

                if (!isEditingQuantity) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SheetActionRow(
                            icon = Icons.Default.LocalHospital,
                            text = stringResource(R.string.medicine_quick_use, displayUnit),
                            onClick = {
                                val newQty = (medicine.quantity - 1.0).coerceAtLeast(0.0)
                                val rounded = java.math.BigDecimal.valueOf(newQty).setScale(3, java.math.RoundingMode.HALF_UP).toDouble()
                                viewModel.updateMedicineQuantity(medicine.id, rounded)
                                sheetVisible = false
                            },
                        )
                        SheetActionRow(
                            icon = Icons.Default.Edit,
                            text = stringResource(R.string.medicine_edit_quantity),
                            onClick = { isEditingQuantity = true },
                        )
                        SheetActionRow(
                            icon = Icons.Default.Delete,
                            text = stringResource(R.string.medicine_delete),
                            iconTint = Color(0xFFC62828),
                            textColor = Color(0xFFC62828),
                            background = Color(0xFFFFEBEE),
                            onClick = {
                                if (!isActionLoading) {
                                    viewModel.deleteMedicine(medicine.id)
                                    sheetVisible = false
                                }
                            },
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.medicine_new_quantity),
                            color = Color(0xFF404751),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        OutlinedTextField(
                            value = quantityDraft,
                            onValueChange = { quantityDraft = sanitizeDecimalInput(it) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text(stringResource(R.string.medicine_quantity)) },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = { isEditingQuantity = false },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFE5E8EC),
                                    contentColor = Color(0xFF404751),
                                ),
                            ) {
                                Text(stringResource(R.string.common_cancel))
                            }
                            Button(
                                onClick = {
                                    val qty = quantityDraft.toDoubleOrNull() ?: 0.0
                                    val clamped = qty.coerceAtLeast(0.0)
                                    val rounded = java.math.BigDecimal.valueOf(clamped).setScale(3, java.math.RoundingMode.HALF_UP).toDouble()
                                    viewModel.updateMedicineQuantity(medicine.id, rounded)
                                    sheetVisible = false
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            ) {
                                Text(stringResource(R.string.common_save), color = Color.White)
                            }
                        }
                    }
                }

                Button(
                    onClick = { sheetVisible = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Color(0xFF404751),
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, Color(0xFFBFC7D3)),
                ) {
                    Text(stringResource(R.string.common_close))
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun QuickMedicalAction(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF5F8FC))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = title }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = title, color = Color(0xFF181C1F), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MedicineHeader(alertCount: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(R.string.medicine_cabinet_title), color = Color(0xFF181C1F), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Box {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF5F8FC)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Notifications, contentDescription = stringResource(R.string.medicine_cabinet_alert), tint = Color(0xFF404751))
            }
            if (alertCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFBA1A1A)),
                )
            }
        }
    }
}

@Composable
private fun MedicineCabinetRow(
    medicine: CabinetMedicineResponse,
    onClick: () -> Unit,
) {
    val config = remember(medicine) { cabinetStatusConfig(medicine) }
    val displayUnit = medicine.inventoryUnit?.getDisplayName() ?: medicine.unit
    val formattedQty = formatQuantity(medicine.quantity)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = medicine.medicineName }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFCFE5FF)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Medication, contentDescription = null, tint = PrimaryBlue)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = medicine.medicineName, color = Color(0xFF181C1F), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                val expiry = medicine.expiryDate?.let { stringResource(R.string.medicine_expiry_suffix, it) } ?: ""
                Text(
                    text = "$formattedQty $displayUnit$expiry",
                    color = Color(0xFF404751),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(config.background)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(text = stringResource(config.labelResId), color = config.textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private data class CabinetStatusConfig(val labelResId: Int, val background: Color, val textColor: Color)

private fun cabinetStatusConfig(medicine: CabinetMedicineResponse): CabinetStatusConfig {
    return when {
        medicine.isExpired -> CabinetStatusConfig(R.string.medicine_status_expired, Color(0xFFFFDAD6), Color(0xFF93000A))
        medicine.isExpiring -> CabinetStatusConfig(R.string.medicine_status_expiring, Color(0xFFFFF3E0), Color(0xFFE65100))
        medicine.quantity <= 0.0 -> CabinetStatusConfig(R.string.medicine_status_out_of_stock, Color(0xFFECEFF1), Color(0xFF546E7A))
        medicine.isLowStock || (medicine.quantity > 0.0 && medicine.quantity <= 3.0) -> CabinetStatusConfig(R.string.medicine_status_low_stock, Color(0xFFFFF3E0), Color(0xFFE65100))
        else -> CabinetStatusConfig(R.string.medicine_status_ok, Color(0xFFE8F5E9), Color(0xFF2E7D32))
    }
}

@Composable
private fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    iconTint: Color = PrimaryBlue,
    textColor: Color = Color(0xFF181C1F),
    background: Color = Color(0xFFE5E8EC),
    onClick: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = text }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = iconTint)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = text, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
