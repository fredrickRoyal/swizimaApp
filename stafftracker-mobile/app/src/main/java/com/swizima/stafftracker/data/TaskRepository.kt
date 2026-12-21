package com.swizima.stafftracker.data

import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StaffTask(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val assignedTo: String,
    val dueDate: String,
    val status: String // PENDING, IN_PROGRESS, COMPLETED
)

object TaskRepository {
    val tasks = mutableStateListOf<StaffTask>()

    suspend fun updateTaskStatus(taskId: String, newStatus: String): Boolean = withContext(Dispatchers.IO) {
        val index = tasks.indexOfFirst { it.id == taskId }
        if (index != -1) {
            val updated = tasks[index].copy(status = newStatus)
            withContext(Dispatchers.Main) {
                tasks[index] = updated
            }
            true
        } else false
    }
}
