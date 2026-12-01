package com.swizima.stafftracker.ui.screens

import android.graphics.Bitmap
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swizima.stafftracker.data.OutOfOfficeRepository
import com.swizima.stafftracker.data.ReportBackAttachment
import com.swizima.stafftracker.data.ReportBackManagementAction
import com.swizima.stafftracker.ui.theme.NavyPrimary
import com.swizima.stafftracker.ui.theme.TextPrimaryNavy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportBackScreen(
    profile: com.swizima.stafftracker.data.StaffProfile,
    notificationId: String,
    onNavigateBack: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val notification = OutOfOfficeRepository.notifications.find { it.id == notificationId }

    if (notification == null || (notification.staffMemberId != profile.staffId && !notification.officerName.equals(profile.fullName, ignoreCase = true))) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Report Back", fontWeight = FontWeight.Bold, color = Color.White) },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = NavyPrimary)
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Notification Record Not Found", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))
                Button(onClick = onNavigateBack) {
                    Text("Return to Out-of-Office List")
                }
            }
        }
        return
    }

    // Return & Stakeholders State
    var actualReturnDate by remember { mutableStateOf(notification.endDate.ifBlank { "2026-11-30" }) }
    var showReturnDatePicker by remember { mutableStateOf(false) }
    val returnDatePickerState = rememberDatePickerState()

    var stakeholdersMet by remember { mutableStateOf("") }

    // Key Issues Raised / Matters Discussed
    val keyIssuesList = remember { mutableStateListOf("") }

    // What Was Achieved (Deliverables)
    val deliverablesList = remember { mutableStateListOf("") }

    // Management Actions
    val managementActions = remember { mutableStateListOf<ReportBackManagementAction>() }
    var activeTargetDateIdx by remember { mutableStateOf<Int?>(null) }
    val targetDatePickerState = rememberDatePickerState()

    // Real File & Camera Attachments State
    val attachedFilesList = remember { mutableStateListOf<ReportBackAttachment>() }

    // System File / Image Picker Launcher
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        uris.forEach { uri ->
            try {
                var fileName = "attachment_${System.currentTimeMillis()}"
                var fileSize = 0L
                val mimeType = ctx.contentResolver.getType(uri) ?: "application/octet-stream"

                ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx != -1) fileName = cursor.getString(nameIdx) ?: fileName
                        if (sizeIdx != -1) fileSize = cursor.getLong(sizeIdx)
                    }
                }

                val kind = when {
                    mimeType.startsWith("image/") -> "IMAGE"
                    mimeType.contains("pdf") -> "DOCUMENT"
                    else -> "DOCUMENT"
                }

                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                val base64Data = if (bytes != null && bytes.size < 5 * 1024 * 1024) {
                    "data:$mimeType;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                } else null

                attachedFilesList.add(
                    ReportBackAttachment(
                        name = fileName,
                        mimeType = mimeType,
                        sizeBytes = if (fileSize > 0) fileSize else (bytes?.size?.toLong() ?: 0L),
                        kind = kind,
                        dataUrl = base64Data
                    )
                )
            } catch (e: Exception) {
                Log.e("ReportBackScreen", "Error reading attachment URI: ${e.message}")
            }
        }
    }



    var showConfirmSubmitDialog by remember { mutableStateOf(false) }
    var submissionSuccessMessage by remember { mutableStateOf<String?>(null) }
    var submissionErrorMessage by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val isFormValid = actualReturnDate.isNotBlank() &&
            keyIssuesList.any { it.isNotBlank() } &&
            deliverablesList.any { it.isNotBlank() }

    fun executeReportSubmission() {
        val keyIssues = keyIssuesList.filter { it.isNotBlank() }
        val achievements = deliverablesList.filter { it.isNotBlank() }

        val compiledIssues = keyIssues.joinToString("\n• ")
        val compiledDeliverables = achievements.joinToString("\n• ")

        isSubmitting = true
        submissionErrorMessage = null
        submissionSuccessMessage = null

        scope.launch {
            val apiResult = OutOfOfficeRepository.submitReportBack(
                notificationId = notification.id,
                actualReturnDate = actualReturnDate,
                stakeholdersMet = stakeholdersMet.ifBlank { "N/A" },
                whatWasDone = compiledIssues.ifBlank { "Official engagement execution" },
                whatWasDiscussed = compiledIssues,
                whatWasAchieved = compiledDeliverables,
                outstandingIssues = "None",
                keyIssuesList = keyIssues,
                achievementsList = achievements,
                actions = managementActions,
                attachments = attachedFilesList
            )
            isSubmitting = false

            apiResult.onSuccess {
                submissionSuccessMessage = "✅ Report Back & Management Actions Submitted to Server!"
                Toast.makeText(ctx, "✅ Report Back Submitted Successfully!", Toast.LENGTH_LONG).show()
                delay(2500L)
                onNavigateBack()
            }.onFailure { err ->
                val detailedErr = err.message ?: "Could not connect to API server at 154.72.196.32:9080"
                submissionErrorMessage = "⚠️ API Connection Error: $detailedErr. Please review your details and tap Submit again."
                delay(30000L)
                if (submissionErrorMessage != null) {
                    submissionErrorMessage = null
                }
            }
        }
    }

    // Return Date Picker Dialog
    if (showReturnDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showReturnDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        returnDatePickerState.selectedDateMillis?.let { millis ->
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            actualReturnDate = sdf.format(Date(millis))
                        }
                        showReturnDatePicker = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReturnDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = returnDatePickerState)
        }
    }

    // Management Action Target Date Picker Dialog
    if (activeTargetDateIdx != null) {
        DatePickerDialog(
            onDismissRequest = { activeTargetDateIdx = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        targetDatePickerState.selectedDateMillis?.let { millis ->
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            val formattedDate = sdf.format(Date(millis))
                            val idx = activeTargetDateIdx!!
                            if (idx in managementActions.indices) {
                                managementActions[idx] = managementActions[idx].copy(targetDate = formattedDate)
                            }
                        }
                        activeTargetDateIdx = null
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTargetDateIdx = null }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = targetDatePickerState)
        }
    }

    // Confirmation Alert Dialog
    if (showConfirmSubmitDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmSubmitDialog = false },
            title = { Text("Confirm Report Submission", fontWeight = FontWeight.Bold, color = TextPrimaryNavy) },
            text = { Text("Are you sure you want to submit report?", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmSubmitDialog = false
                        executeReportSubmission()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Yes, Submit Report", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSubmitDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Report Back", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                        Text("Ref: ${notification.referenceNumber} · ${notification.destination}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NavyPrimary)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Banners
            submissionSuccessMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFE8F5E9),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(msg, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color(0xFF1B5E20), modifier = Modifier.weight(1f))
                    }
                }
            }

            submissionErrorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFEBEE),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Error, contentDescription = null, tint = Color(0xFFC62828), modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("API Connection Error", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFFB71C1C))
                            Text(err, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC62828))
                        }
                        IconButton(onClick = { submissionErrorMessage = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFB71C1C))
                        }
                    }
                }
            }

            // Card 1: Engagement Return & Stakeholders
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Engagement Return & Stakeholders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
                    Text("Confirm actual return date and stakeholders or participants engaged", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    OutlinedTextField(
                        value = actualReturnDate,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Actual Return Date *") },
                        trailingIcon = {
                            IconButton(onClick = { showReturnDatePicker = true }) {
                                Icon(Icons.Default.DateRange, contentDescription = "Select Date")
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showReturnDatePicker = true }
                    )

                    OutlinedTextField(
                        value = stakeholdersMet,
                        onValueChange = { stakeholdersMet = it },
                        label = { Text("Stakeholders / Participants Met") },
                        placeholder = { Text("e.g. OPM & Partners") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Card 2: Key issues raised / matters discussed
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Key issues raised / matters discussed *", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
                    Text("Provide at least 1 key issue raised or matter discussed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Button(
                        onClick = { keyIssuesList.add("") },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Issue / Matter", fontWeight = FontWeight.Bold)
                    }

                    keyIssuesList.forEachIndexed { idx, issueText ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text("${idx + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedTextField(
                                value = issueText,
                                onValueChange = { keyIssuesList[idx] = it },
                                placeholder = { Text("Enter key issue raised or matter discussed...") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            if (keyIssuesList.size > 1) {
                                IconButton(onClick = { keyIssuesList.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                                }
                            }
                        }
                    }
                }
            }

            // Card 3: What Was Achieved (Deliverables)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("What Was Achieved (Deliverables) *", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
                    Text("Provide at least 1 milestone or deliverable achieved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Button(
                        onClick = { deliverablesList.add("") },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add deliverable/achievement", fontWeight = FontWeight.Bold)
                    }

                    deliverablesList.forEachIndexed { idx, delivText ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text("${idx + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedTextField(
                                value = delivText,
                                onValueChange = { deliverablesList[idx] = it },
                                placeholder = { Text("Enter measurable outcome or deliverable achieved...") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            if (deliverablesList.size > 1) {
                                IconButton(onClick = { deliverablesList.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                                }
                            }
                        }
                    }
                }
            }

            // Card 4: Management Action
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Management Action *", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
                    Text("Provide follow-up action required, responsible officer, and target date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Button(
                        onClick = {
                            managementActions.add(
                                ReportBackManagementAction(
                                    followUpAction = "",
                                    responsibleOfficer = notification.unitHeadName ?: "",
                                    targetDate = actualReturnDate
                                )
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Action Row", fontWeight = FontWeight.Bold)
                    }

                    if (managementActions.isEmpty()) {
                        Text("No management follow-up actions added yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    managementActions.forEachIndexed { idx, act ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${idx + 1}. Management Follow-Up Action ${idx + 1}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                    IconButton(
                                        onClick = { managementActions.removeAt(idx) },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color.Red, modifier = Modifier.size(16.dp))
                                    }
                                }

                                OutlinedTextField(
                                    value = act.followUpAction,
                                    onValueChange = { managementActions[idx] = act.copy(followUpAction = it) },
                                    label = { Text("Follow Up Action *") },
                                    placeholder = { Text("Describe follow-up action required...") },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = act.responsibleOfficer,
                                        onValueChange = { managementActions[idx] = act.copy(responsibleOfficer = it) },
                                        label = { Text("Responsible Officer *") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    )

                                    OutlinedTextField(
                                        value = act.targetDate,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Target Date *") },
                                        trailingIcon = {
                                            IconButton(onClick = { activeTargetDateIdx = idx }) {
                                                Icon(Icons.Default.DateRange, contentDescription = "Select Target Date")
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { activeTargetDateIdx = idx }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Card 5: Field Photos or PDF report Attachment Box
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Field Photos or PDF report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text("${attachedFilesList.size} File(s) Attached", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                    Text("Upload supporting field photos (JPG, PNG, WEBP), signed attendance sheets, or PDF reports.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    // Button to Browse Files & Photos
                    Button(
                        onClick = { filePickerLauncher.launch("*/*") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Attach Files & Photos", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable {
                                filePickerLauncher.launch("*/*")
                            }
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Click 'Take Photo' or 'Choose Files' above", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = TextPrimaryNavy)
                            Text("Supports Photos (PNG, JPG, WEBP), PDF documents (.pdf), and Office files", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // Attached Files List
                    if (attachedFilesList.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            attachedFilesList.forEachIndexed { attIdx, file ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = if (file.kind == "IMAGE") Icons.Default.Image else Icons.Default.InsertDriveFile,
                                                contentDescription = null,
                                                tint = NavyPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column {
                                                Text(file.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                                Text("${if (file.sizeBytes > 0) file.sizeBytes / 1024 else 0} KB · ${file.mimeType}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }

                                        IconButton(
                                            onClick = { attachedFilesList.removeAt(attIdx) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove File", tint = Color.Red, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        if (isFormValid) {
                            showConfirmSubmitDialog = true
                        } else {
                            Toast.makeText(ctx, "Please complete required fields (*)", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = isFormValid && !isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier
                        .weight(1.5f)
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSubmitting) "Saving..." else "Save Report Back & Actions", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}
