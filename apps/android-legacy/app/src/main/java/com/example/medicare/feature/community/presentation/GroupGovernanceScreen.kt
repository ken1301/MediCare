package com.example.medicare.feature.community.presentation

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.medicare.MediCareApplication
import com.example.medicare.R
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.community.data.repository.CommunityRepository
import com.example.medicare.feature.community.domain.model.GroupGovernanceAuditEntry
import com.example.medicare.feature.community.domain.model.GroupMember
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

internal fun isCurrentGovernanceLoad(requestToken: Long, currentToken: Long): Boolean =
    requestToken == currentToken

data class GroupGovernanceState(
    val members: List<GroupMember> = emptyList(),
    val auditLogs: List<GroupGovernanceAuditEntry> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val isAdmin: Boolean = false,
    val currentUserId: Long? = null,
    val currentGroupRole: String? = null,
    val isGroupFrozen: Boolean = false,
    val memberOperationUserId: Long? = null,
    val isFreezeUpdating: Boolean = false
) {
    val canManageMembers: Boolean
        get() = isAdmin || currentGroupRole == "HOST"
}

private data class GovernanceAction(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val confirmColor: Color,
    val reasonLabel: String,
    val reasonPlaceholder: String,
    val onConfirm: (String) -> Unit
)

class GroupGovernanceViewModel(
    private val groupId: Long,
    private val repository: CommunityRepository,
    private val sessionManager: SecureSessionManager
) : ViewModel() {

    private val governanceLoadToken = AtomicLong(0L)
    private val _uiState = MutableStateFlow(
        GroupGovernanceState(
            currentUserId = sessionManager.getUserId(),
            isAdmin = sessionManager.getUserRole().normalizedAppRole() == "ADMIN"
        )
    )
    val uiState: StateFlow<GroupGovernanceState> = _uiState.asStateFlow()

    init {
        loadData()
    }

    fun loadData() {
        val requestToken = governanceLoadToken.incrementAndGet()
        viewModelScope.launch {
            if (!isCurrentGovernanceLoad(requestToken, governanceLoadToken.get())) return@launch
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = runCatching {
                val members = repository.getMembers(groupId)
                val preview = repository.preview(groupId)
                val auditLogs = repository.getGovernanceAuditLogs(groupId)
                Triple(members, preview, auditLogs)
            }
            if (!isCurrentGovernanceLoad(requestToken, governanceLoadToken.get())) return@launch
            result.onSuccess { (members, preview, auditLogs) ->
                _uiState.update { state ->
                    if (isCurrentGovernanceLoad(requestToken, governanceLoadToken.get())) {
                        state.copy(
                            isLoading = false,
                            members = members,
                            auditLogs = auditLogs,
                            currentGroupRole = preview.myRole?.uppercase(),
                            isGroupFrozen = preview.isFrozen
                        )
                    } else {
                        state
                    }
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    if (isCurrentGovernanceLoad(requestToken, governanceLoadToken.get())) {
                        state.copy(
                            isLoading = false,
                            error = error.userMessage("Không thể tải dữ liệu quản trị nhóm")
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun updateRole(userId: Long, newRole: String, reason: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(memberOperationUserId = userId, error = null, message = null) }
            runCatching {
                repository.updateMemberRole(groupId, userId, newRole, reason.trim())
                val members = repository.getMembers(groupId)
                val preview = repository.preview(groupId)
                val auditLogs = repository.getGovernanceAuditLogs(groupId)
                Triple(members, preview, auditLogs)
            }.onSuccess { (members, preview, auditLogs) ->
                _uiState.update {
                    it.copy(
                        members = members,
                        auditLogs = auditLogs,
                        currentGroupRole = preview.myRole?.uppercase(),
                        isGroupFrozen = preview.isFrozen,
                        memberOperationUserId = null,
                        message = roleSuccessMessage(newRole)
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        memberOperationUserId = null,
                        error = error.userMessage("Không thể cập nhật vai trò thành viên")
                    )
                }
            }
        }
    }

    fun toggleFreeze(reason: String) {
        viewModelScope.launch {
            val wasFrozen = _uiState.value.isGroupFrozen
            _uiState.update { it.copy(isFreezeUpdating = true, error = null, message = null) }
            runCatching {
                if (wasFrozen) {
                    repository.unfreezeGroup(groupId, reason.trim())
                } else {
                    repository.freezeGroup(groupId, reason.trim())
                }
                val members = repository.getMembers(groupId)
                val preview = repository.preview(groupId)
                val auditLogs = repository.getGovernanceAuditLogs(groupId)
                Triple(members, preview, auditLogs)
            }.onSuccess { (members, preview, auditLogs) ->
                _uiState.update {
                    it.copy(
                        members = members,
                        auditLogs = auditLogs,
                        currentGroupRole = preview.myRole?.uppercase(),
                        isGroupFrozen = preview.isFrozen,
                        isFreezeUpdating = false,
                        message = if (wasFrozen) {
                            "Nhóm đã được mở lại."
                        } else {
                            "Nhóm đã được tạm khóa."
                        }
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isFreezeUpdating = false,
                        error = error.userMessage("Không thể thay đổi trạng thái nhóm")
                    )
                }
            }
        }
    }

    fun kickMember(userId: Long, reason: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(memberOperationUserId = userId, error = null, message = null) }
            runCatching {
                repository.kickMember(groupId, userId, reason.trim())
                val members = repository.getMembers(groupId)
                val preview = repository.preview(groupId)
                val auditLogs = repository.getGovernanceAuditLogs(groupId)
                Triple(members, preview, auditLogs)
            }.onSuccess { (members, preview, auditLogs) ->
                _uiState.update {
                    it.copy(
                        members = members,
                        auditLogs = auditLogs,
                        currentGroupRole = preview.myRole?.uppercase(),
                        isGroupFrozen = preview.isFrozen,
                        memberOperationUserId = null,
                        message = "Đã mời thành viên rời nhóm."
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        memberOperationUserId = null,
                        error = error.userMessage("Không thể mời thành viên rời nhóm")
                    )
                }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun roleSuccessMessage(newRole: String): String {
        return when (newRole.uppercase()) {
            "HOST" -> "Đã chuyển quyền trưởng nhóm."
            "MODERATOR" -> "Đã bổ nhiệm điều phối viên."
            else -> "Đã cập nhật quyền thành viên."
        }
    }

    companion object {
        fun provideFactory(
            groupId: Long,
            repository: CommunityRepository,
            sessionManager: SecureSessionManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return GroupGovernanceViewModel(groupId, repository, sessionManager) as T
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupGovernanceScreen(
    groupId: Long,
    groupName: String,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as MediCareApplication
    val viewModel: GroupGovernanceViewModel = viewModel(
        factory = GroupGovernanceViewModel.provideFactory(
            groupId,
            app.communityRepository,
            app.secureSessionManager
        )
    )
    val state by viewModel.uiState.collectAsState()
    var pendingAction by remember { mutableStateOf<GovernanceAction?>(null) }
    val reopenGroupLabel = stringResource(R.string.community_governance_reopen_group)
    val freezeGroupLabel = stringResource(R.string.community_governance_freeze_group)
    val reopenLabel = stringResource(R.string.community_governance_reopen)
    val freezeLabel = stringResource(R.string.community_governance_freeze)
    val reopenDescription = stringResource(R.string.community_governance_reopen_description)
    val freezeDescription = stringResource(R.string.community_governance_freeze_description)
    val reasonLabel = stringResource(R.string.community_governance_reason_label)
    val reopenReasonPlaceholder = stringResource(R.string.community_governance_reopen_reason_placeholder)
    val freezeReasonPlaceholder = stringResource(R.string.community_governance_freeze_reason_placeholder)
    val promoteModeratorLabel = stringResource(R.string.community_governance_promote_moderator)
    val promoteModeratorDescription = stringResource(R.string.community_governance_promote_moderator_description)
    val promoteReasonLabel = stringResource(R.string.community_governance_promote_reason_label)
    val promoteReasonPlaceholder = stringResource(R.string.community_governance_promote_reason_placeholder)
    val demoteMemberLabel = stringResource(R.string.community_governance_demote_member)
    val demoteMemberDescription = stringResource(R.string.community_governance_demote_member_description)
    val changeReasonLabel = stringResource(R.string.community_governance_change_reason_label)
    val demoteReasonPlaceholder = stringResource(R.string.community_governance_demote_reason_placeholder)
    val promoteHostLabel = stringResource(R.string.community_governance_promote_host)
    val promoteHostDescription = stringResource(R.string.community_governance_promote_host_description)
    val transferLabel = stringResource(R.string.community_governance_transfer)
    val transferReasonLabel = stringResource(R.string.community_governance_transfer_reason_label)
    val transferReasonPlaceholder = stringResource(R.string.community_governance_transfer_reason_placeholder)
    val removeMemberLabel = stringResource(R.string.community_governance_remove_member)
    val removeMemberDescription = stringResource(R.string.community_governance_remove_member_description)
    val removeReasonLabel = stringResource(R.string.community_governance_remove_reason_label)
    val removeReasonPlaceholder = stringResource(R.string.community_governance_remove_reason_placeholder)
    val saveLabel = stringResource(R.string.common_save)
    val confirmLabel = stringResource(R.string.common_confirm)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.community_governance_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::loadData) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.common_reload))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF8FAFC))
                .padding(padding)
        ) {
            GovernanceHeaderCard(
                groupName = groupName,
                currentGroupRole = state.currentGroupRole,
                isAdmin = state.isAdmin,
                isGroupFrozen = state.isGroupFrozen
            )

            state.message?.let { message ->
                GovernanceBanner(
                    text = message,
                    containerColor = Color(0xFFDCFCE7),
                    textColor = Color(0xFF166534),
                    onDismiss = viewModel::clearMessage
                )
            }

            state.error?.let { error ->
                GovernanceBanner(
                    text = error,
                    containerColor = Color(0xFFFEE2E2),
                    textColor = Color(0xFFB91C1C),
                    onDismiss = viewModel::clearError
                )
            }

            if (state.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = PrimaryBlue)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.isAdmin) {
                        item {
                            AdminGovernanceCard(
                                isGroupFrozen = state.isGroupFrozen,
                                isUpdating = state.isFreezeUpdating,
                                onToggleFreeze = {
                                    pendingAction = GovernanceAction(
                                        title = if (state.isGroupFrozen) reopenGroupLabel else freezeGroupLabel,
                                        body = if (state.isGroupFrozen) {
                                            reopenDescription
                                        } else {
                                            freezeDescription
                                        },
                                        confirmLabel = if (state.isGroupFrozen) reopenLabel else freezeLabel,
                                        confirmColor = if (state.isGroupFrozen) Color(0xFF059669) else Color(0xFFDC2626),
                                        reasonLabel = reasonLabel,
                                        reasonPlaceholder = if (state.isGroupFrozen) {
                                            reopenReasonPlaceholder
                                        } else {
                                            freezeReasonPlaceholder
                                        },
                                        onConfirm = viewModel::toggleFreeze
                                    )
                                }
                            )
                        }
                    }

                    item {
                        SectionTitle(stringResource(R.string.community_governance_members_count, state.members.size))
                    }

                    items(state.members, key = { it.userId }) { member ->
                        MemberItem(
                            member = member,
                            currentUserId = state.currentUserId,
                            currentGroupRole = state.currentGroupRole,
                            isAdmin = state.isAdmin,
                            isLoading = state.memberOperationUserId == member.userId,
                            onPromoteModerator = {
                                pendingAction = GovernanceAction(
                                    title = promoteModeratorLabel,
                                    body = promoteModeratorDescription,
                                    confirmLabel = saveLabel,
                                    confirmColor = PrimaryBlue,
                                    reasonLabel = promoteReasonLabel,
                                    reasonPlaceholder = promoteReasonPlaceholder,
                                    onConfirm = { reason ->
                                        viewModel.updateRole(member.userId, "MODERATOR", reason)
                                    }
                                )
                            },
                            onDemoteToMember = {
                                pendingAction = GovernanceAction(
                                    title = demoteMemberLabel,
                                    body = demoteMemberDescription,
                                    confirmLabel = saveLabel,
                                    confirmColor = Color(0xFF475569),
                                    reasonLabel = changeReasonLabel,
                                    reasonPlaceholder = demoteReasonPlaceholder,
                                    onConfirm = { reason ->
                                        viewModel.updateRole(member.userId, "MEMBER", reason)
                                    }
                                )
                            },
                            onPromoteHost = {
                                pendingAction = GovernanceAction(
                                    title = promoteHostLabel,
                                    body = promoteHostDescription,
                                    confirmLabel = transferLabel,
                                    confirmColor = Color(0xFF7C3AED),
                                    reasonLabel = transferReasonLabel,
                                    reasonPlaceholder = transferReasonPlaceholder,
                                    onConfirm = { reason ->
                                        viewModel.updateRole(member.userId, "HOST", reason)
                                    }
                                )
                            },
                            onKick = {
                                pendingAction = GovernanceAction(
                                    title = removeMemberLabel,
                                    body = removeMemberDescription,
                                    confirmLabel = confirmLabel,
                                    confirmColor = Color(0xFFDC2626),
                                    reasonLabel = removeReasonLabel,
                                    reasonPlaceholder = removeReasonPlaceholder,
                                    onConfirm = { reason ->
                                        viewModel.kickMember(member.userId, reason)
                                    }
                                )
                            }
                        )
                    }

                    item {
                        SectionTitle("Nhật ký quản trị")
                    }

                    if (state.auditLogs.isEmpty()) {
                        item {
                            EmptyAuditCard()
                        }
                    } else {
                        items(state.auditLogs, key = { it.id }) { entry ->
                            AuditLogCard(entry = entry)
                        }
                    }
                }
            }
        }
    }

    pendingAction?.let { action ->
        var reason by remember(action.title) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text(action.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(action.body)
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(action.reasonLabel) },
                        placeholder = { Text(action.reasonPlaceholder) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 5
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        action.onConfirm(reason.trim())
                        pendingAction = null
                    },
                    enabled = reason.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = action.confirmColor)
                ) {
                    Text(action.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun GovernanceHeaderCard(
    groupName: String,
    currentGroupRole: String?,
    isAdmin: Boolean,
    isGroupFrozen: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = groupName,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(
                    label = if (isAdmin) stringResource(R.string.community_governance_system_admin)
                    else roleLabel(currentGroupRole),
                    containerColor = if (isAdmin) Color(0xFFFFF7ED) else Color(0xFFEFF6FF),
                    textColor = if (isAdmin) Color(0xFFC2410C) else PrimaryBlue
                )
                StatusChip(
                    label = stringResource(
                        if (isGroupFrozen) R.string.community_governance_group_frozen
                        else R.string.community_governance_group_active
                    ),
                    containerColor = if (isGroupFrozen) Color(0xFFFEE2E2) else Color(0xFFDCFCE7),
                    textColor = if (isGroupFrozen) Color(0xFFB91C1C) else Color(0xFF166534)
                )
            }
            Text(
                text = if (isAdmin) {
                    stringResource(R.string.community_governance_admin_description)
                } else {
                    stringResource(R.string.community_governance_host_description)
                },
                color = Color(0xFF475569),
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun AdminGovernanceCard(
    isGroupFrozen: Boolean,
    isUpdating: Boolean,
    onToggleFreeze: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.community_governance_system_operations),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color(0xFF0F172A)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isGroupFrozen) {
                        stringResource(R.string.community_governance_frozen_description)
                    } else {
                        stringResource(R.string.community_governance_freeze_description)
                    },
                    color = Color(0xFF475569),
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Button(
                onClick = onToggleFreeze,
                enabled = !isUpdating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isGroupFrozen) Color(0xFF059669) else Color(0xFFDC2626)
                )
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        stringResource(
                            if (isGroupFrozen) R.string.community_governance_reopen_group
                            else R.string.community_governance_freeze
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun GovernanceBanner(
    text: String,
    containerColor: Color,
    textColor: Color,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                color = textColor,
                modifier = Modifier.weight(1f),
                lineHeight = 20.sp
            )
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = textColor)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        color = Color(0xFF0F172A)
    )
}

