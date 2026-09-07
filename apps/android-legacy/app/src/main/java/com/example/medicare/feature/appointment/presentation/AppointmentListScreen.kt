package com.example.medicare.feature.appointment.presentation

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.medicare.MediCareApplication
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.PrimaryBlue
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class FilterKey(val labelRes: Int) {
    ALL(R.string.appointment_filter_all),
    UPCOMING(R.string.appointment_filter_upcoming),
    PAST(R.string.appointment_filter_past)
}

private data class AppointmentStatusUi(
    val label: String,
    val textColor: Color,
    val backgroundColor: Color
)

@Composable
fun AppointmentListScreen(
    onBack: () -> Unit,
    onAddAppointment: () -> Unit = {},
    profileId: Long = 0L,
    viewModel: AppointmentViewModel? = null
) {
    val context = LocalContext.current
    val application = context.applicationContext as MediCareApplication

    val vm: AppointmentViewModel = viewModel ?: viewModel(
        factory = AppointmentViewModelFactory(application.appointmentApi)
    )

    val state by vm.appointmentState.collectAsState()
    val actionError by vm.actionError.collectAsState()
    val isActionLoading by vm.isActionLoading.collectAsState()
    var selectedFilter by remember { mutableStateOf(FilterKey.ALL) }
    val resolvedProfileId = remember(profileId) { profileId.takeIf { it > 0L } }
    val hasProfile = resolvedProfileId != null && resolvedProfileId > 0L
    val profileRequiredMessage = stringResource(R.string.appointment_profile_required)

    LaunchedEffect(resolvedProfileId) {
        if (hasProfile) {
            vm.fetchAppointments(resolvedProfileId)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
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
                        text = stringResource(R.string.appointment_list_recheck_title),
                        color = Color(0xFF0F172A),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    items(FilterKey.entries, key = { it.name }) { filter ->
                        val isSelected = selectedFilter == filter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isSelected) PrimaryBlue else Color(0xFFE2E8F0))
                                .clickable { selectedFilter = filter }
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = stringResource(filter.labelRes),
                                color = if (isSelected) Color.White else Color(0xFF0F172A),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            actionError?.let { message ->
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFFFF1F2))
                            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = message,
                            color = Color(0xFFBE123C),
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { resolvedProfileId?.let(vm::fetchAppointments) },
                        ) {
                            Text(stringResource(R.string.common_reload), color = PrimaryBlue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (!hasProfile) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = Color(0xFFCBD5E1)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.appointment_profile_missing_title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            stringResource(R.string.appointment_profile_missing_description),
                            fontSize = 13.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            } else when (val currentState = state) {
                is AppointmentState.Loading -> item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = PrimaryBlue)
                    }
                }

                is AppointmentState.Error -> item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            currentState.message,
                            color = Color(0xFFC62828),
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { vm.fetchAppointments(resolvedProfileId) },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                        ) {
                            Text(stringResource(R.string.common_retry))
                        }
                    }
                }

                is AppointmentState.Empty -> item {
                    EmptyAppointmentState(
                        title = stringResource(R.string.appointment_empty_title),
                        subtitle = stringResource(R.string.appointment_empty_description)
                    )
                }

            is AppointmentState.Success -> {
                    val filteredList = when (selectedFilter) {
                        FilterKey.ALL -> currentState.upcomingAppointments + currentState.appointmentHistory
                        FilterKey.UPCOMING -> currentState.upcomingAppointments
                        FilterKey.PAST -> currentState.appointmentHistory
                    }

                    if (filteredList.isEmpty()) {
                        item {
                            EmptyAppointmentState(
                                title = stringResource(R.string.appointment_filter_empty_title),
                                subtitle = stringResource(R.string.appointment_filter_empty_description)
                            )
                        }
                    } else {
                        items(filteredList, key = { "${it.javaClass.simpleName}_${it.id}" }) { item ->
                            val isUpcoming = item is AppointmentItem.Upcoming
                            val badge = appointmentStatusUi(item.status)
                            val timeText = formatAppointmentDate(item.appointmentDate)
                                ?: if (item is AppointmentItem.History) item.displayDate else ""
                            val location = when (item) {
                                is AppointmentItem.Upcoming -> item.location
                                is AppointmentItem.History -> item.location
                            }?.takeIf { it.isNotBlank() }

                            var showCompleteDialog by remember { mutableStateOf(false) }
                            var showCancelDialog by remember { mutableStateOf(false) }

                            if (showCompleteDialog) {
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { showCompleteDialog = false },
                                    title = { Text(stringResource(R.string.appointment_complete_title)) },
                                    text = { Text(stringResource(R.string.appointment_complete_confirmation)) },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = {
                                            showCompleteDialog = false
                                            vm.completeAppointment(item.id, resolvedProfileId)
                                        }, enabled = !isActionLoading) {
                                            Text(stringResource(R.string.common_confirm), color = PrimaryBlue)
                                        }
                                    },
                                    dismissButton = {
                                        androidx.compose.material3.TextButton(onClick = { showCompleteDialog = false }) {
                                            Text(stringResource(R.string.common_cancel), color = Color.Gray)
                                        }
                                    }
                                )
                            }

                            if (showCancelDialog) {
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { showCancelDialog = false },
                                    title = { Text(stringResource(R.string.appointment_cancel_title)) },
                                    text = { Text(stringResource(R.string.appointment_cancel_confirmation)) },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = {
                                            showCancelDialog = false
                                            vm.cancelAppointment(item.id, resolvedProfileId)
                                        }, enabled = !isActionLoading) {
                                            Text(stringResource(R.string.common_confirm), color = Color(0xFFC62828))
                                        }
                                    },
                                    dismissButton = {
                                        androidx.compose.material3.TextButton(onClick = { showCancelDialog = false }) {
                                            Text(stringResource(R.string.common_cancel), color = Color.Gray)
                                        }
                                    }
                                )
                            }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .then(if (item.status == "CANCELLED") Modifier.alpha(0.72f) else Modifier),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(48.dp)
                                                .height(56.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isUpcoming) Color(0xFFCFE5FF) else Color(0xFFE2E8F0)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                val day = if (isUpcoming) {
                                                    (item as AppointmentItem.Upcoming).dayOfMonth
                                                } else {
                                                    "--"
                                                }
                                                val month = if (isUpcoming) {
                                                    val monthValue = parseAppointmentDate(item.appointmentDate)?.monthValue ?: 1
                                                    "Th${monthValue.toString().padStart(2, '0')}"
                                                } else {
                                                    "--"
                                                }

                                                Text(
                                                    text = day,
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (isUpcoming) PrimaryBlue else Color(0xFF64748B)
                                                )
                                                Text(
                                                    text = month,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isUpcoming) PrimaryBlue else Color(0xFF64748B)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0F172A)
                                            )
                                            Text(
                                                text = item.doctorName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.appointment_doctor_unknown),
                                                fontSize = 13.sp,
                                                color = Color(0xFF64748B)
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(top = 4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.AccessTime,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                    tint = Color(0xFF64748B)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = timeText.ifBlank { item.appointmentDate },
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF64748B)
                                                )
                                            }
                                            location?.let {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(top = 4.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.LocationOn,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(12.dp),
                                                        tint = Color(0xFF64748B)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = it,
                                                        fontSize = 12.sp,
                                                        color = Color(0xFF64748B)
                                                    )
                                                }
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(badge.backgroundColor)
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = badge.label,
                                                color = badge.textColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    if (isUpcoming && item.status == "SCHEDULED") {
                                        androidx.compose.material3.Divider(color = Color(0xFFF1F5F9))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            IconButton(
                                                onClick = { showCancelDialog = true },
                                                enabled = !isActionLoading,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .background(Color(0xFFFEE2E2), RoundedCornerShape(8.dp))
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = stringResource(R.string.appointment_cancel_action),
                                                    tint = Color(0xFFDC2626),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            IconButton(
                                                onClick = { showCompleteDialog = true },
                                                enabled = !isActionLoading,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .background(Color(0xFFDCFCE7), RoundedCornerShape(8.dp))
                                            ) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = stringResource(R.string.appointment_complete_action),
                                                    tint = Color(0xFF16A34A),
                                                    modifier = Modifier.size(20.dp)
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

            item { Spacer(modifier = Modifier.height(90.dp)) }
        }

        FloatingActionButton(
            onClick = {
                if (hasProfile) {
                    onAddAppointment()
                } else {
                    Toast.makeText(
                        context,
                        profileRequiredMessage,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 20.dp)
                .then(if (hasProfile) Modifier else Modifier.alpha(0.55f)),
            containerColor = PrimaryBlue,
            contentColor = Color.White
        ) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.appointment_add_action))
        }
    }
}

