package com.example.medicare.feature.medical.presentation

import android.annotation.SuppressLint
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.medicare.R
import com.example.medicare.feature.dashboard.presentation.DashboardViewModel
import com.example.medicare.feature.medical.data.remote.ParsedMedicationDto
import java.io.File
import java.util.UUID

private const val MAX_OCR_TEXT_LENGTH = 10_000
private const val OCR_SAVE_PENDING = 0
private const val OCR_SAVE_IN_PROGRESS = 1
private const val OCR_SAVE_SUCCEEDED = 2
private const val OCR_SAVE_FAILED = 3

private val UriSaver = Saver<Uri?, String>(
    save = { it?.toString() },
    restore = { it.toUri() }
)

internal val ParsedMedicationListSaver = Saver<List<ParsedMedicationDto>, List<Map<String, Any?>>>(
    save = { list ->
        list.map { dto ->
            mapOf(
                "medicineName" to dto.medicineName,
                "totalQuantity" to dto.totalQuantity,
                "unit" to dto.unit,
                "dosage" to dto.dosage,
                "frequency" to dto.frequency,
                "frequencySource" to dto.frequencySource,
                "frequencyRequiresReview" to dto.frequencyRequiresReview,
                "timesPerDay" to dto.timesPerDay,
                "durationDays" to dto.durationDays,
                "notes" to dto.notes
            )
        }
    },
    restore = { list ->
        list.map { map ->
            ParsedMedicationDto(
                medicineName = map["medicineName"] as? String ?: "",
                totalQuantity = map["totalQuantity"] as? Int,
                unit = map["unit"] as? String,
                dosage = map["dosage"] as? String,
                frequency = map["frequency"] as? String,
                frequencySource = map["frequencySource"] as? String,
                frequencyRequiresReview = map["frequencyRequiresReview"] as? Boolean ?: true,
                timesPerDay = map["timesPerDay"] as? Int,
                durationDays = map["durationDays"] as? Int,
                notes = map["notes"] as? String
            )
        }
    }
)

internal fun normalizeOcrStepState(step: Int, parsedMedications: List<ParsedMedicationDto>): Int {
    return if (step == 1 && parsedMedications.isEmpty()) 0 else step
}

internal fun mergeOcrMedicationNotes(dosage: String?, notes: String?): String? {
    val values = listOfNotNull(
        dosage?.trim()?.takeIf { it.isNotEmpty() },
        notes?.trim()?.takeIf { it.isNotEmpty() }
    )
    return values.takeIf { it.isNotEmpty() }?.joinToString("\n")
}
internal val OcrSaveStatusListSaver = Saver<List<Int>, ArrayList<Int>>(
    save = { ArrayList(it) },
    restore = { statuses ->
        // An interrupted request must be retryable after process death.
        ArrayList(statuses.map { status ->
            if (status == OCR_SAVE_IN_PROGRESS) OCR_SAVE_FAILED else status
        })
    }
)

internal fun normalizeOcrSaveStatuses(statuses: List<Int>, itemCount: Int): List<Int> {
    return statuses.take(itemCount).let { current ->
        current + List(itemCount - current.size) { OCR_SAVE_PENDING }
    }
}

