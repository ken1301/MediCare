package com.example.medicare.feature.family.presentation

import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.AppElevation
import com.example.medicare.core.presentation.theme.AppRadius
import com.example.medicare.core.presentation.theme.AppSpacing
import com.example.medicare.core.presentation.theme.MediCareTextStyles
import com.example.medicare.core.presentation.theme.CardBackground
import com.example.medicare.core.presentation.theme.Outline
import com.example.medicare.core.presentation.theme.PageBackground
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.core.presentation.theme.PrimaryFixed
import com.example.medicare.core.presentation.theme.SurfaceHigh
import com.example.medicare.core.presentation.theme.TextPrimary
import com.example.medicare.core.presentation.theme.TextSecondary
import com.example.medicare.feature.family.domain.model.FamilyMemberSummary

val JOIN_ROLE_OPTIONS = listOf(
    R.string.family_role_member to "MEMBER",
    R.string.family_role_father to "FATHER",
    R.string.family_role_mother to "MOTHER",
    R.string.family_role_older_brother to "OLDER_BROTHER",
    R.string.family_role_older_sister to "OLDER_SISTER",
    R.string.family_role_younger to "YOUNGER",
    R.string.family_role_other to "OTHER"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyManagementScreen(
    viewModel: FamilyViewModel,
    mode: String?,
    onBack: () -> Unit,
    canManageFamily: Boolean,
    onNavigateToMedicalRecord: (Long) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()
    var currentMode by rememberSaveable(mode) { mutableStateOf(mode) }

    LaunchedEffect(currentMode, uiState.activeFamilyId, canManageFamily) {
        viewModel.loadInvitations()
        if (currentMode == null && uiState.activeFamilyId != null && canManageFamily) {
            viewModel.loadJoinCode()
        }
    }

    Scaffold(
        containerColor = PageBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (currentMode) {
                            "create" -> stringResource(R.string.family_create_title)
                            "join" -> stringResource(R.string.family_join_title)
                            else -> stringResource(R.string.family_manage_title)
                        },
                        style = MediCareTextStyles.titleLg,
                        color = TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (currentMode != null) currentMode = null else onBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = TextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CardBackground)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PageBackground)
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(AppSpacing.lg)
        ) {
            FamilyFeedback(
                error = uiState.error,
                message = uiState.message,
                onDismissError = viewModel::clearError,
                onDismissMessage = viewModel::clearMessage
            )
            when (currentMode) {
                "create" -> CreateFamilyContent(viewModel, onDone = { currentMode = null })
                "join" -> JoinFamilyContent(viewModel, onDone = { currentMode = null })
                else -> ManagementContent(viewModel, canManageFamily, onNavigateToMedicalRecord)
            }
        }
    }
}

@Composable
private fun FamilyFeedback(
    error: String?,
    message: String?,
    onDismissError: () -> Unit,
    onDismissMessage: () -> Unit
) {
    val text = error ?: message ?: return
    val isError = error != null

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = AppSpacing.md),
        shape = RoundedCornerShape(AppRadius.lg),
        color = if (isError) Color(0xFFFFF1F2) else Color(0xFFF0FDF4)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MediCareTextStyles.bodyMd,
                color = if (isError) Color(0xFFBE123C) else Color(0xFF15803D),
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = if (isError) onDismissError else onDismissMessage) {
                Text(stringResource(R.string.common_hide))
            }
        }
    }
}

@Composable
fun CreateFamilyContent(viewModel: FamilyViewModel, onDone: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()
    var familyName by rememberSaveable { mutableStateOf("") }
    val canSubmit = familyName.trim().length >= 2 && !uiState.isBusy

    LaunchedEffect(Unit) {
        viewModel.clearError()
        viewModel.clearMessage()
    }

    LaunchedEffect(uiState.message) {
        if (uiState.message == "Tạo gia đình thành công") {
            onDone()
        }
    }

    Column {
        Text(stringResource(R.string.family_name_label), style = MediCareTextStyles.labelMd, color = TextPrimary)
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        OutlinedTextField(
            value = familyName,
            onValueChange = { familyName = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.family_name_placeholder), style = MediCareTextStyles.bodyMd) },
            shape = RoundedCornerShape(AppRadius.lg)
        )
        if (familyName.isNotBlank() && familyName.trim().length < 2) {
            Text(
                text = stringResource(R.string.family_name_min_length),
                style = MediCareTextStyles.bodySm,
                color = Color(0xFFBE123C),
                modifier = Modifier.padding(top = AppSpacing.xs)
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.x2))
        Button(
            onClick = { viewModel.createFamily(familyName) },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
            shape = RoundedCornerShape(AppRadius.lg),
            enabled = canSubmit
        ) {
            Text(
                if (uiState.isBusy) stringResource(R.string.family_create_loading) else stringResource(R.string.family_create_title),
                style = MediCareTextStyles.labelLg,
                color = Color.White
            )
        }
    }
}