@Composable
private fun EmptyAppointmentState(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.CalendarMonth,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = Color(0xFFCBD5E1)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0F172A)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            subtitle,
            fontSize = 13.sp,
            color = Color(0xFF64748B)
        )
    }
}

@Composable
private fun appointmentStatusUi(status: String): AppointmentStatusUi {
    return when (status.uppercase()) {
        "SCHEDULED" -> AppointmentStatusUi(stringResource(R.string.appointment_status_scheduled), Color(0xFF1D4ED8), Color(0xFFDBEAFE))
        "COMPLETED" -> AppointmentStatusUi(stringResource(R.string.appointment_status_completed), Color(0xFF475569), Color(0xFFF1F5F9))
        "CANCELLED" -> AppointmentStatusUi(stringResource(R.string.appointment_status_cancelled), Color(0xFFB91C1C), Color(0xFFFEE2E2))
        else -> AppointmentStatusUi(status, Color(0xFF334155), Color(0xFFE2E8F0))
    }
}

private fun parseAppointmentDate(value: String): ZonedDateTime? {
    return runCatching { ZonedDateTime.parse(value).withZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()
        ?: runCatching { Instant.parse(value).atZone(ZoneId.systemDefault()) }.getOrNull()
}

private fun formatAppointmentDate(value: String): String? {
    val date = parseAppointmentDate(value) ?: return null
    val formatter = DateTimeFormatter.ofPattern("HH:mm - dd/MM/yyyy", Locale.forLanguageTag("vi-VN"))
    return date.format(formatter)
}
