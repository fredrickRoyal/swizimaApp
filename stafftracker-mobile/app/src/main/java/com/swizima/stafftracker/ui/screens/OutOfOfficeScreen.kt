package com.swizima.stafftracker.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swizima.stafftracker.data.OutOfOfficeNotification
import com.swizima.stafftracker.data.OutOfOfficeRepository
import com.swizima.stafftracker.data.OutOfOfficeStatus
import com.swizima.stafftracker.data.StaffProfile
import com.swizima.stafftracker.data.UnitHeadApprovalStatus
import com.swizima.stafftracker.ui.theme.EmeraldGreen
import com.swizima.stafftracker.ui.theme.NavyPrimary
import com.swizima.stafftracker.ui.theme.NavyPrimaryContainer
import com.swizima.stafftracker.ui.theme.TextPrimaryNavy
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutOfOfficeScreen(
    profile: StaffProfile,
    defaultFilter: String = "ACTIVE_PENDING",
    onNavigateToCreate: () -> Unit,
    onNavigateToDetails: (String) -> Unit,
    onNavigateToReportBack: (String) -> Unit,
    onNavigateToViewReport: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val isSupervisor = profile.role.equals("DEPARTMENT_HEAD", ignoreCase = true) ||
            profile.role.equals("UNIT_HEAD", ignoreCase = true) ||
            profile.role.equals("OVERALL_HEAD", ignoreCase = true) ||
            profile.role.equals("SUPER_ADMIN", ignoreCase = true)

    var isRefreshing by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf(defaultFilter) }
    var expandedFilterDropdown by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var pendingDecisionTarget by remember { mutableStateOf<Pair<OutOfOfficeNotification, String>?>(null) }

    fun refreshData() {
        scope.launch {
            isRefreshing = true
            OutOfOfficeRepository.refreshFromApi(
                role = if (profile.role.contains("ADMIN", ignoreCase = true)) "SUPER_ADMIN" else profile.role,
                staffMemberId = profile.staffId,
                officerName = profile.fullName,
                callerEmail = profile.email ?: "",
                callerPhone = profile.phone
            )
            refreshTrigger++
            isRefreshing = false
            Toast.makeText(ctx, "Refreshed out-of-office data", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(profile) {
        isRefreshing = true
        OutOfOfficeRepository.refreshFromApi(
            role = if (profile.role.contains("ADMIN", ignoreCase = true)) "SUPER_ADMIN" else profile.role,
            staffMemberId = profile.staffId,
            officerName = profile.fullName,
            callerEmail = profile.email ?: "",
            callerPhone = profile.phone
        )
        refreshTrigger++
        isRefreshing = false
    }

    val filteredNotifications = remember(selectedFilter, searchQuery, refreshTrigger, OutOfOfficeRepository.notifications.size) {
        val baseList = if (selectedFilter == "MY_REQUESTS") {
            OutOfOfficeRepository.notifications
        } else {
            OutOfOfficeRepository.notifications.filter { 
                it.staffMemberId == profile.staffId || it.officerName.equals(profile.fullName, ignoreCase = true) 
            }
        }
        
        val statusFiltered = when (selectedFilter) {
            "MY_REQUESTS" -> baseList.filter {
                (it.unitHeadSupervisorId == profile.staffId ||
                        it.unitHeadName.equals(profile.fullName, ignoreCase = true) ||
                        it.status == OutOfOfficeStatus.PENDING_APPROVAL ||
                        it.unitHeadApprovalStatus == UnitHeadApprovalStatus.PENDING_UNIT_HEAD) &&
                        (it.unitHeadApprovalStatus == UnitHeadApprovalStatus.PENDING_UNIT_HEAD || it.status == OutOfOfficeStatus.PENDING_APPROVAL)
            }
            "ACTIVE_PENDING" -> baseList.filter {
                it.status == OutOfOfficeStatus.PENDING_APPROVAL ||
                        it.unitHeadApprovalStatus == UnitHeadApprovalStatus.PENDING_UNIT_HEAD ||
                        it.status == OutOfOfficeStatus.ACTIVE_AWAY ||
                        it.status == OutOfOfficeStatus.APPROVED
            }
            "AWAY" -> baseList.filter { it.status == OutOfOfficeStatus.ACTIVE_AWAY }
            "PENDING" -> baseList.filter {
                it.status == OutOfOfficeStatus.PENDING_APPROVAL || it.unitHeadApprovalStatus == UnitHeadApprovalStatus.PENDING_UNIT_HEAD
            }
            "RETURNED" -> baseList.filter { it.status == OutOfOfficeStatus.RETURNED || it.reportBack != null }
            else -> baseList
        }

        if (searchQuery.isBlank()) {
            statusFiltered
        } else {
            val q = searchQuery.trim().lowercase()
            statusFiltered.filter { item ->
                item.destination.lowercase().contains(q) ||
                        item.referenceNumber.lowercase().contains(q) ||
                        item.hostOrganization.lowercase().contains(q) ||
                        item.purpose.lowercase().contains(q) ||
                        item.officerName.lowercase().contains(q)
            }
        }
    }

    // Confirmation Alert Dialog for Supervisor Decision
    pendingDecisionTarget?.let { (notif, decision) ->
        AlertDialog(
            onDismissRequest = { pendingDecisionTarget = null },
            title = { Text("Confirm Approval Decision", fontWeight = FontWeight.Bold, color = TextPrimaryNavy) },
            text = {
                Text(
                    text = if (decision == "ACCEPTED") {
                        "Are you sure you want to accept this out-of-office notification for ${notif.officerName}?"
                    } else {
                        "Are you sure you want to reject this out-of-office notification for ${notif.officerName}?"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetNotif = notif
                        val targetDecision = decision
                        pendingDecisionTarget = null
                        scope.launch {
                            val commentText = if (targetDecision == "ACCEPTED") "Accepted by Unit Head" else "Rejected by Unit Head"
                            val res = OutOfOfficeRepository.reviewByUnitHead(targetNotif.id, targetDecision, profile.fullName, commentText)
                            res.onSuccess {
                                Toast.makeText(ctx, if (targetDecision == "ACCEPTED") "✅ Request Accepted" else "❌ Request Rejected", Toast.LENGTH_SHORT).show()
                                refreshData()
                            }.onFailure { err ->
                                val rawMsg = err.message ?: "Decision updated"
                                if (rawMsg.contains("not found", ignoreCase = true) || rawMsg.contains("404")) {
                                    Toast.makeText(ctx, if (targetDecision == "ACCEPTED") "✅ Request Accepted" else "❌ Request Rejected", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(ctx, "Notice: $rawMsg", Toast.LENGTH_SHORT).show()
                                }
                                refreshData()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (decision == "ACCEPTED") EmeraldGreen else Color(0xFFDC2626)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (decision == "ACCEPTED") "Yes, Accept" else "Yes, Reject", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDecisionTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            if (selectedFilter != "MY_REQUESTS") {
                FloatingActionButton(
                    onClick = onNavigateToCreate,
                    containerColor = NavyPrimary,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Record Out-of-Office")
                }
            }
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { refreshData() },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedFilter == "MY_REQUESTS") "Out of office notifications" else "My Notifications",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimaryNavy
                    )

                    IconButton(onClick = { refreshData() }) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = NavyPrimary)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Data", tint = NavyPrimary)
                        }
                    }
                }

                // Compact Search Bar & Filter Dropdown Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = NavyPrimary, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(20.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = Color.White,
                            focusedContainerColor = Color.White,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedBorderColor = NavyPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )

                    ExposedDropdownMenuBox(
                        expanded = expandedFilterDropdown,
                        onExpandedChange = { expandedFilterDropdown = !expandedFilterDropdown }
                    ) {
                        val selectedLabel = when (selectedFilter) {
                            "MY_REQUESTS" -> "Out of Office Notifications"
                            "ACTIVE_PENDING" -> "Active & Pending"
                            "AWAY" -> "Currently Away"
                            "PENDING" -> "Pending Approval"
                            "RETURNED" -> "Returned"
                            else -> "All Notifications"
                        }

                        OutlinedTextField(
                            value = selectedLabel,
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedFilterDropdown) },
                            leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = "Filter", tint = NavyPrimary, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = Color.White,
                                focusedContainerColor = Color.White,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedBorderColor = NavyPrimary
                            ),
                            modifier = Modifier
                                .width(165.dp)
                                .height(48.dp)
                                .menuAnchor()
                        )

                        ExposedDropdownMenu(
                            expanded = expandedFilterDropdown,
                            onDismissRequest = { expandedFilterDropdown = false }
                        ) {
                            val filterOptions = mutableListOf<Pair<String, String>>()
                            if (isSupervisor) {
                                filterOptions.add("MY_REQUESTS" to "Out of Office Notifications")
                            }
                            filterOptions.addAll(
                                listOf(
                                    "ACTIVE_PENDING" to "Active & Pending Requests",
                                    "AWAY" to "Currently Away",
                                    "PENDING" to "Pending Approval",
                                    "RETURNED" to "Returned & Reported",
                                    "ALL" to "All Notifications"
                                )
                            )
                            filterOptions.forEach { (key, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, fontWeight = if (selectedFilter == key) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp) },
                                    onClick = {
                                        selectedFilter = key
                                        expandedFilterDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Notifications List (Simplified WhatsApp / Gmail Feed Style)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isRefreshing && filteredNotifications.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = NavyPrimary)
                        }
                    } else if (filteredNotifications.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (searchQuery.isNotBlank()) "No records match '$searchQuery'." else "No out-of-office notifications found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    filteredNotifications.forEach { notification ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToDetails(notification.id) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Header Row: Avatar + Staff Name + Status Badge
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val initials = notification.officerName
                                        .trim()
                                        .split("\\s+".toRegex())
                                        .take(2)
                                        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                                        .joinToString("")
                                        .ifBlank { "O" }

                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(NavyPrimaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = initials,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            fontSize = 15.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = notification.officerName.ifBlank { "Staff Officer" },
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = TextPrimaryNavy
                                        )

                                        val (statusBg, statusColor) = when (notification.status) {
                                            OutOfOfficeStatus.ACTIVE_AWAY -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
                                            OutOfOfficeStatus.PENDING_APPROVAL -> Color(0xFFFFF3E0) to Color(0xFFE65100)
                                            OutOfOfficeStatus.APPROVED -> Color(0xFFE8F5E9) to Color(0xFF2E7D32)
                                            OutOfOfficeStatus.RETURNED -> Color(0xFFF3E5F5) to Color(0xFF7B1FA2)
                                            else -> Color.LightGray to Color.DarkGray
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = statusBg
                                        ) {
                                            Text(
                                                text = notification.status.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = statusColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                // Purpose
                                Text(
                                    text = "Purpose: ${notification.purpose}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimaryNavy,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                // Period (Date Range)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.DateRange, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    
                                    val timeStr = if (!notification.startTime.isNullOrBlank() && !notification.endTime.isNullOrBlank()) {
                                        " (${notification.startTime.take(5)} - ${notification.endTime.take(5)})"
                                    } else ""
                                    
                                    Text(
                                        text = "Period: ${notification.startDate} to ${notification.endDate}$timeStr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Action Buttons (Accept / Reject for Supervisor)
                                if (isSupervisor && notification.unitHeadApprovalStatus == UnitHeadApprovalStatus.PENDING_UNIT_HEAD) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = { pendingDecisionTarget = notification to "ACCEPTED" },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Accept", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }

                                        Button(
                                            onClick = { pendingDecisionTarget = notification to "REJECTED" },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Reject", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                    }
                                } else if (notification.reportBack != null || notification.status == OutOfOfficeStatus.RETURNED) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onNavigateToViewReport(notification.id) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A))
                                        ) {
                                            Icon(Icons.Default.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("View Report Back", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (notification.staffMemberId == profile.staffId || notification.officerName.equals(profile.fullName, ignoreCase = true)) {
                                            Button(
                                                onClick = { onNavigateToReportBack(notification.id) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen)
                                            ) {
                                                Icon(Icons.Default.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Submit Report", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                        }

                                        Button(
                                            onClick = { onNavigateToDetails(notification.id) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                        ) {
                                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("View Details", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
