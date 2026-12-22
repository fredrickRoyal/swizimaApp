package com.swizima.stafftracker.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StaffProfile(
    val staffId: String,
    val fullName: String,
    val email: String? = null,
    val phone: String = "",
    val position: String = "",
    val role: String = "",
    val department: String = "",
    val organizationName: String = "",
    val loginMode: String = "email"
) {
    val isUnitHead: Boolean
        get() = role.equals("UNIT_HEAD", ignoreCase = true) ||
                role.equals("DEPARTMENT_HEAD", ignoreCase = true) ||
                role.equals("DEPARTMENT_UNIT_HEAD", ignoreCase = true)
}

data class OtpChallengeInfo(
    val otpReference: String,
    val identifier: String,
    val maskedIdentifier: String,
    val loginMode: String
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

    fun isValidProfile(profile: StaffProfile?): Boolean {
        return profile != null && profile.staffId.isNotBlank() && profile.fullName.isNotBlank()
    }

    fun saveSession(context: Context, profile: StaffProfile) {
        if (!isValidProfile(profile)) {
            clearSession(context)
            return
        }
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

            val staffId = prefs.getString(KEY_STAFF_ID, null)?.takeIf { it.isNotBlank() } ?: return null
            val name = prefs.getString(KEY_STAFF_NAME, null)?.takeIf { it.isNotBlank() } ?: return null
            val email = prefs.getString(KEY_STAFF_EMAIL, null)?.takeIf { it.isNotBlank() }
            val phone = prefs.getString(KEY_STAFF_PHONE, "") ?: ""
            val position = prefs.getString(KEY_STAFF_POSITION, "") ?: ""
            val sysRole = prefs.getString(KEY_STAFF_ROLE, "") ?: ""
            val dept = prefs.getString(KEY_STAFF_DEPT, "") ?: ""
            val org = prefs.getString(KEY_STAFF_ORG, "") ?: ""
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

        apiResult.getOrThrow()
    }

    suspend fun verifyOtp(challenge: OtpChallengeInfo, inputCode: String): StaffProfile = withContext(Dispatchers.IO) {
        val apiResult = ApiClient.verifyAuthOtp(challenge.otpReference, challenge.identifier, inputCode)

        apiResult.getOrThrow()
    }
}
