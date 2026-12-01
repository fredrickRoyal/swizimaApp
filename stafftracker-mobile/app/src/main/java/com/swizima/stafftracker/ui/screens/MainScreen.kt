package com.swizima.stafftracker.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.swizima.stafftracker.data.StaffProfile
import com.swizima.stafftracker.ui.theme.NavyPrimary
import com.swizima.stafftracker.ui.theme.NavyPrimaryContainer
import com.swizima.stafftracker.ui.theme.TextMuted

@Composable
fun MainScreen(
    profile: StaffProfile,
    onLogout: () -> Unit,
    onNavigateToCreateOutOfOffice: () -> Unit,
    onNavigateToDetails: (String) -> Unit,
    onNavigateToReportBack: (String) -> Unit,
    onNavigateToViewReport: (String) -> Unit
) {
    val isSupervisor = profile.role.equals("DEPARTMENT_HEAD", ignoreCase = true) ||
            profile.role.equals("UNIT_HEAD", ignoreCase = true) ||
            profile.role.equals("OVERALL_HEAD", ignoreCase = true) ||
            profile.role.equals("SUPER_ADMIN", ignoreCase = true)

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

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
                        icon = { Icon(Icons.Default.SupervisorAccount, contentDescription = "Out of office notifications") },
                        label = { Text("Out of office notifications") },
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        colors = navColors
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.FlightTakeoff, contentDescription = "My Notifications") },
                        label = { Text("My Notifications") },
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        colors = navColors
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                        label = { Text("Profile") },
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        colors = navColors
                    )
                } else {
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.FlightTakeoff, contentDescription = "My Notifications") },
                        label = { Text("My Notifications") },
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        colors = navColors
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                        label = { Text("Profile") },
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        colors = navColors
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            if (isSupervisor) {
                when (selectedTab) {
                    0 -> OutOfOfficeScreen(
                        profile = profile,
                        defaultFilter = "MY_REQUESTS",
                        onNavigateToCreate = onNavigateToCreateOutOfOffice,
                        onNavigateToDetails = onNavigateToDetails,
                        onNavigateToReportBack = onNavigateToReportBack,
                        onNavigateToViewReport = onNavigateToViewReport
                    )
                    1 -> OutOfOfficeScreen(
                        profile = profile,
                        defaultFilter = "ACTIVE_PENDING",
                        onNavigateToCreate = onNavigateToCreateOutOfOffice,
                        onNavigateToDetails = onNavigateToDetails,
                        onNavigateToReportBack = onNavigateToReportBack,
                        onNavigateToViewReport = onNavigateToViewReport
                    )
                    2 -> ProfileScreen(profile = profile, onLogout = onLogout)
                }
            } else {
                when (selectedTab) {
                    0 -> OutOfOfficeScreen(
                        profile = profile,
                        defaultFilter = "ACTIVE_PENDING",
                        onNavigateToCreate = onNavigateToCreateOutOfOffice,
                        onNavigateToDetails = onNavigateToDetails,
                        onNavigateToReportBack = onNavigateToReportBack,
                        onNavigateToViewReport = onNavigateToViewReport
                    )
                    1 -> ProfileScreen(profile = profile, onLogout = onLogout)
                }
            }
        }
    }
}
