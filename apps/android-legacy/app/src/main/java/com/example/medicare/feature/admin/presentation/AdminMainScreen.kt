package com.example.medicare.feature.admin.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.medicare.R

private val AdminNavy = Color(0xFF00629D) // Sử dụng màu xanh chủ đạo của phía User

private enum class AdminTab(
    val labelRes: Int,
    val icon: @Composable () -> Unit,
) {
    DASHBOARD(
        labelRes = R.string.admin_nav_dashboard,
        icon = { Icon(Icons.Default.Analytics, contentDescription = stringResource(R.string.admin_nav_dashboard)) },
    ),
    USERS(
        labelRes = R.string.admin_nav_users,
        icon = { Icon(Icons.Default.Group, contentDescription = stringResource(R.string.admin_nav_users)) },
    ),
    EKYC(
        labelRes = R.string.admin_nav_doctors,
        icon = { Icon(Icons.Default.VerifiedUser, contentDescription = stringResource(R.string.admin_nav_doctors_content_description)) },
    ),
    MODERATION(
        labelRes = R.string.admin_nav_moderation,
        icon = { Icon(Icons.Default.Report, contentDescription = stringResource(R.string.admin_nav_moderation)) },
    ),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminMainScreen(
    onLogout: () -> Unit = {},
    onNavigateToGroupRequests: () -> Unit = {},
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAuditLogs by rememberSaveable { mutableStateOf(false) }
    val currentTab = AdminTab.entries.getOrNull(selectedTab) ?: AdminTab.DASHBOARD

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.medicare_logo_house),
                            contentDescription = stringResource(R.string.admin_logo_content_description),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(stringResource(R.string.admin_app_title), fontWeight = FontWeight.Black)
                    }
                },
                actions = {
                    if (selectedTab == AdminTab.USERS.ordinal) {
                        IconButton(onClick = { showAuditLogs = true }) {
                            Icon(Icons.Default.History, contentDescription = stringResource(R.string.admin_audit_title))
                        }
                    }
                    IconButton(onClick = onNavigateToGroupRequests) {
                        Icon(Icons.Default.Groups, contentDescription = stringResource(R.string.admin_groups_title))
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = stringResource(R.string.admin_logout_content_description))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = AdminNavy,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = AdminNavy,
                modifier = Modifier.navigationBarsPadding(),
            ) {
                AdminTab.entries.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = tab.icon,
                        label = { Text(stringResource(tab.labelRes)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = Color.White,
                            unselectedIconColor = Color(0xFFB3E5FC),
                            unselectedTextColor = Color(0xFFB3E5FC),
                            indicatorColor = Color(0xFF004D7A),
                        ),
                    )
                }
            }
        },
        containerColor = Color(0xFFF8FAFC),
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            when (currentTab) {
                AdminTab.DASHBOARD -> AdminDashboardScreen(
                    onOpenUsers = { selectedTab = AdminTab.USERS.ordinal },
                    onOpenEkyc = { selectedTab = AdminTab.EKYC.ordinal },
                    onOpenModeration = { selectedTab = AdminTab.MODERATION.ordinal },
                )

                AdminTab.USERS -> AdminUserManagementScreen(
                    showAuditLogs = showAuditLogs,
                    onDismissAuditLogs = { showAuditLogs = false }
                )
                AdminTab.EKYC -> AdminEkycScreen()
                AdminTab.MODERATION -> AdminModerationScreen()
            }
        }
    }
}
