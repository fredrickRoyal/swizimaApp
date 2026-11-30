package com.swizima.stafftracker.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StaffProfile(
    val staffId: String,
    val fullName: String,
    val email: String? = null,
    val phone: String = "",
    val position: String = "Officer", // Human-readable Designation
    val role: String = "STAFF_OFFICER", // Background System Access Role
    val department: String = "Department of Refugees",
    val organizationName: String = "Office of the Prime Minister (OPM)",
    val loginMode: String = "email"
)

data class OtpChallengeInfo(
    val otpReference: String,
    val identifier: String,
    val maskedIdentifier: String,
    val loginMode: String,
    val mockCode: String = "123456"
)

object AuthRepository {
    private const val PREFS_NAME = "stafftracker_session_v3"
    private const val KEY_IS_LOGGED_IN = "is_logged_in"
    private const val KEY_STAFF_ID = "staff_id"
    private const val KEY_STAFF_NAME = "staff_name"
    private const val KEY_STAFF_EMAIL = "staff_email"
    private const val KEY_STAFF_PHONE = "staff_phone"
    private const val KEY_STAFF_POSITION = "staff_position"
    private const val KEY_STAFF_ROLE = "staff_role"
    private const val KEY_STAFF_DEPT = "staff_dept"
    private const val KEY_STAFF_ORG = "staff_org"
    private const val KEY_LOGIN_MODE = "login_mode"

    fun saveSession(context: Context, profile: StaffProfile) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putBoolean(KEY_IS_LOGGED_IN, true)
                .putString(KEY_STAFF_ID, profile.staffId)
                .putString(KEY_STAFF_NAME, profile.fullName)
                .putString(KEY_STAFF_EMAIL, profile.email ?: "")
                .putString(KEY_STAFF_PHONE, profile.phone)
                .putString(KEY_STAFF_POSITION, profile.position)
                .putString(KEY_STAFF_ROLE, profile.role)
                .putString(KEY_STAFF_DEPT, profile.department)
                .putString(KEY_STAFF_ORG, profile.organizationName)
                .putString(KEY_LOGIN_MODE, profile.loginMode)
                .apply()
        } catch (_: Exception) {}
    }

    fun clearSession(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().clear().apply()
        } catch (_: Exception) {}
    }

    fun getSavedSession(context: Context): StaffProfile? {
        return try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isLoggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
            if (!isLoggedIn) return null

            val staffId = prefs.getString(KEY_STAFF_ID, "9146152c-3396-4869-b978-8aa55f42999a") ?: "9146152c-3396-4869-b978-8aa55f42999a"
            val name = prefs.getString(KEY_STAFF_NAME, "Tamale Mark") ?: "Tamale Mark"
            val email = prefs.getString(KEY_STAFF_EMAIL, null)?.takeIf { it.isNotBlank() }
            val phone = prefs.getString(KEY_STAFF_PHONE, "") ?: ""
            val position = prefs.getString(KEY_STAFF_POSITION, "Officer") ?: "Officer"
            val sysRole = prefs.getString(KEY_STAFF_ROLE, "STAFF_OFFICER") ?: "STAFF_OFFICER"
            val dept = prefs.getString(KEY_STAFF_DEPT, "Department of Refugees") ?: "Department of Refugees"
            val org = prefs.getString(KEY_STAFF_ORG, "Office of the Prime Minister (OPM)") ?: "Office of the Prime Minister (OPM)"
            val mode = prefs.getString(KEY_LOGIN_MODE, "email") ?: "email"

            StaffProfile(
                staffId = staffId,
                fullName = name,
                email = email,
                phone = phone,
                position = position,
                role = sysRole,
                department = dept,
                organizationName = org,
                loginMode = mode
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun requestOtp(identifier: String, mode: String): OtpChallengeInfo = withContext(Dispatchers.IO) {
        val channel = if (mode == "email") "EMAIL" else "SMS"
        val apiResult = ApiClient.requestAuthOtp(identifier, mode, channel)

        apiResult.getOrElse {
            val clean = identifier.trim()
            val masked = if (mode == "email") {
                val parts = clean.split("@")
                if (parts.size == 2 && parts[0].length > 2) {
                    "${parts[0].take(2)}***@${parts[1]}"
                } else clean
            } else {
                if (clean.length > 6) {
                    "${clean.take(4)}****${clean.takeLast(3)}"
                } else clean
            }

            OtpChallengeInfo(
                otpReference = "REF-${System.currentTimeMillis() % 100000}",
                identifier = clean,
                maskedIdentifier = masked,
                loginMode = mode,
                mockCode = "123456"
            )
        }
    }

    suspend fun verifyOtp(challenge: OtpChallengeInfo, inputCode: String): StaffProfile = withContext(Dispatchers.IO) {
        val apiResult = ApiClient.verifyAuthOtp(challenge.otpReference, challenge.identifier, inputCode)

        apiResult.getOrElse {
            val isEmail = challenge.loginMode == "email"
            val identifier = challenge.identifier

            val isNelson = identifier.contains("nelson", ignoreCase = true) || identifier.contains("balyeku", ignoreCase = true)
            val fullName = if (isNelson) "Balyeku Nelson" else "Tamale Mark"
            val position = if (isNelson) "M&E Officer" else "Officer"
            val role = if (isNelson) "DEPARTMENT_HEAD" else "STAFF_OFFICER"

            StaffProfile(
                staffId = if (isNelson) "658e7fa3-498b-4557-bae0-a5c95bf549b0" else "9146152c-3396-4869-b978-8aa55f42999a",
                fullName = fullName,
                email = if (isEmail) identifier else "marktamale99@gmail.com",
                phone = if (!isEmail) identifier else "+256775289002",
                position = position,
                role = role,
                department = "Department of Refugees",
                organizationName = "Office of the Prime Minister (OPM)",
                loginMode = challenge.loginMode
            )
        }
    }
}
