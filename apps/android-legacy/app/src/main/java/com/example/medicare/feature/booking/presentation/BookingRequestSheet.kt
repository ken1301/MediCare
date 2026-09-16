package com.example.medicare.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.booking.domain.model.BookingRequestType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingRequestSheet(
    doctorId: Long,
    onDismissRequest: () -> Unit,
    onSubmitRequest: (doctorId: Long, requestType: BookingRequestType, note: String, preferredTimeNote: String?) -> Unit,
    isLoading: Boolean
) {
    var selectedTypeName by rememberSaveable(doctorId) {
        mutableStateOf(BookingRequestType.ONLINE_CHAT.name)
    }
    val selectedType = runCatching { BookingRequestType.valueOf(selectedTypeName) }
        .getOrDefault(BookingRequestType.ONLINE_CHAT)
    var note by rememberSaveable(doctorId) { mutableStateOf("") }
    var preferredTime by rememberSaveable(doctorId) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                stringResource(com.example.medicare.R.string.booking_request_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(16.dp))

            // Request Type Selection
            Text(stringResource(com.example.medicare.R.string.booking_type_label), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TypeOption(
                    title = stringResource(com.example.medicare.R.string.booking_online_title),
                    description = stringResource(com.example.medicare.R.string.booking_online_description),
                    isSelected = selectedType == BookingRequestType.ONLINE_CHAT,
                    onClick = { selectedTypeName = BookingRequestType.ONLINE_CHAT.name },
                    modifier = Modifier.weight(1f)
                )
                TypeOption(
                    title = stringResource(com.example.medicare.R.string.booking_offline_title),
                    description = stringResource(com.example.medicare.R.string.booking_offline_description),
                    isSelected = selectedType == BookingRequestType.OFFLINE_CLINIC,
                    onClick = { selectedTypeName = BookingRequestType.OFFLINE_CLINIC.name },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Note (Required)
            Text(stringResource(com.example.medicare.R.string.booking_note_label), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 2000) note = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp),
                placeholder = { Text(stringResource(com.example.medicare.R.string.booking_note_placeholder), color = Color(0xFF94A3B8)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryBlue,
                    unfocusedBorderColor = Color(0xFFE2E8F0)
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Preferred Time (Optional)
            Text(stringResource(com.example.medicare.R.string.booking_preferred_time_label), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF334155))
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = preferredTime,
                onValueChange = { if (it.length <= 300) preferredTime = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(com.example.medicare.R.string.booking_preferred_time_placeholder), color = Color(0xFF94A3B8)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryBlue,
                    unfocusedBorderColor = Color(0xFFE2E8F0)
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (note.isNotBlank()) {
                        onSubmitRequest(doctorId, selectedType, note, preferredTime.takeIf { it.isNotBlank() })
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                enabled = !isLoading && note.isNotBlank()
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text(stringResource(com.example.medicare.R.string.booking_submit), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TypeOption(
    title: String,
    description: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isSelected) PrimaryBlue else Color(0xFFE2E8F0)
    val bgColor = if (isSelected) Color(0xFFF0F9FF) else Color.White

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.Circle,
            contentDescription = null,
            tint = if (isSelected) PrimaryBlue else Color(0xFF94A3B8),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
            Text(description, fontSize = 11.sp, color = Color(0xFF64748B))
        }
    }
}