@Composable
private fun MemberItem(
    member: GroupMember,
    currentUserId: Long?,
    currentGroupRole: String?,
    isAdmin: Boolean,
    isLoading: Boolean,
    onPromoteModerator: () -> Unit,
    onDemoteToMember: () -> Unit,
    onPromoteHost: () -> Unit,
    onKick: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val isSelf = currentUserId == member.userId
    val isHostViewer = currentGroupRole == "HOST"
    val canHostManage = isHostViewer && !isSelf && member.role != "HOST"
    val canAdminManage = isAdmin && !isSelf

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(Color(0xFFE2E8F0), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (!member.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = member.avatarUrl,
                        contentDescription = stringResource(R.string.community_governance_avatar),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                } else {
                    Text(
                        text = (member.name ?: "?").take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF64748B),
                        fontSize = 18.sp
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isSelf) "${member.name ?: "Unknown"} (bạn)" else (member.name ?: "Unknown"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color(0xFF0F172A)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val (roleColor, roleBg, roleText) = when (member.role) {
                        "HOST" -> Triple(Color(0xFF7C3AED), Color(0xFFEDE9FE), "Trưởng nhóm")
                        "MODERATOR" -> Triple(PrimaryBlue, PrimaryBlue.copy(alpha = 0.15f), "Điều phối viên")
                        else -> Triple(Color(0xFF475569), Color(0xFFF1F5F9), "Thành viên")
                    }
                    StatusChip(roleText, roleBg, roleColor)
                }
            }

            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = PrimaryBlue,
                    strokeWidth = 2.dp
                )
            } else if (canHostManage || canAdminManage) {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.community_governance_options))
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        if (canAdminManage) {
                            if (member.role != "HOST") {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.community_governance_set_host)) },
                                    onClick = {
                                        showMenu = false
                                        onPromoteHost()
                                    }
                                )
                            }
                            if (member.role != "MODERATOR") {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.community_governance_set_moderator)) },
                                    onClick = {
                                        showMenu = false
                                        onPromoteModerator()
                                    }
                                )
                            }
                            if (member.role != "MEMBER") {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.community_governance_set_member)) },
                                    onClick = {
                                        showMenu = false
                                        onDemoteToMember()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.community_governance_remove_member), color = Color(0xFFDC2626)) },
                                onClick = {
                                    showMenu = false
                                    onKick()
                                }
                            )
                        } else if (canHostManage) {
                            if (member.role == "MEMBER") {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.community_governance_assign_moderator)) },
                                    onClick = {
                                        showMenu = false
                                        onPromoteModerator()
                                    }
                                )
                            }
                            if (member.role == "MODERATOR") {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.community_governance_remove_moderator)) },
                                    onClick = {
                                        showMenu = false
                                        onDemoteToMember()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.community_governance_remove_member), color = Color(0xFFDC2626)) },
                                onClick = {
                                    showMenu = false
                                    onKick()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAuditCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.community_governance_empty_audit_title),
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A)
            )
            Text(
                text = stringResource(R.string.community_governance_empty_audit_description),
                color = Color(0xFF64748B),
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun AuditLogCard(entry: GroupGovernanceAuditEntry) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusChip(
                    label = actionLabel(entry.action),
                    containerColor = actionColor(entry.action).copy(alpha = 0.12f),
                    textColor = actionColor(entry.action)
                )
                entry.createdAt?.takeIf { it.isNotBlank() }?.let { createdAt ->
                    Text(
                        text = createdAt,
                        color = Color(0xFF64748B),
                        fontSize = 12.sp
                    )
                }
            }
            Text(
                text = buildAuditHeadline(entry),
                color = Color(0xFF0F172A),
                fontWeight = FontWeight.SemiBold,
                lineHeight = 20.sp
            )
            entry.note?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = stringResource(R.string.community_governance_reason_format, note),
                    color = Color(0xFF475569),
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun StatusChip(
    label: String,
    containerColor: Color,
    textColor: Color
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun roleLabel(role: String?): String {
    return when (role) {
        "HOST" -> "Trưởng nhóm"
        "MODERATOR" -> "Điều phối viên"
        else -> "Thành viên"
    }
}

private fun actionLabel(action: String?): String {
    return when (action) {
        "ADMIN_ROLE_OVERRIDE" -> "Admin đổi vai trò"
        "ROLE_UPDATED" -> "Đổi vai trò"
        "ADMIN_MEMBER_REMOVED" -> "Admin mời rời nhóm"
        "MEMBER_REMOVED" -> "Mời rời nhóm"
        "GROUP_FROZEN" -> "Tạm khóa nhóm"
        "GROUP_UNFROZEN" -> "Mở lại nhóm"
        else -> "Quản trị nhóm"
    }
}

private fun actionColor(action: String?): Color {
    return when (action) {
        "GROUP_FROZEN", "ADMIN_MEMBER_REMOVED", "MEMBER_REMOVED" -> Color(0xFFDC2626)
        "GROUP_UNFROZEN" -> Color(0xFF059669)
        "ADMIN_ROLE_OVERRIDE", "ROLE_UPDATED" -> PrimaryBlue
        else -> Color(0xFF475569)
    }
}

private fun buildAuditHeadline(entry: GroupGovernanceAuditEntry): String {
    val actor = entry.actorName ?: "Người quản trị"
    val target = entry.targetUserName ?: "thành viên"
    return when (entry.action) {
        "ADMIN_ROLE_OVERRIDE", "ROLE_UPDATED" -> {
            val previousRole = roleLabel(entry.previousRole)
            val newRole = roleLabel(entry.newRole)
            "$actor đã chuyển $target từ $previousRole sang $newRole."
        }
        "ADMIN_MEMBER_REMOVED", "MEMBER_REMOVED" -> "$actor đã mời $target rời khỏi nhóm."
        "GROUP_FROZEN" -> "$actor đã tạm khóa hội nhóm."
        "GROUP_UNFROZEN" -> "$actor đã mở lại hội nhóm."
        else -> "$actor đã thực hiện một thao tác quản trị."
    }
}

private fun String?.normalizedAppRole(): String? {
    return this?.removePrefix("ROLE_")?.uppercase()
}
