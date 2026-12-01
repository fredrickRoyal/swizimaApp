package com.swizima.stafftracker.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swizima.stafftracker.data.ApiClient
import com.swizima.stafftracker.data.OutOfOfficeRepository
import com.swizima.stafftracker.data.OutOfOfficeStatus
import com.swizima.stafftracker.data.ReportBackAttachment
import com.swizima.stafftracker.ui.theme.NavyPrimary
import com.swizima.stafftracker.ui.theme.NavyPrimaryContainer
import com.swizima.stafftracker.ui.theme.TextPrimaryNavy
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewReportScreen(
    notificationId: String,
    onNavigateBack: () -> Unit
) {
    val ctx = LocalContext.current
    var notificationDetails by remember {
        mutableStateOf(OutOfOfficeRepository.notifications.find { it.id == notificationId })
    }
    var isLoading by remember { mutableStateOf(notificationDetails?.reportBack == null) }
    var selectedAttachmentForPreview by remember { mutableStateOf<ReportBackAttachment?>(null) }

    LaunchedEffect(notificationId) {
        isLoading = true
        ApiClient.fetchNotificationById(notificationId).onSuccess { remoteItem ->
            notificationDetails = remoteItem
            isLoading = false
        }.onFailure {
            isLoading = false
        }
    }

    fun decodeBase64Image(dataUrl: String?): Bitmap? {
        if (dataUrl.isNullOrBlank()) return null
        return try {
            val base64Str = dataUrl.substringAfter("base64,", "")
            if (base64Str.isNotBlank()) {
                val bytes = Base64.decode(base64Str, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else null
        } catch (_: Exception) {
            null
        }
    }

    fun downloadAttachmentFile(context: Context, attachment: ReportBackAttachment) {
        try {
            if (!attachment.dataUrl.isNullOrBlank()) {
                val base64Str = attachment.dataUrl.substringAfter("base64,", "")
                if (base64Str.isNotBlank()) {
                    val bytes = Base64.decode(base64Str, Base64.NO_WRAP)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, attachment.name)
                            put(MediaStore.MediaColumns.MIME_TYPE, attachment.mimeType)
                            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        }
                        val resolver = context.contentResolver
                        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        if (uri != null) {
                            resolver.openOutputStream(uri)?.use { out ->
                                out.write(bytes)
                                out.flush()
                            }
                            Toast.makeText(context, "✅ Downloaded: ${attachment.name}", Toast.LENGTH_LONG).show()

                            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, attachment.mimeType)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            try {
                                context.startActivity(openIntent)
                            } catch (_: Exception) {}
                            return
                        }
                    } else {
                        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        val file = File(downloadsDir, attachment.name)
                        file.outputStream().use { out ->
                            out.write(bytes)
                            out.flush()
                        }
                        Toast.makeText(context, "✅ Downloaded: ${attachment.name}", Toast.LENGTH_LONG).show()
                        return
                    }
                }
            }
            Toast.makeText(context, "Downloading ${attachment.name}...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val notification = notificationDetails
    val report = notification?.reportBack

    // Attachment Image Preview Dialog
    selectedAttachmentForPreview?.let { att ->
        val bitmap = decodeBase64Image(att.dataUrl)
        AlertDialog(
            onDismissRequest = { selectedAttachmentForPreview = null },
            title = { Text(att.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimaryNavy) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = att.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.AttachFile, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(att.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                Text("${if (att.sizeBytes > 0) att.sizeBytes / 1024 else 0} KB · ${att.mimeType}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedAttachmentForPreview = null }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Report Back", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                        Text(notification?.let { "Ref: ${it.referenceNumber} · ${it.destination}" } ?: "", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NavyPrimary)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (isLoading && notification == null) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = NavyPrimary)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Fetching notification & report details...", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (notification == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("No notification record found.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = onNavigateBack) {
                        Text("Back to Out-of-Office List")
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // SECTION A: NOTIFICATION DETAILS
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = NavyPrimary
                            ) {
                                Text("Section A: Notification Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(shape = RoundedCornerShape(8.dp), color = NavyPrimaryContainer) {
                                    Text(notification.engagementType.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }

                                val (statusBg, statusColor) = when (notification.status) {
                                    OutOfOfficeStatus.ACTIVE_AWAY -> Color(0xFFE3F2FD) to Color(0xFF1565C0)
                                    OutOfOfficeStatus.PENDING_APPROVAL -> Color(0xFFFFF3E0) to Color(0xFFE65100)
                                    OutOfOfficeStatus.APPROVED -> Color(0xFFE8F5E9) to Color(0xFF2E7D32)
                                    OutOfOfficeStatus.RETURNED -> Color(0xFFF3E5F5) to Color(0xFF7B1FA2)
                                    else -> Color.LightGray to Color.DarkGray
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                                    Text(notification.status.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = statusColor, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }

                            Text(notification.destination, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
                            Text("Host Organization: ${notification.hostOrganization}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DateRange, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Dates: ${notification.startDate} to ${notification.endDate}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Officer Name: ${notification.officerName}", style = MaterialTheme.typography.bodyMedium)
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Business, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Department: ${notification.department} · Duty Station: ${notification.dutyStation}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            Text("Purpose: ${notification.purpose}", style = MaterialTheme.typography.bodyMedium)

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.SupervisorAccount, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Supervisor: ${notification.unitHeadName ?: "Unit Head"} (${notification.unitHeadApprovalStatus.label})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }

                            Text("Ref: ${notification.referenceNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // SECTION B: REPORT BACK & MANAGEMENT ACTIONS
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFFF3E0)
                            ) {
                                Text("Section B: Activity Report & Management Actions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFFE65100), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }

                            if (report == null) {
                                Text("No report back submitted yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text("Actual Return Date: ${report.actualReturnDate}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = TextPrimaryNavy)
                                Text("Stakeholders / Participants Met: ${report.stakeholdersMet.ifBlank { "N/A" }}", style = MaterialTheme.typography.bodyMedium)

                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Key Issues Raised & Matters Discussed:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = TextPrimaryNavy)
                                if (report.keyIssuesList.isNotEmpty()) {
                                    report.keyIssuesList.forEachIndexed { idx, issue ->
                                        Row(verticalAlignment = Alignment.Top) {
                                            Text("${idx + 1}. ", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            Text(issue, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                } else {
                                    Text(report.whatWasDiscussed.ifBlank { "N/A" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Text("What Was Achieved (Deliverables):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = TextPrimaryNavy)
                                if (report.achievementsList.isNotEmpty()) {
                                    report.achievementsList.forEach { deliv ->
                                        Row(verticalAlignment = Alignment.Top) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(deliv, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = TextPrimaryNavy)
                                        }
                                    }
                                } else {
                                    Text(report.whatWasAchieved.ifBlank { "N/A" }, style = MaterialTheme.typography.bodyMedium, color = TextPrimaryNavy)
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Management Follow-Up Actions (${report.managementActions.size}):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = TextPrimaryNavy)
                                if (report.managementActions.isEmpty()) {
                                    Text("No follow-up management actions required.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    report.managementActions.forEachIndexed { idx, act ->
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text("${idx + 1}. ${act.followUpAction}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                Text("Responsible: ${act.responsibleOfficer} | Target Date: ${act.targetDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }

                                // Attachments Section with Download and Preview Options
                                if (report.attachments.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Field Photos & Attached Reports (${report.attachments.size}):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = TextPrimaryNavy)
                                    report.attachments.forEach { att ->
                                        val isImage = att.kind == "IMAGE" || att.mimeType.startsWith("image/")

                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    if (isImage) {
                                                        selectedAttachmentForPreview = att
                                                    } else {
                                                        downloadAttachmentFile(ctx, att)
                                                    }
                                                },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = if (isImage) Icons.Default.Image else Icons.Default.InsertDriveFile,
                                                    contentDescription = null,
                                                    tint = NavyPrimary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(att.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                                    Text(
                                                        text = "${if (att.sizeBytes > 0) att.sizeBytes / 1024 else 0} KB · ${att.mimeType} (${if (isImage) "Tap to view photo" else "Tap to download file"})",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = NavyPrimary
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (isImage) {
                                                            selectedAttachmentForPreview = att
                                                        } else {
                                                            downloadAttachmentFile(ctx, att)
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = if (isImage) Icons.Default.Visibility else Icons.Default.Download,
                                                        contentDescription = if (isImage) "View Photo" else "Download File",
                                                        tint = NavyPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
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
    }
}
