package com.swizima.stafftracker.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swizima.stafftracker.data.DutyActivity
import com.swizima.stafftracker.data.DutyStatus
import com.swizima.stafftracker.data.DutyTrackerRepository
import com.swizima.stafftracker.data.PriorityLevel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DutyTrackerScreen(
    showCreateDialogInitially: Boolean = false,
    onDialogHandled: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFilter by remember { mutableStateOf("ALL") }
    var showCreateDialog by remember { mutableStateOf(showCreateDialogInitially) }

    val filteredList = remember(selectedFilter, DutyTrackerRepository.duties.size) {
        when (selectedFilter) {
            "IN_PROGRESS" -> DutyTrackerRepository.duties.filter { it.status == DutyStatus.IN_PROGRESS }
            "COMPLETED" -> DutyTrackerRepository.duties.filter { it.status == DutyStatus.COMPLETED }
            "BLOCKED" -> DutyTrackerRepository.duties.filter { it.status == DutyStatus.BLOCKED }
            "FOLLOW_UP" -> DutyTrackerRepository.duties.filter { it.status == DutyStatus.FOLLOW_UP_REQUIRED }
            else -> DutyTrackerRepository.duties
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = Color(0xFF2E7D32),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = "Log Duty Activity")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Duty Tracker",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Daily activity progress & follow-up management",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Log Duty", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            // Filter Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val filters = listOf(
                    "ALL" to "All Activities",
                    "IN_PROGRESS" to "In Progress",
                    "COMPLETED" to "Completed",
                    "BLOCKED" to "Blocked / Escalated",
                    "FOLLOW_UP" to "Follow-Up Required"
                )
                items(filters) { (key, label) ->
                    FilterChip(
                        selected = selectedFilter == key,
                        onClick = { selectedFilter = key },
                        label = { Text(label, fontWeight = if (selectedFilter == key) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }

            // Duties List
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (filteredList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No duty activities match this filter.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                filteredList.forEach { duty ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val (priorityBg, priorityColor) = when (duty.priority) {
                                    PriorityLevel.HIGH -> Color(0xFFFFEBEE) to Color(0xFFC62828)
                                    PriorityLevel.MEDIUM -> Color(0xFFFFF3E0) to Color(0xFFE65100)
                                    PriorityLevel.LOW -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
                                }

                                Surface(shape = RoundedCornerShape(8.dp), color = priorityBg) {
                                    Text(
                                        text = duty.priority.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = priorityColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }

                                val (statusBg, statusColor) = when (duty.status) {
                                    DutyStatus.COMPLETED -> Color(0xFFE8F5E9) to Color(0xFF2E7D32)
                                    DutyStatus.IN_PROGRESS -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
                                    DutyStatus.BLOCKED -> Color(0xFFFFEBEE) to Color(0xFFC62828)
                                    DutyStatus.FOLLOW_UP_REQUIRED -> Color(0xFFFFF3E0) to Color(0xFFE65100)
                                    DutyStatus.NOT_STARTED -> Color.LightGray to Color.DarkGray
                                }

                                Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                                    Text(
                                        text = duty.status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(duty.activityTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Category: ${duty.assignmentCategory} · Date: ${duty.date}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            // Progress Bar & Quick Adjust
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Completion Progress", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text("${duty.progressPercent}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }

                            LinearProgressIndicator(
                                progress = { duty.progressPercent / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = if (duty.progressPercent == 100) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
                            )

                            // Outcomes & Follow up
                            Text("Outcomes: ${duty.outcomes}", style = MaterialTheme.typography.bodySmall)

                            if (duty.followUpAction.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Follow-Up: ${duty.followUpAction}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        Text("Assigned Owner: ${duty.followUpOwner} | Target: ${duty.followUpDueDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }

                            // Update Progress Controls
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val nextProg = (duty.progressPercent - 25).coerceAtLeast(0)
                                        scope.launch {
                                            DutyTrackerRepository.updateDutyProgress(duty.id, nextProg, duty.status)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("-25%", fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = {
                                        val nextProg = (duty.progressPercent + 25).coerceAtMost(100)
                                        scope.launch {
                                            DutyTrackerRepository.updateDutyProgress(duty.id, nextProg, duty.status)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("+25%", fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = {
                                        scope.launch {
                                            DutyTrackerRepository.updateDutyProgress(duty.id, 100, DutyStatus.COMPLETED)
                                            Toast.makeText(ctx, "Duty Marked Completed!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                                ) {
                                    Text("Complete", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Duty Activity Dialog
    if (showCreateDialog) {
        CreateDutyDialog(
            onDismiss = {
                showCreateDialog = false
                onDialogHandled()
            },
            onSubmit = { title, cat, priority, prog, status, outcomes, follow, owner, due ->
                scope.launch {
                    DutyTrackerRepository.addDutyActivity(title, cat, priority, prog, status, outcomes, follow, owner, due)
                    Toast.makeText(ctx, "Duty Activity Logged!", Toast.LENGTH_SHORT).show()
                    showCreateDialog = false
                    onDialogHandled()
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateDutyDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, PriorityLevel, Int, DutyStatus, String, String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Field Inspection") }
    var priority by remember { mutableStateOf(PriorityLevel.MEDIUM) }
    var expandedPriorityDropdown by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(50) }
    var status by remember { mutableStateOf(DutyStatus.IN_PROGRESS) }
    var expandedStatusDropdown by remember { mutableStateOf(false) }
    var outcomes by remember { mutableStateOf("") }
    var followUpAction by remember { mutableStateOf("") }
    var followUpOwner by remember { mutableStateOf("JOSEPH AGABA") }
    var followUpDueDate by remember { mutableStateOf("2025-03-12") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log New Duty Activity", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Activity Title / Description") },
                    placeholder = { Text("e.g. Conduct Regional Facility Inspection") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Assignment Category") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenuBox(
                    expanded = expandedPriorityDropdown,
                    onExpandedChange = { expandedPriorityDropdown = !expandedPriorityDropdown }
                ) {
                    OutlinedTextField(
                        value = priority.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Priority Urgency") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedPriorityDropdown) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = expandedPriorityDropdown,
                        onDismissRequest = { expandedPriorityDropdown = false }
                    ) {
                        PriorityLevel.values().forEach { prio ->
                            DropdownMenuItem(
                                text = { Text(prio.label) },
                                onClick = {
                                    priority = prio
                                    expandedPriorityDropdown = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = expandedStatusDropdown,
                    onExpandedChange = { expandedStatusDropdown = !expandedStatusDropdown }
                ) {
                    OutlinedTextField(
                        value = status.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Current Status") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedStatusDropdown) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = expandedStatusDropdown,
                        onDismissRequest = { expandedStatusDropdown = false }
                    ) {
                        DutyStatus.values().forEach { stat ->
                            DropdownMenuItem(
                                text = { Text(stat.label) },
                                onClick = {
                                    status = stat
                                    expandedStatusDropdown = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = outcomes,
                    onValueChange = { outcomes = it },
                    label = { Text("Outcomes / Findings Achieved") },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = followUpAction,
                    onValueChange = { followUpAction = it },
                    label = { Text("Follow-Up Action (If required)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = followUpOwner,
                        onValueChange = { followUpOwner = it },
                        label = { Text("Follow-Up Owner") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = followUpDueDate,
                        onValueChange = { followUpDueDate = it },
                        label = { Text("Due Date") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSubmit(title, category, priority, progress, status, outcomes.ifBlank { "Ongoing activity." }, followUpAction, followUpOwner, followUpDueDate)
                    }
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Log Activity")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
