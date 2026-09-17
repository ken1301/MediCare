package com.example.medicare.feature.booking.presentation.consultation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medicare.MediCareApplication
import com.example.medicare.R
import com.example.medicare.core.presentation.components.MediCareAvatar
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.booking.domain.model.BookingStatus
import com.example.medicare.feature.booking.domain.model.ConsultationMessage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsultationRoomScreen(
    bookingId: Long,
    viewModel: ConsultationRoomViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val application = context.applicationContext as MediCareApplication
    val currentUserId = application.secureSessionManager.getUserId() ?: -1L

    val state by viewModel.state.collectAsState()
    var showDoctorMenu by remember { mutableStateOf(false) }
    var showEndSessionDialog by remember { mutableStateOf(false) }
    var showRestrictDialog by remember { mutableStateOf(false) }
    var messageText by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.actionSuccess) {
        state.actionSuccess?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearActionSuccess()
        }
    }

    LaunchedEffect(state.error, state.thread?.id) {
        val message = state.error
        if (message != null && state.thread != null && state.messages.isNotEmpty()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    LaunchedEffect(bookingId) {
        viewModel.loadRoom(bookingId)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    ConsultationRoomTopBarTitle(
                        currentUserId = currentUserId,
                        state = state
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    titleContentColor = Color(0xFF1E293B),
                    navigationIconContentColor = Color(0xFF1E293B)
                ),
                actions = {
                    val thread = state.thread
                    val controllableThread = thread?.takeIf {
                        it.doctorId == currentUserId &&
                            (it.status == BookingStatus.APPROVED ||
                                it.status == BookingStatus.ACTIVE ||
                                it.status == BookingStatus.RESTRICTED)
                    }
                    if (controllableThread != null) {
                        IconButton(
                            onClick = { showDoctorMenu = true },
                            enabled = !state.isActionLoading
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.consultation_options), tint = Color(0xFF1E293B))
                        }
                        DropdownMenu(
                            expanded = showDoctorMenu,
                            onDismissRequest = { showDoctorMenu = false }
                        ) {
                            if (controllableThread.status != BookingStatus.RESTRICTED) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.consultation_restrict_messaging), color = Color(0xFFF59E0B)) },
                                    onClick = {
                                        showDoctorMenu = false
                                        showRestrictDialog = true
                                    }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.consultation_unrestrict_messaging), color = Color(0xFF3B82F6)) },
                                    onClick = {
                                        showDoctorMenu = false
                                        state.thread?.bookingRequestId?.let(viewModel::unrestrictMessaging)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.consultation_end_session_menu), color = Color(0xFF22C55E)) },
                                onClick = {
                                    showDoctorMenu = false
                                    showEndSessionDialog = true
                                }
                            )
                        }
                    }
                }
            )
        },
        containerColor = Color(0xFFF8FAFC)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            val thread = state.thread
            when {
                state.isLoading -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = PrimaryBlue)
                    }
                }

                state.error != null && thread == null -> {
                    ConsultationRoomBlockingError(
                        message = state.error.orEmpty(),
                        onRetry = { viewModel.loadRoom(bookingId) }
                    )
                }

                thread != null -> {
                    if (!state.isConnected && !thread.status.isReadOnlyConsultation()) {
                        Surface(
                            color = Color(0xFFFFF7ED),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.consultation_connection_lost),
                                color = Color(0xFF9A3412),
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when {
                            state.messages.isEmpty() && !state.error.isNullOrBlank() -> {
                                ConsultationHistoryErrorState(
                                    message = state.error.orEmpty(),
                                    onRetry = viewModel::retryMessages
                                )
                            }

                            state.messages.isEmpty() -> {
                                ConsultationEmptyState(thread = thread)
                            }

                            else -> {
                                ConsultationMessagesList(
                                    messages = state.messages,
                                    currentUserId = currentUserId,
                                    threadStatus = thread.status
                                )
                            }
                        }
                    }

                    ConsultationComposer(
                        threadStatus = thread.status,
                        isConnected = state.isConnected,
                        messageText = messageText,
                        onMessageTextChange = { messageText = it },
                        onSend = {
                            if (messageText.isNotBlank()) {
                                val queued = viewModel.sendMessage(messageText)
                                if (queued) {
                                    messageText = ""
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showEndSessionDialog) {
        AlertDialog(
            onDismissRequest = { showEndSessionDialog = false },
            title = { Text(stringResource(R.string.consultation_end_session_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.consultation_end_session_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showEndSessionDialog = false
                        state.thread?.bookingRequestId?.let { activeBookingId ->
                            viewModel.completeConsultation(activeBookingId) {}
                        }
                    },
                    enabled = !state.isActionLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))
                ) { Text(stringResource(R.string.consultation_end_session_confirm)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEndSessionDialog = false }) { Text(stringResource(R.string.common_cancel)) }
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showRestrictDialog) {
        AlertDialog(
            onDismissRequest = { showRestrictDialog = false },
            title = { Text(stringResource(R.string.consultation_restrict_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.consultation_restrict_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showRestrictDialog = false
                        state.thread?.bookingRequestId?.let(viewModel::restrictMessaging)
                    },
                    enabled = !state.isActionLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
                ) { Text(stringResource(R.string.consultation_restrict_confirm)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRestrictDialog = false }) { Text(stringResource(R.string.common_cancel)) }
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
private fun ConsultationRoomTopBarTitle(
    currentUserId: Long,
    state: ConsultationRoomState
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val thread = state.thread
        if (thread != null) {
            val isPatient = thread.patientId == currentUserId
            val counterpartName = if (isPatient) {
                "BS. ${thread.doctorFullName.ifBlank { "MediCare" }}"
            } else {
                thread.patientFullName.ifBlank { "Bệnh nhân MediCare" }
            }
            val counterpartAvatar = if (isPatient) {
                thread.doctorAvatarUrl
            } else {
                thread.patientAvatarUrl
            }

            MediCareAvatar(
                avatarUrl = counterpartAvatar,
                displayName = counterpartName,
                contentDescription = stringResource(R.string.consultation_avatar, counterpartName),
                modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(counterpartName, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.consultation_private_session), fontSize = 12.sp, color = Color.Gray)
            }
        } else {
            Text(stringResource(R.string.consultation_private_room), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ConsultationRoomBlockingError(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(stringResource(R.string.consultation_enter_error_title), fontWeight = FontWeight.Bold, color = Color(0xFFB91C1C))
        Spacer(modifier = Modifier.height(8.dp))
        Text(message, color = Color(0xFF64748B), fontSize = 14.sp)
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
        ) {
            Text(stringResource(R.string.common_retry), color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ConsultationHistoryErrorState(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = Color(0xFFDC2626),
            modifier = Modifier.size(42.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            stringResource(R.string.consultation_history_error_title),
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0F172A)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            message,
            color = Color(0xFF64748B),
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
        ) {
            Text(stringResource(R.string.common_retry), color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ConsultationEmptyState(thread: com.example.medicare.feature.booking.domain.model.ConsultationThreadResponse) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = Color(0xFFCBD5E1),
            modifier = Modifier.size(42.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            stringResource(R.string.consultation_empty_title),
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0F172A)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (thread.status.isReadOnlyConsultation()) {
                stringResource(R.string.consultation_empty_read_only)
            } else {
                stringResource(R.string.consultation_empty_active)
            },
            color = Color(0xFF64748B),
            fontSize = 14.sp
        )
    }
}

@Composable
private fun ConsultationMessagesList(
    messages: List<ConsultationMessage>,
    currentUserId: Long,
    threadStatus: BookingStatus?
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        reverseLayout = true
    ) {
        items(messages.reversed(), key = { it.id }) { message ->
            val isMe = message.senderId == currentUserId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
            ) {
                if (!isMe) {
                    MediCareAvatar(
                        avatarUrl = message.senderAvatarUrl,
                        displayName = message.senderName,
                        contentDescription = stringResource(R.string.consultation_avatar, message.senderName),
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Box(
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .background(
                            color = if (isMe) PrimaryBlue else Color.White,
                            shape = RoundedCornerShape(16.dp).copy(
                                bottomEnd = if (isMe) CornerSize(0.dp) else CornerSize(16.dp),
                                bottomStart = if (!isMe) CornerSize(0.dp) else CornerSize(16.dp)
                            )
                        )
                        .padding(12.dp)
                ) {
                    Text(
                        text = message.content,
                        color = if (isMe) Color.White else Color(0xFF1E293B),
                        fontSize = 15.sp
                    )
                }
            }
        }

        item {
            val bannerTitle = when (threadStatus) {
                BookingStatus.COMPLETED -> stringResource(R.string.consultation_banner_completed)
                BookingStatus.RESTRICTED -> stringResource(R.string.consultation_banner_restricted)
                else -> stringResource(R.string.consultation_banner_connected)
            }
            val bannerDesc = when (threadStatus) {
                BookingStatus.COMPLETED -> stringResource(R.string.consultation_banner_completed_description)
                BookingStatus.RESTRICTED -> stringResource(R.string.consultation_banner_restricted_description)
                else -> stringResource(R.string.consultation_banner_connected_description)
            }
            val bannerBgColor = if (threadStatus == BookingStatus.RESTRICTED) Color(0xFFFEF3C7) else Color(0xFFEFF6FF)
            val bannerTextColor = if (threadStatus == BookingStatus.RESTRICTED) Color(0xFF92400E) else Color(0xFF1E3A8A)
            val bannerIconColor = if (threadStatus == BookingStatus.RESTRICTED) Color(0xFFD97706) else Color(0xFF3B82F6)

            Card(
                colors = CardDefaults.cardColors(containerColor = bannerBgColor),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp, top = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = stringResource(R.string.consultation_info),
                        tint = bannerIconColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = bannerTitle,
                            fontWeight = FontWeight.SemiBold,
                            color = bannerTextColor,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = bannerDesc,
                            color = bannerTextColor,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsultationComposer(
    threadStatus: BookingStatus?,
    isConnected: Boolean,
    messageText: String,
    onMessageTextChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Surface(
        color = Color.White,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        val isReadOnly = threadStatus.isReadOnlyConsultation()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isReadOnly) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(Color(0xFFF1F5F9), shape = RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = when (threadStatus) {
                            BookingStatus.RESTRICTED -> stringResource(R.string.consultation_input_restricted)
                            BookingStatus.COMPLETED -> stringResource(R.string.consultation_input_completed)
                            else -> stringResource(R.string.consultation_input_unavailable)
                        },
                        color = Color(0xFF94A3B8),
                        fontSize = 15.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color(0xFFE2E8F0), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.consultation_send_disabled),
                        tint = Color(0xFF94A3B8)
                    )
                }
            } else {
                OutlinedTextField(
                    value = messageText,
                    onValueChange = onMessageTextChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.consultation_message_placeholder)) },
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryBlue,
                        unfocusedBorderColor = Color(0xFFCBD5E1),
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color(0xFFF8FAFC)
                    ),
                    maxLines = 3
                )
                Spacer(modifier = Modifier.width(12.dp))
                IconButton(
                    onClick = onSend,
                    enabled = messageText.isNotBlank() && isConnected,
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            if (messageText.isNotBlank() && isConnected) PrimaryBlue else Color(0xFFE2E8F0),
                            shape = CircleShape
                        )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.common_send),
                        tint = if (messageText.isNotBlank() && isConnected) Color.White else Color(0xFF94A3B8)
                    )
                }
            }
        }
    }
}

private fun BookingStatus?.isReadOnlyConsultation(): Boolean {
    return this == null ||
        this == BookingStatus.COMPLETED ||
        this == BookingStatus.REJECTED ||
        this == BookingStatus.CANCELLED ||
        this == BookingStatus.PENDING ||
        this == BookingStatus.RESTRICTED
}
