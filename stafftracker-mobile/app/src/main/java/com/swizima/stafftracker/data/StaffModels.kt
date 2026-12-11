package com.swizima.stafftracker.data

enum class EngagementType(val label: String) {
    TRAVEL("Travel"),
    MEETING("External Meeting"),
    WORKSHOP("Workshop / Training"),
    FIELD_ASSIGNMENT("Field Assignment"),
    ENGAGEMENT("Engagement"),
    OTHER("Other (Specify)")
}

enum class OutOfOfficeStatus(val label: String) {
    PENDING_APPROVAL("Pending Approval"),
    APPROVED("Approved (Upcoming)"),
    ACTIVE_AWAY("Currently Away"),
    RETURNED("Returned"),
    CANCELLED("Cancelled")
}

enum class UnitHeadApprovalStatus(val label: String) {
    PENDING_UNIT_HEAD("Pending Unit Head"),
    ACCEPTED("Accepted by Unit Head"),
    REJECTED("Rejected by Unit Head"),
    NOT_REQUIRED("Not Required")
}

enum class DutyStatus(val label: String) {
    NOT_STARTED("Not Started"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed"),
    FOLLOW_UP_REQUIRED("Follow-Up Required"),
    BLOCKED("Blocked / Escalated")
}

enum class PriorityLevel(val label: String) {
    HIGH("High Urgency"),
    MEDIUM("Medium"),
    LOW("Low")
}

data class AttendingOfficer(
    val id: String = "att_${System.currentTimeMillis()}",
    val staffMemberId: String? = null,
    val name: String,
    val designation: String = "Officer",
    val department: String = "OPM Main",
    val dutyStation: String = "Headquarters",
    val isCustom: Boolean = true
)

data class ReportBackManagementAction(
    val id: String = "ma_${System.currentTimeMillis()}",
    val followUpAction: String,
    val responsibleOfficer: String,
    val targetDate: String
)

data class ReportBackAttachment(
    val id: String = "att_${System.currentTimeMillis()}",
    val name: String,
    val mimeType: String = "image/jpeg",
    val sizeBytes: Long = 0,
    val kind: String = "IMAGE",
    val dataUrl: String? = null
)

data class OutOfOfficeReportBack(
    val id: String = "rb_${System.currentTimeMillis()}",
    val notificationId: String,
    val actualReturnDate: String,
    val stakeholdersMet: String,
    val whatWasDone: String,
    val whatWasDiscussed: String,
    val whatWasAchieved: String,
    val outstandingIssues: String,
    val keyIssuesList: List<String> = emptyList(),
    val achievementsList: List<String> = emptyList(),
    val managementActions: List<ReportBackManagementAction> = emptyList(),
    val attachments: List<ReportBackAttachment> = emptyList(),
    val submittedAt: String
)

data class OutOfOfficeNotification(
    val id: String,
    val referenceNumber: String,
    val staffMemberId: String? = null,
    val officerName: String,
    val officerRole: String,
    val department: String,
    val dutyStation: String,
    val engagementType: EngagementType,
    val customEngagementType: String? = null,
    val destination: String,
    val hostOrganization: String,
    val startDate: String,
    val endDate: String,
    val startTime: String? = null,
    val endTime: String? = null,
    val timeNotApplicable: Boolean = false,
    val purpose: String,
    val purposeList: List<String> = emptyList(),
    val attendingWithOthers: Boolean = false,
    val attendingOfficers: List<AttendingOfficer> = emptyList(),
    val actingOfficer: String = "",
    val contactPhone: String = "",
    val status: OutOfOfficeStatus,
    val unitHeadSupervisorId: String? = null,
    val unitHeadName: String? = null,
    val unitHeadEmail: String? = null,
    val unitHeadPhone: String? = null,
    val unitHeadApprovalStatus: UnitHeadApprovalStatus = UnitHeadApprovalStatus.PENDING_UNIT_HEAD,
    val unitHeadComment: String? = null,
    val reportBack: OutOfOfficeReportBack? = null,
    val createdAt: String
)

data class DutyActivity(
    val id: String,
    val date: String,
    val officerName: String,
    val officerDesignation: String,
    val department: String,
    val dutyStation: String,
    val activityTitle: String,
    val assignmentCategory: String,
    val priority: PriorityLevel,
    val progressPercent: Int,
    val status: DutyStatus,
    val outcomes: String,
    val followUpAction: String,
    val followUpOwner: String,
    val followUpDueDate: String
)
