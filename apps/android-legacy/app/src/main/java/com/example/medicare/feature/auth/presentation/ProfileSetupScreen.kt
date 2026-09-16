package com.example.medicare.feature.auth.presentation

import android.app.DatePickerDialog
import android.widget.DatePicker
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.example.medicare.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale

private val BUSINESS_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(
    viewModel: ProfileSetupViewModel,
    userName: String,
    onSetupComplete: () -> Unit
) {
    val context = LocalContext.current
    val setupState by viewModel.setupState.collectAsState()

    var selectedDate by rememberSaveable { mutableStateOf("") }
    var selectedGender by rememberSaveable { mutableStateOf("MALE") }
    
    val genderOptions = listOf(
        "MALE" to "Nam",
        "FEMALE" to "Nữ",
        "OTHER" to "Khác"
    )

    // Handle success
    LaunchedEffect(setupState) {
        if (setupState is ProfileSetupState.Success) {
            onSetupComplete()
        }
    }

    val calendar = Calendar.getInstance()
    val datePickerDialog = DatePickerDialog(
        context,
        { _: DatePicker, year: Int, month: Int, dayOfMonth: Int ->
            val formattedDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
            selectedDate = formattedDate
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    )
    datePickerDialog.datePicker.maxDate = LocalDate.now(BUSINESS_ZONE)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.profile_setup_title), fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(R.string.profile_setup_welcome, userName),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = stringResource(R.string.profile_setup_description),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(32.dp))
            
            // Date of birth
            OutlinedTextField(
                value = selectedDate,
                onValueChange = { },
                label = { Text(stringResource(R.string.profile_setup_date_of_birth)) },
                readOnly = true,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    IconButton(onClick = { datePickerDialog.show() }) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = stringResource(R.string.profile_setup_pick_date)
                        )
                    }
                }
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // Gender
            Text(
                text = stringResource(R.string.profile_setup_gender),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Start)
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                genderOptions.forEach { (value, label) ->
                    FilterChip(
                        selected = selectedGender == value,
                        onClick = { selectedGender = value },
                        label = { Text(label) }
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(48.dp))
            
            if (setupState is ProfileSetupState.Error) {
                Text(
                    text = (setupState as ProfileSetupState.Error).error,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
            
            Button(
                onClick = {
                    viewModel.completeProfile(
                        fullName = userName,
                        dateOfBirth = selectedDate,
                        gender = selectedGender
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                enabled = selectedDate.isNotBlank() && setupState !is ProfileSetupState.Loading
            ) {
                if (setupState is ProfileSetupState.Loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(stringResource(R.string.profile_setup_complete), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
