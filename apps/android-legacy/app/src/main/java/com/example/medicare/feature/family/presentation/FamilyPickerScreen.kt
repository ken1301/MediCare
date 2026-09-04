package com.example.medicare.feature.family.presentation

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.medicare.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medicare.core.presentation.components.MediCareIcon
import com.example.medicare.core.presentation.theme.AppElevation
import com.example.medicare.core.presentation.theme.AppRadius
import com.example.medicare.core.presentation.theme.AppSpacing
import com.example.medicare.core.presentation.theme.MediCareTextStyles
import com.example.medicare.core.presentation.theme.CardBackground
import com.example.medicare.core.presentation.theme.PageBackground
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.core.presentation.theme.PrimaryFixed
import com.example.medicare.core.presentation.theme.SurfaceHigh
import com.example.medicare.core.presentation.theme.TextPrimary
import com.example.medicare.core.presentation.theme.TextSecondary
import com.example.medicare.feature.family.domain.model.FamilySummary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyPickerScreen(
    viewModel: FamilyViewModel,
    onNavigateToManagement: (mode: String?) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    var showBottomSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val loadError = uiState.error ?: uiState.invitationError

    LaunchedEffect(Unit) {
        viewModel.loadFamilies()
        viewModel.loadInvitations()
    }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }

    Scaffold(
        containerColor = PageBackground,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardBackground)
                    .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.lg),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.family_picker_title),
                    style = MediCareTextStyles.titleXl,
                    color = TextPrimary,
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(PrimaryBlue)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { showBottomSheet = true },
                    contentAlignment = Alignment.Center,
                ) {
                    MediCareIcon(name = "add", contentDescription = stringResource(R.string.family_add_action), tint = Color.White)
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PageBackground)
                .padding(padding),
        ) {
            when {
                uiState.isLoading || (
                    uiState.isInvitationsLoading &&
                        uiState.myFamilies.isEmpty() &&
                        uiState.receivedInvitations.isEmpty()
                    ) -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = PrimaryBlue,
                    )
                }

                !loadError.isNullOrBlank() && uiState.myFamilies.isEmpty() && uiState.receivedInvitations.isEmpty() -> {
                    FamilyPickerErrorState(
                        message = loadError.orEmpty(),
                        onRetry = {
                            viewModel.loadFamilies()
                            viewModel.loadInvitations()
                        },
                        onOpenActions = { showBottomSheet = true },
                    )
                }

                uiState.myFamilies.isEmpty() && uiState.receivedInvitations.isEmpty() -> {
                    FamilyPickerEmptyState(onStart = { showBottomSheet = true })
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.xl),
                    ) {
                        if (!loadError.isNullOrBlank()) {
                            item {
                                InlineFamilyErrorCard(
                                    message = loadError.orEmpty(),
                                    onRetry = {
                                        viewModel.loadFamilies()
                                        viewModel.loadInvitations()
                                    },
                                )
                            }
                        }

                        if (uiState.myFamilies.isNotEmpty()) {
                            item {
                                Text(
                                    text = stringResource(R.string.family_joined_section),
                                    style = MediCareTextStyles.overline,
                                    color = Color(0xFF94A3B8),
                                    modifier = Modifier.padding(bottom = AppSpacing.md),
                                )
                            }

                            items(uiState.myFamilies, key = { it.id }) { family ->
                                FamilyCard(
                                    item = family,
                                    isActive = family.id == uiState.activeFamilyId,
                                    onPress = {
                                        viewModel.selectFamily(family.id)
                                        onNavigateToManagement(null)
                                    },
                                )
                            }
                        }

                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = AppSpacing.xs)
                                    .clip(RoundedCornerShape(AppRadius.xl))
                                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { showBottomSheet = true }
                                    .background(Color.Transparent)
                                    .border(1.5.dp, Color(0xFFE2E8F0), RoundedCornerShape(AppRadius.xl))
                                    .padding(vertical = AppSpacing.lg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    MediCareIcon(
                                        name = "add_circle",
                                        contentDescription = null,
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                                    Text(
                                        text = stringResource(R.string.family_add_action),
                                        style = MediCareTextStyles.labelMd,
                                        color = PrimaryBlue,
                                    )
                                }
                            }
                        }

                        if (uiState.receivedInvitations.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(AppSpacing.x2))
                                Text(
                                    text = stringResource(R.string.family_pending_invitations_title),
                                    style = MediCareTextStyles.overline,
                                    color = Color(0xFF94A3B8),
                                    modifier = Modifier.padding(bottom = AppSpacing.md),
                                )
                            }

                            items(uiState.receivedInvitations, key = { it.inviteId }) { invite ->
                                val isInFlight = uiState.inFlightInvitationIds.contains(invite.inviteId)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = AppSpacing.sm),
                                    shape = RoundedCornerShape(AppRadius.lg),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    color = CardBackground,
                                    shadowElevation = AppElevation.sm
                                ) {
                                    Row(
                                        modifier = Modifier.padding(AppSpacing.lg),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                invite.name ?: stringResource(R.string.family_default_label),
                                                style = MediCareTextStyles.labelLg,
                                                color = TextPrimary
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                stringResource(R.string.family_invitation_from, invite.senderEmail.orEmpty()),
                                                style = MediCareTextStyles.bodySm,
                                                color = TextSecondary
                                            )
                                        }
                                        Row {
                                            Button(
                                                onClick = { viewModel.handleInvitation(invite.inviteId, true) },
                                                enabled = !isInFlight,
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                                                modifier = Modifier.padding(end = AppSpacing.sm),
                                                contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = 0.dp),
                                                shape = RoundedCornerShape(AppRadius.md)
                                            ) {
                                                Text(stringResource(R.string.family_invitation_accept), color = Color.White, style = MediCareTextStyles.labelSm)
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.handleInvitation(invite.inviteId, false) },
                                                enabled = !isInFlight,
                                                contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = 0.dp),
                                                shape = RoundedCornerShape(AppRadius.md),
                                                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                            ) {
                                                Text(stringResource(R.string.family_invitation_reject), style = MediCareTextStyles.labelSm, color = TextSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = { showBottomSheet = false },
                sheetState = sheetState,
                containerColor = CardBackground,
                dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFE2E8F0)) },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.x2, vertical = AppSpacing.lg)
                        .padding(bottom = AppSpacing.x2),
                ) {
                    Text(
                        text = stringResource(R.string.family_add_action),
                        style = MediCareTextStyles.titleLg,
                        color = TextPrimary,
                        modifier = Modifier.padding(bottom = AppSpacing.lg),
                    )

                    BottomSheetOption(
                        iconName = "home",
                        iconBgColor = PrimaryFixed,
                        iconColor = PrimaryBlue,
                        title = stringResource(R.string.family_create_option_title),
                        subtitle = stringResource(R.string.family_create_option_subtitle),
                        onClick = {
                            scope.launch {
                                sheetState.hide()
                                showBottomSheet = false
                                onNavigateToManagement("create")
                            }
                        },
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    BottomSheetOption(
                        iconName = "qr_code",
                        iconBgColor = Color(0xFFF0FDF4),
                        iconColor = Color(0xFF16A34A),
                        title = stringResource(R.string.family_join_code_option_title),
                        subtitle = stringResource(R.string.family_join_code_option_subtitle),
                        onClick = {
                            scope.launch {
                                sheetState.hide()
                                showBottomSheet = false
                                onNavigateToManagement("join")
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FamilyPickerErrorState(
    message: String,
    onRetry: () -> Unit,
    onOpenActions: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.x3),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(Color(0xFFFFF1F2)),
            contentAlignment = Alignment.Center,
        ) {
            MediCareIcon(
                name = "notifications_active",
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = Color(0xFFDC2626),
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.xl))
        Text(
            text = stringResource(R.string.family_load_error_title),
            style = MediCareTextStyles.titleLg,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        Text(
            text = message,
            style = MediCareTextStyles.bodyMd,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(AppSpacing.x2))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
            shape = RoundedCornerShape(AppRadius.xl),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
        ) {
            Text(stringResource(R.string.common_retry), style = MediCareTextStyles.labelLg, color = Color.White)
        }
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        OutlinedButton(
            onClick = onOpenActions,
            shape = RoundedCornerShape(AppRadius.xl),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        ) {
            Text(stringResource(R.string.family_create_or_join_action), style = MediCareTextStyles.labelLg, color = PrimaryBlue)
        }
    }
}

@Composable
private fun InlineFamilyErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = AppSpacing.md),
        shape = RoundedCornerShape(AppRadius.lg),
        color = Color(0xFFFFF7F7),
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Text(
                text = stringResource(R.string.family_last_load_failed),
                style = MediCareTextStyles.labelLg,
                color = Color(0xFFB91C1C),
            )
            Text(
                text = message,
                style = MediCareTextStyles.bodySm,
                color = Color(0xFF7F1D1D),
            )
            OutlinedButton(
                onClick = onRetry,
                shape = RoundedCornerShape(AppRadius.full),
                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
            ) {
                Text(stringResource(R.string.family_reload_list), color = Color(0xFFB91C1C))
            }
        }
    }
}

