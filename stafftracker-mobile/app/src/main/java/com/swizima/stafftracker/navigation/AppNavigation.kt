package com.swizima.stafftracker.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.swizima.stafftracker.data.AuthRepository
import com.swizima.stafftracker.data.StaffProfile
import com.swizima.stafftracker.ui.screens.CreateOutOfOfficeScreen
import com.swizima.stafftracker.ui.screens.LoginScreen
import com.swizima.stafftracker.ui.screens.MainScreen
import com.swizima.stafftracker.ui.screens.NotificationDetailsScreen
import com.swizima.stafftracker.ui.screens.ReportBackScreen
import com.swizima.stafftracker.ui.screens.ViewReportScreen

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Main : Screen("main")
    object CreateOutOfOffice : Screen("out_of_office/new")
    object ViewNotificationDetails : Screen("out_of_office/details/{notificationId}") {
        fun createRoute(notificationId: String) = "out_of_office/details/$notificationId"
    }
    object ReportBack : Screen("out_of_office/{notificationId}/report_back") {
        fun createRoute(notificationId: String) = "out_of_office/$notificationId/report_back"
    }
    object ViewReport : Screen("out_of_office/{notificationId}/view_report") {
        fun createRoute(notificationId: String) = "out_of_office/$notificationId/view_report"
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    var activeProfile by remember { mutableStateOf(AuthRepository.getSavedSession(context)) }
    val startDestination = remember {
        if (activeProfile != null) Screen.Main.route else Screen.Login.route
    }

    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = { profile ->
                    activeProfile = profile
                    navController.navigate(Screen.Main.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Main.route) {
            val profile = activeProfile ?: AuthRepository.getSavedSession(context) ?: StaffProfile("", "User", null, "", "Officer", "STAFF_OFFICER", "", "")
            MainScreen(
                profile = profile,
                onLogout = {
                    AuthRepository.clearSession(context)
                    activeProfile = null
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onNavigateToCreateOutOfOffice = {
                    navController.navigate(Screen.CreateOutOfOffice.route)
                },
                onNavigateToDetails = { notificationId ->
                    navController.navigate(Screen.ViewNotificationDetails.createRoute(notificationId))
                },
                onNavigateToReportBack = { notificationId ->
                    navController.navigate(Screen.ReportBack.createRoute(notificationId))
                },
                onNavigateToViewReport = { notificationId ->
                    navController.navigate(Screen.ViewReport.createRoute(notificationId))
                }
            )
        }

        composable(Screen.CreateOutOfOffice.route) {
            val profile = activeProfile ?: AuthRepository.getSavedSession(context) ?: StaffProfile("", "User", null, "", "Officer", "STAFF_OFFICER", "", "")
            CreateOutOfOfficeScreen(
                profile = profile,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.ViewNotificationDetails.route,
            arguments = listOf(navArgument("notificationId") { type = NavType.StringType })
        ) { backStackEntry ->
            val notificationId = backStackEntry.arguments?.getString("notificationId") ?: ""
            NotificationDetailsScreen(
                notificationId = notificationId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToReportBack = { id -> navController.navigate(Screen.ReportBack.createRoute(id)) },
                onNavigateToViewReport = { id -> navController.navigate(Screen.ViewReport.createRoute(id)) }
            )
        }

        composable(
            route = Screen.ReportBack.route,
            arguments = listOf(navArgument("notificationId") { type = NavType.StringType })
        ) { backStackEntry ->
            val profile = activeProfile ?: AuthRepository.getSavedSession(context) ?: StaffProfile("", "User", null, "", "Officer", "STAFF_OFFICER", "", "")
            val notificationId = backStackEntry.arguments?.getString("notificationId") ?: ""
            ReportBackScreen(
                profile = profile,
                notificationId = notificationId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.ViewReport.route,
            arguments = listOf(navArgument("notificationId") { type = NavType.StringType })
        ) { backStackEntry ->
            val notificationId = backStackEntry.arguments?.getString("notificationId") ?: ""
            ViewReportScreen(
                notificationId = notificationId,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
