package com.example.medicare.feature.admin.presentation

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.medicare.MediCareApplication

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminEkycScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as MediCareApplication
    val viewModel: AdminEkycViewModel = viewModel(
        factory = AdminEkycViewModelFactory(application.ekycRepository),
    )
    val state by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showRejectDialog by remember { mutableStateOf(false) }
    var rejectTargetId by remember { mutableStateOf<Long?>(null) }
    var rejectionReason by remember { mutableStateOf("") }

    LaunchedEffect(state.error, state.message) {
        state.error?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearTransientMessage()
        }
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearTransientMessage()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.White,
            contentColor = Color(0xFF1E3A8A),
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = Color(0xFF1E3A8A),
                )
            },
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    selectedTab = 0
                    viewModel.loadPending()
                },
                text = { Text(stringResource(com.example.medicare.R.string.admin_ekyc_pending_tab), fontWeight = FontWeight.Bold) },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    selectedTab = 1
                    viewModel.loadDoctors()
                },
                text = { Text(stringResource(com.example.medicare.R.string.admin_ekyc_verified_doctors_tab), fontWeight = FontWeight.Bold) },
            )
        }

        when (selectedTab) {
            0 -> {
                when {
                    state.isLoadingPending && state.pendingList.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    !state.pendingLoadError.isNullOrBlank() && state.pendingList.isEmpty() -> {
                        AdminVerificationErrorState(
                            title = stringResource(com.example.medicare.R.string.admin_ekyc_pending_load_error),
                            message = state.pendingLoadError.orEmpty(),
                            onRetry = viewModel::loadPending,
                        )
                    }

                    state.pendingList.isEmpty() -> {
                        EmptyListPlaceholder(stringResource(com.example.medicare.R.string.admin_ekyc_pending_empty))
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(state.pendingList, key = { it.id }) { item ->
                                PendingVerificationCard(
                                    item = item,
                                    onApprove = { viewModel.approveVerification(item.id) },
                                    onReject = {
                                        rejectTargetId = item.id
                                        rejectionReason = ""
                                        showRejectDialog = true
                                    },
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                when {
                    state.isLoadingDoctors && state.doctorList.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    !state.doctorLoadError.isNullOrBlank() && state.doctorList.isEmpty() -> {
                        AdminVerificationErrorState(
                            title = stringResource(com.example.medicare.R.string.admin_ekyc_doctors_load_error),
                            message = state.doctorLoadError.orEmpty(),
                            onRetry = viewModel::loadDoctors,
                        )
                    }

                    state.doctorList.isEmpty() -> {
                        EmptyListPlaceholder(stringResource(com.example.medicare.R.string.admin_ekyc_doctors_empty))
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(state.doctorList, key = { it.id }) { doctor ->
                                DoctorSummaryCard(
                                    item = doctor,
                                    onRevoke = { viewModel.revokeDoctor(doctor.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRejectDialog) {
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text(stringResource(com.example.medicare.R.string.admin_ekyc_rejection_title), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        text = stringResource(com.example.medicare.R.string.admin_ekyc_rejection_prompt),
                        color = Color(0xFF64748B),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = rejectionReason,
                        onValueChange = { rejectionReason = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(com.example.medicare.R.string.admin_ekyc_rejection_hint)) },
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        rejectTargetId?.let { id ->
                            viewModel.rejectVerification(id, rejectionReason)
                        }
                        showRejectDialog = false
                    },
                    enabled = rejectionReason.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                ) {
                    Text(stringResource(com.example.medicare.R.string.admin_ekyc_send_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialog = false }) {
                    Text(stringResource(com.example.medicare.R.string.admin_ekyc_cancel_action))
                }
            },
        )
    }
}

@Composable
private fun AdminVerificationErrorState(
    title: String,
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0F172A),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            color = Color(0xFFDC2626),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(onClick = onRetry) {
            Text(stringResource(com.example.medicare.R.string.admin_ekyc_retry_action), color = Color(0xFF1E3A8A))
        }
    }
}