@Composable
fun JoinFamilyContent(viewModel: FamilyViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var joinCode by rememberSaveable { mutableStateOf("") }
    var selectedRole by rememberSaveable { mutableStateOf("MEMBER") }
    val canSubmit = joinCode.isNotBlank() && !uiState.isBusy
    val qrPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            viewModel.joinFamilyByQr(context.applicationContext, uri, selectedRole)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.clearError()
        viewModel.clearMessage()
    }

    LaunchedEffect(uiState.message) {
        if (uiState.message == "Tham gia thành công" || uiState.message == "Tham gia bằng QR thành công") {
            onDone()
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(64.dp), tint = PrimaryBlue)
        Spacer(modifier = Modifier.height(AppSpacing.lg))
        Text(stringResource(R.string.family_join_title), style = MediCareTextStyles.titleXl, color = TextPrimary)
        Text(stringResource(R.string.family_join_description), style = MediCareTextStyles.bodyMd, color = TextSecondary, modifier = Modifier.padding(bottom = AppSpacing.x2))

        OutlinedTextField(
            value = joinCode,
            onValueChange = { joinCode = it.filterNot(Char::isWhitespace).uppercase().take(12) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.family_join_code_placeholder), style = MediCareTextStyles.bodyMd) },
            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
            shape = RoundedCornerShape(AppRadius.lg)
        )
        Spacer(modifier = Modifier.height(AppSpacing.lg))

        Text(stringResource(R.string.family_role_label), style = MediCareTextStyles.labelMd, color = TextPrimary, modifier = Modifier.align(Alignment.Start))
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            items(JOIN_ROLE_OPTIONS) { role ->
                val isSelected = selectedRole == role.second
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppRadius.full))
                        .background(if (isSelected) PrimaryBlue else SurfaceHigh)
                        .clickable { selectedRole = role.second }
                        .semantics {
                            this.role = Role.RadioButton
                            selected = isSelected
                        }
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                ) {
                    Text(
                        text = stringResource(role.first),
                        style = MediCareTextStyles.labelMd,
                        color = if (isSelected) Color.White else TextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(AppSpacing.x2))
        Button(
            onClick = { viewModel.joinFamilyByCode(joinCode, selectedRole) },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
            shape = RoundedCornerShape(AppRadius.lg),
            enabled = canSubmit
        ) {
            Text(
                if (uiState.isBusy) stringResource(R.string.family_join_loading) else stringResource(R.string.family_join_action),
                style = MediCareTextStyles.labelLg,
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(AppSpacing.lg))
        Text(stringResource(R.string.family_or), style = MediCareTextStyles.overline, color = Outline)
        Spacer(modifier = Modifier.height(AppSpacing.lg))

        OutlinedButton(
            onClick = { qrPicker.launch("image/*") },
            enabled = !uiState.isBusy,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(AppRadius.lg),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlue)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.QrCode, contentDescription = null)
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Text(
                    if (uiState.isBusy) stringResource(R.string.family_qr_loading) else stringResource(R.string.family_join_qr_action),
                    style = MediCareTextStyles.labelMd
                )
            }
        }
    }
}

