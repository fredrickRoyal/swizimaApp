package com.swizima.stafftracker.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.swizima.stafftracker.data.OutOfOfficeRepository
import com.swizima.stafftracker.data.StaffProfile
import com.swizima.stafftracker.ui.screens.CreateOutOfOfficeScreen
import com.swizima.stafftracker.ui.screens.LoginScreen
import com.swizima.stafftracker.ui.screens.MainScreen
import com.swizima.stafftracker.ui.screens.NotificationDetailsScreen
import com.swizima.stafftracker.ui.screens.ReportBackScreen
import com.swizima.stafftracker.ui.screens.SelfRegisterScreen
import com.swizima.stafftracker.ui.screens.ViewReportScreen

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object SelfRegister : Screen("register")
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
    var activeProfile by remember {
        val saved = AuthRepository.getSavedSession(context)
        val valid = saved?.takeIf { AuthRepository.isValidProfile(it) }
        if (saved != null && valid == null) {
            AuthRepository.clearSession(context)
        }
        mutableStateOf(valid)
    }
    val startDestination = remember {
        if (activeProfile != null) Screen.Main.route else Screen.Login.route
    }

    val navController = rememberNavController()
    var prefilledLoginEmail by remember { mutableStateOf("") }

    fun resolveValidProfile(): StaffProfile? {
        return (activeProfile ?: AuthRepository.getSavedSession(context))
            ?.takeIf { AuthRepository.isValidProfile(it) }
    }

    fun performLogout() {
        AuthRepository.clearSession(context)
        OutOfOfficeRepository.notifications.clear()
        activeProfile = null
        navController.navigate(Screen.Login.route) {
            popUpTo(0) { inclusive = true }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Screen.Login.route) {
            LoginScreen(
                initialEmail = prefilledLoginEmail,
                onLoginSuccess = { profile ->
                    if (AuthRepository.isValidProfile(profile)) {
                        prefilledLoginEmail = ""
                        activeProfile = profile
                        navController.navigate(Screen.Main.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                    } else {
                        performLogout()
                    }
                },
                onNavigateToRegister = {
                    navController.navigate(Screen.SelfRegister.route)
                }
            )
        }

        composable(Screen.SelfRegister.route) {
            SelfRegisterScreen(
                onNavigateBack = { navController.popBackStack() },
                onRegisterSuccess = { registeredEmail ->
                    prefilledLoginEmail = registeredEmail
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.Main.route) {
            val profile = resolveValidProfile()
            if (profile == null) {
                LaunchedEffect(Unit) { performLogout() }
                return@composable
            }
            MainScreen(
                profile = profile,
                onLogout = { performLogout() },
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
            val profile = resolveValidProfile()
            if (profile == null) {
                LaunchedEffect(Unit) { performLogout() }
                return@composable
            }
            CreateOutOfOfficeScreen(
                profile = profile,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.ViewNotificationDetails.route,
            arguments = listOf(navArgument("notificationId") { type = NavType.StringType })
        ) { backStackEntry ->
            if (resolveValidProfile() == null) {
                LaunchedEffect(Unit) { performLogout() }
                return@composable
            }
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
            val profile = resolveValidProfile()
            if (profile == null) {
                LaunchedEffect(Unit) { performLogout() }
                return@composable
            }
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
            if (resolveValidProfile() == null) {
                LaunchedEffect(Unit) { performLogout() }
                return@composable
            }
            val notificationId = backStackEntry.arguments?.getString("notificationId") ?: ""
            ViewReportScreen(
                notificationId = notificationId,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
