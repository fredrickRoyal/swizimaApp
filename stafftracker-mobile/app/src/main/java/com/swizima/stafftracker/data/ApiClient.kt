package com.swizima.stafftracker.data

import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class SupervisorInfo(
    val id: String,
    val name: String,
    val email: String? = null,
    val phone: String? = null,
    val department: String? = null,
    val category: String? = null,
    val status: String? = null
)

data class StaffMemberInfo(
    val id: String,
    val surname: String,
    val lastName: String,
    val fullName: String,
    val designation: String,
    val department: String,
    val dutyStation: String
)

data class DesignationInfo(
    val id: String,
    val code: String,
    val name: String,
    val organisationType: String? = null,
    val contactPerson: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val city: String? = null,
    val country: String? = null,
    val address: String? = null,
    val status: String? = null,
    val createdAt: String? = null
)

data class LookupOption(
    val id: String,
    val code: String,
    val name: String
)

data class StaffRegistrationRequest(
    val surname: String,
    val lastName: String,
    val email: String,
    val alternativeEmail: String? = null,
    val phone: String,
    val alternativePhone: String? = null,
    val designation: String,
    val designationId: String? = null,
    val department: String,
    val departmentId: String? = null,
    val dutyStation: String,
    val dutyStationId: String? = null,
    val status: String = "ACTIVE"
)

object ApiClient {

    private const val TAG = "StaffTrackApiClient"

    private fun getCandidateBaseUrls(): List<String> {
        val list = mutableListOf<String>()
        val configured = ApiConfig.gatewayBaseUrl.trim().removeSuffix("/")

        val configuredWithStafftrack = if (configured.endsWith("/stafftrack")) configured else "$configured/stafftrack"
        list.add(configuredWithStafftrack)

        val configuredWithoutStafftrack = if (configured.endsWith("/stafftrack")) configured.removeSuffix("/stafftrack") else configured
        if (!list.contains(configuredWithoutStafftrack)) list.add(configuredWithoutStafftrack)

        // Hardcoded Fallbacks
        val fallbackStafftrack = "http://154.72.196.32:9080/api/v1/stafftrack"
        val fallbackPlain = "http://154.72.196.32:9080/api/v1"

        if (!list.contains(fallbackStafftrack)) list.add(fallbackStafftrack)
        if (!list.contains(fallbackPlain)) list.add(fallbackPlain)
        return list
    }

    private suspend fun makeHttpRequest(
        endpoint: String,
        method: String = "GET",
        bodyJson: String? = null
    ): String = withContext(Dispatchers.IO) {
        val candidateUrls = getCandidateBaseUrls()
        var lastException: Exception? = null

        for (baseUrl in candidateUrls) {
            val cleanEndpoint = endpoint.removePrefix("/")
            val fullUrl = "$baseUrl/$cleanEndpoint"
            Log.d(TAG, "Attempting HTTP $method -> $fullUrl")
            var conn: HttpURLConnection? = null
            try {
                val url = URL(fullUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = 30000
                    readTimeout = 60000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                    if (bodyJson != null && (method == "POST" || method == "PUT")) {
                        doOutput = true
                    }
                }

                if (bodyJson != null && (method == "POST" || method == "PUT")) {
                    OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                        writer.write(bodyJson)
                        writer.flush()
                    }
                }

                val statusCode = conn.responseCode
                Log.d(TAG, "HTTP Status: $statusCode from $fullUrl")

                val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
                if (stream == null) {
                    throw Exception("HTTP $statusCode (empty response stream)")
                }

                val responseStr = BufferedReader(InputStreamReader(stream, "UTF-8")).use { it.readText() }
                if (statusCode in 200..299) {
                    return@withContext responseStr
                } else {
                    val errMsg = extractJsonError(responseStr, statusCode)
                    lastException = Exception(errMsg)
                    Log.w(TAG, "HTTP $statusCode error from $fullUrl: $errMsg")
                    if (statusCode in 400..499 && statusCode != 404) {
                        throw lastException!!
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed connection to $fullUrl: ${e.message}")
                lastException = e
            } finally {
                conn?.disconnect()
            }
        }

        throw lastException ?: Exception("Unable to connect to StaffTrack API Gateway server.")
    }

    private fun extractJsonError(responseStr: String, statusCode: Int): String {
        return try {
            val json = JSONObject(responseStr)
            when {
                json.has("message") && !json.isNull("message") -> json.getString("message")
                json.has("detail") && !json.isNull("detail") -> json.getString("detail")
                json.has("error") && !json.isNull("error") -> json.getString("error")
                else -> "HTTP $statusCode request failed"
            }
        } catch (_: Exception) {
            "HTTP $statusCode: ${responseStr.take(120)}"
        }
    }

    // ---------- Auth APIs ----------

    suspend fun requestAuthOtp(
        identifier: String,
        loginMode: String,
        channel: String = "EMAIL"
    ): Result<OtpChallengeInfo> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("identifier", identifier)
                put("loginMode", loginMode)
                put("channel", channel.uppercase())
            }

