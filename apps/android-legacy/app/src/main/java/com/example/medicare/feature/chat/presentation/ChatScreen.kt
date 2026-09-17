package com.example.medicare.feature.chat.presentation

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.medicare.MediCareApplication
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.chat.domain.model.ChatMessage
import com.example.medicare.feature.chat.presentation.components.MessageBubble

private val ChatBlue = Color(0xFF1A73E8)
private val ChatBackIcon = Color(0xFF0369A1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    groupId: Long,
    groupName: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as MediCareApplication
    val viewModel: ChatViewModel = viewModel(
        key = "chat-$groupId",
        factory = ChatViewModelFactory(
            groupId = groupId,
            repository = application.chatRepository,
            networkStateProvider = application.networkStateMonitor,
        ),
    )
    val state by viewModel.uiState.collectAsState()
    val currentRole by application.secureSessionManager.userRoleFlow.collectAsState()
    val normalizedAppRole = currentRole?.removePrefix("ROLE_")?.uppercase()
    val normalizedGroupRole = state.myRole?.uppercase()
    val canSend = state.inputText.isNotBlank() && state.slowCountdown == 0 && !state.isSending
    val canManageMembers = normalizedAppRole == "ADMIN" || normalizedGroupRole == "HOST"
    val isFallbackMode = !state.isConnected && state.isFallbackSuccess
    val leaveGroupSuccessMessage = stringResource(com.example.medicare.R.string.chat_leave_group_success)
    val removeMemberSuccessMessage = stringResource(com.example.medicare.R.string.chat_remove_member_success)
    val memberIdUnavailableMessage = stringResource(com.example.medicare.R.string.chat_member_id_unavailable)
    val memberCount = state.memberCount
    var showOptions by remember { mutableStateOf(false) }
    var selectedMessageForOptions by remember { mutableStateOf<ChatMessage?>(null) }
    var showReportDialog by remember { mutableStateOf<ChatMessage?>(null) }
    var reportReason by remember { mutableStateOf("") }
    var showKickConfirmation by remember { mutableStateOf<ChatMessage?>(null) }
    var kickReason by remember { mutableStateOf("") }

    if (showOptions) {
        ModalBottomSheet(
            onDismissRequest = { showOptions = false },
            containerColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = groupName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF0F172A),
                    fontWeight = FontWeight.Black,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(com.example.medicare.R.string.chat_room_options),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF64748B),
                )
                Spacer(modifier = Modifier.height(18.dp))
                ChatOptionRow(
                    icon = {
                        Icon(
                            Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            tint = Color(0xFFDC2626),
                        )
                    },
                    title = stringResource(com.example.medicare.R.string.chat_leave_group),
                    subtitle = stringResource(com.example.medicare.R.string.chat_leave_group_description),
                    titleColor = Color(0xFFDC2626),
                    onClick = {
                        showOptions = false
                        viewModel.leaveGroup(
                            onSuccess = {
                                Toast.makeText(
                                    context,
                                    leaveGroupSuccessMessage,
                                    Toast.LENGTH_SHORT
                                ).show()
                                onBack()
                            },
                            onError = { err ->
                                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                            }
                        )
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    val msgOptions = selectedMessageForOptions
    if (msgOptions != null) {
        val reportableMessageId = msgOptions.serverMessageId()
        ModalBottomSheet(
            onDismissRequest = { selectedMessageForOptions = null },
            containerColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(
                        com.example.medicare.R.string.chat_message_options_title,
                        msgOptions.senderName
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF0F172A),
                    fontWeight = FontWeight.Black,
                )
                Spacer(modifier = Modifier.height(18.dp))
                if (reportableMessageId != null) {
                    ChatOptionRow(
                        icon = {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                tint = Color(0xFFEAB308),
                            )
                        },
                        title = stringResource(com.example.medicare.R.string.chat_report_message),
                        subtitle = stringResource(com.example.medicare.R.string.chat_report_message_description),
                        onClick = {
                            selectedMessageForOptions = null
                            showReportDialog = msgOptions
                        },
                    )
                }
                if (canManageMembers && !msgOptions.isMe && msgOptions.senderId != null) {
                    ChatOptionRow(
                        icon = {
                            Icon(
                                Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                            )
                        },
                        title = stringResource(com.example.medicare.R.string.chat_remove_member),
                        subtitle = stringResource(com.example.medicare.R.string.chat_remove_member_description),
                        titleColor = Color(0xFFDC2626),
                        onClick = {
                            selectedMessageForOptions = null
                            showKickConfirmation = msgOptions
                        },
                    )
                }
                if (reportableMessageId == null && (!canManageMembers || msgOptions.isMe || msgOptions.senderId == null)) {
                    Text(
                        text = stringResource(com.example.medicare.R.string.chat_message_action_unavailable),
                        color = Color(0xFF64748B),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    val reportMsg = showReportDialog
    val reportMessageId = reportMsg?.serverMessageId()
    if (reportMsg != null && reportMessageId != null) {
        AlertDialog(
            onDismissRequest = { showReportDialog = null },
            title = {
                Text(
                    stringResource(com.example.medicare.R.string.chat_report_message),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(stringResource(com.example.medicare.R.string.chat_report_reason_prompt))
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(stringResource(com.example.medicare.R.string.chat_report_reason_placeholder))
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val reason = reportReason.trim().ifBlank { "Vi phạm quy chuẩn cộng đồng" }
                        showReportDialog = null
                        reportReason = ""
                        viewModel.reportMessage(
                            messageId = reportMessageId,
                            reason = reason,
                            onSuccess = {
                                Toast.makeText(context, "Đã gửi báo cáo tin nhắn thành công.", Toast.LENGTH_SHORT).show()
                            },
                            onError = { err ->
                                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                ) {
                    Text(stringResource(com.example.medicare.R.string.chat_submit_report), color = PrimaryBlue)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = null }) {
                    Text(stringResource(com.example.medicare.R.string.common_cancel), color = Color(0xFF64748B))
                }
            }
        )
    }

    val kickMsg = showKickConfirmation
    if (kickMsg != null) {
        AlertDialog(
            onDismissRequest = {
                showKickConfirmation = null
                kickReason = ""
            },
            title = {
                Text(
                    stringResource(com.example.medicare.R.string.chat_remove_member),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    stringResource(
                        com.example.medicare.R.string.chat_remove_member_confirmation,
                        kickMsg.senderName
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showKickConfirmation = null
                        kickReason = ""
                        val userId = kickMsg.senderId
                        if (userId != null) {
                            viewModel.kickMember(
                                userId = userId,
                                reason = kickReason.trim().ifBlank { "Điều phối thành viên từ phòng chat nhóm" },
                                onSuccess = {
                                    Toast.makeText(
                                        context,
                                        removeMemberSuccessMessage,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onError = { err ->
                                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                }
                            )
                        } else {
                            Toast.makeText(
                                context,
                                memberIdUnavailableMessage,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    Text(stringResource(com.example.medicare.R.string.chat_remove_member_confirm), color = Color(0xFFDC2626))
                }
            },
            dismissButton = {
                TextButton(onClick = { showKickConfirmation = null }) {
                    Text(stringResource(com.example.medicare.R.string.common_cancel), color = Color(0xFF64748B))
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEEF4F8))
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(com.example.medicare.R.string.common_back),
                    tint = ChatBackIcon,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = groupName,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF0F172A),
                    maxLines = 1,
                )
                Text(
                    text = when {
                        memberCount != null -> stringResource(
                            com.example.medicare.R.string.chat_member_count,
                            memberCount
                        )
                        isFallbackMode -> stringResource(com.example.medicare.R.string.chat_fallback_mode)
                        state.isLoading -> stringResource(com.example.medicare.R.string.chat_loading_messages)
                        else -> stringResource(com.example.medicare.R.string.chat_community_room)
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        state.isConnected -> Color(0xFF94A3B8)
                        isFallbackMode -> Color(0xFF0F766E)
                        else -> Color(0xFF0F766E)
                    },
                )
            }

            IconButton(onClick = { showOptions = true }) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = stringResource(com.example.medicare.R.string.chat_group_options),
                    tint = Color(0xFF0F172A),
                )
            }
        }

        HorizontalDivider(color = Color(0xFFE2E8F0))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFFFFBEB))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                Icons.Default.Shield,
                contentDescription = null,
                tint = Color(0xFFB45309),
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(com.example.medicare.R.string.chat_medical_disclaimer),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 17.sp,
                color = Color(0xFF92400E),
            )
        }

        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = PrimaryBlue)
                }
            }

            state.messages.isEmpty() && !state.error.isNullOrBlank() && !isFallbackMode -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(42.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(com.example.medicare.R.string.chat_history_load_error),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF0F172A),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = state.error.orEmpty(),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    TextButton(
                        onClick = if (state.canRetry) viewModel::retryInitialLoad else onBack,
                    ) {
                        Text(
                            stringResource(
                                if (state.canRetry) {
                                    com.example.medicare.R.string.common_retry
                                } else {
                                    com.example.medicare.R.string.common_back
                                }
                            ),
                            color = PrimaryBlue,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            state.messages.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(42.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(com.example.medicare.R.string.chat_empty_title),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF0F172A),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(com.example.medicare.R.string.chat_empty_message),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(state.messages, key = { it.id }) { message ->
                        MessageBubble(
                            msg = message,
                            onLongClick = { selectedMessageForOptions = it }
                        )
                    }
                }
            }
        }

        Surface(
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.ime),
            shadowElevation = 0.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val errorMsg = state.error
                val hintMsg = state.connectionStatusHint
                if (!hintMsg.isNullOrBlank()) {
                    Text(
                        text = hintMsg,
                        color = Color(0xFF0F766E),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                } else if (!errorMsg.isNullOrBlank()) {
                    val textColor = if (state.isFallbackSuccess) Color(0xFF0F766E) else Color(0xFFDC2626)
                    Text(
                        text = errorMsg,
                        color = textColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    TextField(
                        value = state.inputText,
                        onValueChange = viewModel::onInputChange,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp, max = 112.dp),
                        placeholder = {
                            Text(
                                text = when {
                                    state.slowCountdown > 0 -> stringResource(
                                        com.example.medicare.R.string.chat_wait_before_send,
                                        state.slowCountdown
                                    )
                                    state.isSending -> stringResource(com.example.medicare.R.string.chat_sending)
                                    else -> stringResource(com.example.medicare.R.string.chat_input_placeholder)
                                },
                                color = Color(0xFF94A3B8),
                                fontSize = 15.sp,
                            )
                        },
                        enabled = !state.isSending,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFFF1F5F9),
                            unfocusedContainerColor = Color(0xFFF1F5F9),
                            disabledContainerColor = Color(0xFFF1F5F9),
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                        ),
                        shape = RoundedCornerShape(22.dp),
                        keyboardOptions = KeyboardOptions.Default.copy(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = { if (canSend) viewModel.sendMessage() },
                        ),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (canSend) ChatBlue else Color(0xFFCBD5E1)),
                        contentAlignment = Alignment.Center,
                    ) {
                        IconButton(onClick = viewModel::sendMessage, enabled = canSend) {
                            if (state.slowCountdown > 0) {
                                Text(
                                    text = state.slowCountdown.toString(),
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black,
                                )
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(com.example.medicare.R.string.common_send),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun ChatMessage.serverMessageId(): Long? {
    return id.toLongOrNull()?.takeIf { it > 0L }
}

@Composable
private fun ChatOptionRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    titleColor: Color = Color(0xFF0F172A),
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF8FAFC)),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = title,
                    color = titleColor,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = Color(0xFF64748B),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }
    }
}
