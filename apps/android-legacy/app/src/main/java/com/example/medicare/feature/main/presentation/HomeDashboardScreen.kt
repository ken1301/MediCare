package com.example.medicare.feature.main.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.example.medicare.R
import com.example.medicare.core.presentation.components.MediCareIcon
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
import com.example.medicare.feature.dashboard.domain.model.DashboardTask
import com.example.medicare.feature.dashboard.domain.model.Family
import com.example.medicare.feature.dashboard.domain.model.Member
import com.example.medicare.feature.dashboard.presentation.DashboardState
import com.example.medicare.feature.dashboard.presentation.DashboardViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDashboardScreen(
    viewModel: DashboardViewModel,
    refreshTrigger: Int = 0,
    onNavigateToMedicine: () -> Unit,
    onNavigateToAppointment: () -> Unit,
    onNavigateToVaccine: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToTask: (DashboardTask) -> Unit
) {
    val uiState by viewModel.dashboardState.collectAsState()
    val selectedMemberId by viewModel.selectedMemberId.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val currentFamilyId by viewModel.currentFamilyId.collectAsState()
    val scrollState = rememberScrollState()
    var showFamilySwitcher by remember { mutableStateOf(false) }

    LaunchedEffect(refreshTrigger) {
        viewModel.fetchDashboard()
    }

    when (val state = uiState) {
        is DashboardState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PrimaryBlue)
            }
        }

        is DashboardState.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.dashboard_load_error),
                    style = MediCareTextStyles.titleLg,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                Text(
                    text = state.error,
                    style = MediCareTextStyles.bodyMd,
                    color = Color(0xFFEF4444),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(AppSpacing.lg))
                OutlinedButton(onClick = viewModel::fetchDashboard) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.sm))
                    Text(stringResource(R.string.dashboard_retry))
                }
            }
        }

        is DashboardState.Success -> {
            val dashboard = state.data
            val activeFamily = dashboard.families.firstOrNull { it.id == currentFamilyId } ?: dashboard.families.firstOrNull()

            Scaffold(
                containerColor = PageBackground
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PageBackground)
                        .padding(padding)
                        .verticalScroll(scrollState)
                        .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xl / 2)
                ) {
                    HomeHeader(
                        activeFamilyName = activeFamily?.name ?: stringResource(R.string.dashboard_default_family),
                        hasMultipleFamilies = dashboard.families.size > 1,
                        unreadCount = state.unreadCount,
                        onOpenSwitcher = { showFamilySwitcher = true },
                        onNavigateToNotifications = onNavigateToNotifications,
                        onNavigateToProfile = onNavigateToProfile
                    )

                    state.warning?.let { warning ->
                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        InlineDashboardWarning(
                            message = warning,
                            onRetry = viewModel::fetchDashboard,
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.x2))

                    GreetingSection(currentUser?.fullName ?: stringResource(R.string.dashboard_default_user))

                    Spacer(modifier = Modifier.height(AppSpacing.x2))

                    MemberSelector(
                        members = dashboard.members,
                        selectedId = selectedMemberId,
                        onSelect = { viewModel.selectMember(it) }
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.x2))

                    ShortcutGrid(
                        onMed = onNavigateToMedicine,
                        onAppt = onNavigateToAppointment,
                        onVac = onNavigateToVaccine
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.x2))

                    HeroCard(
                        memberCount = dashboard.members.size,
                        unreadCount = state.unreadCount,
                        medCount = state.tasks.count { it.type == "MEDICATION" }
                    )

                    Spacer(modifier = Modifier.height(AppSpacing.x2))

                    TasksSection(
                        tasks = state.tasks,
                        onTaskClick = onNavigateToTask
                    )

                    if (state.tomorrowTasks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(AppSpacing.x2))
                        TomorrowTasksSection(
                            tasks = state.tomorrowTasks,
                            onTaskClick = onNavigateToTask
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.x2))

                    HealthBriefCard(text = state.aiSummaryText)

                    Spacer(modifier = Modifier.height(AppSpacing.x8))
                }

                if (showFamilySwitcher) {
                    ModalBottomSheet(
                        onDismissRequest = { showFamilySwitcher = false },
                        containerColor = CardBackground,
                        shape = RoundedCornerShape(topStart = AppRadius.x2 + 4.dp, topEnd = AppRadius.x2 + 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.x2).padding(bottom = AppSpacing.x4)) {
                            Text(
                                stringResource(R.string.dashboard_select_family),
                                style = MediCareTextStyles.titleLg,
                                color = TextPrimary,
                                modifier = Modifier.padding(bottom = AppSpacing.md)
                            )
                            dashboard.families.forEach { family ->
                                val isActive = family.id == (activeFamily?.id ?: "")
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = AppSpacing.xs)
                                        .clip(RoundedCornerShape(AppRadius.xl))
                                        .background(if (isActive) PrimaryFixed else Color.Transparent)
                                        .clickable {
                                            viewModel.switchFamily(family)
                                            showFamilySwitcher = false
                                        }
                                        .semantics { role = Role.Button }
                                        .padding(horizontal = AppSpacing.lg, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            family.name,
                                            style = MediCareTextStyles.labelLg.copy(fontSize = 15.sp),
                                            color = if (isActive) PrimaryBlue else TextPrimary
                                        )
                                        Text(
                                            stringResource(R.string.dashboard_family_member),
                                            style = MediCareTextStyles.bodySm,
                                            color = TextSecondary
                                        )
                                    }
                                    if (isActive) {
                                        Text("✓", style = MediCareTextStyles.titleLg, color = PrimaryBlue)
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

@Composable
fun HomeHeader(
    activeFamilyName: String,
    hasMultipleFamilies: Boolean,
    unreadCount: Int,
    onOpenSwitcher: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToProfile: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable { if (hasMultipleFamilies) onOpenSwitcher() }
                .semantics { role = Role.Button }
        ) {
            Icon(Icons.Default.Home, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(activeFamilyName, style = MediCareTextStyles.titleXl.copy(fontSize = 22.sp), color = PrimaryBlue)
            if (hasMultipleFamilies) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = PrimaryBlue)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(SurfaceHigh)
                    .clickable { onNavigateToProfile() }
                    .semantics { role = Role.Button },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Person, contentDescription = null, tint = Outline, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onNavigateToNotifications() }
                    .semantics { role = Role.Button }
            ) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = stringResource(R.string.dashboard_notifications),
                    tint = Color(0xFF475569),
                    modifier = Modifier.size(28.dp)
                )
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color.Red)
                            .align(Alignment.TopEnd)
                            .offset(x = (-2).dp, y = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun GreetingSection(name: String) {
    Column {
        Text(stringResource(R.string.dashboard_greeting, name), style = MediCareTextStyles.headlineLg.copy(fontSize = 26.sp), color = TextPrimary)
        Text(
            stringResource(R.string.dashboard_greeting_subtitle),
            style = MediCareTextStyles.bodyMd,
            color = TextSecondary,
            modifier = Modifier.padding(top = AppSpacing.xs)
        )
    }
}

@Composable
fun MemberSelector(members: List<Member>, selectedId: String?, onSelect: (String?) -> Unit) {
    Column {
        Text(stringResource(R.string.dashboard_members_heading), style = MediCareTextStyles.overline, color = Color(0xFF94A3B8))
        Spacer(modifier = Modifier.height(AppSpacing.md))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            item {
                MemberPill(stringResource(R.string.dashboard_all_members), selectedId == null) { onSelect(null) }
            }
            items(members) { member ->
                MemberPill(member.name, selectedId == member.selectorId) {
                    onSelect(member.selectorId)
                }
            }
        }
    }
}

