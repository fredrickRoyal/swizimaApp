package com.swizima.stafftracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swizima.stafftracker.R
import com.swizima.stafftracker.data.ApiConfig
import com.swizima.stafftracker.data.AuthRepository
import com.swizima.stafftracker.data.InputValidation
import com.swizima.stafftracker.data.OtpChallengeInfo
import com.swizima.stafftracker.data.StaffProfile
import com.swizima.stafftracker.ui.theme.EmeraldGreen
import com.swizima.stafftracker.ui.theme.NavyPrimary
import com.swizima.stafftracker.ui.theme.NavyPrimaryContainer
import com.swizima.stafftracker.ui.theme.TextPrimaryNavy
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    initialEmail: String = "",
    onLoginSuccess: (StaffProfile) -> Unit,
    onNavigateToRegister: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var emailInput by remember(initialEmail) { mutableStateOf(initialEmail) }
    var challengeInfo by remember { mutableStateOf<OtpChallengeInfo?>(null) }
    var otpInput by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Settings Dialog PIN Protection State (Code 9019)
    var showSettingsDialog by remember { mutableStateOf(false) }
    var isPinUnlocked by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf(ApiConfig.gatewayBaseUrl) }
    var pinInput by remember { mutableStateOf("") }
    var settingsErrorMessage by remember { mutableStateOf<String?>(null) }
    var settingsSuccessMessage by remember { mutableStateOf<String?>(null) }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = {
                showSettingsDialog = false
                isPinUnlocked = false
                pinInput = ""
                settingsErrorMessage = null
                settingsSuccessMessage = null
            },
            title = {
                Text(
                    text = if (isPinUnlocked) "Server Gateway Settings" else "Admin Security Access",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryNavy
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!isPinUnlocked) {
                        Text("Enter security code to access app settings:", style = MaterialTheme.typography.bodyMedium)

                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { pinInput = it },
                            label = { Text("Security Code (PIN)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text("Configure primary API Gateway URL:", style = MaterialTheme.typography.bodyMedium)

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("Gateway Base URL") },
                            placeholder = { Text("http://154.72.196.32:9080/api/v1") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (settingsErrorMessage != null) {
                        Text(settingsErrorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (settingsSuccessMessage != null) {
                        Text(settingsSuccessMessage!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                if (!isPinUnlocked) {
                    Button(
                        onClick = {
                            if (pinInput.trim() == "9019") {
                                isPinUnlocked = true
                                settingsErrorMessage = null
                                pinInput = ""
                            } else {
                                settingsErrorMessage = "Incorrect security code."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Unlock Settings", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            ApiConfig.saveGatewayUrl(ctx, urlInput)
                            settingsErrorMessage = null
                            settingsSuccessMessage = "Gateway URL updated successfully!"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save Gateway URL", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSettingsDialog = false
                    isPinUnlocked = false
                    pinInput = ""
                    settingsErrorMessage = null
                    settingsSuccessMessage = null
                }) {
                    Text("Close")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Branding Header Banner Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = NavyPrimary),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_stafftrack_logo),
                                    contentDescription = "StaffTracker Logo",
                                    tint = Color.Unspecified,
                                    modifier = Modifier.size(40.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column {
                                Text(
                                    text = "Staff Out-of-Office Tracker",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        IconButton(onClick = {
                            showSettingsDialog = true
                            isPinUnlocked = false
                            pinInput = ""
                        }) {
                            Icon(Icons.Default.Settings, contentDescription = "Server Gateway Settings", tint = Color.White)
                        }
                    }

                    Text(
                        text = "A simple platform for notifying out of office engagements and feedback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            // OTP Authentication Form Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = if (challengeInfo == null) "Sign in" else "Verify One-Time Password (OTP)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryNavy
                    )

                    if (challengeInfo == null) {
                        // Step 1: Email Address Input
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it.trim() },
                            label = { Text("Email Address *") },
                            placeholder = { Text("name@organisation.go.ug") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = NavyPrimary) },
                            isError = emailInput.isNotEmpty() && !InputValidation.isValidEmail(emailInput),
                            supportingText = if (emailInput.isNotEmpty() && !InputValidation.isValidEmail(emailInput)) {
                                { Text("Enter a valid email address") }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (errorMessage != null) {
                            Text(errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }

                        Button(
                            onClick = {
                                val target = InputValidation.normalizeEmail(emailInput)
                                emailInput = target
                                if (!InputValidation.isValidEmail(target)) {
                                    errorMessage = "Please enter a valid email address"
                                    return@Button
                                }
                                isLoading = true
                                errorMessage = null
                                scope.launch {
                                    try {
                                        val challenge = AuthRepository.requestOtp(target, "email")
                                        challengeInfo = challenge
                                        otpInput = ""
                                    } catch (e: Exception) {
                                        errorMessage = e.message ?: "Failed to request verification code."
                                    } finally {
                                        isLoading = false
                                    }
                                }
                            },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isLoading) "Sending Code..." else "Send Verification Code", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            Text(
                                text = "OR",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }

                        OutlinedButton(
                            onClick = onNavigateToRegister,
                            enabled = !isLoading,
                            border = BorderStroke(1.dp, NavyPrimary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp), tint = NavyPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Register / Sign Up", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = NavyPrimary)
                        }

                    } else {
                        // Step 2: Verification Code Input
                        val challenge = challengeInfo!!

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Verification Code Sent", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                }
                                Text("Sent to ${challenge.maskedIdentifier} (Ref: ${challenge.otpReference})", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Enter 6-Digit Verification Code (OTP) *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
                            OtpDigitInputBoxes(
                                otpValue = otpInput,
                                onOtpChange = { otpInput = it }
                            )
                        }

                        if (errorMessage != null) {
                            Text(errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }

                        Button(
                            onClick = {
                                val cleanOtp = otpInput.trim()
                                otpInput = cleanOtp
                                if (cleanOtp.length < 4) {
                                    errorMessage = "Please enter the 6-digit verification code"
                                    return@Button
                                }
                                isLoading = true
                                errorMessage = null
                                scope.launch {
                                    try {
                                        val profile = AuthRepository.verifyOtp(challenge, cleanOtp)
                                        if (!AuthRepository.isValidProfile(profile)) {
                                            AuthRepository.clearSession(ctx)
                                            errorMessage = "Logged-in user details could not be loaded. Please sign in again."
                                        } else {
                                            AuthRepository.saveSession(ctx, profile)
                                            onLoginSuccess(profile)
                                        }
                                    } catch (e: Exception) {
                                        errorMessage = e.message ?: "Verification failed. Please try again."
                                    } finally {
                                        isLoading = false
                                    }
                                }
                            },
                            enabled = !isLoading && otpInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isLoading) "Verifying..." else "Verify & Sign In", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        }

                        TextButton(
                            onClick = { challengeInfo = null },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("Change Email / Re-send", color = NavyPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Security Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Secured with Two-Factor One-Time Password Authentication", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun OtpDigitInputBoxes(
    otpValue: String,
    onOtpChange: (String) -> Unit,
    length: Int = 6,
    modifier: Modifier = Modifier
) {
    BasicTextField(
        value = otpValue,
        onValueChange = {
            if (it.length <= length && it.all { char -> char.isDigit() }) {
                onOtpChange(it)
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        decorationBox = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = modifier.fillMaxWidth()
            ) {
                for (i in 0 until length) {
                    val char = otpValue.getOrNull(i)?.toString() ?: ""
                    val isFocused = otpValue.length == i || (i == length - 1 && otpValue.length == length)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .border(
                                width = if (isFocused) 2.dp else 1.dp,
                                color = if (isFocused) NavyPrimary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .background(
                                color = if (char.isNotEmpty()) Color(0xFFF0F7FF) else Color.White,
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = char,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryNavy
                        )
                    }
                }
            }
        }
    )
}
