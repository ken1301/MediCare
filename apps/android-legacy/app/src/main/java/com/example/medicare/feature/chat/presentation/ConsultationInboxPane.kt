package com.example.medicare.feature.chat.presentation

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.medicare.MediCareApplication
import com.example.medicare.R
import com.example.medicare.core.presentation.components.MediCareAvatar
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.booking.domain.model.BookingStatus
import com.example.medicare.feature.booking.domain.model.ConsultationThreadInboxResponse
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun ConsultationInboxPane(
    onNavigateToConsultationRoom: (Long) -> Unit
) {
    val context = LocalContext.current
    val application = context.applicationContext as MediCareApplication
    val currentUserId = application.secureSessionManager.getUserId()
    val viewModel: ConsultationInboxViewModel = viewModel(
        factory = ConsultationInboxViewModel.Factory(application.bookingRepository)
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadInbox()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        when {
            uiState.isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = PrimaryBlue)
            }

            uiState.error != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(46.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.consultation_inbox_load_error_title),
                        color = Color(0xFF0F172A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = uiState.error.orEmpty(),
                        color = Color(0xFF64748B),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = viewModel::refresh,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.common_retry), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            uiState.threads.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = stringResource(R.string.consultation_inbox_empty_icon),
                        modifier = Modifier.size(48.dp),
                        tint = Color(0xFFCBD5E1)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.consultation_inbox_empty_title),
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF475569),
                        fontSize = 18.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.consultation_inbox_empty_message),
                        color = Color(0xFF64748B),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                val active = uiState.threads.filter { it.status == BookingStatus.ACTIVE || it.status == BookingStatus.APPROVED }
                val restricted = uiState.threads.filter { it.status == BookingStatus.RESTRICTED }
                val completed = uiState.threads.filter { it.status == BookingStatus.COMPLETED }
                val others = uiState.threads.filterNot { thread ->
                    thread in active || thread in restricted || thread in completed
                }

                val listState = rememberLazyListState()
                LaunchedEffect(listState, uiState.threads.size, uiState.isLoadingMore) {
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                        .distinctUntilChanged()
                        .collect { lastVisibleIndex ->
                            if (lastVisibleIndex >= listState.layoutInfo.totalItemsCount - 4) {
                                viewModel.loadMore()
                            }
                        }
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (active.isNotEmpty()) {
                        item {
                            SectionHeader(label = stringResource(R.string.consultation_inbox_active_section), color = Color(0xFF22C55E))
                        }
                        items(active, key = { it.id }) { thread ->
                            ConsultationThreadCard(
                                thread = thread,
                                currentUserId = currentUserId,
                                onClick = { onNavigateToConsultationRoom(thread.latestBookingId) }
                            )
                        }
                    }

                    if (restricted.isNotEmpty()) {
                        item {
                            SectionHeader(label = stringResource(R.string.consultation_inbox_restricted_section), color = Color(0xFFF59E0B))
                        }
                        items(restricted, key = { it.id }) { thread ->
                            ConsultationThreadCard(
                                thread = thread,
                                currentUserId = currentUserId,
                                onClick = { onNavigateToConsultationRoom(thread.latestBookingId) }
                            )
                        }
                    }

                    if (completed.isNotEmpty()) {
                        item {
                            SectionHeader(label = stringResource(R.string.consultation_inbox_completed_section), color = Color(0xFF64748B))
                        }
                        items(completed, key = { it.id }) { thread ->
                            ConsultationThreadCard(
                                thread = thread,
                                currentUserId = currentUserId,
                                onClick = { onNavigateToConsultationRoom(thread.latestBookingId) }
                            )
                        }
                    }

                    if (others.isNotEmpty()) {
                        item {
                            SectionHeader(label = stringResource(R.string.consultation_inbox_other_section), color = Color(0xFF64748B))
                        }
                        items(others, key = { it.id }) { thread ->
                            ConsultationThreadCard(
                                thread = thread,
                                currentUserId = currentUserId,
                                onClick = { onNavigateToConsultationRoom(thread.latestBookingId) }
                            )
                        }
                    }

                    if (uiState.isLoadingMore) {
                        item(key = "consultation-inbox-pagination-loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = PrimaryBlue)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(label: String, color: Color) {
    Text(
        text = label,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
fun ConsultationThreadCard(
    thread: ConsultationThreadInboxResponse,
    currentUserId: Long?,
    onClick: () -> Unit
) {
    val isPatient = currentUserId != null && thread.patientId == currentUserId
    val counterpartName = if (isPatient) {
        thread.doctorFullName.ifBlank { stringResource(R.string.consultation_inbox_default_doctor) }.let { "BS. $it" }
    } else {
        thread.patientFullName.ifBlank { stringResource(R.string.consultation_inbox_default_patient) }
    }

    val counterpartAvatar = if (isPatient) {
        thread.doctorAvatarUrl
    } else {
        thread.patientAvatarUrl
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediCareAvatar(
                avatarUrl = counterpartAvatar,
                displayName = counterpartName,
                contentDescription = stringResource(R.string.consultation_inbox_avatar, counterpartName),
                modifier = Modifier.size(52.dp),
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = counterpartName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    val (statusColor, statusText) = thread.status.toInboxStatus()
                    if (statusText.isNotBlank()) {
                        Text(
                            text = statusText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = statusColor,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = when (thread.status) {
                        BookingStatus.COMPLETED -> stringResource(R.string.consultation_inbox_completed_hint)
                        BookingStatus.RESTRICTED -> stringResource(R.string.consultation_inbox_restricted_hint)
                        BookingStatus.ACTIVE -> stringResource(R.string.consultation_inbox_active_hint)
                        BookingStatus.APPROVED -> stringResource(R.string.consultation_inbox_approved_hint)
                        else -> stringResource(R.string.consultation_inbox_other_hint)
                    },
                    color = if (thread.status == BookingStatus.RESTRICTED) Color(0xFFF59E0B) else Color(0xFF64748B),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BookingStatus.toInboxStatus(): Pair<Color, String> {
    return when (this) {
        BookingStatus.APPROVED -> Color(0xFF22C55E) to stringResource(R.string.consultation_status_approved)
        BookingStatus.ACTIVE -> Color(0xFF3B82F6) to stringResource(R.string.consultation_status_active)
        BookingStatus.COMPLETED -> Color(0xFF64748B) to stringResource(R.string.consultation_status_completed)
        BookingStatus.RESTRICTED -> Color(0xFFF59E0B) to stringResource(R.string.consultation_status_restricted)
        BookingStatus.CANCELLED -> Color(0xFFDC2626) to stringResource(R.string.consultation_status_cancelled)
        BookingStatus.REJECTED -> Color(0xFFDC2626) to stringResource(R.string.consultation_status_rejected)
        BookingStatus.PENDING -> Color(0xFF64748B) to stringResource(R.string.consultation_status_pending)
    }
}
