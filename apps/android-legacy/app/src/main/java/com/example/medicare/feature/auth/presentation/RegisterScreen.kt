package com.example.medicare.feature.auth.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medicare.R

@Composable
fun RegisterScreen(
    viewModel: AuthViewModel,
    onNavigateToLogin: () -> Unit,
    onNavigateBack: () -> Unit = onNavigateToLogin,
    onNavigateToPolicy: () -> Unit = {},
) {
    var fullName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var phoneNumber by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var agreed by rememberSaveable { mutableStateOf(false) }

    val authState by viewModel.authState.collectAsState()
    val isLoading = authState is AuthState.Loading

    val context = androidx.compose.ui.platform.LocalContext.current
    val googleAuthClient = remember { GoogleAuthClient(context) }
    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val idToken = googleAuthClient.getSignInResult(result.data)
            if (idToken != null) {
                viewModel.loginWithGoogle(idToken)
            }
        }
    }

    LaunchedEffect(authState) {
        if (authState is AuthState.Success) {
            onNavigateToLogin()
            viewModel.resetState()
        }
    }

    Scaffold(containerColor = LegacyBackground) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(LegacyBackground)
                .windowInsetsPadding(WindowInsets.ime)
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier
                    .padding(bottom = 20.dp)
                    .size(40.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.register_back_content_description), tint = LegacyOnSurface)
            }

            Image(
                painter = painterResource(R.drawable.medicare_logo_full),
                contentDescription = stringResource(R.string.login_logo_content_description),
                modifier = Modifier.size(132.dp),
                contentScale = ContentScale.Fit,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.register_title),
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = LegacyOnSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.register_subtitle),
                fontSize = 14.sp,
                color = LegacyOnSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(28.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = LegacySurface.copy(alpha = 0.9f)),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AuthField(
                        label = stringResource(R.string.register_full_name_label),
                        value = fullName,
                        onValueChange = { fullName = it },
                        placeholder = stringResource(R.string.register_full_name_placeholder),
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null, tint = LegacyOutline, modifier = Modifier.size(20.dp))
                        },
                    )
                    AuthField(
                        label = stringResource(R.string.login_email_label),
                        value = email,
                        onValueChange = { email = it },
                        placeholder = stringResource(R.string.login_email_placeholder),
                        leadingIcon = {
                            Icon(Icons.Default.Email, contentDescription = null, tint = LegacyOutline, modifier = Modifier.size(20.dp))
                        },
                        keyboardType = KeyboardType.Email,
                    )
                    AuthField(
                        label = stringResource(R.string.register_phone_number_label),
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it },
                        placeholder = stringResource(R.string.register_phone_number_placeholder),
                        leadingIcon = {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = LegacyOutline, modifier = Modifier.size(20.dp))
                        },
                        keyboardType = KeyboardType.Phone,
                    )
                    AuthField(
                        label = stringResource(R.string.login_password_label),
                        value = password,
                        onValueChange = { password = it },
                        placeholder = stringResource(R.string.register_password_placeholder),
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = LegacyOutline, modifier = Modifier.size(20.dp))
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = LegacyOutline,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Checkbox(
                            checked = agreed,
                            onCheckedChange = { agreed = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = LegacyPrimary,
                                uncheckedColor = LegacyOutline,
                                checkmarkColor = Color.White,
                            ),
                        )
                        Text(
                            text = buildAnnotatedString {
                                append(stringResource(R.string.register_terms_agree_prefix))
                                pushStringAnnotation(tag = "terms", annotation = "terms")
                                withStyle(SpanStyle(color = LegacyPrimary, fontWeight = FontWeight.SemiBold)) {
                                    append(stringResource(R.string.register_terms_of_service))
                                }
                                pop()
                                append(stringResource(R.string.register_terms_and))
                                pushStringAnnotation(tag = "policy", annotation = "policy")
                                withStyle(SpanStyle(color = LegacyPrimary, fontWeight = FontWeight.SemiBold)) {
                                    append(stringResource(R.string.register_privacy_policy))
                                }
                                pop()
                            },
                            fontSize = 13.sp,
                            color = LegacyOnSurfaceVariant,
                            lineHeight = 20.sp,
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 12.dp)
                                .clickable(role = Role.Button, onClick = onNavigateToPolicy),
                        )
                    }

                    PrimaryPillButton(
                        text = if (isLoading) stringResource(R.string.register_button_loading) else stringResource(R.string.register_button),
                        loading = isLoading,
                        enabled = agreed && !isLoading,
                        onClick = { viewModel.register(email, password, fullName, phoneNumber) },
                        icon = {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        },
                    )

                    if (authState is AuthState.Error) {
                        Text(
                            text = (authState as AuthState.Error).error,
                            color = LegacyError,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }

                    DividerRow()

                    OutlinePillButton(
                        text = stringResource(R.string.register_google_button),
                        enabled = !isLoading,
                        onClick = {
                            googleSignInLauncher.launch(googleAuthClient.getSignInIntent())
                        },
                        leading = {
                            Text(
                                text = stringResource(R.string.login_google_icon_text),
                                color = Color(0xFF4285F4),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.register_already_have_account_prompt), fontSize = 14.sp, color = LegacyOnSurfaceVariant)
                TextButton(
                    onClick = onNavigateToLogin,
                ) {
                    Text(
                        text = stringResource(R.string.register_login_action),
                        fontSize = 14.sp,
                        color = LegacyPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