            val response = makeHttpRequest("auth/request-otp", "POST", payload.toString())
            val json = JSONObject(response)

            val challenge = OtpChallengeInfo(
                otpReference = json.optString("otpReference", "REF-${System.currentTimeMillis() % 100000}"),
                identifier = json.optString("identifier", identifier),
                maskedIdentifier = json.optString("maskedIdentifier", identifier),
                loginMode = json.optString("loginMode", loginMode)
            )
            Result.success(challenge)
        } catch (e: Exception) {
            Log.e(TAG, "requestAuthOtp error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun verifyAuthOtp(
        otpReference: String,
        identifier: String,
        code: String
    ): Result<StaffProfile> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("otpReference", otpReference)
                put("identifier", identifier)
                put("code", code)
            }

            val response = makeHttpRequest("auth/verify-otp", "POST", payload.toString())
            val json = JSONObject(response)

            val staffId = json.optString("staffId", json.optString("id", "")).trim()
            val fullName = json.optString("fullName", "").trim()
            if (staffId.isBlank() || fullName.isBlank()) {
                return@withContext Result.failure(Exception("User details not found in server response. Please sign in again."))
            }

            val desig = when {
                json.has("designation") && !json.isNull("designation") && json.getString("designation").isNotBlank() -> json.getString("designation")
                json.has("officerRole") && !json.isNull("officerRole") && json.getString("officerRole").isNotBlank() -> json.getString("officerRole")
                else -> ""
            }

            val sysRole = when {
                json.has("role") && !json.isNull("role") && json.getString("role").isNotBlank() -> json.getString("role")
                else -> "STAFF_OFFICER"
            }

            val profile = StaffProfile(
                staffId = staffId,
                fullName = fullName,
                email = json.optString("email", if (identifier.contains("@")) identifier else ""),
                phone = json.optString("phone", if (!identifier.contains("@")) identifier else ""),
                position = desig,
                role = sysRole,
                department = json.optString("department", ""),
                organizationName = json.optString("organisationName", ""),
                loginMode = json.optString("loginMode", "email")
            )
            Result.success(profile)
        } catch (e: Exception) {
            Log.e(TAG, "verifyAuthOtp error: ${e.message}")
            Result.failure(e)
        }
    }

    // ---------- Supervisors API ----------

    suspend fun fetchSupervisors(): Result<List<SupervisorInfo>> = withContext(Dispatchers.IO) {
        try {
            val response = makeHttpRequest("supervisors/all", "GET")
            val array = JSONArray(response)
            val list = mutableListOf<SupervisorInfo>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    SupervisorInfo(
                        id = obj.optString("id", ""),
                        name = obj.optString("name", ""),
                        email = if (obj.has("email") && !obj.isNull("email")) obj.getString("email") else null,
                        phone = if (obj.has("phone") && !obj.isNull("phone")) obj.getString("phone") else null,
                        department = if (obj.has("department") && !obj.isNull("department")) obj.getString("department") else null,
                        category = obj.optString("category", "OVERALL_HEAD"),
                        status = obj.optString("status", "ACTIVE")
                    )
                )
            }
            Result.success(list)
        } catch (e: Exception) {
            Log.e(TAG, "fetchSupervisors error: ${e.message}")
            Result.failure(e)
        }
    }

    // ---------- Staff Register API ----------

    suspend fun fetchStaffMembers(): Result<List<StaffMemberInfo>> = withContext(Dispatchers.IO) {
        try {
            val response = makeHttpRequest("staff/all", "GET")
            val array = JSONArray(response)
            val list = mutableListOf<StaffMemberInfo>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val surname = obj.optString("surname", "")
                val lastName = obj.optString("lastName", "")
                val full = obj.optString("fullName", "$surname $lastName".trim()).ifBlank { "Staff Member" }
                list.add(
                    StaffMemberInfo(
                        id = obj.optString("id", "st_$i"),
                        surname = surname,
                        lastName = lastName,
                        fullName = full,
                        designation = obj.optString("designation", "Officer"),
                        department = obj.optString("department", "OPM Main"),
                        dutyStation = obj.optString("dutyStation", "Headquarters")
                    )
                )
            }
            Result.success(list)
        } catch (e: Exception) {
            Log.e(TAG, "fetchStaffMembers error: ${e.message}")
            Result.failure(e)
        }
    }

    // ---------- Designations API ----------

    suspend fun fetchDesignations(): Result<List<DesignationInfo>> = withContext(Dispatchers.IO) {
        try {
            val response = makeHttpRequest("designations/all", "GET")
            val array = JSONArray(response)
            val list = mutableListOf<DesignationInfo>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    DesignationInfo(
                        id = obj.optString("id", ""),
                        code = obj.optString("code", ""),
                        name = obj.optString("name", ""),
                        organisationType = obj.optString("organisationType", ""),
                        contactPerson = obj.optString("contactPerson", ""),
                        email = obj.optString("email", ""),
                        phone = obj.optString("phone", ""),
                        city = obj.optString("city", ""),
                        country = obj.optString("country", ""),
                        address = obj.optString("address", ""),
                        status = obj.optString("status", "ACTIVE"),
                        createdAt = obj.optString("createdAt", "")
                    )
                )
            }
            Result.success(list)
        } catch (e: Exception) {
            Log.e(TAG, "fetchDesignations error: ${e.message}")
            Result.failure(e)
        }
    }

    // ---------- Departments & Duty Stations APIs ----------

    private suspend fun fetchLookupOptions(endpoint: String): Result<List<LookupOption>> = withContext(Dispatchers.IO) {
        try {
            val response = makeHttpRequest(endpoint, "GET")
            val array = JSONArray(response)
            val list = mutableListOf<LookupOption>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val name = obj.optString("name", "").trim()
                if (name.isNotEmpty()) {
                    list.add(
                        LookupOption(
                            id = obj.optString("id", ""),
                            code = obj.optString("code", ""),
                            name = name
                        )
                    )
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Log.e(TAG, "fetchLookupOptions($endpoint) error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun fetchDepartments(): Result<List<LookupOption>> = fetchLookupOptions("departments/all")

    suspend fun fetchDutyStations(): Result<List<LookupOption>> = fetchLookupOptions("duty-stations/all")

    // ---------- Staff Self-Registration API ----------

    suspend fun registerStaff(request: StaffRegistrationRequest): Result<StaffMemberInfo> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("surname", request.surname.trim())
                put("lastName", request.lastName.trim())
                put("designation", request.designation.trim())
                if (!request.designationId.isNullOrBlank()) put("designationId", request.designationId.trim())
                put("email", request.email.trim().lowercase())
                if (!request.alternativeEmail.isNullOrBlank()) put("alternativeEmail", request.alternativeEmail.trim().lowercase())
                put("phone", request.phone.trim())
                if (!request.alternativePhone.isNullOrBlank()) put("alternativePhone", request.alternativePhone.trim())
                put("department", request.department.trim())
                if (!request.departmentId.isNullOrBlank()) put("departmentId", request.departmentId.trim())
                put("dutyStation", request.dutyStation.trim())
                if (!request.dutyStationId.isNullOrBlank()) put("dutyStationId", request.dutyStationId.trim())
                put("status", request.status)
            }

            val response = makeHttpRequest("staff", "POST", payload.toString())
            val obj = JSONObject(response)
            val surname = obj.optString("surname", request.surname.trim())
            val lastName = obj.optString("lastName", request.lastName.trim())
            val fullName = obj.optString("fullName", "$surname $lastName".trim())
            Result.success(
                StaffMemberInfo(
                    id = obj.optString("id", ""),
                    surname = surname,
                    lastName = lastName,
                    fullName = fullName,
                    designation = obj.optString("designation", request.designation.trim()),
                    department = obj.optString("department", request.department.trim()),
                    dutyStation = obj.optString("dutyStation", request.dutyStation.trim())
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "registerStaff error: ${e.message}")
            Result.failure(e)
        }
    }

    // ---------- Out of Office APIs ----------

    suspend fun fetchOutOfOfficeNotifications(
        role: String = "STAFF_OFFICER",
        staffMemberId: String = "",
        officerName: String = "",
        callerEmail: String = "",
        callerPhone: String = ""
    ): Result<List<OutOfOfficeNotification>> = withContext(Dispatchers.IO) {
        try {
            val encName = Uri.encode(officerName)
            val encEmail = Uri.encode(callerEmail)
            val encPhone = Uri.encode(callerPhone)

            val endpoint = "out-of-office/all?role=$role&staffMemberId=$staffMemberId&officerName=$encName&callerEmail=$encEmail&callerPhone=$encPhone"
            val response = makeHttpRequest(endpoint, "GET")

            val array = JSONArray(response)
            val list = mutableListOf<OutOfOfficeNotification>()

            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val engagementStr = obj.optString("engagementType", "FIELD_ASSIGNMENT")
                val engagementType = try {
                    EngagementType.valueOf(engagementStr)
                } catch (_: Exception) {
                    EngagementType.FIELD_ASSIGNMENT
                }

                val statusStr = obj.optString("status", "ACTIVE_AWAY")
                val status = try {
                    OutOfOfficeStatus.valueOf(statusStr)
                } catch (_: Exception) {
                    OutOfOfficeStatus.ACTIVE_AWAY
                }

                val unitHeadStatusStr = obj.optString("unitHeadApprovalStatus", "PENDING_UNIT_HEAD")
                val unitHeadStatus = try {
                    UnitHeadApprovalStatus.valueOf(unitHeadStatusStr)
                } catch (_: Exception) {
                    UnitHeadApprovalStatus.PENDING_UNIT_HEAD
                }

                val customEngagementType = if (obj.has("customEngagementType") && !obj.isNull("customEngagementType")) {
                    obj.getString("customEngagementType")
                } else null

                // Purpose List
                val purposeList = mutableListOf<String>()
                val purpArray = obj.optJSONArray("purposeList")
                if (purpArray != null) {
                    for (k in 0 until purpArray.length()) {
                        purposeList.add(purpArray.getString(k))
                    }
                }

                // Attending Officers
                val attendingOfficers = mutableListOf<AttendingOfficer>()
                val attArray = obj.optJSONArray("attendingOfficers")
                if (attArray != null) {
                    for (k in 0 until attArray.length()) {
                        val attObj = attArray.getJSONObject(k)
                        attendingOfficers.add(
                            AttendingOfficer(
                                id = attObj.optString("id", "att_$k"),
                                staffMemberId = if (attObj.has("staffMemberId") && !attObj.isNull("staffMemberId")) attObj.getString("staffMemberId") else null,
                                name = attObj.optString("name", ""),
                                designation = attObj.optString("designation", "Officer"),
                                department = attObj.optString("department", "OPM Main"),
                                dutyStation = attObj.optString("dutyStation", "Headquarters"),
                                isCustom = attObj.optBoolean("isCustom", true)
                            )
                        )
                    }
                }

                val reportBackObj = obj.optJSONObject("reportBack")
                val reportBack = if (reportBackObj != null) {
                    val actionsArray = reportBackObj.optJSONArray("managementActions")
                    val actionsList = mutableListOf<ReportBackManagementAction>()
                    if (actionsArray != null) {
                        for (j in 0 until actionsArray.length()) {
                            val actObj = actionsArray.getJSONObject(j)
                            actionsList.add(
                                ReportBackManagementAction(
                                    id = actObj.optString("id", "ma_$j"),
                                    followUpAction = actObj.optString("followUpAction", ""),
                                    responsibleOfficer = actObj.optString("responsibleOfficer", ""),
                                    targetDate = actObj.optString("targetDate", "")
                                )
                            )
                        }
                    }

                    val attachmentsList = mutableListOf<ReportBackAttachment>()
                    val attsJsonArray = reportBackObj.optJSONArray("attachments")
                    if (attsJsonArray != null) {
                        for (m in 0 until attsJsonArray.length()) {
                            val aObj = attsJsonArray.getJSONObject(m)
                            attachmentsList.add(
                                ReportBackAttachment(
                                    id = aObj.optString("id", "att_$m"),
                                    name = aObj.optString("name", "Attachment"),
                                    mimeType = aObj.optString("mimeType", "image/jpeg"),
                                    sizeBytes = aObj.optLong("sizeBytes", 0L),
                                    kind = aObj.optString("kind", "IMAGE"),
                                    dataUrl = if (aObj.has("dataUrl") && !aObj.isNull("dataUrl")) aObj.getString("dataUrl") else null
                                )
                            )
                        }
                    }

                    OutOfOfficeReportBack(
                        id = reportBackObj.optString("id", "rb_$i"),
                        notificationId = obj.optString("id"),
                        actualReturnDate = reportBackObj.optString("actualReturnDate", obj.optString("endDate")),
                        stakeholdersMet = reportBackObj.optString("stakeholdersMet", ""),
                        whatWasDone = reportBackObj.optString("whatWasDone", ""),
                        whatWasDiscussed = reportBackObj.optString("whatWasDiscussed", ""),
                        whatWasAchieved = reportBackObj.optString("whatWasAchieved", ""),
                        outstandingIssues = reportBackObj.optString("outstandingIssues", "None"),
                        managementActions = actionsList,
                        attachments = attachmentsList,
                        submittedAt = reportBackObj.optString("submittedAt", "")
                    )
                } else null

                list.add(
                    OutOfOfficeNotification(
                        id = obj.optString("id"),
                        referenceNumber = obj.optString("referenceNumber", ""),
                        staffMemberId = obj.optString("staffMemberId", staffMemberId),
                        officerName = obj.optString("officerName", officerName),
                        officerRole = obj.optString("officerRole", ""),
                        department = obj.optString("department", ""),
                        dutyStation = obj.optString("dutyStation", ""),
                        engagementType = engagementType,
                        customEngagementType = customEngagementType,
                        destination = obj.optString("destination", ""),
                        hostOrganization = obj.optString("hostOrganization", ""),
                        startDate = obj.optString("startDate", ""),
                        endDate = obj.optString("endDate", ""),
                        startTime = if (obj.has("startTime") && !obj.isNull("startTime")) obj.getString("startTime") else null,
                        endTime = if (obj.has("endTime") && !obj.isNull("endTime")) obj.getString("endTime") else null,
                        purpose = obj.optString("purpose", ""),
                        purposeList = purposeList,
                        attendingWithOthers = obj.optBoolean("attendingWithOthers", false),
                        attendingOfficers = attendingOfficers,
                        actingOfficer = obj.optString("actingOfficer", ""),
                        contactPhone = obj.optString("contactPhone", ""),
                        status = status,
                        unitHeadSupervisorId = if (obj.has("unitHeadSupervisorId") && !obj.isNull("unitHeadSupervisorId")) obj.getString("unitHeadSupervisorId") else null,
                        unitHeadName = if (obj.has("unitHeadName") && !obj.isNull("unitHeadName")) obj.optString("unitHeadName", "") else null,
                        unitHeadEmail = if (obj.has("unitHeadEmail") && !obj.isNull("unitHeadEmail")) obj.getString("unitHeadEmail") else null,
                        unitHeadPhone = if (obj.has("unitHeadPhone") && !obj.isNull("unitHeadPhone")) obj.getString("unitHeadPhone") else null,
                        unitHeadApprovalStatus = unitHeadStatus,
                        unitHeadComment = if (obj.has("unitHeadComment") && !obj.isNull("unitHeadComment")) obj.getString("unitHeadComment") else null,
                        reportBack = reportBack,
                        createdAt = obj.optString("createdAt", "")
                    )
                )
            }
            Result.success(list)
        } catch (e: Exception) {
            Log.e(TAG, "fetchOutOfOfficeNotifications error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun fetchNotificationById(id: String): Result<OutOfOfficeNotification> = withContext(Dispatchers.IO) {
        try {
            val response = makeHttpRequest("out-of-office/$id", "GET")
            val obj = JSONObject(response)

            val engagementStr = obj.optString("engagementType", "FIELD_ASSIGNMENT")
            val engagementType = try { EngagementType.valueOf(engagementStr) } catch (_: Exception) { EngagementType.FIELD_ASSIGNMENT }

            val statusStr = obj.optString("status", "ACTIVE_AWAY")
            val status = try { OutOfOfficeStatus.valueOf(statusStr) } catch (_: Exception) { OutOfOfficeStatus.ACTIVE_AWAY }

            val unitHeadStatusStr = obj.optString("unitHeadApprovalStatus", "PENDING_UNIT_HEAD")
            val unitHeadStatus = try { UnitHeadApprovalStatus.valueOf(unitHeadStatusStr) } catch (_: Exception) { UnitHeadApprovalStatus.PENDING_UNIT_HEAD }

            val customEngagementType = if (obj.has("customEngagementType") && !obj.isNull("customEngagementType")) {
                obj.getString("customEngagementType")
            } else null

            val purposeList = mutableListOf<String>()
            val purpArray = obj.optJSONArray("purposeList")
            if (purpArray != null) {
                for (k in 0 until purpArray.length()) {
                    purposeList.add(purpArray.getString(k))
                }
            }

            val attendingOfficers = mutableListOf<AttendingOfficer>()
            val attArray = obj.optJSONArray("attendingOfficers")
            if (attArray != null) {
                for (k in 0 until attArray.length()) {
                    val attObj = attArray.getJSONObject(k)
                    attendingOfficers.add(
                        AttendingOfficer(
                            id = attObj.optString("id", "att_$k"),
                            staffMemberId = if (attObj.has("staffMemberId") && !attObj.isNull("staffMemberId")) attObj.getString("staffMemberId") else null,
                            name = attObj.optString("name", ""),
                            designation = attObj.optString("designation", "Officer"),
                            department = attObj.optString("department", "OPM Main"),
                            dutyStation = attObj.optString("dutyStation", "Headquarters"),
                            isCustom = attObj.optBoolean("isCustom", true)
                        )
                    )
                }
            }

            val reportBackObj = obj.optJSONObject("reportBack")
            val reportBack = if (reportBackObj != null) {
                val actionsArray = reportBackObj.optJSONArray("managementActions")
                val actionsList = mutableListOf<ReportBackManagementAction>()
                if (actionsArray != null) {
                    for (j in 0 until actionsArray.length()) {
                        val actObj = actionsArray.getJSONObject(j)
                        actionsList.add(
                            ReportBackManagementAction(
                                id = actObj.optString("id", "ma_$j"),
                                followUpAction = actObj.optString("followUpAction", ""),
                                responsibleOfficer = actObj.optString("responsibleOfficer", ""),
                                targetDate = actObj.optString("targetDate", "")
                            )
                        )
                    }
                }

                val attachmentsList = mutableListOf<ReportBackAttachment>()
                val attsJsonArray = reportBackObj.optJSONArray("attachments")
                if (attsJsonArray != null) {
                    for (m in 0 until attsJsonArray.length()) {
                        val aObj = attsJsonArray.getJSONObject(m)
                        attachmentsList.add(
                            ReportBackAttachment(
                                id = aObj.optString("id", "att_$m"),
                                name = aObj.optString("name", "Attachment"),
                                mimeType = aObj.optString("mimeType", "image/jpeg"),
                                sizeBytes = aObj.optLong("sizeBytes", 0L),
                                kind = aObj.optString("kind", "IMAGE"),
                                dataUrl = if (aObj.has("dataUrl") && !aObj.isNull("dataUrl")) aObj.getString("dataUrl") else null
                            )
                        )
                    }
                }

                OutOfOfficeReportBack(
                    id = reportBackObj.optString("id", "rb_0"),
                    notificationId = obj.optString("id"),
                    actualReturnDate = reportBackObj.optString("actualReturnDate", obj.optString("endDate")),
                    stakeholdersMet = reportBackObj.optString("stakeholdersMet", ""),
                    whatWasDone = reportBackObj.optString("whatWasDone", ""),
                    whatWasDiscussed = reportBackObj.optString("whatWasDiscussed", ""),
                    whatWasAchieved = reportBackObj.optString("whatWasAchieved", ""),
                    outstandingIssues = reportBackObj.optString("outstandingIssues", "None"),
                    managementActions = actionsList,
                    attachments = attachmentsList,
                    submittedAt = reportBackObj.optString("submittedAt", "")
                )
            } else null

            val notification = OutOfOfficeNotification(
                id = obj.optString("id", id),
                referenceNumber = obj.optString("referenceNumber", ""),
                staffMemberId = if (obj.has("staffMemberId") && !obj.isNull("staffMemberId")) obj.getString("staffMemberId") else null,
                officerName = obj.optString("officerName", ""),
                officerRole = obj.optString("officerRole", ""),
                department = obj.optString("department", ""),
                dutyStation = obj.optString("dutyStation", ""),
                engagementType = engagementType,
                customEngagementType = customEngagementType,
                destination = obj.optString("destination", ""),
                hostOrganization = obj.optString("hostOrganization", ""),
                startDate = obj.optString("startDate", ""),
                endDate = obj.optString("endDate", ""),
                startTime = if (obj.has("startTime") && !obj.isNull("startTime")) obj.getString("startTime") else null,
                endTime = if (obj.has("endTime") && !obj.isNull("endTime")) obj.getString("endTime") else null,
                purpose = obj.optString("purpose", ""),
                purposeList = purposeList,
                attendingWithOthers = obj.optBoolean("attendingWithOthers", false),
                attendingOfficers = attendingOfficers,
                actingOfficer = obj.optString("actingOfficer", ""),
                contactPhone = obj.optString("contactPhone", ""),
                status = status,
                unitHeadSupervisorId = if (obj.has("unitHeadSupervisorId") && !obj.isNull("unitHeadSupervisorId")) obj.getString("unitHeadSupervisorId") else null,
                unitHeadName = if (obj.has("unitHeadName") && !obj.isNull("unitHeadName")) obj.optString("unitHeadName", "") else null,
                unitHeadEmail = if (obj.has("unitHeadEmail") && !obj.isNull("unitHeadEmail")) obj.getString("unitHeadEmail") else null,
                unitHeadPhone = if (obj.has("unitHeadPhone") && !obj.isNull("unitHeadPhone")) obj.getString("unitHeadPhone") else null,
                unitHeadApprovalStatus = unitHeadStatus,
                unitHeadComment = if (obj.has("unitHeadComment") && !obj.isNull("unitHeadComment")) obj.getString("unitHeadComment") else null,
                reportBack = reportBack,
                createdAt = obj.optString("createdAt", "")
            )
            Result.success(notification)
        } catch (e: Exception) {
            Log.e(TAG, "fetchNotificationById error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun uploadMultipleFilesApi(
        organisationId: String,
        entityRefId: String,
        category: String = "OUT_OF_OFFICE",
        subcategory: String = "REPORT_BACK",
        subEntityRefId: String,
        attachmentOrigin: String = "MOBILE_APP",
        filesData: List<Pair<String, ByteArray>>
    ): Result<String> = withContext(Dispatchers.IO) {
        val candidateUrls = getCandidateBaseUrls()
        var lastException: Exception? = null

        val queryParams = "organisationId=${Uri.encode(organisationId)}" +
                "&entityRefId=${Uri.encode(entityRefId)}" +
                "&category=${Uri.encode(category)}" +
                "&subcategory=${Uri.encode(subcategory)}" +
                "&subEntityRefId=${Uri.encode(subEntityRefId)}" +
                "&attachmentOrigin=${Uri.encode(attachmentOrigin)}"

        val endpoint = "files/generalattachments/upload/multiple?$queryParams"

        for (baseUrl in candidateUrls) {
            val fullUrl = "$baseUrl/$endpoint".replace("//", "/").replace(":/", "://")
            Log.d(TAG, "Multipart POST -> $fullUrl")
            var conn: HttpURLConnection? = null
            try {
                val boundary = "---StaffTrackBoundary" + System.currentTimeMillis()
                val url = URL(fullUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 30000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                }

                conn.outputStream.use { out ->
                    filesData.forEach { (fileName, bytes) ->
                        val header = "--$boundary\r\n" +
                                "Content-Disposition: form-data; name=\"files\"; filename=\"$fileName\"\r\n" +
                                "Content-Type: application/octet-stream\r\n\r\n"
                        out.write(header.toByteArray(Charsets.UTF_8))
                        out.write(bytes)
                        out.write("\r\n".toByteArray(Charsets.UTF_8))
                    }
                    val footer = "--$boundary--\r\n"
                    out.write(footer.toByteArray(Charsets.UTF_8))
                    out.flush()
                }

                val statusCode = conn.responseCode
                val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
                val responseStr = stream?.bufferedReader()?.use { it.readText() } ?: ""

                if (statusCode in 200..299) {
                    return@withContext Result.success(responseStr)
                } else {
                    lastException = Exception("Upload HTTP $statusCode: $responseStr")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Multipart upload failed on $fullUrl: ${e.message}")
                lastException = e
            } finally {
                conn?.disconnect()
            }
        }

        Result.failure(lastException ?: Exception("Upload failed"))
    }

    suspend fun createOutOfOfficeNotification(dto: OutOfOfficeNotification): Result<OutOfOfficeNotification> = withContext(Dispatchers.IO) {
        try {
            val purpArray = JSONArray()
            dto.purposeList.forEach { purp -> purpArray.put(purp) }

            val attArray = JSONArray()
            dto.attendingOfficers.forEach { att ->
                attArray.put(JSONObject().apply {
                    put("name", att.name)
                    put("designation", att.designation)
                    put("department", att.department)
                    put("dutyStation", att.dutyStation)
                    put("isCustom", att.isCustom)
                })
            }

            val payload = JSONObject().apply {
                if (!dto.staffMemberId.isNullOrBlank()) put("staffMemberId", dto.staffMemberId)
                put("officerName", dto.officerName)
                put("officerRole", dto.officerRole)
                put("submitterRole", dto.officerRole)
                put("department", dto.department)
                put("dutyStation", dto.dutyStation)
                put("engagementType", dto.engagementType.name)
                if (!dto.customEngagementType.isNullOrBlank()) {
                    put("customEngagementType", dto.customEngagementType)
                }
                put("destination", dto.destination)
                put("hostOrganization", dto.hostOrganization)
                put("startDate", dto.startDate)
                put("endDate", dto.endDate)
                if (!dto.startTime.isNullOrBlank()) put("startTime", dto.startTime)
                if (!dto.endTime.isNullOrBlank()) put("endTime", dto.endTime)
                put("timeNotApplicable", dto.timeNotApplicable)
                put("purpose", dto.purpose)
                put("purposeList", purpArray)
                put("attendingWithOthers", dto.attendingWithOthers)
                put("attendingOfficers", attArray)
                put("actingOfficer", dto.actingOfficer)
                put("contactPhone", dto.contactPhone)
                if (dto.unitHeadSupervisorId != null) put("unitHeadSupervisorId", dto.unitHeadSupervisorId)
                if (dto.unitHeadName != null) put("unitHeadName", dto.unitHeadName)
                if (dto.unitHeadEmail != null) put("unitHeadEmail", dto.unitHeadEmail)
                if (dto.unitHeadPhone != null) put("unitHeadPhone", dto.unitHeadPhone)
                put("status", dto.status.name)
            }

            Log.d(TAG, "Submitting payload: ${payload.toString()}")
            val response = makeHttpRequest("out-of-office", "POST", payload.toString())
            val json = JSONObject(response)
            val created = dto.copy(
                id = json.optString("id", dto.id),
                referenceNumber = json.optString("referenceNumber", dto.referenceNumber)
            )
            Log.d(TAG, "Successfully created notification on API. Ref: ${created.referenceNumber}")
            Result.success(created)
        } catch (e: Exception) {
            Log.e(TAG, "createOutOfOfficeNotification error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun submitReportBackApi(notificationId: String, report: OutOfOfficeReportBack): Result<OutOfOfficeReportBack> = withContext(Dispatchers.IO) {
        try {
            val keyIssuesArray = JSONArray()
            report.keyIssuesList.forEach { keyIssuesArray.put(it) }

            val achievementsArray = JSONArray()
            report.achievementsList.forEach { achievementsArray.put(it) }

            val actionsArray = JSONArray()
            report.managementActions.forEach { act ->
                actionsArray.put(JSONObject().apply {
                    put("followUpAction", act.followUpAction)
                    put("responsibleOfficer", act.responsibleOfficer)
                    put("targetDate", act.targetDate)
                })
            }

            val attachmentsArray = JSONArray()
            report.attachments.forEach { att ->
                attachmentsArray.put(JSONObject().apply {
                    put("name", att.name)
                    put("mimeType", att.mimeType)
                    put("sizeBytes", att.sizeBytes)
                    put("kind", att.kind)
                    if (!att.dataUrl.isNullOrBlank()) {
                        put("dataUrl", att.dataUrl)
                    }
                })
            }

            val payload = JSONObject().apply {
                put("actualReturnDate", report.actualReturnDate)
                put("stakeholdersMet", report.stakeholdersMet)
                put("whatWasDone", report.whatWasDone)
                put("whatWasDiscussed", report.whatWasDiscussed)
                put("whatWasAchieved", report.whatWasAchieved)
                put("outstandingIssues", report.outstandingIssues)
                put("keyIssuesList", keyIssuesArray)
                put("achievementsList", achievementsArray)
                put("managementActions", actionsArray)
                put("attachments", attachmentsArray)
            }

            Log.d(TAG, "Submitting Report-Back payload (PUT) to notification $notificationId: ${payload.toString()}")
            val response = try {
                makeHttpRequest("out-of-office/$notificationId/report-back", "PUT", payload.toString())
            } catch (_: Exception) {
                makeHttpRequest("out-of-office/$notificationId/report-back", "POST", payload.toString())
            }

            Log.d(TAG, "submitReportBack response: $response")
            Result.success(report)
        } catch (e: Exception) {
            Log.e(TAG, "submitReportBackApi error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun submitUnitHeadDecisionApi(
        notificationId: String,
        decision: String,
        reviewedBy: String,
        comment: String = ""
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("decision", decision)
                put("reviewedBy", reviewedBy)
                put("comment", comment)
            }

            val endpoint = "out-of-office/$notificationId/unit-head-decision"
            Log.d(TAG, "Submitting Unit Head decision to $endpoint: ${payload.toString()}")

            val response = try {
                makeHttpRequest(endpoint, "POST", payload.toString())
            } catch (_: Exception) {
                try {
                    makeHttpRequest(endpoint, "PUT", payload.toString())
                } catch (_: Exception) {
                    makeHttpRequest(endpoint, "PATCH", payload.toString())
                }
            }

            Log.d(TAG, "submitUnitHeadDecision response: $response")
            Result.success(true)
        } catch (e: Exception) {
            Log.e(TAG, "submitUnitHeadDecisionApi error: ${e.message}")
            Result.failure(e)
        }
    }
}