@Composable
fun ManagementContent(viewModel: FamilyViewModel, canManageFamily: Boolean, onNavigateToMedicalRecord: (Long) -> Unit) {
    val context = LocalContext.current
    val inviteCodeCopiedMessage = stringResource(R.string.family_invite_code_copied)
    val clipboardManager = LocalClipboardManager.current
    val uiState by viewModel.uiState.collectAsState()
    var inviteEmail by rememberSaveable { mutableStateOf("") }
    var selectedRole by rememberSaveable { mutableStateOf("MEMBER") }
    var showCreateDependentSheet by rememberSaveable { mutableStateOf(false) }
    val trimmedInviteEmail = inviteEmail.trim()
    val inviteEmailInvalid = trimmedInviteEmail.isNotBlank() &&
            (!trimmedInviteEmail.contains("@") || !trimmedInviteEmail.contains("."))
    val canInvite = uiState.activeFamilyId != null &&
            trimmedInviteEmail.isNotBlank() &&
            !inviteEmailInvalid &&
            !uiState.isBusy

    LaunchedEffect(uiState.message) {
        if (uiState.message == "Đã gửi lời mời") {
            inviteEmail = ""
        }
        if (uiState.message == "Đã tạo hồ sơ người phụ thuộc") {
            showCreateDependentSheet = false
        }
    }
    if (!canManageFamily) {
        Text(
            text = stringResource(R.string.family_view_only_notice),
            style = MediCareTextStyles.bodyMd,
            color = TextSecondary,
            modifier = Modifier.padding(bottom = AppSpacing.lg),
        )
        uiState.activeFamily?.members?.forEach { member -> FamilyMemberRow(member, onEdit = onNavigateToMedicalRecord) }
        return
    }

    val familyDetail = uiState.activeFamily
    if (familyDetail == null) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = AppSpacing.x2),
            shape = RoundedCornerShape(AppRadius.lg),
            color = SurfaceHigh
        ) {
            Text(
                text = stringResource(R.string.family_select_or_create_notice),
                style = MediCareTextStyles.bodyMd,
                color = TextSecondary,
                modifier = Modifier.padding(AppSpacing.lg)
            )
        }
        return
    }

    val adultMembers = familyDetail.members.filter { !it.isChild }
    val dependentMembers = familyDetail.members.filter { it.isChild }

    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = AppSpacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.family_adult_members_count, adultMembers.size), style = MediCareTextStyles.titleMd, color = TextPrimary)
        OutlinedButton(onClick = { showCreateDependentSheet = true }) {
            Text(stringResource(R.string.family_add_dependent), fontSize = 12.sp)
        }
    }
    adultMembers.forEach { member ->
        FamilyMemberRow(member, onEdit = onNavigateToMedicalRecord)
    }

    if (dependentMembers.isNotEmpty()) {
        Spacer(modifier = Modifier.height(AppSpacing.md))
        Text(stringResource(R.string.family_dependent_members_count, dependentMembers.size), style = MediCareTextStyles.titleMd, color = TextPrimary, modifier = Modifier.padding(bottom = AppSpacing.sm))
        dependentMembers.forEach { member ->
            FamilyMemberRow(member, onEdit = onNavigateToMedicalRecord)
        }
    }
    Spacer(modifier = Modifier.height(AppSpacing.x2))


    Surface(
        shape = RoundedCornerShape(AppRadius.xl),
        shadowElevation = AppElevation.sm,
        color = CardBackground,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
            Text(stringResource(R.string.family_invite_section_title), style = MediCareTextStyles.overline, color = Outline)
            Spacer(modifier = Modifier.height(AppSpacing.md))

            OutlinedTextField(
                value = inviteEmail,
                onValueChange = { inviteEmail = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        stringResource(R.string.family_invite_email_placeholder),
                        style = MediCareTextStyles.bodyMd
                    )
                },
                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(AppRadius.lg),
                isError = inviteEmailInvalid,
                supportingText = {
                    if (inviteEmailInvalid) {
                        Text(stringResource(R.string.family_invalid_email))
                    }
                },
                enabled = uiState.activeFamilyId != null && !uiState.isBusy
            )

            Spacer(modifier = Modifier.height(AppSpacing.md))
            LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                items(JOIN_ROLE_OPTIONS) { role ->
                    val isSelected = selectedRole == role.second
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .background(if (isSelected) PrimaryFixed else SurfaceHigh)
                            .clickable { selectedRole = role.second }
                            .semantics {
                                this.role = Role.RadioButton
                                selected = isSelected
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(role.first),
                            style = MediCareTextStyles.labelSm,
                            color = if (isSelected) PrimaryBlue else TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))
            Button(
                onClick = { viewModel.inviteMember(inviteEmail, selectedRole) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                shape = RoundedCornerShape(AppRadius.lg),
                enabled = canInvite
            ) {
                Text(
                    if (uiState.isBusy) stringResource(R.string.family_invite_loading) else stringResource(R.string.family_invite_action),
                    style = MediCareTextStyles.labelLg,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
            }

            uiState.joinCodeInfo?.let { codeInfo ->
                Spacer(modifier = Modifier.height(AppSpacing.x2))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(AppSpacing.lg))
                Text(stringResource(R.string.family_qr_title), style = MediCareTextStyles.titleMd, color = TextPrimary, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(modifier = Modifier.height(AppSpacing.sm))

                if (!codeInfo.qrCodeBase64.isNullOrEmpty()) {
                    val decodedString = Base64.decode(codeInfo.qrCodeBase64, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(decodedString, 0, decodedString.size)
                    bitmap?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = stringResource(R.string.family_qr_content_description),
                            modifier = Modifier.size(150.dp).align(Alignment.CenterHorizontally)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.lg)
                        .background(PrimaryFixed, RoundedCornerShape(AppRadius.md))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(codeInfo.joinCode, style = MediCareTextStyles.headlineMd.copy(letterSpacing = 2.sp), color = PrimaryBlue)
                }
                OutlinedButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(codeInfo.joinCode))
                        Toast.makeText(context, inviteCodeCopiedMessage, Toast.LENGTH_SHORT).show()
                    },
                    enabled = !uiState.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.sm),
                    shape = RoundedCornerShape(AppRadius.lg)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text(stringResource(R.string.family_copy_invite_code))
                }
                OutlinedButton(
                    onClick = { viewModel.rotateJoinCode() },
                    enabled = !uiState.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.sm),
                    shape = RoundedCornerShape(AppRadius.lg)
                ) {
                    Text(if (uiState.isBusy) stringResource(R.string.family_rotate_code_loading) else stringResource(R.string.family_rotate_code))
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(AppSpacing.x2))

    Text(stringResource(R.string.family_pending_invitations_title), style = MediCareTextStyles.titleMd, color = TextPrimary, modifier = Modifier.padding(bottom = AppSpacing.sm))
    if (uiState.sentInvitations.isEmpty()) {
        Text(stringResource(R.string.family_no_invitations), style = MediCareTextStyles.bodyMd, color = TextSecondary, modifier = Modifier.padding(bottom = AppSpacing.lg))
    } else {
        uiState.sentInvitations.forEach { invite ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(SurfaceHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Text(invite.receiverEmail?.take(1)?.uppercase() ?: "?", style = MediCareTextStyles.labelMd, color = TextSecondary)
                }
                Spacer(modifier = Modifier.width(AppSpacing.md))
                Column {
                    Text(invite.receiverEmail ?: "Người thân", style = MediCareTextStyles.labelMd, color = TextPrimary)
                    Text(
                        invitationStatusLabel(invite.status),
                        style = MediCareTextStyles.bodySm,
                        color = TextSecondary
                    )
                }
            }
        }
    }

    if (showCreateDependentSheet) {
        CreateDependentBottomSheet(
            isBusy = uiState.isBusy,
            onDismissRequest = { showCreateDependentSheet = false },
            onSubmit = { name, dob, gender, relation ->
                viewModel.onCreateDependentSubmit(name, dob, gender, relation)
            }
        )
    }
}