@Composable
fun MemberPill(name: String, isActive: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(AppRadius.full))
            .background(if (isActive) PrimaryBlue else Color(0xFFF1F5F9))
            .clickable { onClick() }
            .semantics { role = Role.Button }
            .padding(horizontal = AppSpacing.xl, vertical = 10.dp)
    ) {
        Text(
            name,
            style = MediCareTextStyles.labelMd,
            color = if (isActive) Color.White else Color(0xFF475569)
        )
    }
}
@Composable
fun ShortcutGrid(onMed: () -> Unit, onAppt: () -> Unit, onVac: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md), modifier = Modifier.fillMaxWidth()) {
        ShortcutCard(stringResource(R.string.dashboard_medication_shortcut), "pill", 0xFF0EA5E9, 0xFFE0F2FE, Modifier.weight(1f), onMed)
        ShortcutCard(stringResource(R.string.dashboard_appointment_shortcut), "calendar_month", 0xFFA855F7, 0xFFF3E8FF, Modifier.weight(1f), onAppt)
        ShortcutCard(stringResource(R.string.dashboard_vaccination_shortcut), "syringe", 0xFF0097A7, 0xFFE0F7FA, Modifier.weight(1f), onVac)
    }
}

@Composable
fun ShortcutCard(label: String, iconName: String, iconColor: Long, bgColor: Long, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .height(100.dp)
            .clickable { onClick() }
            .semantics { role = Role.Button },
        shape = RoundedCornerShape(AppRadius.x2),
        color = CardBackground,
        shadowElevation = AppElevation.sm,
        border = BorderStroke(1.dp, Color(0xFFF1F5F9))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(54.dp).clip(CircleShape).background(Color(bgColor)),
                contentAlignment = Alignment.Center
            ) {
                MediCareIcon(name = iconName, contentDescription = null, tint = Color(iconColor), modifier = Modifier.size(26.dp))
            }
            Spacer(modifier = Modifier.height(AppSpacing.sm + 2.dp))
            Text(label, style = MediCareTextStyles.labelSm, color = TextPrimary)
        }
    }
}

