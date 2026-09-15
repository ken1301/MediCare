package com.example.medicare.feature.ekyc.presentation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medicare.core.presentation.theme.BackgroundLight
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.core.presentation.theme.TextSecondary
import com.example.medicare.R
import com.example.medicare.feature.ekyc.domain.model.VerificationStatus

@Composable
fun DoctorVerificationScreen(
    viewModel: EkycViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        viewModel.onCertificateSelected(uri)
    }
    val hasInitialLoadError =
        !state.isLoading &&
            !state.isSubmitting &&
            state.verification == null &&
            state.error != null &&
            state.certificationNumber.isBlank() &&
            state.specialty.isBlank() &&
            state.hospitalName.isBlank() &&
            state.selectedCertificateUri == null &&
            state.uploadedDocumentUrl.isNullOrBlank()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.ime),
        containerColor = BackgroundLight,
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            when {
                state.isLoading -> {
                    CircularProgressIndicator(
                        color = PrimaryBlue,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                hasInitialLoadError -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Header(onBack = onBack)
                        VerificationLoadErrorState(
                            message = state.error.orEmpty(),
                            onRetry = viewModel::loadStatus,
                        )
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Header(onBack = onBack)
                        StatusBanner(state)
                        VerificationForm(
                            state = state,
                            onCertificationNumberChange = viewModel::onCertificationNumberChange,
                            onSpecialtyChange = viewModel::onSpecialtyChange,
                            onHospitalNameChange = viewModel::onHospitalNameChange,
                            onChooseImage = { imagePicker.launch("image/*") },
                            onSubmit = { viewModel.submit(context) },
                            onRetryStatus = viewModel::loadStatus,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerificationLoadErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Report,
            contentDescription = null,
            tint = Color(0xFFDC2626),
            modifier = Modifier.size(48.dp),
        )
        Text(
            text = stringResource(R.string.ekyc_load_error_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0F172A),
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
            Text(stringResource(R.string.common_retry), modifier = Modifier.padding(start = 8.dp), color = Color.White)
        }
    }
}

@Composable
private fun Header(onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                    tint = Color(0xFF0F172A),
                )
            }
            Text(
                text = stringResource(R.string.ekyc_header_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Color(0xFF0F172A),
            )
        }
        Text(
            text = stringResource(R.string.ekyc_header_description),
            color = TextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun StatusBanner(state: EkycUiState) {
    val status = state.status
    val rejectedFallback = stringResource(R.string.ekyc_status_rejected_fallback)
    val banner = when (status) {
        VerificationStatus.PENDING -> BannerSpec(
            title = stringResource(R.string.ekyc_status_pending_title),
            body = stringResource(R.string.ekyc_status_pending_body),
            iconTint = Color(0xFFD97706),
            background = Color(0xFFFFFBEB),
            icon = Icons.Default.HourglassTop,
        )

        VerificationStatus.APPROVED -> BannerSpec(
            title = stringResource(R.string.ekyc_status_approved_title),
            body = stringResource(R.string.ekyc_status_approved_body),
            iconTint = Color(0xFF16A34A),
            background = Color(0xFFF0FDF4),
            icon = Icons.Default.CheckCircle,
        )

        VerificationStatus.REJECTED -> BannerSpec(
            title = stringResource(R.string.ekyc_status_rejected_title),
            body = state.verification?.rejectionReason ?: rejectedFallback,
            iconTint = Color(0xFFDC2626),
            background = Color(0xFFFEF2F2),
            icon = Icons.Default.Report,
        )

        null -> BannerSpec(
            title = stringResource(R.string.ekyc_status_empty_title),
            body = stringResource(R.string.ekyc_status_empty_body),
            iconTint = PrimaryBlue,
            background = Color.White,
            icon = Icons.Default.VerifiedUser,
        )
    }

    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = banner.background),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(banner.icon, contentDescription = null, tint = banner.iconTint, modifier = Modifier.size(28.dp))
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(banner.title, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                Text(
                    text = banner.body,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun VerificationForm(
    state: EkycUiState,
    onCertificationNumberChange: (String) -> Unit,
    onSpecialtyChange: (String) -> Unit,
    onHospitalNameChange: (String) -> Unit,
    onChooseImage: () -> Unit,
    onSubmit: () -> Unit,
    onRetryStatus: () -> Unit,
) {
    val enabled = !state.isLocked

    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.certificationNumber,
                onValueChange = onCertificationNumberChange,
                enabled = enabled,
                singleLine = true,
                label = { Text(stringResource(R.string.ekyc_certification_number)) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.specialty,
                onValueChange = onSpecialtyChange,
                enabled = enabled,
                singleLine = true,
                label = { Text(stringResource(R.string.ekyc_specialty)) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.hospitalName,
                onValueChange = onHospitalNameChange,
                enabled = enabled,
                singleLine = true,
                label = { Text(stringResource(R.string.ekyc_workplace)) },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedButton(
                onClick = onChooseImage,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = when {
                        state.selectedCertificateUri != null -> stringResource(R.string.ekyc_certificate_selected)
                        !state.uploadedDocumentUrl.isNullOrBlank() -> stringResource(R.string.ekyc_certificate_existing)
                        else -> stringResource(R.string.ekyc_certificate_choose)
                    },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            state.message?.let {
                Text(it, color = PrimaryBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            state.error?.let {
                Text(it, color = Color(0xFFDC2626), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }

            if (!state.isLoading && state.verification != null && state.error != null) {
                OutlinedButton(onClick = onRetryStatus, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ekyc_retry_status), color = PrimaryBlue)
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = onSubmit,
                enabled = state.canSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.isSubmitting) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.ekyc_submitting), modifier = Modifier.padding(start = 8.dp))
                } else {
                    Text(
                        when (state.status) {
                            VerificationStatus.REJECTED -> stringResource(R.string.ekyc_resubmit)
                            else -> stringResource(R.string.ekyc_submit)
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (state.status == VerificationStatus.PENDING) {
                Text(
                    text = stringResource(R.string.ekyc_pending_locked),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private data class BannerSpec(
    val title: String,
    val body: String,
    val iconTint: Color,
    val background: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)
