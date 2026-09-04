package com.example.medicare.feature.auth.presentation

import androidx.compose.foundation.background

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.example.medicare.R

@Composable
fun ForgotPasswordScreen(
    viewModel: AuthViewModel,
    onNavigateToLogin: () -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var otp by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }

    val forgotState by viewModel.forgotPasswordState.collectAsState()
    val isLoading = when (val state = forgotState) {
        is ForgotPasswordState.Loading -> true
        is ForgotPasswordState.OtpSent -> state.isLoading
        else -> false
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.resetForgotPasswordState()
        }
    }

    Scaffold(containerColor = LegacyBackground) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LegacyBackground)
                .windowInsetsPadding(WindowInsets.ime)
                .padding(paddingValues)
        ) {
            // Decorative blobs
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 60.dp, y = (-30).dp)
                    .clip(CircleShape)
                    .background(LegacyPrimaryContainer.copy(alpha = 0.12f))
            )
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .align(Alignment.BottomStart)
                    .padding(bottom = 100.dp)
                    .offset(x = (-60).dp)
                    .clip(CircleShape)
                    .background(LegacyTertiaryContainer.copy(alpha = 0.10f))
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 24.dp, bottom = 32.dp)
            ) {
                // Back Button
                IconButton(
                    onClick = onNavigateToLogin,
                    modifier = Modifier.padding(bottom = 24.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.forgot_password_back_content_description),
                        tint = LegacyOnSurface
                    )
                }

                when (val state = forgotState) {
                    is ForgotPasswordState.ResetSuccess -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 40.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(LegacyPrimaryContainer.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = LegacyPrimary,
                                    modifier = Modifier.size(48.dp)
                                )
                            }

                            Text(
                                text = stringResource(R.string.forgot_password_success_title),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = LegacyOnSurface
                            )

                            Text(
                                text = stringResource(R.string.forgot_password_success_description),
                                fontSize = 14.sp,
                                color = LegacyOnSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                                letterSpacing = 0.1.sp
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            PrimaryPillButton(
                                text = stringResource(R.string.forgot_password_back_to_login),
                                loading = false,
                                enabled = true,
                                onClick = onNavigateToLogin
                            )
                        }
                    }

                    is ForgotPasswordState.OtpSent -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(LegacyPrimaryContainer.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = LegacyPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.forgot_password_reset_title),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = LegacyOnSurface
                            )
                            Text(
                                text = stringResource(R.string.forgot_password_otp_hint, email),
                                fontSize = 14.sp,
                                color = LegacyOnSurfaceVariant,
                                modifier = Modifier.padding(bottom = 16.dp)
                            )
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = LegacySurface.copy(alpha = 0.9f)),
                            shape = RoundedCornerShape(24.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                AuthField(
                                    label = stringResource(R.string.forgot_password_otp_label),
                                    value = otp,
                                    onValueChange = { otp = it.take(6) },
                                    placeholder = stringResource(R.string.forgot_password_otp_placeholder),
                                    leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null, tint = LegacyOutline, modifier = Modifier.size(20.dp)) },
                                    keyboardType = KeyboardType.Number
                                )

                                AuthField(
                                    label = stringResource(R.string.forgot_password_new_password_label),
                                    value = newPassword,
                                    onValueChange = { newPassword = it },
                                    placeholder = stringResource(R.string.forgot_password_new_password_placeholder),
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = LegacyOutline, modifier = Modifier.size(20.dp)) },
                                    visualTransformation = PasswordVisualTransformation()
                                )

                                AuthField(
                                    label = stringResource(R.string.forgot_password_confirm_password_label),
                                    value = confirmPassword,
                                    onValueChange = { confirmPassword = it },
                                    placeholder = stringResource(R.string.forgot_password_confirm_password_placeholder),
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = LegacyOutline, modifier = Modifier.size(20.dp)) },
                                    visualTransformation = PasswordVisualTransformation()
                                )

                                PrimaryPillButton(
                                    text = if (isLoading) stringResource(R.string.forgot_password_processing) else stringResource(R.string.forgot_password_confirm),
                                    loading = isLoading,
                                    enabled = otp.length == 6 && newPassword.length >= 6 && confirmPassword == newPassword && !isLoading,
                                    onClick = { viewModel.resetPassword(email, otp, newPassword, confirmPassword) }
                                )

                                if (state.error != null) {
                                    Text(
                                        text = state.error,
                                        color = LegacyError,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(start = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TextButton(
                                enabled = !isLoading,
                                onClick = { viewModel.forgotPassword(email) }
                            ) {
                                Text(
                                    text = stringResource(R.string.forgot_password_resend_email),
                                    color = LegacyPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    else -> {
                        // Idle / Loading / Error in initial email step
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(LegacyPrimaryContainer.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = LegacyPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.forgot_password_title),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = LegacyOnSurface
                            )
                            Text(
                                text = stringResource(R.string.forgot_password_description),
                                fontSize = 14.sp,
                                color = LegacyOnSurfaceVariant,
                                modifier = Modifier.padding(bottom = 16.dp)
                            )
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = LegacySurface.copy(alpha = 0.9f)),
                            shape = RoundedCornerShape(24.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                AuthField(
                                    label = stringResource(R.string.login_email_label),
                                    value = email,
                                    onValueChange = { email = it },
                                    placeholder = stringResource(R.string.login_email_placeholder),
                                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = LegacyOutline, modifier = Modifier.size(20.dp)) },
                                    keyboardType = KeyboardType.Email
                                )

                                PrimaryPillButton(
                                    text = if (isLoading) stringResource(R.string.forgot_password_sending) else stringResource(R.string.forgot_password_send_code),
                                    loading = isLoading,
                                    enabled = email.isNotBlank() && !isLoading,
                                    onClick = { viewModel.forgotPassword(email) },
                                    icon = {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                )

                                val stepState = state as? ForgotPasswordState.EmailError
                                if (stepState != null) {
                                    Text(
                                        text = stepState.error,
                                        color = LegacyError,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(start = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TextButton(
                                onClick = onNavigateToLogin
                            ) {
                                Text(
                                    text = stringResource(R.string.forgot_password_back_to_login),
                                    color = LegacyPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
