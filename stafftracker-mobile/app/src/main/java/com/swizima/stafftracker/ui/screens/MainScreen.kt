package com.swizima.stafftracker.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swizima.stafftracker.data.StaffProfile
import com.swizima.stafftracker.ui.theme.NavyPrimary
import com.swizima.stafftracker.ui.theme.NavyPrimaryContainer
import com.swizima.stafftracker.ui.theme.TextMuted
import com.swizima.stafftracker.ui.theme.TextPrimaryNavy

@Composable
fun MainScreen(
    profile: StaffProfile,
    onLogout: () -> Unit,
    onNavigateToCreateOutOfOffice: () -> Unit,
    onNavigateToDetails: (String) -> Unit,
    onNavigateToReportBack: (String) -> Unit,
    onNavigateToViewReport: (String) -> Unit
) {
    val isUnitHead = profile.isUnitHead
    val isSupervisor = isUnitHead ||
            profile.role.equals("OVERALL_HEAD", ignoreCase = true) ||
            profile.role.equals("SUPER_ADMIN", ignoreCase = true)

    val outOfOfficeTabLabel = if (isUnitHead) "Staff out of office" else "Out of office notifications"
    val myNotificationsTabLabel = if (isUnitHead) "Submit Notification" else "My Notifications"

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showLogoutDialog by remember { mutableStateOf(false) }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = {
                Text("Confirm Log Out", fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
            },
            text = {
                Text(
                    "Are you sure you want to log out of StaffTracker?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Log Out", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val navColors = NavigationBarItemDefaults.colors(
        selectedIconColor = Color.White,
        selectedTextColor = Color.White,
        indicatorColor = NavyPrimaryContainer,
        unselectedIconColor = TextMuted,
        unselectedTextColor = TextMuted
    )

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = NavyPrimary
            ) {
                if (isSupervisor) {
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.SupervisorAccount, contentDescription = outOfOfficeTabLabel) },
                        label = { Text(outOfOfficeTabLabel) },
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        colors = navColors
                    )
                    NavigationBarItem(
                        icon = {
                            Icon(
                                imageVector = if (isUnitHead) Icons.Default.AddCircleOutline else Icons.Default.FlightTakeoff,
                                contentDescription = myNotificationsTabLabel
                            )
                        },
                        label = { Text(myNotificationsTabLabel) },
                        selected = !isUnitHead && selectedTab == 1,
                        onClick = {
                            if (isUnitHead) {
                                onNavigateToCreateOutOfOffice()
                            } else {
                                selectedTab = 1
                            }
                        },
                        colors = navColors
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Log Out") },
                        label = { Text("Log Out") },
                        selected = false,
                        onClick = { showLogoutDialog = true },
                        colors = navColors
                    )
                } else {
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.FlightTakeoff, contentDescription = myNotificationsTabLabel) },
                        label = { Text(myNotificationsTabLabel) },
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        colors = navColors
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Log Out") },
                        label = { Text("Log Out") },
                        selected = false,
                        onClick = { showLogoutDialog = true },
                        colors = navColors
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            if (isSupervisor) {
                when (selectedTab) {
                    1 if !isUnitHead -> OutOfOfficeScreen(
                        profile = profile,
                        defaultFilter = "PENDING",
                        onNavigateToCreate = onNavigateToCreateOutOfOffice,
                        onNavigateToDetails = onNavigateToDetails,
                        onNavigateToReportBack = onNavigateToReportBack,
                        onNavigateToViewReport = onNavigateToViewReport
                    )
                    else -> OutOfOfficeScreen(
                        profile = profile,
                        defaultFilter = "MY_REQUESTS",
                        onNavigateToCreate = onNavigateToCreateOutOfOffice,
                        onNavigateToDetails = onNavigateToDetails,
                        onNavigateToReportBack = onNavigateToReportBack,
                        onNavigateToViewReport = onNavigateToViewReport
                    )
                }
            } else {
                OutOfOfficeScreen(
                    profile = profile,
                    defaultFilter = "PENDING",
                    onNavigateToCreate = onNavigateToCreateOutOfOffice,
                    onNavigateToDetails = onNavigateToDetails,
                    onNavigateToReportBack = onNavigateToReportBack,
                    onNavigateToViewReport = onNavigateToViewReport
                )
            }
        }
    }
}
