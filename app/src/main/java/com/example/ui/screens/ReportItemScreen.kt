package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.ImageStorageHelper
import com.example.data.ImageValidationResult
import com.example.data.ItemCategories
import com.example.data.ReportType
import com.example.ui.VisionUiState
import com.example.ui.components.CameraCaptureDialog
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.FullScreenImagePreviewDialog
import com.example.ui.components.InlineAiLoadingCard
import com.example.ui.theme.Lavender100
import com.example.ui.theme.Lavender300
import com.example.ui.theme.Lavender50
import com.example.ui.theme.Lavender500
import com.example.ui.theme.Lavender600
import com.example.ui.theme.Navy800
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportItemScreen(
    reportType: ReportType,
    isSubmitting: Boolean,
    busyMessage: String?,
    visionState: VisionUiState,
    onAnalyzePhoto: (Uri) -> Unit,
    onClearVision: () -> Unit,
    onBack: () -> Unit,
    onSwitchMode: (ReportType) -> Unit,
    onSubmit: (
        itemName: String,
        description: String,
        category: String,
        location: String,
        dateTimeText: String,
        pickedPhotoUri: Uri?,
        detectedColor: String,
        detectedBrandOrMarkings: String,
        visibleFeatures: List<String>
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isLost = reportType == ReportType.LOST

    var pickedPhotoUri by remember(reportType) { mutableStateOf<Uri?>(null) }
    var selectedPhotoName by remember(reportType) { mutableStateOf<String?>(null) }
    var pendingCapturedUri by remember(reportType) { mutableStateOf<Uri?>(null) }
    var zoomedPreviewUri by remember(reportType) { mutableStateOf<Uri?>(null) }
    var showCameraDialog by remember { mutableStateOf(false) }
    var cameraPermissionError by remember(reportType) { mutableStateOf<String?>(null) }
    var photoUploadError by remember(reportType) { mutableStateOf<String?>(null) }
    var isValidatingUpload by remember(reportType) { mutableStateOf(false) }

    var itemName by remember(reportType) { mutableStateOf("") }
    var description by remember(reportType) { mutableStateOf("") }
    var selectedCategory by remember(reportType) { mutableStateOf(ItemCategories.all.first()) }
    var detectedColor by remember(reportType) { mutableStateOf("") }
    var detectedBrandOrMarkings by remember(reportType) { mutableStateOf("") }
    var visibleFeatures by remember(reportType) { mutableStateOf<List<String>>(emptyList()) }
    var location by remember(reportType) { mutableStateOf("") }

    val defaultDateTime = remember {
        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date())
    }
    var dateTimeText by remember(reportType) { mutableStateOf(defaultDateTime) }
    var validationError by remember(reportType) { mutableStateOf<String?>(null) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }

    // Apply Gemini Vision findings automatically when analysis completes
    LaunchedEffect(visionState) {
        if (visionState is VisionUiState.Success) {
            val analysis = visionState.analysis
            selectedCategory = analysis.category
            detectedColor = analysis.primaryColor
            detectedBrandOrMarkings = analysis.brandOrMarkings
            visibleFeatures = analysis.visibleFeatures
            if (itemName.isBlank() && analysis.suggestedName.isNotBlank()) {
                itemName = analysis.suggestedName
            }
            if (description.isBlank() && analysis.suggestedDescription.isNotBlank()) {
                description = analysis.suggestedDescription
            }
        }
    }

    fun handlePickedFileUri(uri: Uri?) {
        if (uri == null) return
        photoUploadError = null
        cameraPermissionError = null
        validationError = null
        isValidatingUpload = true
        coroutineScope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            when (val result = ImageStorageHelper.validateSelectedImage(context, uri)) {
                is ImageValidationResult.Valid -> {
                    ImageStorageHelper.deleteTempCaptureUri(context, pendingCapturedUri)
                    pendingCapturedUri = null
                    pickedPhotoUri = uri
                    selectedPhotoName = result.displayName
                    photoUploadError = null
                    isValidatingUpload = false
                    onAnalyzePhoto(uri)
                }

                is ImageValidationResult.Invalid -> {
                    isValidatingUpload = false
                    photoUploadError = result.errorMessage
                }
            }
        }
    }

    fun clearSelectedPhoto() {
        ImageStorageHelper.deleteTempCaptureUri(context, pickedPhotoUri)
        pickedPhotoUri = null
        selectedPhotoName = null
        detectedColor = ""
        detectedBrandOrMarkings = ""
        visibleFeatures = emptyList()
        photoUploadError = null
        onClearVision()
    }

    // Native device file picker via Storage Access Framework (zero storage permissions, Play compliant)
    // Allows browsing all device/laptop folders (Downloads, Images, Drive, etc.) for JPG/JPEG/PNG/WEBP
    val nativeFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        handlePickedFileUri(uri)
    }

    // Fallback content picker if a device lacks the DocumentsUI OpenDocument handler
    val fallbackFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        handlePickedFileUri(uri)
    }

    // Runtime CAMERA permission request for Take Photo
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        if (granted) {
            cameraPermissionError = null
            showCameraDialog = true
        } else {
            cameraPermissionError =
                "Camera permission was denied. Enable camera access to take a photo, or use Upload Photo to pick an image from your device."
        }
    }

    fun openCameraWithPermissionCheck() {
        photoUploadError = null
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPermission) {
            cameraPermissionError = null
            showCameraDialog = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchNativeFilePicker() {
        cameraPermissionError = null
        photoUploadError = null
        try {
            nativeFilePickerLauncher.launch(ImageStorageHelper.SUPPORTED_IMAGE_MIME_TYPES)
        } catch (_: ActivityNotFoundException) {
            try {
                fallbackFilePickerLauncher.launch("image/*")
            } catch (_: Exception) {
                photoUploadError =
                    "Unable to open the file picker on this device. Please ensure a Files or Gallery app is installed, or use Take Photo instead."
            }
        } catch (_: Exception) {
            photoUploadError =
                "Could not open the file picker. Please try again or use Take Photo instead."
        }
    }

    if (showCameraDialog) {
        CameraCaptureDialog(
            onPhotoCaptured = { capturedUri ->
                ImageStorageHelper.deleteTempCaptureUri(context, pendingCapturedUri)
                pendingCapturedUri = capturedUri
                showCameraDialog = false
                cameraPermissionError = null
                photoUploadError = null
                validationError = null
            },
            onFallbackToUpload = {
                launchNativeFilePicker()
            },
            onDismiss = {
                showCameraDialog = false
            }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = pendingDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDateMillis = datePickerState.selectedDateMillis ?: System.currentTimeMillis()
                        showDatePicker = false
                        showTimePicker = true
                    }
                ) {
                    Text("Next: Time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val cal = remember { Calendar.getInstance() }
        val timePickerState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedCal = Calendar.getInstance().apply {
                            timeInMillis = pendingDateMillis
                            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                            set(Calendar.MINUTE, timePickerState.minute)
                        }
                        dateTimeText = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                            .format(pickedCal.time)
                        showTimePicker = false
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        onClearVision()
                        onBack()
                    },
                    modifier = Modifier.testTag("report_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Navigate back"
                    )
                }
                Column {
                    Text(
                        text = if (isLost) "Report Lost Item" else "Report Found Item",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (isLost) {
                            "Upload a photo for Gemini Vision analysis and top-3 match ranking."
                        } else {
                            "Gemini identifies features automatically to match with the owner."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Mode toggle pill
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReportType.entries.forEach { mode ->
                        val active = mode == reportType
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) Navy800 else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onClearVision()
                                    onSwitchMode(mode)
                                }
                                .testTag("switch_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = if (mode == ReportType.LOST) "Lost Item" else "Found Item",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(vertical = 10.dp)
                                    .align(Alignment.CenterVertically),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Photo Upload & Gemini Vision Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isLost) "Item Photo" else "Found Item Photo",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = CircleShape,
                            color = Lavender100
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = Lavender600,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Gemini Vision",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Lavender600,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    when {
                        pendingCapturedUri != null -> {
                            // Captured Photo Preview with Retake, Remove, and Confirm actions
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("captured_photo_preview_section"),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Lavender50)
                                        .clickable { zoomedPreviewUri = pendingCapturedUri }
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(pendingCapturedUri)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "Captured photo preview awaiting confirmation",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, Navy900.copy(alpha = 0.55f))
                                                )
                                            )
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = Navy800.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PhotoCamera,
                                                contentDescription = null,
                                                tint = Lavender100,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "Captured Preview",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PureWhite,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Navy900.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ZoomIn,
                                                contentDescription = "Inspect captured photo",
                                                tint = PureWhite,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Inspect",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PureWhite
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "Review your photo, then tap Confirm to run Gemini AI image analysis.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            ImageStorageHelper.deleteTempCaptureUri(context, pendingCapturedUri)
                                            pendingCapturedUri = null
                                            openCameraWithPermissionCheck()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("retake_photo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retake", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            ImageStorageHelper.deleteTempCaptureUri(context, pendingCapturedUri)
                                            pendingCapturedUri = null
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("remove_captured_photo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Remove", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }

                                Button(
                                    onClick = {
                                        val confirmedUri = pendingCapturedUri ?: return@Button
                                        pickedPhotoUri = confirmedUri
                                        selectedPhotoName = ImageStorageHelper.readDisplayName(context, confirmedUri)
                                            ?: "Captured Photo"
                                        pendingCapturedUri = null
                                        photoUploadError = null
                                        validationError = null
                                        onAnalyzePhoto(confirmedUri)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Lavender500,
                                        contentColor = PureWhite
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("confirm_captured_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Confirm", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }

                        pickedPhotoUri != null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("selected_photo_preview"),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(212.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Lavender50)
                                        .clickable { zoomedPreviewUri = pickedPhotoUri }
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(pickedPhotoUri)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "Selected item photo preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, Navy900.copy(alpha = 0.55f))
                                                )
                                            )
                                    )
                                    if (!selectedPhotoName.isNullOrBlank()) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Navy800.copy(alpha = 0.86f),
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(10.dp)
                                                .widthIn(max = 220.dp)
                                        ) {
                                            Text(
                                                text = selectedPhotoName!!,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PureWhite,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Navy800.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(10.dp)
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable { clearSelectedPhoto() }
                                            .testTag("remove_confirmed_photo_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove photo",
                                                tint = PureWhite,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Navy900.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ZoomIn,
                                                contentDescription = "Inspect photo full screen",
                                                tint = PureWhite,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Zoom",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PureWhite
                                            )
                                        }
                                    }
                                }

                                // Explicit Change Photo and Remove Photo options
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { launchNativeFilePicker() },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("change_photo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddPhotoAlternate,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Change Photo",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = { clearSelectedPhoto() },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("remove_photo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Remove Photo",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(136.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Lavender50.copy(alpha = 0.85f))
                                    .drawBehind {
                                        val strokeWidth = 1.5.dp.toPx()
                                        val dash = 8.dp.toPx()
                                        val gap = 6.dp.toPx()
                                        drawRoundRect(
                                            color = Lavender300,
                                            style = Stroke(
                                                width = strokeWidth,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), 0f)
                                            ),
                                            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                                        )
                                    }
                                    .clickable { launchNativeFilePicker() }
                                    .testTag("upload_image_area"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Lavender100,
                                            modifier = Modifier.size(42.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                                    contentDescription = null,
                                                    tint = Lavender600,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Navy800.copy(alpha = 0.1f),
                                            modifier = Modifier.size(42.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PhotoCamera,
                                                    contentDescription = null,
                                                    tint = Navy800,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "Add a clear photo of the item",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Navy800,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Supports JPG, JPEG, PNG & WEBP from your device or laptop",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // Upload validation progress indicator
                    AnimatedVisibility(visible = isValidatingUpload) {
                        InlineAiLoadingCard(
                            title = "Preparing Selected Photo",
                            subtitle = "Validating format and loading high-clarity preview..."
                        )
                    }

                    // Helpful inline file upload error banner
                    AnimatedVisibility(visible = photoUploadError != null) {
                        ErrorBannerCard(
                            title = "Photo Upload Issue",
                            message = photoUploadError.orEmpty(),
                            primaryActionLabel = "Try Again",
                            onPrimaryAction = { launchNativeFilePicker() },
                            primaryActionTestTag = "retry_upload_photo_button",
                            onDismiss = { photoUploadError = null },
                            modifier = Modifier.testTag("photo_upload_error_banner")
                        )
                    }

                    // Helpful inline camera permission denied error card
                    AnimatedVisibility(visible = cameraPermissionError != null) {
                        ErrorBannerCard(
                            title = "Camera Access Required",
                            message = cameraPermissionError.orEmpty(),
                            primaryActionLabel = "Open Settings",
                            onPrimaryAction = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                context.startActivity(intent)
                            },
                            primaryActionTestTag = "open_camera_settings_button",
                            secondaryActionLabel = "Try Again",
                            onSecondaryAction = { openCameraWithPermissionCheck() },
                            secondaryActionTestTag = "retry_camera_permission_button",
                            onDismiss = { cameraPermissionError = null },
                            modifier = Modifier.testTag("camera_permission_error_banner")
                        )
                    }

                    // Gemini Vision Analysis Result / Loading / Error Panel
                    AnimatedVisibility(visible = visionState !is VisionUiState.Idle) {
                        when (visionState) {
                            is VisionUiState.Analyzing -> {
                                InlineAiLoadingCard(
                                    title = "Analyzing Photo with Gemini AI",
                                    subtitle = "Identifying category, main colour, brand/markings, and visible features...",
                                    modifier = Modifier.testTag("vision_loading_banner")
                                )
                            }

                            is VisionUiState.Success -> {
                                val analysis = visionState.analysis
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Lavender50,
                                    border = BorderStroke(1.dp, Lavender100),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("vision_result_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = Lavender600,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "AI Image Understanding",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Navy800
                                                )
                                            }
                                            if (analysis.suggestedDescription.isNotBlank() && description != analysis.suggestedDescription) {
                                                TextButton(
                                                    onClick = { description = analysis.suggestedDescription }
                                                ) {
                                                    Text("Use AI Description", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }

                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(shape = CircleShape, color = Navy800) {
                                                Text(
                                                    text = "Category: ${analysis.category}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PureWhite,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                            if (analysis.primaryColor.isNotBlank()) {
                                                Surface(shape = CircleShape, color = Lavender100) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Palette,
                                                            contentDescription = null,
                                                            tint = Lavender600,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = analysis.primaryColor,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = Navy800,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = if (analysis.brandOrMarkings.isNotBlank()) Lavender100 else PureWhite,
                                                border = BorderStroke(1.dp, Lavender100)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.Label,
                                                        contentDescription = null,
                                                        tint = Lavender600,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = if (analysis.brandOrMarkings.isNotBlank()) {
                                                            "Brand/Markings: ${analysis.brandOrMarkings}"
                                                        } else {
                                                            "No readable brand/markings"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Navy800
                                                    )
                                                }
                                            }
                                            analysis.visibleFeatures.forEach { feature ->
                                                Surface(
                                                    shape = CircleShape,
                                                    color = PureWhite,
                                                    border = BorderStroke(1.dp, Lavender100)
                                                ) {
                                                    Text(
                                                        text = feature,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Lavender600,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            is VisionUiState.Error -> {
                                ErrorBannerCard(
                                    title = "Gemini AI Unavailable — Manual Entry Ready",
                                    message = visionState.message,
                                    primaryActionLabel = if (pickedPhotoUri != null) "Retry Analysis" else null,
                                    onPrimaryAction = if (pickedPhotoUri != null) {
                                        { onAnalyzePhoto(pickedPhotoUri!!) }
                                    } else null,
                                    primaryActionTestTag = "retry_vision_button",
                                    modifier = Modifier.testTag("vision_error_banner")
                                )
                            }

                            VisionUiState.Idle -> Unit
                        }
                    }

                    // Side-by-side Upload Photo & Take Photo action buttons (or Take Photo + Re-analyze when a photo is already selected)
                    if (pendingCapturedUri == null) {
                        if (pickedPhotoUri == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { launchNativeFilePicker() },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("upload_image_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Upload Photo",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = { openCameraWithPermissionCheck() },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Navy800,
                                        contentColor = PureWhite
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("take_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Take Photo",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { openCameraWithPermissionCheck() },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Navy800,
                                        contentColor = PureWhite
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("take_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Take Photo",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = { onAnalyzePhoto(pickedPhotoUri!!) },
                                    enabled = visionState !is VisionUiState.Analyzing,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("reanalyze_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Re-analyze",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Form Fields Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = itemName,
                        onValueChange = {
                            itemName = it.take(120)
                            validationError = null
                        },
                        label = { Text("Item Name *") },
                        placeholder = {
                            Text(
                                if (isLost) "e.g., Navy Commuter Backpack"
                                else "e.g., Black Wireless Headphones"
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("report_item_name_input")
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = {
                            description = it.take(1000)
                            validationError = null
                        },
                        label = { Text("Description *") },
                        placeholder = {
                            Text("Include color, brand, unique tags, scratches, or accessories...")
                        },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("report_description_input")
                    )

                    // Category selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Category",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ItemCategories.all.forEach { category ->
                                FilterChip(
                                    selected = selectedCategory == category,
                                    onClick = { selectedCategory = category },
                                    label = { Text(category) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Lavender500,
                                        selectedLabelColor = PureWhite
                                    ),
                                    modifier = Modifier.testTag("category_chip_${category.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = detectedColor,
                        onValueChange = { detectedColor = it.take(60) },
                        label = { Text("Main Colour (AI-detected or manual)") },
                        placeholder = { Text("e.g., Dark Navy, Matte Black, Silver") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = Lavender500
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("report_color_input")
                    )

                    OutlinedTextField(
                        value = detectedBrandOrMarkings,
                        onValueChange = { detectedBrandOrMarkings = it.take(80) },
                        label = { Text("Brand or Visible Markings (if readable)") },
                        placeholder = { Text("e.g., Apex logo, monogram initials, woven tag") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Label,
                                contentDescription = null,
                                tint = Lavender500
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("report_brand_input")
                    )

                    OutlinedTextField(
                        value = location,
                        onValueChange = {
                            location = it.take(200)
                            validationError = null
                        },
                        label = { Text(if (isLost) "Last Seen Location *" else "Found Location *") },
                        placeholder = {
                            Text(
                                if (isLost) "e.g., Central Library 2nd Floor"
                                else "e.g., Blue Bottle Cafe, 3rd St"
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = Lavender500
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("report_location_input")
                    )

                    // Date and Time Picker Row
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isLost) "Date & Time Last Seen *" else "Date & Time Found *",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = dateTimeText,
                            onValueChange = {
                                dateTimeText = it.take(80)
                                validationError = null
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = Lavender500
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showDatePicker = true },
                                    modifier = Modifier.testTag("pick_date_time_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = "Pick date and time",
                                        tint = Navy800
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_datetime_input")
                        )
                    }
                }
            }

            if (validationError != null) {
                ErrorBannerCard(
                    title = "Please Complete Required Fields",
                    message = validationError!!,
                    onDismiss = { validationError = null }
                )
            }

            Button(
                onClick = {
                    when {
                        pendingCapturedUri != null ->
                            validationError = "Please confirm or remove your captured photo before submitting."
                        itemName.isBlank() -> validationError = "Please enter the item name."
                        description.isBlank() -> validationError = "Please provide a short description."
                        location.isBlank() -> validationError = "Please enter the location."
                        dateTimeText.isBlank() -> validationError = "Please specify the date and time."
                        else -> {
                            validationError = null
                            onSubmit(
                                itemName.trim(),
                                description.trim(),
                                selectedCategory,
                                location.trim(),
                                dateTimeText.trim(),
                                pickedPhotoUri,
                                detectedColor.trim(),
                                detectedBrandOrMarkings.trim(),
                                visibleFeatures
                            )
                        }
                    }
                },
                enabled = !isSubmitting && visionState !is VisionUiState.Analyzing,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLost) Navy800 else Lavender500,
                    contentColor = PureWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("submit_report_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = PureWhite,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = busyMessage ?: "Submitting & ranking matches...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isLost) "Submit Lost Report & Match" else "Submit Found Report & Match",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (zoomedPreviewUri != null) {
        FullScreenImagePreviewDialog(
            imageKey = zoomedPreviewUri.toString(),
            title = selectedPhotoName ?: if (isLost) "Lost Item Photo" else "Found Item Photo",
            subtitle = if (pendingCapturedUri != null) "Captured preview • awaiting confirmation" else "Selected photo",
            onDismiss = { zoomedPreviewUri = null }
        )
    }
}
