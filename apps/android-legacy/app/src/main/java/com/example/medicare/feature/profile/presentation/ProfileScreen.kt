package com.example.medicare.feature.profile.presentation

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpCenter
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.PrimaryBlue
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    refreshTrigger: Int = 0,

    onNavigateBack: () -> Unit = {},
    onNavigateToMedicalRecord: () -> Unit = {},
    onNavigateToFamilySetup: () -> Unit = {},
    onNavigateToDoctorVerification: () -> Unit = {},
    onNavigateToDoctorWorkspace: () -> Unit = {},
    onNavigateToPatientBookingCenter: () -> Unit = {},
    onNavigateToPolicy: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(refreshTrigger) {
        viewModel.loadCurrentUser()
    }

    LaunchedEffect(state.successMessage, state.error) {
        if (state.successMessage != null) {
            Toast.makeText(context, state.successMessage, Toast.LENGTH_SHORT).show()
            viewModel.onEvent(ProfileEvent.ClearMessage)
        }
        if (state.error != null) {
            Toast.makeText(context, state.error, Toast.LENGTH_LONG).show()
            viewModel.onEvent(ProfileEvent.ClearMessage)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? ->
            if (uri != null) {
                viewModel.onEvent(ProfileEvent.AvatarSelected(context, uri))
            }
        }
    )

    val calendar = Calendar.getInstance()
    val datePickerDialog = DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val formattedDate = String.format(Locale.US, "%02d/%02d/%04d", dayOfMonth, month + 1, year)
            viewModel.onEvent(ProfileEvent.BirthdayChanged(formattedDate))
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    )
    datePickerDialog.datePicker.maxDate = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(modifier = Modifier.size(48.dp))
            Text(
                text = stringResource(R.string.profile_account_info),
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF1E3A8A)
            )
            TextButton(
                onClick = {
                    if (!state.isEditing) {
                        viewModel.onEvent(ProfileEvent.EditClicked)
                    } else {
                        viewModel.onEvent(ProfileEvent.SaveClicked)
                    }
                },
                enabled = !state.isSaving
            ) {
                Text(
                    text = stringResource(
                        when {
                            state.isSaving -> R.string.profile_saving
                            state.isEditing -> R.string.profile_save
                            else -> R.string.profile_edit
                        }
                    ),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 100.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .shadow(4.dp, CircleShape)
                        .background(Color.White, CircleShape)
                        .padding(4.dp)
                ) {
                    if (state.avatarUri != null) {
                        AsyncImage(
                            model = state.avatarUri,
                            contentDescription = stringResource(R.string.profile_avatar_content_description),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Color(0xFFE2E8F0)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(60.dp))
                        }
                    }

                    if (state.isUploadingAvatar) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Color(0x66000000)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-2).dp, y = (-2).dp)
                            .size(36.dp)
                            .background(PrimaryBlue, CircleShape)
                            .border(3.dp, Color.White, CircleShape)
                            .clickable {
                                if (!state.isUploadingAvatar) {
                                    imagePickerLauncher.launch(
                                        androidx.activity.result.PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = stringResource(R.string.profile_change_avatar), tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = state.fullName.ifBlank { stringResource(R.string.profile_default_user) },
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1E293B)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(state.memberRole, fontSize = 14.sp, color = Color(0xFF64748B))
            }

            Box(modifier = Modifier.padding(bottom = 24.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(2.dp, RoundedCornerShape(24.dp))
                        .background(Color.White, RoundedCornerShape(24.dp))
                        .clickable(role = Role.Button) { onNavigateToMedicalRecord() }
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(PrimaryBlue, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.profile_medical_record), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(stringResource(R.string.profile_medical_record_summary), fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFCBD5E1))
                }
            }

            SectionLabel(stringResource(R.string.profile_personal_info))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Column {
                    InputField(icon = Icons.Default.Person, label = stringResource(R.string.profile_full_name), value = state.fullName, onValueChange = { viewModel.onEvent(ProfileEvent.FullNameChanged(it)) }, editable = state.isEditing)
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    InputField(icon = Icons.Default.Mail, label = stringResource(R.string.profile_email), value = state.email, onValueChange = {}, editable = false, keyboardType = KeyboardType.Email)
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    InputField(icon = Icons.Default.Phone, label = stringResource(R.string.profile_phone), value = state.phone, onValueChange = { viewModel.onEvent(ProfileEvent.PhoneChanged(it)) }, editable = state.isEditing, keyboardType = KeyboardType.Phone)
                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = state.isEditing, role = Role.Button) { datePickerDialog.show() }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color(0xFFEFF6FF), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.profile_birth_date), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = state.birthday.ifEmpty { stringResource(R.string.profile_birth_date_placeholder) },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (state.birthday.isEmpty()) Color(0xFF94A3B8) else Color(0xFF1E293B)
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    InputField(icon = Icons.Default.Cake, label = stringResource(R.string.profile_age), value = state.age, onValueChange = {}, editable = false)
                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    SelectField(
                        icon = Icons.Default.Wc,
                        label = stringResource(R.string.profile_gender),
                        value = state.gender,
                        options = listOf(
                            "MALE" to stringResource(R.string.profile_gender_male),
                            "FEMALE" to stringResource(R.string.profile_gender_female),
                            "OTHER" to stringResource(R.string.profile_gender_other)
                        ),
                        editable = state.isEditing,
                        onSelect = { viewModel.onEvent(ProfileEvent.GenderChanged(it)) }
                    )
                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    SelectField(
                        icon = Icons.Default.Bloodtype,
                        label = stringResource(R.string.profile_blood_type),
                        value = state.bloodType,
                        options = listOf(
                            "A_POSITIVE" to "A+", "A_NEGATIVE" to "A-",
                            "B_POSITIVE" to "B+", "B_NEGATIVE" to "B-",
                            "AB_POSITIVE" to "AB+", "AB_NEGATIVE" to "AB-",
                            "O_POSITIVE" to "O+", "O_NEGATIVE" to "O-",
                            "UNKNOWN" to stringResource(R.string.profile_blood_unknown)
                        ),
                        editable = state.isEditing,
                        onSelect = { viewModel.onEvent(ProfileEvent.BloodTypeChanged(it)) }
                    )
                }
            }

            SectionLabel(stringResource(R.string.profile_notification_settings))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Column {
                    SettingsRowSwitch(icon = Icons.Default.Medication, iconBg = Color(0xFFF0F9FF), iconTint = Color(0xFF0EA5E9), label = stringResource(R.string.profile_medication_reminder), checked = state.medReminder, onCheckedChange = { viewModel.onEvent(ProfileEvent.MedReminderChanged(it)) })
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    SettingsRowSwitch(icon = Icons.Default.CalendarMonth, iconBg = Color(0xFFFDF2F8), iconTint = Color(0xFFDB2777), label = stringResource(R.string.profile_appointment_reminder), checked = state.apptReminder, onCheckedChange = { viewModel.onEvent(ProfileEvent.ApptReminderChanged(it)) })
                }
            }

            SectionLabel(stringResource(R.string.profile_application))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Column {
                    if (state.role == "USER") {
                        SettingsRow(icon = Icons.Default.Verified, iconBg = Color(0xFFECFDF5), iconTint = Color(0xFF16A34A), label = stringResource(R.string.profile_doctor_verification), onClick = onNavigateToDoctorVerification)
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                    }
                    if (state.role == "DOCTOR") {
                        SettingsRow(icon = Icons.Default.LocalHospital, iconBg = Color(0xFFEFF6FF), iconTint = Color(0xFF3B82F6), label = stringResource(R.string.profile_my_clinic), onClick = onNavigateToDoctorWorkspace)
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                    }
                    SettingsRow(icon = Icons.AutoMirrored.Filled.EventNote, iconBg = Color(0xFFF0FDF4), iconTint = Color(0xFF22C55E), label = stringResource(R.string.profile_booking_history), onClick = onNavigateToPatientBookingCenter)
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    SettingsRow(icon = Icons.Default.Language, iconBg = Color(0xFFF5F3FF), iconTint = Color(0xFF7C3AED), label = stringResource(R.string.profile_language), value = stringResource(R.string.profile_vietnamese), enabled = false)
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    SettingsRow(icon = Icons.Default.Security, iconBg = Color(0xFFF0FDFA), iconTint = Color(0xFF0D9488), label = stringResource(R.string.profile_privacy_policy), onClick = onNavigateToPolicy)
                }
            }

            SectionLabel(stringResource(R.string.profile_support))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Column {
                    SettingsRow(icon = Icons.AutoMirrored.Filled.HelpCenter, iconBg = Color(0xFFFFF7ED), iconTint = Color(0xFFEA580C), label = stringResource(R.string.profile_help_center), value = stringResource(R.string.profile_not_enabled), enabled = false)
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    SettingsRow(icon = Icons.Default.BugReport, iconBg = Color(0xFFEFF6FF), iconTint = Color(0xFF2563EB), label = stringResource(R.string.profile_issue_report), value = stringResource(R.string.profile_not_enabled), enabled = false)
                }
            }

            Box(modifier = Modifier.padding(bottom = 20.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFEF2F2), RoundedCornerShape(24.dp))
                        .clickable(role = Role.Button) { onLogout() }
                        .padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(stringResource(R.string.profile_logout), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                }
            }
        }
    }
}