internal fun editableProfileId(member: FamilyMemberSummary): Long? {
    if (!member.isEditable) return null
    return member.profileId?.takeIf { it > 0L }
}

@Composable
fun FamilyMemberRow(member: FamilyMemberSummary, onEdit: (Long) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = AppSpacing.sm),
        shape = RoundedCornerShape(AppRadius.lg),
        shadowElevation = AppElevation.sm,
        color = CardBackground
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(SurfaceHigh),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    member.fullName.take(1).uppercase().ifBlank { "?" },
                    style = MediCareTextStyles.titleLg,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(member.fullName, style = MediCareTextStyles.labelLg.copy(fontSize = 15.sp), color = TextPrimary)
                Text(familyRoleLabel(member.role), style = MediCareTextStyles.bodySm.copy(fontSize = 13.sp), color = TextSecondary)
            }
            val editableProfileId = editableProfileId(member)
            if (editableProfileId != null) {
                IconButton(onClick = { onEdit(editableProfileId) }) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.family_edit_profile),
                        tint = PrimaryBlue,
                    )
                }
            }
        }
    }
}

@Composable
private fun familyRoleLabel(role: String?): String {
    return when (role) {
        "OWNER" -> stringResource(R.string.family_role_owner)
        "ADMIN" -> stringResource(R.string.family_role_admin)
        "FATHER" -> stringResource(R.string.family_role_father)
        "MOTHER" -> stringResource(R.string.family_role_mother)
        "OLDER_BROTHER" -> stringResource(R.string.family_role_older_brother)
        "OLDER_SISTER" -> stringResource(R.string.family_role_older_sister)
        "YOUNGER" -> stringResource(R.string.family_role_younger)
        "OTHER" -> stringResource(R.string.family_role_other)
        "MEMBER" -> stringResource(R.string.family_role_member)
        else -> stringResource(R.string.family_role_member)
    }
}

@Composable
private fun invitationStatusLabel(status: String?): String {
    return when (status) {
        "PENDING" -> stringResource(R.string.family_invitation_pending)
        "ACCEPTED" -> stringResource(R.string.family_invitation_accepted)
        "REJECTED" -> stringResource(R.string.family_invitation_rejected)
        "EXPIRED" -> stringResource(R.string.family_invitation_expired)
        else -> stringResource(R.string.family_invitation_processed)
    }
}
