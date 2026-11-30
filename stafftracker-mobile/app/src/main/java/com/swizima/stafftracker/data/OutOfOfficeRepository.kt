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
        role: String = "STAFF_OFFICER",
        staffMemberId: String = "9146152c-3396-4869-b978-8aa55f42999a",
        officerName: String = "Tamale Mark",
        callerEmail: String = "marktamale99@gmail.com",
        callerPhone: String = "+256775289002"
    ): Boolean = withContext(Dispatchers.IO) {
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
        officerName: String = "Tamale Mark",
        officerRole: String = "Principal Officer",
        department: String = "Department of Refugees",
        dutyStation: String = "DOR-Kampala"
    ): Result<OutOfOfficeNotification> = withContext(Dispatchers.IO) {
        val nowStr = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.getDefault()).format(Date())
        val refNum = "OOO-${SimpleDateFormat("yyyy", Locale.getDefault()).format(Date())}-${(1000..9999).random()}"

        val newRecord = OutOfOfficeNotification(
            id = "ooo_${System.currentTimeMillis()}",
            referenceNumber = refNum,
            staffMemberId = staffMemberId ?: "9146152c-3396-4869-b978-8aa55f42999a",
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
            purpose = purpose,
            purposeList = purposeList.ifEmpty { listOf(purpose) },
            attendingWithOthers = attendingWithOthers,
            attendingOfficers = attendingOfficers,
            actingOfficer = actingOfficer,
            contactPhone = contactPhone,
            status = OutOfOfficeStatus.PENDING_APPROVAL,
            unitHeadSupervisorId = unitHeadSupervisorId ?: "658e7fa3-498b-4557-bae0-a5c95bf549b0",
            unitHeadName = unitHeadName ?: "Balyeku Nelson",
            unitHeadEmail = unitHeadEmail ?: "nbalyeku@gmail.com",
            unitHeadPhone = unitHeadPhone ?: "+256755148844",
            unitHeadApprovalStatus = UnitHeadApprovalStatus.PENDING_UNIT_HEAD,
            unitHeadComment = null,
            reportBack = null,
            createdAt = nowStr
        )

        // API creation
        val apiResult = ApiClient.createOutOfOfficeNotification(newRecord)
        val finalRecord = apiResult.getOrDefault(newRecord)

        withContext(Dispatchers.Main) {
            notifications.add(0, finalRecord)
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
        val apiResult = ApiClient.submitUnitHeadDecisionApi(notificationId, decision, reviewedBy, comment)

        val index = notifications.indexOfFirst { it.id == notificationId }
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