@Composable
fun FamilyPickerEmptyState(onStart: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.x3),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(Color(0xFFF1F5F9)),
            contentAlignment = Alignment.Center,
        ) {
            MediCareIcon(
                name = "home",
                contentDescription = null,
                modifier = Modifier.size(52.dp),
                tint = Color(0xFF94A3B8),
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.xl))
        Text(
            text = stringResource(R.string.family_empty_title),
            style = MediCareTextStyles.titleLg,
            color = TextPrimary,
        )
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        Text(
            text = stringResource(R.string.family_empty_description),
            style = MediCareTextStyles.bodyMd,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(AppSpacing.x2))
        Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
            shape = RoundedCornerShape(AppRadius.xl),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
        ) {
            Text(stringResource(R.string.family_start_action), style = MediCareTextStyles.labelLg, color = Color.White)
        }
    }
}

@Composable
fun FamilyCard(item: FamilySummary, isActive: Boolean, onPress: () -> Unit) {
    val bgColor = if (isActive) PrimaryFixed else CardBackground
    val borderColor = if (isActive) PrimaryBlue else Color(0xFFF1F5F9)
    val iconBgColor = if (isActive) PrimaryBlue else PrimaryFixed
    val iconColor = if (isActive) Color.White else PrimaryBlue

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = AppSpacing.md)
            .clickable(role = androidx.compose.ui.semantics.Role.Button) { onPress() },
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        border = BorderStroke(1.5.dp, borderColor),
        shadowElevation = if (isActive) 0.dp else AppElevation.sm,
    ) {
        Row(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(iconBgColor),
                contentAlignment = Alignment.Center,
            ) {
                MediCareIcon(name = "home", contentDescription = null, tint = iconColor, modifier = Modifier.size(28.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MediCareTextStyles.labelLg.copy(fontSize = 16.sp),
                    color = if (isActive) PrimaryBlue else TextPrimary,
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                Text(
                    text = stringResource(R.string.family_member_owner_summary, item.memberCount, item.ownerName),
                    style = MediCareTextStyles.bodySm,
                    color = TextSecondary,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                RoleBadge(role = item.myRole)
                Spacer(modifier = Modifier.height(6.dp))
                if (isActive) {
                    MediCareIcon(name = "check_circle", contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(20.dp))
                } else {
                    MediCareIcon(name = "chevron_right", contentDescription = null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
fun RoleBadge(role: String) {
    val isOwner = role == "OWNER"
    val label = when (role) {
        "OWNER" -> stringResource(R.string.family_role_owner)
        "FATHER" -> stringResource(R.string.family_role_father)
        "MOTHER" -> stringResource(R.string.family_role_mother)
        "OLDER_BROTHER" -> stringResource(R.string.family_role_older_brother)
        "OLDER_SISTER" -> stringResource(R.string.family_role_older_sister)
        "YOUNGER" -> stringResource(R.string.family_role_younger)
        else -> stringResource(R.string.family_role_member)
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isOwner) PrimaryFixed else SurfaceHigh)
            .padding(horizontal = AppSpacing.sm, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MediCareTextStyles.labelSm.copy(fontSize = 11.sp),
            color = if (isOwner) PrimaryBlue else TextSecondary,
        )
    }
}

@Composable
fun BottomSheetOption(
    iconName: String,
    iconBgColor: Color,
    iconColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = androidx.compose.ui.semantics.Role.Button) { onClick() }
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(iconBgColor),
            contentAlignment = Alignment.Center,
        ) {
            MediCareIcon(name = iconName, contentDescription = null, tint = iconColor, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(text = title, style = MediCareTextStyles.labelLg.copy(fontSize = 15.sp), color = TextPrimary)
            Spacer(modifier = Modifier.height(3.dp))
            Text(text = subtitle, style = MediCareTextStyles.bodySm.copy(fontSize = 13.sp), color = TextSecondary)
        }
    }
}