@SuppressLint("LocalContextResourcesRead")
@Composable
fun OcrScannerScreen(
    dashboardViewModel: DashboardViewModel,
    medicineViewModel: MedicineViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val cameraSuccessMessage = stringResource(R.string.ocr_camera_success_message)
    val cameraFailureMessage = stringResource(R.string.ocr_camera_failure_message)
    val noMedicationDetectedMessage = stringResource(R.string.ocr_no_medication_detected)
    val emptyMedicationListMessage = stringResource(R.string.ocr_empty_medication_list)
    val medicineNameRequiredMessage = stringResource(R.string.ocr_medicine_name_required)
    var rawStep by rememberSaveable { mutableIntStateOf(0) } // 0 = Scan/Raw Text, 1 = Confirm/Edit
    var selectedImageUri by rememberSaveable(stateSaver = UriSaver) { mutableStateOf<Uri?>(null) }
    var rawText by rememberSaveable { mutableStateOf("") }
    var consentGiven by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var ocrBatchId by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var ocrSaveStatuses by rememberSaveable(stateSaver = OcrSaveStatusListSaver) {
        mutableStateOf(emptyList())
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var parsedMedications by rememberSaveable(stateSaver = ParsedMedicationListSaver) {
        mutableStateOf<List<ParsedMedicationDto>>(emptyList())
    }
    var pendingCameraUri by rememberSaveable(stateSaver = UriSaver) { mutableStateOf<Uri?>(null) }

    val step = normalizeOcrStepState(rawStep, parsedMedications)
    LaunchedEffect(step) {
        if (step != rawStep) {
            rawStep = step
        }
    }


    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImageUri = uri
            errorMessage = null
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured: Boolean ->
        val uri = pendingCameraUri
        if (captured && uri != null) {
            selectedImageUri = uri
            errorMessage = null
            Toast.makeText(
                context,
                cameraSuccessMessage,
                Toast.LENGTH_LONG
            ).show()
        } else {
            Toast.makeText(
                context,
                cameraFailureMessage,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun createCameraImageUri(): Uri {
        val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
        val imageFile = File.createTempFile("medicine_ocr_", ".jpg", cameraDir)
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .border(width = 1.dp, color = Color(0xFFF1F5F9), shape = RoundedCornerShape(0.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (!isSaving) {
                            if (step == 1) {
                                rawStep = 0
                            } else {
                                onBack()
                            }
                        }
                    },
                    enabled = !isSaving
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.ocr_back_content_description),
                        tint = Color(0xFF0F172A)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(
                        if (step == 0) R.string.ocr_scan_title else R.string.ocr_confirm_title
                    ),
                    color = Color(0xFF0F172A),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        containerColor = Color(0xFFF8FAFC)
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (step == 0) {
                // Step 0: Scan image and get raw text
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Image Container
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0F172A))
                            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selectedImageUri != null) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = selectedImageUri,
                                    contentDescription = stringResource(R.string.ocr_selected_image_description),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color.Black.copy(alpha = 0.6f))
                                        .clickable {
                                            selectedImageUri = null
                                            rawText = ""
                                        }
                                        .padding(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(R.string.ocr_remove_image_description),
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Icon(
                                    Icons.Default.DocumentScanner,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.ocr_no_image_title),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.ocr_no_image_description),
                                    color = Color(0xFF94A3B8),
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                val cameraUri = createCameraImageUri()
                                pendingCameraUri = cameraUri
                                errorMessage = null
                                cameraLauncher.launch(cameraUri)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFF1F5F9),
                                contentColor = Color(0xFF334155)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.ocr_take_photo),
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = { imagePicker.launch("image/*") },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFEEF2FF),
                                contentColor = Color(0xFF4F46E5)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.ocr_gallery),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Raw text field for OCR text review before AI parsing.
                    if (selectedImageUri != null || rawText.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.ocr_result_title),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF334155),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                        )

                        OutlinedTextField(
                            value = rawText,
                            onValueChange = { rawText = it.take(MAX_OCR_TEXT_LENGTH) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            shape = RoundedCornerShape(12.dp),
                            placeholder = {
                                Text(stringResource(R.string.ocr_raw_text_placeholder))
                            }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = consentGiven,
                                onCheckedChange = { consentGiven = it }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ocr_ai_consent),
                                fontSize = 12.sp,
                                color = Color(0xFF475569),
                                lineHeight = 16.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Parse buttons
                        Button(
                            onClick = {
                                isLoading = true
                                errorMessage = null
                                medicineViewModel.parseOcrText(
                                    rawText = rawText,
                                    consentGiven = consentGiven,
                                    onSuccess = { results ->
                                        isLoading = false
                                        if (results.isEmpty()) {
                                            errorMessage = noMedicationDetectedMessage
                                        } else {
                                            ocrBatchId = UUID.randomUUID().toString()
                                            parsedMedications = results
                                            ocrSaveStatuses = emptyList()
                                            rawStep = 1
                                        }
                                    },
                                    onError = { err ->
                                        isLoading = false
                                        errorMessage = err
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                            shape = RoundedCornerShape(12.dp),
                            enabled = rawText.isNotBlank() && consentGiven && !isLoading
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.ocr_analyze_action),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Display Error
                        AnimatedVisibility(visible = errorMessage != null) {
                            Column(
                                modifier = Modifier
                                    .padding(vertical = 12.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFFEF2F2))
                                    .border(1.dp, Color(0xFFFCA5A5), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.ReportProblem, contentDescription = null, tint = Color(0xFFDC2626))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.ocr_analysis_error_title),
                                        color = Color(0xFFDC2626),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = errorMessage ?: "",
                                    color = Color(0xFF991B1B),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            } else {
                // Step 1: Confirmation & Edit screen
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item {
                            Text(
                                stringResource(R.string.ocr_review_notice),
                                fontSize = 13.sp,
                                color = Color(0xFF475569),
                                fontWeight = FontWeight.Medium
                            )
                        }

                        itemsIndexed(parsedMedications) { index, med ->
                            val saveStatus = ocrSaveStatuses.getOrNull(index) ?: OCR_SAVE_PENDING
                            val itemIsSaved = saveStatus == OCR_SAVE_SUCCEEDED
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            stringResource(R.string.ocr_medication_number, index + 1),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = Color(0xFF4F46E5)
                                        )
                                        IconButton(
                                            onClick = {
                                                if (!isSaving && !itemIsSaved) {
                                                    parsedMedications = parsedMedications.filterIndexed { i, _ -> i != index }
                                                    ocrSaveStatuses = ocrSaveStatuses.filterIndexed { i, _ -> i != index }
                                                }
                                            },
                                            enabled = !isSaving && !itemIsSaved
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = stringResource(R.string.ocr_delete_row),
                                                tint = if (isSaving) Color(0xFF94A3B8) else Color(0xFFEF4444)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Medicine Name
                                    OutlinedTextField(
                                        value = med.medicineName,
                                        onValueChange = { newName ->
                                            if (!isSaving && !itemIsSaved) {
                                                parsedMedications = parsedMedications.mapIndexed { i, m ->
                                                    if (i == index) m.copy(medicineName = newName) else m
                                                }
                                            }
                                        },
                                        label = { Text(stringResource(R.string.ocr_medicine_name)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        enabled = !isSaving && !itemIsSaved
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        // Quantity
                                        OutlinedTextField(
                                            value = (med.totalQuantity ?: "").toString(),
                                            onValueChange = { qtyStr ->
                                                if (!isSaving && !itemIsSaved) {
                                                    val newQty = qtyStr.toIntOrNull()
                                                    parsedMedications = parsedMedications.mapIndexed { i, m ->
                                                        if (i == index) m.copy(totalQuantity = newQty) else m
                                                    }
                                                }
                                            },
                                            label = { Text(stringResource(R.string.ocr_quantity)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            enabled = !isSaving && !itemIsSaved
                                        )

                                        // Unit
                                        OutlinedTextField(
                                            value = med.unit ?: "",
                                            onValueChange = { newUnit ->
                                                if (!isSaving && !itemIsSaved) {
                                                    parsedMedications = parsedMedications.mapIndexed { i, m ->
                                                        if (i == index) m.copy(unit = newUnit) else m
                                                    }
                                                }
                                            },
                                            label = { Text(stringResource(R.string.ocr_unit)) },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            enabled = !isSaving && !itemIsSaved
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Dosage/Notes
                                    OutlinedTextField(
                                        value = med.dosage ?: "",
                                        onValueChange = { newDosage ->
                                            if (!isSaving && !itemIsSaved) {
                                                parsedMedications = parsedMedications.mapIndexed { i, m ->
                                                    if (i == index) m.copy(dosage = newDosage) else m
                                                }
                                            }
                                        },
                                        label = { Text(stringResource(R.string.ocr_dosage)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        enabled = !isSaving && !itemIsSaved
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    val frequencyText = med.frequencySource
                                        ?: med.frequency
                                        ?: stringResource(R.string.ocr_frequency_unknown)
                                    val frequencyDetail = med.timesPerDay
                                        ?.let { stringResource(R.string.ocr_frequency_detail, it) }
                                        .orEmpty()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = if (med.frequencyRequiresReview) {
                                                Icons.Default.ReportProblem

                                            } else {
                                                Icons.Default.Schedule
                                            },
                                            contentDescription = null,
                                            tint = if (med.frequencyRequiresReview) {
                                                Color(0xFFB45309)
                                            } else {
                                                Color(0xFF047857)
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (med.frequencyRequiresReview) {
                                                stringResource(R.string.ocr_frequency_review, frequencyText)
                                            } else {
                                                stringResource(
                                                    R.string.ocr_frequency_ocr,
                                                    frequencyText,
                                                    frequencyDetail
                                                )
                                            },
                                            color = if (med.frequencyRequiresReview) {
                                                Color(0xFF92400E)
                                            } else {
                                                Color(0xFF065F46)
                                            },
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp
                                        )
                                    if (saveStatus != OCR_SAVE_PENDING) {
                                        Text(
                                            text = when (saveStatus) {
                                                OCR_SAVE_SUCCEEDED -> stringResource(R.string.ocr_save_succeeded)
                                                OCR_SAVE_IN_PROGRESS -> stringResource(R.string.ocr_save_in_progress)
                                                else -> stringResource(R.string.ocr_save_failed)
                                            },
                                            color = if (itemIsSaved) Color(0xFF047857) else Color(0xFFB45309),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(top = 8.dp)
                                        )
                                    }
                                    }
                                }
                            }
                        }

                        item {
                            Button(
                                onClick = {
                                    if (!isSaving) {
                                        parsedMedications = parsedMedications + ParsedMedicationDto(
                                            medicineName = "",
                                            totalQuantity = 1,
                                            unit = "viên",
                                            dosage = ""
                                        )
                                        ocrSaveStatuses = normalizeOcrSaveStatuses(ocrSaveStatuses, parsedMedications.size)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF4F46E5)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                border = borderStroke(1.dp, Color(0xFFE2E8F0)),
                                enabled = !isSaving
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    stringResource(R.string.ocr_add_manual_medication),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Bottom action bar
                    Card(
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (parsedMedications.isEmpty()) {
                                        Toast.makeText(
                                            context,
                                            emptyMedicationListMessage,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@Button
                                    }
                                    // Verify all meds have a name
                                    if (parsedMedications.any { it.medicineName.isBlank() }) {
                                        Toast.makeText(
                                            context,
                                            medicineNameRequiredMessage,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@Button
                                    }

                                    val saveSnapshot = parsedMedications.toList()
                                    ocrSaveStatuses = normalizeOcrSaveStatuses(ocrSaveStatuses, saveSnapshot.size)
                                    isSaving = true

                                    fun saveNext(idx: Int) {
                                        if (idx >= saveSnapshot.size) {
                                            val finalStatuses = normalizeOcrSaveStatuses(ocrSaveStatuses, saveSnapshot.size)
                                            val savedCount = finalStatuses.count { it == OCR_SAVE_SUCCEEDED }
                                            val failedCount = finalStatuses.count { it == OCR_SAVE_FAILED }
                                            ocrSaveStatuses = finalStatuses
                                            isSaving = false
                                            if (failedCount == 0 && savedCount == saveSnapshot.size) {
                                                Toast.makeText(
                                                    context,
                                                    context.resources.getQuantityString(
                                                        R.plurals.ocr_save_all_succeeded,
                                                        savedCount,
                                                        savedCount
                                                    ),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                onBack()
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    context.resources.getQuantityString(
                                                        R.plurals.ocr_save_partial,
                                                        savedCount,
                                                        savedCount,
                                                        failedCount
                                                    ),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                            return
                                        }
                                        if (ocrSaveStatuses.getOrNull(idx) == OCR_SAVE_SUCCEEDED) {
                                            saveNext(idx + 1)
                                            return
                                        }
                                        val med = saveSnapshot[idx]
                                        ocrSaveStatuses = ocrSaveStatuses.mapIndexed { i, status ->
                                            if (i == idx) OCR_SAVE_IN_PROGRESS else status
                                        }
                                        medicineViewModel.addMedicine(
                                            name = med.medicineName,
                                            quantity = med.totalQuantity ?: 1,
                                            unit = med.unit ?: "viên",
                                            expiryDate = null,
                                            notes = mergeOcrMedicationNotes(med.dosage, med.notes),
                                            idempotencyKey = "$ocrBatchId:$idx",
                                            onSuccess = {
                                                ocrSaveStatuses = ocrSaveStatuses.mapIndexed { i, status ->
                                                    if (i == idx) OCR_SAVE_SUCCEEDED else status
                                                }
                                                saveNext(idx + 1)
                                            },
                                            onError = {
                                                ocrSaveStatuses = ocrSaveStatuses.mapIndexed { i, status ->
                                                    if (i == idx) OCR_SAVE_FAILED else status
                                                }
                                                saveNext(idx + 1)
                                            }
                                        )
                                    }

                                    saveNext(0)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                                shape = RoundedCornerShape(12.dp),
                                enabled = !isSaving
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                                } else {
                                    Icon(Icons.Default.Save, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (ocrSaveStatuses.any { it == OCR_SAVE_FAILED || it == OCR_SAVE_SUCCEEDED }) {
                                            stringResource(R.string.ocr_retry_unsaved)
                                        } else {
                                            stringResource(R.string.ocr_save_all)
                                        },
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
}

@Composable
private fun borderStroke(width: androidx.compose.ui.unit.Dp, color: Color) =
    androidx.compose.foundation.BorderStroke(width, color)
