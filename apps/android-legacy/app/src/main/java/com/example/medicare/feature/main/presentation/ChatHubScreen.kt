package com.example.medicare.feature.main.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medicare.AppConfig
import com.example.medicare.R
import com.example.medicare.core.presentation.components.MediCareIcon
import com.example.medicare.core.presentation.theme.AppRadius
import com.example.medicare.core.presentation.theme.AppSpacing
import com.example.medicare.core.presentation.theme.CardBackground
import com.example.medicare.core.presentation.theme.MediCareTextStyles
import com.example.medicare.core.presentation.theme.Outline
import com.example.medicare.core.presentation.theme.PageBackground
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.core.presentation.theme.TextPrimary
import com.example.medicare.core.presentation.theme.TextSecondary
import com.example.medicare.feature.chat.presentation.AiChatPane
import com.example.medicare.feature.chat.presentation.ConsultationInboxPane

private enum class ChatHubTab {
    AI,
    DOCTOR,
}

@Composable
fun ChatHubScreen(
    onNavigateToConsultationRoom: (Long) -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf(ChatHubTab.DOCTOR) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBackground)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBackground),
        ) {
            ChatHubTab.entries.forEach { tab ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .selectable(
                            selected = activeTab == tab,
                            role = Role.Tab,
                            onClick = { activeTab = tab },
                        )
                        .padding(top = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(
                            if (tab == ChatHubTab.AI) {
                                R.string.chat_hub_ai_tab
                            } else {
                                R.string.chat_hub_doctor_tab
                            }
                        ),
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

        when (activeTab) {
            ChatHubTab.AI -> {
                if (AppConfig.AI_CHAT_ENABLED) {
                    AiChatPane()
                } else {
                    AiCareDisabledPane(onOpenDoctorInbox = { activeTab = ChatHubTab.DOCTOR })
                }
            }
            ChatHubTab.DOCTOR -> ConsultationInboxPane(onNavigateToConsultationRoom = onNavigateToConsultationRoom)
        }
    }
}

@Composable
private fun AiCareDisabledPane(onOpenDoctorInbox: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardBackground)
            .padding(AppSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        MediCareIcon(
            name = "chat",
            contentDescription = stringResource(R.string.chat_hub_ai_content_description),
            tint = PrimaryBlue,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(AppSpacing.lg))
        Text(
            text = stringResource(R.string.chat_hub_ai_disabled_title),
            style = MediCareTextStyles.titleMd,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(AppSpacing.sm))
        Text(
            text = stringResource(R.string.chat_hub_ai_disabled_description),
            style = MediCareTextStyles.bodyMd.copy(lineHeight = 22.sp),
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = AppSpacing.lg)
        )
        Spacer(modifier = Modifier.height(AppSpacing.xl))
        Button(
            onClick = onOpenDoctorInbox,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
            shape = RoundedCornerShape(AppRadius.md),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = stringResource(R.string.chat_hub_open_doctor_consultation),
                style = MediCareTextStyles.labelMd,
                color = Color.White
            )
        }
    }
}