@Composable
fun HeroCard(memberCount: Int, unreadCount: Int, medCount: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF0EA5E9),
                        Color(0xFF2563EB),
                        Color(0xFF1D4ED8),
                    )
                )
            )
            .padding(20.dp)
    ) {
        Box(
            modifier = Modifier
                .size(150.dp)
                .align(Alignment.TopEnd)
                .offset(x = 48.dp, y = (-56).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
        )
        Box(
            modifier = Modifier
                .size(96.dp)
                .align(Alignment.BottomStart)
                .offset(x = (-42).dp, y = 46.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
        )

        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.dashboard_today),
                        style = MediCareTextStyles.labelMd.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        if (unreadCount > 0) stringResource(R.string.dashboard_attention) else stringResource(R.string.dashboard_all_good),
                        style = MediCareTextStyles.headlineLg.copy(fontSize = 25.sp, lineHeight = 30.sp),
                        color = Color.White,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassModule(
                    label = stringResource(R.string.dashboard_members_stat),
                    value = memberCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                GlassModule(
                    label = stringResource(R.string.dashboard_reminders_stat),
                    value = unreadCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                GlassModule(
                    label = stringResource(R.string.dashboard_medication_stat),
                    value = medCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun GlassModule(
    label: String,
    value: String,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .height(76.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(value, style = MediCareTextStyles.titleLg.copy(fontSize = 20.sp), color = Color.White)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            label.uppercase(Locale.ROOT),
            style = MediCareTextStyles.labelSm.copy(fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.78f),
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
fun TasksSection(tasks: List<DashboardTask>, onTaskClick: (DashboardTask) -> Unit) {
    Column {
        Text(stringResource(R.string.dashboard_tasks_today), style = MediCareTextStyles.overline, color = Color(0xFF94A3B8))
        Spacer(modifier = Modifier.height(AppSpacing.md))

        if (tasks.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.x2),
                color = CardBackground,
                shadowElevation = AppElevation.sm,
                border = BorderStroke(1.dp, Color(0xFFF1F5F9))
            ) {
                Row(modifier = Modifier.padding(AppSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFFF1F5F9)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(24.dp))
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.lg))
                    Column {
                        Text(stringResource(R.string.dashboard_tasks_complete), style = MediCareTextStyles.labelLg.copy(fontSize = 15.sp), color = TextPrimary)
                    }
                }
            }
        } else {
            tasks.forEach { task ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppSpacing.md)
                        .clickable { onTaskClick(task) }
                        .semantics { role = Role.Button },
                    shape = RoundedCornerShape(AppRadius.x2),
                    color = CardBackground,
                    shadowElevation = AppElevation.sm,
                    border = BorderStroke(1.dp, Color(0xFFF1F5F9))
                ) {
                    Row(modifier = Modifier.padding(AppSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(Color(task.iconBgColor)), contentAlignment = Alignment.Center) {
                            MediCareIcon(
                                name = task.icon.ifBlank { "check_circle" },
                                contentDescription = null,
                                tint = Color(task.iconColor),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.lg))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.title, style = MediCareTextStyles.labelLg.copy(fontSize = 15.sp), color = TextPrimary)
                            Text(task.subtitle, style = MediCareTextStyles.bodySm.copy(fontSize = 13.sp), color = TextSecondary)
                        }
                        if (task.badge != null) {
                            val isTomorrow = task.badge.contains("Ngày mai")
                            val isToday = task.badge.contains("Hôm nay")
                            val badgeBg = if (isTomorrow) Color(0xFFFFEDD5) else if (isToday) Color(0xFFFEE2E2) else Color(0xFFEEF2FF)
                            val badgeColor = if (isTomorrow) Color(0xFFF97316) else if (isToday) Color(0xFFEF4444) else Color(0xFF4F46E5)

                            Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(badgeBg).padding(horizontal = 10.dp, vertical = 5.dp)) {
                                Text(task.badge, style = MediCareTextStyles.labelSm.copy(fontSize = 11.sp), color = badgeColor)
                            }
                        } else {
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TomorrowTasksSection(tasks: List<DashboardTask>, onTaskClick: (DashboardTask) -> Unit) {
    Column {
        Text(stringResource(R.string.dashboard_tasks_tomorrow), style = MediCareTextStyles.overline, color = Color(0xFF94A3B8))
        Spacer(modifier = Modifier.height(AppSpacing.md))

        tasks.forEach { task ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = AppSpacing.md)
                    .clickable { onTaskClick(task) }
                    .semantics { role = Role.Button },
                shape = RoundedCornerShape(AppRadius.x2),
                color = CardBackground,
                shadowElevation = AppElevation.sm,
                border = BorderStroke(1.dp, Color(0xFFF1F5F9))
            ) {
                Row(modifier = Modifier.padding(AppSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(Color(task.iconBgColor)), contentAlignment = Alignment.Center) {
                        MediCareIcon(
                            name = task.icon.ifBlank { "check_circle" },
                            contentDescription = null,
                            tint = Color(task.iconColor),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.lg))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(task.title, style = MediCareTextStyles.labelLg.copy(fontSize = 15.sp), color = TextPrimary)
                        Text(task.subtitle, style = MediCareTextStyles.bodySm.copy(fontSize = 13.sp), color = TextSecondary)
                    }
                    if (task.badge != null) {
                        val isTomorrow = task.badge.contains("Ngày mai")
                        val isToday = task.badge.contains("Hôm nay")
                        val badgeBg = if (isTomorrow) Color(0xFFFFEDD5) else if (isToday) Color(0xFFFEE2E2) else Color(0xFFEEF2FF)
                        val badgeColor = if (isTomorrow) Color(0xFFF97316) else if (isToday) Color(0xFFEF4444) else Color(0xFF4F46E5)

                        Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(badgeBg).padding(horizontal = 10.dp, vertical = 5.dp)) {
                            Text(task.badge, style = MediCareTextStyles.labelSm.copy(fontSize = 11.sp), color = badgeColor)
                        }
                    } else {
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun HealthBriefCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.x2),
        color = Color(0xFFE1F5FE),
        border = BorderStroke(1.dp, Color(0xFF0047AB).copy(alpha = 0.05f))
    ) {
        Column(modifier = Modifier.padding(AppSpacing.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(36.dp).clip(RoundedCornerShape(AppRadius.lg)).background(Color(0xFF0047AB)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(AppSpacing.sm + 2.dp))
                Text(stringResource(R.string.dashboard_health_summary), style = MediCareTextStyles.overline.copy(letterSpacing = 1.sp), color = Color(0xFF0047AB))
            }
            Spacer(modifier = Modifier.height(AppSpacing.md))
            Text("\"$text\"", style = MediCareTextStyles.bodyMd.copy(fontStyle = FontStyle.Italic, lineHeight = 22.sp), color = TextPrimary)
        }
    }
}

@Composable
private fun InlineDashboardWarning(
    message: String,
    onRetry: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.xl),
        color = Color(0xFFFFF7ED),
        border = BorderStroke(1.dp, Color(0xFFFED7AA))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Notifications,
                contentDescription = null,
                tint = Color(0xFFEA580C),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(AppSpacing.sm))
            Text(
                text = message,
                style = MediCareTextStyles.bodySm,
                color = Color(0xFF9A3412),
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(AppSpacing.xs))
                Text(stringResource(R.string.dashboard_retry))
            }
        }
    }
}
