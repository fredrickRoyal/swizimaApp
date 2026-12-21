package com.swizima.stafftracker.data

import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DutyTrackerRepository {

    val duties = mutableStateListOf<DutyActivity>()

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
        officerName: String = "",
        officerDesignation: String = "",
        department: String = "",
        dutyStation: String = ""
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
