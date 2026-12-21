package com.swizima.stafftracker.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swizima.stafftracker.data.ApiClient
import com.swizima.stafftracker.data.CountryDialCode
import com.swizima.stafftracker.data.InputValidation
import com.swizima.stafftracker.data.LookupOption
import com.swizima.stafftracker.data.StaffRegistrationRequest
import com.swizima.stafftracker.ui.theme.EmeraldGreen
import com.swizima.stafftracker.ui.theme.NavyPrimary
import com.swizima.stafftracker.ui.theme.TextPrimaryNavy
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val OTHER_DESIGNATION_OPTION = "Other (Specify)"
private const val OTHER_STATION_OPTION = "Other (Specify)"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelfRegisterScreen(
    onNavigateBack: () -> Unit,
    onRegisterSuccess: (String) -> Unit
) {
    val scope = rememberCoroutineScope()

    var designations by remember { mutableStateOf<List<LookupOption>>(emptyList()) }
    var departments by remember { mutableStateOf<List<LookupOption>>(emptyList()) }
    var dutyStations by remember { mutableStateOf<List<LookupOption>>(emptyList()) }
    var isLoadingLookups by remember { mutableStateOf(true) }
    var lookupError by remember { mutableStateOf<String?>(null) }

    var surname by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var alternativeEmail by remember { mutableStateOf("") }
    var primaryDial by remember { mutableStateOf(InputValidation.COUNTRY_DIAL_CODES.first()) }
    var primaryPhoneLocal by remember { mutableStateOf("") }
    var altDial by remember { mutableStateOf(InputValidation.COUNTRY_DIAL_CODES.first()) }
    var altPhoneLocal by remember { mutableStateOf("") }

    var selectedDesignation by remember { mutableStateOf("") }
    var otherDesignation by remember { mutableStateOf("") }
    var selectedDepartment by remember { mutableStateOf("") }
    var selectedDutyStation by remember { mutableStateOf("") }
    var otherDutyStation by remember { mutableStateOf("") }

    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var registeredEmail by remember { mutableStateOf<String?>(null) }

    suspend fun loadLookups() {
        isLoadingLookups = true
        lookupError = null
        try {
            val (desigRes, deptRes, stationRes) = coroutineScope {
                val desigDeferred = async { ApiClient.fetchDesignations() }
                val deptDeferred = async { ApiClient.fetchDepartments() }
                val stationDeferred = async { ApiClient.fetchDutyStations() }
                Triple(desigDeferred.await(), deptDeferred.await(), stationDeferred.await())
            }

            desigRes.onSuccess { list ->
                designations = list
                    .filter { it.name.isNotBlank() }
                    .map { LookupOption(id = it.id, code = it.code, name = it.name.trim()) }
                if (selectedDesignation.isBlank() && designations.isNotEmpty()) {
                    selectedDesignation = designations.first().name
                }
            }
            deptRes.onSuccess { list ->
                departments = list
                if (selectedDepartment.isBlank() && departments.isNotEmpty()) {
                    selectedDepartment = departments.first().name
                }
            }
            stationRes.onSuccess { list ->
                dutyStations = list
                if (selectedDutyStation.isBlank() && dutyStations.isNotEmpty()) {
                    selectedDutyStation = dutyStations.first().name
                }
            }

            if (desigRes.isFailure || deptRes.isFailure || stationRes.isFailure) {
                val firstError = desigRes.exceptionOrNull()
                    ?: deptRes.exceptionOrNull()
                    ?: stationRes.exceptionOrNull()
                lookupError = firstError?.message ?: "Could not load dropdown options from server."
            }
        } finally {
            isLoadingLookups = false
        }
    }

    LaunchedEffect(Unit) {
        loadLookups()
    }

    fun submitRegistration() {
        val cleanSurname = surname.trim()
        val cleanLastName = lastName.trim()
        val cleanEmail = InputValidation.normalizeEmail(email)
        val cleanAltEmail = InputValidation.normalizeEmail(alternativeEmail)
        val trimmedPrimaryPhone = primaryPhoneLocal.trim()
        val trimmedAltPhone = altPhoneLocal.trim()

        val primaryPhoneError = InputValidation.validatePhoneNumber(primaryDial, trimmedPrimaryPhone)
        val altPhoneError = if (trimmedAltPhone.isNotEmpty()) {
            InputValidation.validatePhoneNumber(altDial, trimmedAltPhone)
        } else null

        val cleanPhone = InputValidation.formatPhoneNumber(primaryDial.dial, trimmedPrimaryPhone)
        val cleanAltPhone = if (trimmedAltPhone.isNotEmpty()) {
            InputValidation.formatPhoneNumber(altDial.dial, trimmedAltPhone)
        } else ""

        val resolvedDesignation = if (selectedDesignation == OTHER_DESIGNATION_OPTION) {
            otherDesignation.trim()
        } else {
            selectedDesignation.trim()
        }
        val resolvedStation = if (selectedDutyStation == OTHER_STATION_OPTION) {
            otherDutyStation.trim()
        } else {
            selectedDutyStation.trim()
        }
        val cleanDepartment = selectedDepartment.trim()

        // Keep trimmed values reflected in the fields
        surname = cleanSurname
        lastName = cleanLastName
        email = cleanEmail
        alternativeEmail = cleanAltEmail
        primaryPhoneLocal = trimmedPrimaryPhone
        altPhoneLocal = trimmedAltPhone
        if (selectedDesignation == OTHER_DESIGNATION_OPTION) otherDesignation = resolvedDesignation
        if (selectedDutyStation == OTHER_STATION_OPTION) otherDutyStation = resolvedStation

        when {
            cleanSurname.isBlank() -> {
                errorMessage = "Please enter your surname."
                return
            }
            cleanLastName.isBlank() -> {
                errorMessage = "Please enter your last name."
                return
            }
            !InputValidation.isValidEmail(cleanEmail) -> {
                errorMessage = "Please enter a valid email address."
                return
            }
            cleanAltEmail.isNotBlank() && !InputValidation.isValidEmail(cleanAltEmail) -> {
                errorMessage = "Please enter a valid alternative email address."
                return
            }
            primaryPhoneError != null -> {
                errorMessage = primaryPhoneError
                return
            }
            altPhoneError != null -> {
                errorMessage = "Alternative phone: $altPhoneError"
                return
            }
            resolvedDesignation.isBlank() -> {
                errorMessage = "Please select or specify your designation."
                return
            }
            cleanDepartment.isBlank() -> {
                errorMessage = "Please select your department / unit."
                return
            }
            resolvedStation.isBlank() -> {
                errorMessage = "Please select or specify your duty station."
                return
            }
        }

        val matchedDesigId = if (selectedDesignation == OTHER_DESIGNATION_OPTION) null
        else designations.find { it.name == resolvedDesignation }?.id?.takeIf { it.isNotBlank() }
        val matchedDeptId = departments.find { it.name == cleanDepartment }?.id?.takeIf { it.isNotBlank() }
        val matchedStationId = if (selectedDutyStation == OTHER_STATION_OPTION) null
        else dutyStations.find { it.name == resolvedStation }?.id?.takeIf { it.isNotBlank() }

        errorMessage = null
        isSubmitting = true
        scope.launch {
            try {
                val result = ApiClient.registerStaff(
                    StaffRegistrationRequest(
                        surname = cleanSurname,
                        lastName = cleanLastName,
                        email = cleanEmail,
                        alternativeEmail = cleanAltEmail.ifBlank { null },
                        phone = cleanPhone,
                        alternativePhone = cleanAltPhone.ifBlank { null },
                        designation = resolvedDesignation,
                        designationId = matchedDesigId,
                        department = cleanDepartment,
                        departmentId = matchedDeptId,
                        dutyStation = resolvedStation,
                        dutyStationId = matchedStationId,
                        status = "ACTIVE"
                    )
                )
                result.onSuccess {
                    registeredEmail = cleanEmail
                }.onFailure { err ->
                    errorMessage = err.message ?: "Registration failed. Please try again."
                }
            } finally {
                isSubmitting = false
            }
        }
    }

    registeredEmail?.let { successEmail ->
        AlertDialog(
            onDismissRequest = {
                registeredEmail = null
                onRegisterSuccess(successEmail)
            },
            icon = {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = EmeraldGreen,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text("Registration Successful", fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
            },
            text = {
                Text(
                    "Your staff profile and Staff Officer account have been created for $successEmail. Sign in using your email to receive a one-time verification code.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        registeredEmail = null
                        onRegisterSuccess(successEmail)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Proceed to Sign In", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Register / Sign Up",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Color.White
                        )
                        Text(
                            "Create your Staff Officer account",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Sign In",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NavyPrimary)
            )
        }
    ) { innerPadding ->
        if (isLoadingLookups) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = NavyPrimary)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (lookupError != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFEBEE),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = lookupError!!,
                            color = Color(0xFFB91C1C),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { scope.launch { loadLookups() } }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = Color(0xFFB91C1C))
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
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Personal Details",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
                    )

                    OutlinedTextField(
                        value = surname,
                        onValueChange = { surname = it },
                        label = { Text("Surname *") },
                        placeholder = { Text("e.g. Kasoma") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = lastName,
                        onValueChange = { lastName = it },
                        label = { Text("Last Name *") },
                        placeholder = { Text("e.g. Fredrick") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Text(
                        text = "Contact Information",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.trim() },
                        label = { Text("Email Address *") },
                        placeholder = { Text("officer@opm.go.ug") },
                        isError = email.isNotEmpty() && !InputValidation.isValidEmail(email),
                        supportingText = if (email.isNotEmpty() && !InputValidation.isValidEmail(email)) {
                            { Text("Enter a valid email address") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = alternativeEmail,
                        onValueChange = { alternativeEmail = it.trim() },
                        label = { Text("Alternative Email") },
                        placeholder = { Text("personal@gmail.com (optional)") },
                        isError = alternativeEmail.isNotEmpty() && !InputValidation.isValidEmail(alternativeEmail),
                        supportingText = if (alternativeEmail.isNotEmpty() && !InputValidation.isValidEmail(alternativeEmail)) {
                            { Text("Enter a valid email address") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    PhoneWithCountryRow(
                        label = "Phone Number *",
                        placeholder = "700 000 000",
                        selectedCountry = primaryDial,
                        onCountrySelected = { primaryDial = it },
                        localNumber = primaryPhoneLocal,
                        onLocalNumberChange = { primaryPhoneLocal = it }
                    )

                    PhoneWithCountryRow(
                        label = "Alternative Phone",
                        placeholder = "772 ... (optional)",
                        selectedCountry = altDial,
                        onCountrySelected = { altDial = it },
                        localNumber = altPhoneLocal,
                        onLocalNumberChange = { altPhoneLocal = it }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Text(
                        text = "Role & Duty Station",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
                    )

                    val designationOptions = designations.map { it.name } + OTHER_DESIGNATION_OPTION
                    LookupDropdownField(
                        label = "Designation of Officer *",
                        selectedValue = selectedDesignation,
                        options = designationOptions,
                        onOptionSelected = { selectedDesignation = it }
                    )

                    if (selectedDesignation == OTHER_DESIGNATION_OPTION) {
                        OutlinedTextField(
                            value = otherDesignation,
                            onValueChange = { otherDesignation = it },
                            label = { Text("Specify Other Designation *") },
                            placeholder = { Text("Enter custom job title / designation") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    LookupDropdownField(
                        label = "Department / Unit *",
                        selectedValue = selectedDepartment,
                        options = departments.map { it.name },
                        onOptionSelected = { selectedDepartment = it }
                    )

                    val stationOptions = dutyStations.map { it.name } + OTHER_STATION_OPTION
                    LookupDropdownField(
                        label = "Duty station / office / settlement *",
                        selectedValue = selectedDutyStation,
                        options = stationOptions,
                        onOptionSelected = { selectedDutyStation = it }
                    )

                    if (selectedDutyStation == OTHER_STATION_OPTION) {
                        OutlinedTextField(
                            value = otherDutyStation,
                            onValueChange = { otherDutyStation = it },
                            label = { Text("Specify Other Duty Station *") },
                            placeholder = { Text("Enter custom duty station / office / settlement") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFEBEE),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage!!,
                                color = Color(0xFFB91C1C),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onNavigateBack,
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { submitRegistration() },
                            enabled = !isSubmitting,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(50.dp)
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Registering...", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            } else {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Register", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneWithCountryRow(
    label: String,
    placeholder: String,
    selectedCountry: CountryDialCode,
    onCountrySelected: (CountryDialCode) -> Unit,
    localNumber: String,
    onLocalNumberChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val trimmedLocal = localNumber.trim()
    val phoneError = if (trimmedLocal.isNotEmpty()) {
        InputValidation.validatePhoneNumber(selectedCountry, trimmedLocal)
    } else null
    val formattedPreview = if (trimmedLocal.isNotEmpty() && phoneError == null) {
        InputValidation.formatPhoneNumber(selectedCountry.dial, trimmedLocal)
    } else null

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimaryNavy
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded },
                modifier = Modifier.width(138.dp)
            ) {
                OutlinedTextField(
                    value = "${selectedCountry.flag} ${selectedCountry.dial}",
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.White,
                        focusedContainerColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    InputValidation.COUNTRY_DIAL_CODES.forEach { country ->
                        DropdownMenuItem(
                            text = { Text("${country.flag} ${country.dial}  ${country.name}", fontSize = 13.sp) },
                            onClick = {
                                onCountrySelected(country)
                                expanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = localNumber,
                onValueChange = { onLocalNumberChange(it.trimStart()) },
                placeholder = { Text(placeholder) },
                isError = phoneError != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            )
        }
        if (phoneError != null) {
            Text(
                text = phoneError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = 4.dp)
            )
        } else if (formattedPreview != null) {
            Text(
                text = "Full number: $formattedPreview",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LookupDropdownField(
    label: String,
    selectedValue: String,
    options: List<String>,
    onOptionSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selectedValue,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text("Select an option") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = Color.White,
                focusedContainerColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            option,
                            fontWeight = if (option == selectedValue) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp
                        )
                    },
                    onClick = {
                        onOptionSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
