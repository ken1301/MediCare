package com.example.medicare.feature.family.presentation

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.medicare.MediCareApplication
import com.example.medicare.core.presentation.theme.CardBackground
import com.example.medicare.core.presentation.theme.MediCareTextStyles
import com.example.medicare.core.presentation.theme.Outline
import com.example.medicare.core.presentation.theme.PageBackground
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.chat.presentation.FamilyChatDirectoryPane
import com.example.medicare.feature.dashboard.presentation.DashboardViewModel
import com.example.medicare.feature.family.domain.model.FamilySummary
import com.example.medicare.feature.medical.presentation.MedicineScreen
import com.example.medicare.feature.medical.presentation.MedicineViewModel

private enum class FamilyTab(val label: String) {
    MEMBERS("Thành viên"),
    MEDICINE("Tủ thuốc"),
    CHAT("Trò chuyện"),
}

internal fun isFamilyManagerRole(role: String?): Boolean {
    return role == "OWNER" || role == "ADMIN"
}

internal fun canManageFamily(
    activeFamily: com.example.medicare.feature.family.domain.model.FamilyDetailResponse?,
    activeFamilyId: Long?,
    myFamilies: List<FamilySummary>,
    currentUserId: Long?,
): Boolean {
    if (activeFamily != null) {
        if (currentUserId != null) {
            val isOwner = (activeFamily.ownerUserId != null && activeFamily.ownerUserId == currentUserId) ||
                (activeFamily.ownerId != null && activeFamily.ownerId == currentUserId)
            if (isOwner) return true

            val memberMatch = activeFamily.members.firstOrNull { it.userId == currentUserId }
            if (memberMatch != null && isFamilyManagerRole(memberMatch.role)) {
                return true
            }
            return false
        } else {
            return false
        }
    }

    if (activeFamilyId == null) return false
    val summary = myFamilies.firstOrNull { it.id == activeFamilyId }
    return summary?.let { isFamilyManagerRole(it.myRole) } ?: false
}

@Composable
fun FamilyFlowScreen(
    dashboardViewModel: DashboardViewModel,
    medicineViewModel: MedicineViewModel,
    refreshTrigger: Int = 0,
    onNavigateToAddMedicine: () -> Unit = {},
    onNavigateToMedicineSchedule: () -> Unit = {},
    onNavigateToAddSchedule: () -> Unit = {},
    onNavigateToOcrScanner: () -> Unit = {},
    onOpenFamilyChat: (FamilySummary) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val application = context.applicationContext as MediCareApplication
    val currentUserId = remember(context) {
        runCatching {
            com.example.medicare.core.data.storage.SecureSessionManager(context.applicationContext).getUserId()
        }.getOrNull()
    }
    val familyViewModel: FamilyViewModel = viewModel(
        factory = FamilyViewModelFactory(
            repository = application.familyRepository,
            currentUserId = currentUserId,
        ),
    )
    val familyUiState by familyViewModel.uiState.collectAsState()

    var activeTabName by rememberSaveable { mutableStateOf(FamilyTab.MEMBERS.name) }
    val activeTab = try {
        FamilyTab.valueOf(activeTabName)
    } catch (e: Exception) {
        FamilyTab.MEMBERS
    }

    var currentScreen by rememberSaveable { mutableStateOf("picker") }
    var managementMode by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = activeTab == FamilyTab.MEMBERS && currentScreen != "picker") {
        currentScreen = "picker"
    }
    BackHandler(enabled = activeTab == FamilyTab.MEDICINE || activeTab == FamilyTab.CHAT) {
        activeTabName = FamilyTab.MEMBERS.name
    }

    LaunchedEffect(refreshTrigger, activeTab) {
        if (activeTab == FamilyTab.MEMBERS) {
            familyViewModel.loadFamilies()
        }
    }

    val activeFamilyId = familyUiState.activeFamily?.id ?: familyUiState.activeFamilyId
    val canManageFamily = canManageFamily(
        activeFamily = familyUiState.activeFamily,
        activeFamilyId = activeFamilyId,
        myFamilies = familyUiState.myFamilies,
        currentUserId = currentUserId ?: familyViewModel.currentUserId,
    )

    fun openTab(tab: FamilyTab) {
        val requiresFamily = tab == FamilyTab.MEDICINE || tab == FamilyTab.CHAT
        if (requiresFamily && familyUiState.myFamilies.isEmpty()) {
            Toast.makeText(
                context,
                "Hãy tạo hoặc tham gia gia đình trước khi dùng tính năng này.",
                Toast.LENGTH_SHORT,
            ).show()
            activeTabName = FamilyTab.MEMBERS.name
            currentScreen = "picker"
            return
        }
        activeTabName = tab.name
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PageBackground)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBackground),
        ) {
            FamilyTab.entries.forEach { tab ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { openTab(tab) }
                        .semantics {
                            role = Role.Tab
                            selected = activeTab == tab
                        }
                        .padding(top = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = tab.label,
                        style = MediCareTextStyles.labelMd,
                        color = if (activeTab == tab) PrimaryBlue else Outline,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(if (activeTab == tab) PrimaryBlue else Color.Transparent),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
        ) {
            when (activeTab) {
                FamilyTab.MEMBERS -> {
                    when (currentScreen) {
                        "picker" -> FamilyPickerScreen(
                            viewModel = familyViewModel,
                            onNavigateToManagement = { mode ->
                                managementMode = mode
                                currentScreen = "management"
                            },
                        )

                        "management" -> FamilyManagementScreen(
                            viewModel = familyViewModel,
                            mode = managementMode,
                            canManageFamily = canManageFamily,
                            onBack = { currentScreen = "picker" },
                        )
                    }
                }

                FamilyTab.MEDICINE -> MedicineScreen(
                    viewModel = medicineViewModel,
                    refreshTrigger = refreshTrigger,
                    onAddMedicineClick = onNavigateToAddMedicine,
                    onScheduleClick = onNavigateToMedicineSchedule,
                    onAddScheduleClick = onNavigateToAddSchedule,
                    onOcrClick = onNavigateToOcrScanner,
                )

                FamilyTab.CHAT -> FamilyChatDirectoryPane(
                    families = familyUiState.myFamilies,
                    activeFamilyId = activeFamilyId,
                    onOpenMembersTab = { activeTabName = FamilyTab.MEMBERS.name },
                    onSelectFamily = { family ->
                        onOpenFamilyChat(family)
                    },
                )
            }
        }
    }
}
