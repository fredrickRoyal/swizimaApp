package com.swizima.stafftracker.data

import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DutyTrackerRepository {

    val duties = mutableStateListOf<DutyActivity>(
        DutyActivity(
            id = "duty_101",
            date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()),
            officerName = "JOSEPH AGABA",
            officerDesignation = "Field Operations Supervisor",
            department = "Field Operations & Inspections",
            dutyStation = "Headquarters, Kampala",
            activityTitle = "Regional Vehicle Safety & Inspection Audit",
            assignmentCategory = "Field Audit",
            priority = PriorityLevel.HIGH,
            progressPercent = 75,
            status = DutyStatus.IN_PROGRESS,
            outcomes = "Completed safety checks for 15 operational fleet vehicles. Identified 2 units requiring brake servicing.",
            followUpAction = "Schedule preventive maintenance with Central Garage workshop.",
            followUpOwner = "Sarah Namubiru",
            followUpDueDate = "2025-03-08"
        ),
        DutyActivity(
            id = "duty_102",
            date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()),
            officerName = "JOSEPH AGABA",
            officerDesignation = "Field Operations Supervisor",
            department = "Field Operations & Inspections",
            dutyStation = "Headquarters, Kampala",
            activityTitle = "Lugogo Bypass Facility Access Verification",
            assignmentCategory = "Site Compliance",
            priority = PriorityLevel.MEDIUM,
            progressPercent = 100,
            status = DutyStatus.COMPLETED,
            outcomes = "Verified gate logs, security badge scanning, and visitor registration logs.",
            followUpAction = "Submit monthly access security report to commandant.",
            followUpOwner = "JOSEPH AGABA",
            followUpDueDate = "2025-03-02"
        ),
        DutyActivity(
            id = "duty_103",
            date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()),
            officerName = "JOSEPH AGABA",
            officerDesignation = "Field Operations Supervisor",
            department = "Field Operations & Inspections",
            dutyStation = "Headquarters, Kampala",
            activityTitle = "OBD-II Diagnostic Review on Patrol Units",
            assignmentCategory = "Technical Repair",
            priority = PriorityLevel.HIGH,
            progressPercent = 40,
            status = DutyStatus.BLOCKED,
            outcomes = "Engine diagnostic scan revealed sensor malfunction on Unit UBN778N.",
            followUpAction = "Procure replacement oxygen sensor from authorized distributor.",
            followUpOwner = "Logistics Unit",
            followUpDueDate = "2025-03-10"
        )
    )

    suspend fun updateDutyProgress(
        dutyId: String,
        newProgress: Int,
        newStatus: DutyStatus
    ): Boolean = withContext(Dispatchers.IO) {
        val index = duties.indexOfFirst { it.id == dutyId }
        if (index != -1) {
            val updated = duties[index].copy(
                progressPercent = newProgress.coerceIn(0, 100),
                status = if (newProgress == 100) DutyStatus.COMPLETED else newStatus
            )
            withContext(Dispatchers.Main) {
                duties[index] = updated
            }
            true
        } else false
    }

    suspend fun addDutyActivity(
        title: String,
        category: String,
        priority: PriorityLevel,
        progress: Int,
        status: DutyStatus,
        outcomes: String,
        followUpAction: String,
        followUpOwner: String,
        followUpDueDate: String,
        officerName: String = "JOSEPH AGABA",
        officerDesignation: String = "Field Operations Supervisor",
        department: String = "Field Operations & Inspections",
        dutyStation: String = "Headquarters, Kampala"
    ): Boolean = withContext(Dispatchers.IO) {
        val nowDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        val newDuty = DutyActivity(
            id = "duty_${System.currentTimeMillis()}",
            date = nowDate,
            officerName = officerName,
            officerDesignation = officerDesignation,
            department = department,
            dutyStation = dutyStation,
            activityTitle = title,
            assignmentCategory = category,
            priority = priority,
            progressPercent = progress,
            status = status,
            outcomes = outcomes,
            followUpAction = followUpAction,
            followUpOwner = followUpOwner,
            followUpDueDate = followUpDueDate
        )

        withContext(Dispatchers.Main) {
            duties.add(0, newDuty)
        }
        true
    }
}