@Composable
fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(Locale.ROOT),
        fontSize = 14.sp,
        fontWeight = FontWeight.ExtraBold,
        color = Color(0xFF64748B),
        letterSpacing = 0.5.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
    )
}

@Composable
fun InputField(
    icon: ImageVector,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    editable: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text,
    placeholder: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(Color(0xFFEFF6FF), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8))
            Spacer(modifier = Modifier.height(2.dp))
            if (editable) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    decorationBox = { innerTextField ->
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(placeholder, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color(0xFF94A3B8))
                        }
                        innerTextField()
                    }
                )
            } else {
                Text(
                    text = value.ifEmpty { placeholder },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (value.isEmpty()) Color(0xFF94A3B8) else Color(0xFF1E293B)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectField(
    icon: ImageVector,
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    editable: Boolean,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val displayValue = options.find { it.first == value }?.second ?: value

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = editable, role = Role.Button) { expanded = true }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(Color(0xFFEFF6FF), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8))
            Spacer(modifier = Modifier.height(2.dp))

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { if (editable) expanded = !expanded }
            ) {
                Text(
                    text = displayValue,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B),
                    modifier = Modifier.menuAnchor(
                        type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                        enabled = editable
                    )
                )
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.second) },
                            onClick = {
                                onSelect(option.first)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
        if (editable) {
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color(0xFFCBD5E1))
        }
    }
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    label: String,
    value: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit = {}
) {
    val textColor = if (enabled) Color(0xFF1E293B) else Color(0xFF94A3B8)
    val chevronColor = if (enabled) Color(0xFFCBD5E1) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(iconBg, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = textColor, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(value, fontSize = 14.sp, color = Color(0xFF64748B), modifier = Modifier.padding(end = 4.dp))
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = chevronColor)
    }
}

@Composable
fun SettingsRowSwitch(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(iconBg, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E293B), modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF3B82F6),
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFFE2E8F0)
            )
        )
    }
}
