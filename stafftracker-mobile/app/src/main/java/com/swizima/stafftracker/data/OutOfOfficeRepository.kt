package com.swizima.stafftracker.data

import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object OutOfOfficeRepository {

    private const val TAG = "OutOfOfficeRepository"

    val notifications = mutableStateListOf<OutOfOfficeNotification>()

    suspend fun refreshFromApi(
        role: String = "",
        staffMemberId: String = "",
        officerName: String = "",
        callerEmail: String = "",
        callerPhone: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        if (staffMemberId.isBlank() && officerName.isBlank() && callerEmail.isBlank() && callerPhone.isBlank()) {
            withContext(Dispatchers.Main) {
                notifications.clear()
            }
            return@withContext false
        }
        val result = ApiClient.fetchOutOfOfficeNotifications(
            role = role,
            staffMemberId = staffMemberId,
            officerName = officerName,
            callerEmail = callerEmail,
            callerPhone = callerPhone
        )
        result.onSuccess { remoteList ->
            withContext(Dispatchers.Main) {
                notifications.clear()
                notifications.addAll(remoteList)
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to load notifications from API: ${err.message}")
        }
        result.isSuccess
    }

    suspend fun addNotification(
        staffMemberId: String? = null,
        engagementType: EngagementType,
        customEngagementType: String? = null,
        destination: String,
        hostOrganization: String,
        startDate: String,
        endDate: String,
        startTime: String? = null,
        endTime: String? = null,
        timeNotApplicable: Boolean = false,
        purpose: String,
        purposeList: List<String> = emptyList(),
        attendingWithOthers: Boolean = false,
        attendingOfficers: List<AttendingOfficer> = emptyList(),
        actingOfficer: String = "",
        contactPhone: String = "",
        unitHeadSupervisorId: String? = null,
        unitHeadName: String? = null,
        unitHeadEmail: String? = null,
        unitHeadPhone: String? = null,
        officerName: String = "",
        officerRole: String = "Officer",
        department: String = "",
        dutyStation: String = ""
    ): Result<OutOfOfficeNotification> = withContext(Dispatchers.IO) {
        val nowStr = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault()).format(Date())
        val refNum = "OOO-${SimpleDateFormat("yyyy", Locale.getDefault()).format(Date())}-${(1000..9999).random()}"

        val isHead = officerRole.equals("DEPARTMENT_HEAD", ignoreCase = true) ||
                officerRole.equals("UNIT_HEAD", ignoreCase = true) ||
                officerRole.equals("OVERALL_HEAD", ignoreCase = true) ||
                officerRole.equals("DEPARTMENT_UNIT_HEAD", ignoreCase = true)

        val initialStatus = if (isHead) OutOfOfficeStatus.ACTIVE_AWAY else OutOfOfficeStatus.PENDING_APPROVAL
        val initialApproval = if (isHead) UnitHeadApprovalStatus.NOT_REQUIRED else UnitHeadApprovalStatus.PENDING_UNIT_HEAD

        val newRecord = OutOfOfficeNotification(
            id = "ooo_${System.currentTimeMillis()}",
            referenceNumber = refNum,
            staffMemberId = staffMemberId,
            officerName = officerName,
            officerRole = officerRole,
            department = department,
            dutyStation = dutyStation,
            engagementType = engagementType,
            customEngagementType = customEngagementType,
            destination = destination,
            hostOrganization = hostOrganization,
            startDate = startDate,
            endDate = endDate,
            startTime = startTime,
            endTime = endTime,
            timeNotApplicable = timeNotApplicable,
            purpose = purpose,
            purposeList = purposeList.ifEmpty { listOf(purpose) },
            attendingWithOthers = attendingWithOthers,
            attendingOfficers = attendingOfficers,
            actingOfficer = actingOfficer,
            contactPhone = contactPhone,
            status = initialStatus,
            unitHeadSupervisorId = if (isHead) null else unitHeadSupervisorId,
            unitHeadName = if (isHead) null else (unitHeadName ?: ""),
            unitHeadEmail = if (isHead) null else unitHeadEmail,
            unitHeadPhone = if (isHead) null else unitHeadPhone,
            unitHeadApprovalStatus = initialApproval,
            unitHeadComment = null,
            reportBack = null,
            createdAt = nowStr
        )

        // API creation
        val apiResult = ApiClient.createOutOfOfficeNotification(newRecord)
        apiResult.onSuccess { finalRecord ->
            withContext(Dispatchers.Main) {
                notifications.add(0, finalRecord)
            }
        }

        apiResult
    }

    suspend fun submitReportBack(
        notificationId: String,
        actualReturnDate: String,
        stakeholdersMet: String,
        whatWasDone: String,
        whatWasDiscussed: String,
        whatWasAchieved: String,
        outstandingIssues: String,
        keyIssuesList: List<String> = emptyList(),
        achievementsList: List<String> = emptyList(),
        actions: List<ReportBackManagementAction> = emptyList(),
        attachments: List<ReportBackAttachment> = emptyList()
    ): Result<OutOfOfficeReportBack> = withContext(Dispatchers.IO) {
        val nowStr = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault()).format(Date())
        val index = notifications.indexOfFirst { it.id == notificationId }

        val report = OutOfOfficeReportBack(
            id = "rb_${System.currentTimeMillis()}",
            notificationId = notificationId,
            actualReturnDate = actualReturnDate,
            stakeholdersMet = stakeholdersMet,
            whatWasDone = whatWasDone,
            whatWasDiscussed = whatWasDiscussed,
            whatWasAchieved = whatWasAchieved,
            outstandingIssues = outstandingIssues,
            keyIssuesList = keyIssuesList,
            achievementsList = achievementsList,
            managementActions = actions,
            attachments = attachments,
            submittedAt = nowStr
        )

        val apiResult = ApiClient.submitReportBackApi(notificationId, report)

        if (index != -1) {
            val updatedNotification = notifications[index].copy(
                status = OutOfOfficeStatus.RETURNED,
                reportBack = report
            )

            withContext(Dispatchers.Main) {
                notifications[index] = updatedNotification
            }
        }

        apiResult
    }

    suspend fun reviewByUnitHead(
        notificationId: String,
        decision: String,
        reviewedBy: String,
        comment: String = ""
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val index = notifications.indexOfFirst { it.id == notificationId }
        if (index != -1) {
            val notif = notifications[index]
            if (notif.officerName.equals(reviewedBy, ignoreCase = true) || notif.staffMemberId == reviewedBy) {
                return@withContext Result.failure(Exception("You cannot accept or reject your own out-of-office notification."))
            }
        }

        val apiResult = ApiClient.submitUnitHeadDecisionApi(notificationId, decision, reviewedBy, comment)

        if (index != -1) {
            val updatedStatus = if (decision == "ACCEPTED") UnitHeadApprovalStatus.ACCEPTED else UnitHeadApprovalStatus.REJECTED
            val updatedNotif = notifications[index].copy(
                unitHeadApprovalStatus = updatedStatus,
                unitHeadComment = comment.ifBlank { null }
            )
            withContext(Dispatchers.Main) {
                notifications[index] = updatedNotif
            }
        }

        apiResult
    }
}
