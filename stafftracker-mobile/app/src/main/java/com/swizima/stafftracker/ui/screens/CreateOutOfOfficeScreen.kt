package com.swizima.stafftracker.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swizima.stafftracker.data.ApiClient
import com.swizima.stafftracker.data.AttendingOfficer
import com.swizima.stafftracker.data.EngagementType
import com.swizima.stafftracker.data.InputValidation
import com.swizima.stafftracker.data.OutOfOfficeRepository
import com.swizima.stafftracker.data.StaffMemberInfo
import com.swizima.stafftracker.data.StaffProfile
import com.swizima.stafftracker.data.SupervisorInfo
import com.swizima.stafftracker.ui.theme.NavyPrimary
import com.swizima.stafftracker.ui.theme.NavyPrimaryContainer
import com.swizima.stafftracker.ui.theme.TextPrimaryNavy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateOutOfOfficeScreen(
    profile: StaffProfile,
    onNavigateBack: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentStep by remember { mutableIntStateOf(1) } // Step 1 or Step 2

    // Step 1 State
    var engagementType by remember { mutableStateOf(EngagementType.TRAVEL) }
    var customEngagementType by remember { mutableStateOf("") }
    var expandedTypeDropdown by remember { mutableStateOf(false) }

    var supervisorsList by remember { mutableStateOf<List<SupervisorInfo>>(emptyList()) }
    var selectedSupervisor by remember { mutableStateOf<SupervisorInfo?>(null) }
    var expandedSupervisorDropdown by remember { mutableStateOf(false) }

    var destination by remember { mutableStateOf("") }
    var hostOrg by remember { mutableStateOf("") }

    // Date Pickers State (Formatted ISO YYYY-MM-DD)
    var startDate by remember { mutableStateOf("2026-11-29") }
    var endDate by remember { mutableStateOf("2026-12-01") }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    val startDatePickerState = rememberDatePickerState()
    val endDatePickerState = rememberDatePickerState()
    var timeNotApplicable by remember { mutableStateOf(false) }
    
    var startTime by remember { mutableStateOf("08:00 AM") }
    var expectedReturnTime by remember { mutableStateOf("05:00 PM") }
    var expandedStartTime by remember { mutableStateOf(false) }
    var expandedReturnTime by remember { mutableStateOf(false) }
    
    val timeOptions = listOf("06:00 AM", "07:00 AM", "08:00 AM", "09:00 AM", "10:00 AM", "11:00 AM", "12:00 PM", "01:00 PM", "02:00 PM", "03:00 PM", "04:00 PM", "05:00 PM", "06:00 PM", "07:00 PM", "08:00 PM")

    // Step 2 State
    val purposeItems = remember { mutableStateListOf("") }
    var attendingWithOthers by remember { mutableStateOf(false) }

    // Co-attending staff & Staff Register API list
    var registeredStaffList by remember { mutableStateOf<List<StaffMemberInfo>>(emptyList()) }
    val coAttendingOfficers = remember { mutableStateListOf<AttendingOfficer>() }
    val coAttendingDropdownStates = remember { mutableStateListOf<Boolean>() }

    var actingOfficer by remember { mutableStateOf("") }
    val initialPhoneSplit = remember(profile.phone) { InputValidation.splitPhoneAndCountry(profile.phone) }
    var contactPhoneCountry by remember(profile.phone) { mutableStateOf(initialPhoneSplit.first) }
    var contactPhoneLocal by remember(profile.phone) { mutableStateOf(initialPhoneSplit.second) }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showConfirmSubmitDialog by remember { mutableStateOf(false) }
    var submissionSuccessMessage by remember { mutableStateOf<String?>(null) }
    var submissionErrorMessage by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val isDeptOrUnitHead = profile.role.equals("DEPARTMENT_HEAD", ignoreCase = true) ||
            profile.role.equals("UNIT_HEAD", ignoreCase = true) ||
            profile.role.equals("OVERALL_HEAD", ignoreCase = true) ||
            profile.role.equals("DEPARTMENT_UNIT_HEAD", ignoreCase = true)

    val isStep1Valid = destination.isNotBlank() &&
            hostOrg.isNotBlank() &&
            startDate.isNotBlank() &&
            endDate.isNotBlank() &&
            (selectedSupervisor != null || isDeptOrUnitHead) &&
            (engagementType != EngagementType.OTHER || customEngagementType.isNotBlank())

    val isContactPhoneValid = contactPhoneLocal.isBlank() ||
            InputValidation.validatePhoneNumber(contactPhoneCountry, contactPhoneLocal.trim()) == null

    val isStep2Valid = purposeItems.any { it.isNotBlank() } &&
            (!attendingWithOthers || (coAttendingOfficers.isNotEmpty() && coAttendingOfficers.all { it.name.isNotBlank() })) &&
            isContactPhoneValid

    LaunchedEffect(Unit) {
        ApiClient.fetchSupervisors().onSuccess { allSupervisors ->
            val activeSupervisors = allSupervisors.filter { it.status.equals("ACTIVE", ignoreCase = true) }
            val isStaffOfficer = profile.role.equals("STAFF_OFFICER", ignoreCase = true) || profile.role.equals("OFFICER", ignoreCase = true)
            
            supervisorsList = when {
                isStaffOfficer -> activeSupervisors.filter { it.category.equals("UNIT_HEAD", ignoreCase = true) }
                isDeptOrUnitHead -> activeSupervisors.filter { it.category.equals("OVERALL_HEAD", ignoreCase = true) }
                else -> activeSupervisors
            }
        }
        ApiClient.fetchStaffMembers().onSuccess { registeredStaffList = it }
    }

    fun normalizeToIsoDate(raw: String): String {
        return try {
            if (raw.contains("/")) {
                val parts = raw.split("/")
                if (parts.size == 3) {
                    val day = parts[0].padStart(2, '0')
                    val month = parts[1].padStart(2, '0')
                    val year = parts[2]
                    "$year-$month-$day"
                } else raw
            } else raw
        } catch (_: Exception) {
            raw
        }
    }

    fun normalizeToIsoTime(raw: String): String {
        return try {
            val sdfIn = SimpleDateFormat("hh:mm a", Locale.getDefault())
            val sdfOut = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            val date = sdfIn.parse(raw)
            if (date != null) sdfOut.format(date) else "08:00:00"
        } catch (_: Exception) {
            "08:00:00"
        }
    }

    // Submission Helper Function
    fun executeNotificationSubmission() {
        val mainPurpose = purposeItems.firstOrNull { it.isNotBlank() } ?: "Assignment"
        val isoStartDate = normalizeToIsoDate(startDate)
        val isoEndDate = normalizeToIsoDate(endDate)
        val isoStartTime = if (startDate == endDate && !timeNotApplicable) normalizeToIsoTime(startTime) else null
        val isoEndTime = if (startDate == endDate && !timeNotApplicable) normalizeToIsoTime(expectedReturnTime) else null

        val sup = selectedSupervisor
        if (!isDeptOrUnitHead && sup == null) return

        val trimmedContactPhone = contactPhoneLocal.trim()
        if (trimmedContactPhone.isNotEmpty()) {
            val phoneError = InputValidation.validatePhoneNumber(contactPhoneCountry, trimmedContactPhone)
            if (phoneError != null) {
                errorMessage = "Emergency contact phone: $phoneError"
                return
            }
        }
        val formattedContactPhone = if (trimmedContactPhone.isNotEmpty()) {
            InputValidation.formatPhoneNumber(contactPhoneCountry.dial, trimmedContactPhone)
        } else ""

        isSubmitting = true
        submissionErrorMessage = null
        submissionSuccessMessage = null

        scope.launch {
            val apiResult = OutOfOfficeRepository.addNotification(
                staffMemberId = profile.staffId,
                engagementType = engagementType,
                customEngagementType = if (engagementType == EngagementType.OTHER) customEngagementType else null,
                destination = destination,
                hostOrganization = hostOrg,
                startDate = isoStartDate,
                endDate = isoEndDate,
                startTime = isoStartTime,
                endTime = isoEndTime,
                purpose = mainPurpose,
                purposeList = purposeItems.filter { it.isNotBlank() },
                attendingWithOthers = attendingWithOthers,
                attendingOfficers = coAttendingOfficers,
                actingOfficer = actingOfficer.trim(),
                contactPhone = formattedContactPhone,
                unitHeadSupervisorId = if (isDeptOrUnitHead) null else sup?.id,
                unitHeadName = if (isDeptOrUnitHead) null else sup?.name,
                unitHeadEmail = if (isDeptOrUnitHead) null else sup?.email,
                unitHeadPhone = if (isDeptOrUnitHead) null else sup?.phone,
                officerName = profile.fullName,
                officerRole = profile.role,
                department = profile.department,
                dutyStation = "DOR-Kampala"
            )
            isSubmitting = false

            apiResult.onSuccess { created ->
                isSubmitting = false
                submissionSuccessMessage = "✅ Successfully submitted to StaffTrack API Server! Ref: ${created.referenceNumber}"
                Toast.makeText(ctx, "✅ Successfully submitted to StaffTrack API Server!", Toast.LENGTH_LONG).show()
                delay(2500L)
                onNavigateBack()
            }.onFailure { err ->
                isSubmitting = false
                // On Failure: STAY ON PAGE! Display error message banner for 30 seconds!
                val detailedErr = err.message ?: "Could not connect to API server at 154.72.196.32:9080"
                submissionErrorMessage = "⚠️ API Connection Error: $detailedErr. Please review your connection and tap Submit again."
                delay(30000L)
                if (submissionErrorMessage != null) {
                    submissionErrorMessage = null
                }
            }
        }
    }

    // Material 3 Date Picker Dialogs
    if (showStartDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        startDatePickerState.selectedDateMillis?.let { millis ->
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            startDate = sdf.format(Date(millis))
                        }
                        showStartDatePicker = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = startDatePickerState)
        }
    }

    if (showEndDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        endDatePickerState.selectedDateMillis?.let { millis ->
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            endDate = sdf.format(Date(millis))
                        }
                        showEndDatePicker = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = endDatePickerState)
        }
    }

    // Confirmation Alert Dialog
    if (showConfirmSubmitDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmSubmitDialog = false },
            title = { Text("Confirm Submission", fontWeight = FontWeight.Bold, color = TextPrimaryNavy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("are you sure you want to submit this out of office notification?", style = MaterialTheme.typography.bodyMedium)
                    Text("Destination: $destination", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                    
                    val timeString = if (startDate == endDate && !timeNotApplicable) ", $startTime to $expectedReturnTime" else ""
                    Text("Date: $startDate to $endDate$timeString", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmSubmitDialog = false
                        executeNotificationSubmission()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Yes, Submit Notification", fontWeight = FontWeight.Bold)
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
                title = { Text("New Out-of-Office Notification", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White) },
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
        ) {
            // Stepper Header Banner
            Surface(
                color = NavyPrimaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (currentStep == 1) "Step 1 of 2: Engagement & Schedule" else "Step 2 of 2: Purpose & Co-Attending Staff",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "$currentStep / 2",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LinearProgressIndicator(
                        progress = { if (currentStep == 1) 0.5f else 1.0f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f)
                    )
                }
            }

            // Step Content Scrollable Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Success Delivery Banner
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

                // Error Delivery Banner (Stays visible for 30 seconds or until dismissed)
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

                if (currentStep == 1) {
                    // ---------- STEP 1: Engagement & Schedule Details ----------

                    // Officer Banner
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NavyPrimaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Officer & Duty Station Details", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(profile.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
                                Text("Department: ${profile.department} · Duty Station: DOR-Kampala", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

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
                            Text("Engagement, Station & Schedule", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)

                            // Engagement Type Dropdown
                            ExposedDropdownMenuBox(
                                expanded = expandedTypeDropdown,
                                onExpandedChange = { expandedTypeDropdown = !expandedTypeDropdown }
                            ) {
                                OutlinedTextField(
                                    value = if (engagementType == EngagementType.OTHER && customEngagementType.isNotBlank()) "Other ($customEngagementType)" else engagementType.label,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Engagement Type *") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedTypeDropdown) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                ExposedDropdownMenu(
                                    expanded = expandedTypeDropdown,
                                    onDismissRequest = { expandedTypeDropdown = false }
                                ) {
                                    EngagementType.entries.forEach { type ->
                                        DropdownMenuItem(
                                            text = { Text(type.label) },
                                            onClick = {
                                                engagementType = type
                                                expandedTypeDropdown = false
                                            }
                                        )
                                    }
                                }
                            }

                            if (engagementType == EngagementType.OTHER) {
                                OutlinedTextField(
                                    value = customEngagementType,
                                    onValueChange = { customEngagementType = it },
                                    label = { Text("Specify Engagement Type *") },
                                    placeholder = { Text("e.g. Leave / Special Mission / Personal") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Supervisor Dropdown or Auto-Approval Notice
                            if (isDeptOrUnitHead) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                                    shape = RoundedCornerShape(12.dp),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text("Unit Head Auto-Approval Enabled", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32), fontSize = 14.sp)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text("As a Unit Head / Supervisor, your notification is auto-approved and will show as Currently Away.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF1B5E20))
                                    }
                                }
                            } else {
                                ExposedDropdownMenuBox(
                                    expanded = expandedSupervisorDropdown,
                                    onExpandedChange = { expandedSupervisorDropdown = !expandedSupervisorDropdown }
                                ) {
                                    OutlinedTextField(
                                        value = selectedSupervisor?.name ?: "-- Select your Unit Head/supervisor --",
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Unit Head / Supervisor *") },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedSupervisorDropdown) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .menuAnchor(),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    ExposedDropdownMenu(
                                        expanded = expandedSupervisorDropdown,
                                        onDismissRequest = { expandedSupervisorDropdown = false }
                                    ) {
                                        if (supervisorsList.isEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text("No supervisors available") },
                                                onClick = { expandedSupervisorDropdown = false }
                                            )
                                        } else {
                                            supervisorsList.forEach { sup ->
                                                DropdownMenuItem(
                                                    text = { Text("${sup.name} ${if (!sup.department.isNullOrBlank()) "(${sup.department})" else ""}") },
                                                    onClick = {
                                                        selectedSupervisor = sup
                                                        expandedSupervisorDropdown = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = destination,
                                onValueChange = { destination = it },
                                label = { Text("Destination / Venue *") },
                                placeholder = { Text("e.g. Nakivale & Oruchinga Refugee Settlements") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = hostOrg,
                                onValueChange = { hostOrg = it },
                                label = { Text("Host / Organizer Institution *") },
                                placeholder = { Text("e.g. UNHCR & OPM Regional Desk Officer Mbarara") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = startDate,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Start Date *") },
                                    placeholder = { Text("2026-11-29") },
                                    trailingIcon = {
                                        IconButton(onClick = { showStartDatePicker = true }) {
                                            Icon(Icons.Default.DateRange, contentDescription = "Select Start Date")
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { showStartDatePicker = true }
                                )
                                OutlinedTextField(
                                    value = endDate,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Expected Return Date *") },
                                    placeholder = { Text("2026-12-01") },
                                    trailingIcon = {
                                        IconButton(onClick = { showEndDatePicker = true }) {
                                            Icon(Icons.Default.DateRange, contentDescription = "Select Return Date")
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { showEndDatePicker = true }
                                )
                            }

                            if (startDate == endDate) {
                                if (!timeNotApplicable) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ExposedDropdownMenuBox(
                                            expanded = expandedStartTime,
                                            onExpandedChange = { expandedStartTime = !expandedStartTime },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            OutlinedTextField(
                                                value = startTime,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("Start Time *") },
                                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedStartTime) },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.menuAnchor().fillMaxWidth()
                                            )
                                            ExposedDropdownMenu(
                                                expanded = expandedStartTime,
                                                onDismissRequest = { expandedStartTime = false }
                                            ) {
                                                timeOptions.forEach { t ->
                                                    DropdownMenuItem(
                                                        text = { Text(t) },
                                                        onClick = {
                                                            startTime = t
                                                            expandedStartTime = false
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        ExposedDropdownMenuBox(
                                            expanded = expandedReturnTime,
                                            onExpandedChange = { expandedReturnTime = !expandedReturnTime },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            OutlinedTextField(
                                                value = expectedReturnTime,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text("Return Time *") },
                                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedReturnTime) },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.menuAnchor().fillMaxWidth()
                                            )
                                            ExposedDropdownMenu(
                                                expanded = expandedReturnTime,
                                                onDismissRequest = { expandedReturnTime = false }
                                            ) {
                                                timeOptions.forEach { t ->
                                                    DropdownMenuItem(
                                                        text = { Text(t) },
                                                        onClick = {
                                                            expectedReturnTime = t
                                                            expandedReturnTime = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    androidx.compose.material3.Checkbox(
                                        checked = timeNotApplicable,
                                        onCheckedChange = { timeNotApplicable = it },
                                        colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = NavyPrimary)
                                    )
                                    Text("Time is not applicable", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }

                    if (!isStep1Valid) {
                        Text(
                            text = "* Please select Unit Head/Supervisor and fill Destination, Host Institution & Date to continue.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    if (errorMessage != null) {
                        Text(errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }

                    Button(
                        onClick = {
                            if (!isStep1Valid) {
                                errorMessage = "Please complete all required fields (*)"
                                return@Button
                            }
                            errorMessage = null
                            currentStep = 2
                        },
                        enabled = isStep1Valid,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Next", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }

                } else {
                    // ---------- STEP 2: Purpose & Co-Attending Officers ----------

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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Purpose & Deliverables *", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = TextPrimaryNavy)
                                Button(
                                    onClick = { purposeItems.add("") },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Purpose", fontSize = 11.sp)
                                }
                            }

                            purposeItems.forEachIndexed { idx, itemText ->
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
                                        value = itemText,
                                        onValueChange = { purposeItems[idx] = it },
                                        placeholder = { Text("Purpose or planned deliverables...") },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (purposeItems.size > 1) {
                                        IconButton(onClick = { purposeItems.removeAt(idx) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                                        }
                                    }
                                }
                            }
                        }
                    }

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
                            Text(
                                text = "* Are you attending this activity with other officers from OPM?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimaryNavy
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { attendingWithOthers = true }
                                ) {
                                    RadioButton(selected = attendingWithOthers, onClick = { attendingWithOthers = true })
                                    Text("Yes", fontWeight = FontWeight.Bold)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { attendingWithOthers = false }
                                ) {
                                    RadioButton(selected = !attendingWithOthers, onClick = { attendingWithOthers = false })
                                    Text("No", fontWeight = FontWeight.Bold)
                                }
                            }

                            if (attendingWithOthers) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Co-Attending Staff (${coAttendingOfficers.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                        Button(
                                            onClick = {
                                                coAttendingOfficers.add(
                                                    AttendingOfficer(
                                                        name = "",
                                                        designation = "Officer",
                                                        department = "OPM Main"
                                                    )
                                                )
                                                coAttendingDropdownStates.add(false)
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Add Attending Officer", fontSize = 11.sp)
                                        }
                                    }

                                    val rawStaff = registeredStaffList

                                    // Token-based Filter: Exclude logged-in user
                                    val currentUserTokens = profile.fullName.trim().lowercase().split("\\s+".toRegex()).filter { it.length > 1 }

                                    val availableStaff = rawStaff.filter { staff ->
                                        val staffTokens = (staff.fullName + " " + staff.surname + " " + staff.lastName).trim().lowercase().split("\\s+".toRegex()).filter { it.length > 1 }
                                        val isMatch = currentUserTokens.isNotEmpty() && currentUserTokens.all { userTok ->
                                            staffTokens.any { staffTok -> staffTok.contains(userTok) || userTok.contains(staffTok) }
                                        }
                                        !isMatch
                                    }

                                    coAttendingOfficers.forEachIndexed { attIdx, att ->
                                        var isExpanded by remember { mutableStateOf(false) }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp))
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("${attIdx + 1}. Co-Attending staff ${attIdx + 1}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                                IconButton(
                                                    onClick = {
                                                        coAttendingOfficers.removeAt(attIdx)
                                                        if (attIdx < coAttendingDropdownStates.size) {
                                                            coAttendingDropdownStates.removeAt(attIdx)
                                                        }
                                                    },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color.Red, modifier = Modifier.size(16.dp))
                                                }
                                            }

                                            // Staff Register Dropdown (Excluding Logged-In User)
                                            ExposedDropdownMenuBox(
                                                expanded = isExpanded,
                                                onExpandedChange = { isExpanded = !isExpanded }
                                            ) {
                                                OutlinedTextField(
                                                    value = if (att.name.isBlank()) "-- Select Co-Attending Staff --" else if (!att.isCustom) "${att.name} (${att.designation})" else "Not in list — Type Officer Manually",
                                                    onValueChange = {},
                                                    readOnly = true,
                                                    label = { Text("Select Staff Member") },
                                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isExpanded) },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .menuAnchor(),
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                ExposedDropdownMenu(
                                                    expanded = isExpanded,
                                                    onDismissRequest = { isExpanded = false }
                                                ) {
                                                    availableStaff.forEach { staff ->
                                                        DropdownMenuItem(
                                                            text = { Text("${staff.fullName} (${staff.designation})") },
                                                            onClick = {
                                                                coAttendingOfficers[attIdx] = att.copy(
                                                                    staffMemberId = staff.id,
                                                                    name = staff.fullName,
                                                                    designation = staff.designation,
                                                                    department = staff.department,
                                                                    dutyStation = staff.dutyStation,
                                                                    isCustom = false
                                                                )
                                                                isExpanded = false
                                                            }
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text("Not in list — Type Officer Manually", fontWeight = FontWeight.Bold, color = NavyPrimary) },
                                                        onClick = {
                                                            coAttendingOfficers[attIdx] = att.copy(
                                                                staffMemberId = null,
                                                                name = "",
                                                                designation = "Officer",
                                                                department = "OPM Main",
                                                                isCustom = true
                                                            )
                                                            isExpanded = false
                                                        }
                                                    )
                                                }
                                            }

                                            OutlinedTextField(
                                                value = att.name,
                                                onValueChange = { coAttendingOfficers[attIdx] = att.copy(name = it) },
                                                label = { Text("Officer Full Name *") },
                                                placeholder = { Text("Type full name of officer...") },
                                                singleLine = true,
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedTextField(
                                                    value = att.designation,
                                                    onValueChange = { coAttendingOfficers[attIdx] = att.copy(designation = it) },
                                                    label = { Text("Designation") },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = att.department,
                                                    onValueChange = { coAttendingOfficers[attIdx] = att.copy(department = it) },
                                                    label = { Text("Department / Duty Station") },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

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
                            Text("Stand-in & Contact Information", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = TextPrimaryNavy)

                            OutlinedTextField(
                                value = actingOfficer,
                                onValueChange = { actingOfficer = it },
                                label = { Text("Acting Officer / Stand-in") },
                                placeholder = { Text("e.g. Sarah Namubiru (Senior Desk Officer)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            PhoneWithCountryRow(
                                label = "Emergency Contact Phone",
                                placeholder = "700 000 000",
                                selectedCountry = contactPhoneCountry,
                                onCountrySelected = { contactPhoneCountry = it },
                                localNumber = contactPhoneLocal,
                                onLocalNumberChange = { contactPhoneLocal = it }
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Text(errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { currentStep = 1 },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Back to Step 1", fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                if (!isStep2Valid) {
                                    errorMessage = "Please enter planned purpose / deliverable"
                                    return@Button
                                }
                                errorMessage = null
                                showConfirmSubmitDialog = true
                            },
                            enabled = isStep2Valid && !isSubmitting,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isSubmitting) "Submitting..." else "Submit Notification", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
