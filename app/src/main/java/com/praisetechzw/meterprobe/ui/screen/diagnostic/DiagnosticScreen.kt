package com.praisetechzw.meterprobe.ui.screen.diagnostic

import android.content.Context
import android.os.Environment
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.praisetechzw.meterprobe.data.model.*
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.ui.theme.CyanAccent
import com.praisetechzw.meterprobe.util.TimestampUtils.toReadableTimestamp
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticScreen(
    navController: NavController,
    address: String,
    bleRepository: BleRepository,
    viewModel: DiagnosticViewModel = viewModel(factory = DiagnosticViewModel.Factory(bleRepository))
) {
    val step by viewModel.step.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val selectedDevice by bleRepository.selectedDevice.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Final Diagnostic Run") })
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            
            // Shared Header Info
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Session-Based Multi-Probe Diagnostic", fontSize = 10.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                    Text(selectedDevice?.name ?: "Unknown Meter", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CyanAccent)
                    Text(selectedDevice?.address ?: address, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                }
            }

            AnimatedVisibility(visible = step == DiagnosticStep.Idle) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Because the meter disconnects quickly, this diagnostic runs in short autonomous sessions (Connect → Probe → Disconnect). Results are saved across sessions.",
                        color = Color.Gray, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                    Button(
                        onClick = { viewModel.startDiagnostic(address) },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("START SESSION 1", fontWeight = FontWeight.Black)
                    }
                }
            }

            // Overview list of sessions progress
            if (sessions.size > 0 && step !is DiagnosticStep.Completed && step !is DiagnosticStep.Failed) {
                Text("PROBE QUEUE", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.Gray)
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    items(sessions) { session ->
                        SessionStatusRow(session)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Active Session View
            AnimatedVisibility(visible = step is DiagnosticStep.SessionRunning) {
                val s = (step as? DiagnosticStep.SessionRunning)
                if (s != null) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color.DarkGray)) {
                        Column(modifier = Modifier.padding(16.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("RUNNING SESSION ${s.session.id}", fontWeight = FontWeight.Black, color = CyanAccent)
                            Text(s.stage, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(16.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CyanAccent)
                        }
                    }
                }
            }

            // Paused State between sessions
            AnimatedVisibility(visible = step is DiagnosticStep.SessionPaused) {
                val p = (step as? DiagnosticStep.SessionPaused)
                if (p != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2E2E2E))) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Session ${p.lastSession.id} ended: ${p.lastSession.status}", fontWeight = FontWeight.Bold, color = Color.Yellow)
                                Text("Partial evidence saved. Enforcing 3s cooling...", fontSize = 12.sp, color = Color.Gray)
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { viewModel.runNextProbe() },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("RUN NEXT PROBE (${p.nextSessionIndex + 1})", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = step is DiagnosticStep.Completed) {
                val report = (step as? DiagnosticStep.Completed)?.report
                if (report != null) {
                    SessionReportView(report, onExport = { exportDetailedReport(context, report) }, onRestart = { viewModel.restartDiagnostic() })
                }
            }

            AnimatedVisibility(visible = step is DiagnosticStep.Failed) {
                val errorMsg = (step as? DiagnosticStep.Failed)?.message ?: "Error"
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
                    Text(errorMsg, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(16.dp))
                    Button(onClick = { navController.navigate("scan") }) {
                        Text("GO TO SCANNER")
                    }
                }
            }
        }
    }
}

@Composable
fun SessionStatusRow(session: ProbeSession) {
    val color = when (session.status) {
        SessionStatus.COMPLETED -> Color.Green
        SessionStatus.RUNNING -> CyanAccent
        SessionStatus.IDLE -> Color.Gray
        else -> Color.Yellow
    }
    
    val icon = when (session.status) {
        SessionStatus.COMPLETED -> Icons.Default.CheckCircle
        SessionStatus.RUNNING -> Icons.Default.Sync
        SessionStatus.IDLE -> Icons.Default.Circle
        else -> Icons.Default.Warning
    }

    val uuidStr = session.target.characteristicUuid.toString()
    val shortUuid = if (uuidStr.length > 8) uuidStr.substring(0, 8) else uuidStr

    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Session ${session.id}:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.width(4.dp))
        Text(shortUuid, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        Spacer(modifier = Modifier.weight(1f))
        Text(session.status.name, fontSize = 10.sp, color = color)
    }
}

@Composable
fun SessionReportView(report: ConclusionReport, onExport: () -> Unit, onRestart: () -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = CyanAccent), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("FINAL CONSOLIDATED CONCLUSION", fontWeight = FontWeight.Black, color = Color.Black, fontSize = 20.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(report.finalConclusion, color = Color.Black, fontSize = 15.sp)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        items(report.sessions) { session ->
            SessionEvidenceItem(session)
            Spacer(modifier = Modifier.height(8.dp))
        }
        
        item {
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onExport, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Text(" EXPORT")
                }
                Button(onClick = onRestart, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color.DarkGray)) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Text(" RESTART")
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun SessionEvidenceItem(session: ProbeSession) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Session ${session.id}", fontWeight = FontWeight.Bold, color = CyanAccent)
                Text("${session.duration}ms", fontSize = 10.sp, color = Color.Gray)
            }
            
            val uuidStr = session.target.characteristicUuid.toString()
            val dispUuid = if (uuidStr.length > 12) uuidStr.substring(0, 12) else uuidStr
            
            Text("Target: $dispUuid", fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            Text("Payload: ${session.target.payloadHex}", fontSize = 11.sp, color = Color.LightGray)
            
            var changed = false
            val bSize = session.baselineSnapshot.size
            val pSize = session.postWriteSnapshot.size
            if (bSize > 0 && bSize == pSize) {
                var i = 0
                while (i < bSize) {
                    if (session.baselineSnapshot.get(i).valueHex != session.postWriteSnapshot.get(i).valueHex) {
                        changed = true
                        break
                    }
                    i++
                }
            }
            
            if (changed) {
                Text("STATE CHANGE DETECTED", color = Color.Green, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            if (session.status != SessionStatus.COMPLETED) {
                Text("Terminated: ${session.status.name}", color = Color.Yellow, fontSize = 11.sp)
            }
        }
    }
}

fun exportDetailedReport(context: Context, report: ConclusionReport) {
    try {
        val timestamp = System.currentTimeMillis()
        val filename = "MeterProbe_SessionReport_$timestamp.txt"
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val file = File(downloadsDir, filename)
        
        FileOutputStream(file).use { out ->
            out.write("METERPROBE MULTI-SESSION DIAGNOSTIC REPORT\n".toByteArray())
            out.write("Generated: ${timestamp.toReadableTimestamp()}\n".toByteArray())
            out.write("Target: ${report.deviceAddress}\n".toByteArray())
            out.write("-----------------------------------------\n\n".toByteArray())
            out.write("CONSOLIDATED CONCLUSION:\n${report.finalConclusion}\n\n".toByteArray())
            out.write("SESSION EVIDENCE:\n".toByteArray())
            
            val sessions = report.sessions
            var i = 0
            while (i < sessions.size) {
                val s = sessions.get(i)
                val uuidStr = s.target.characteristicUuid.toString()
                val shortUuid = if (uuidStr.length > 8) uuidStr.substring(0, 8) else uuidStr
                val line = "Session " + s.id + ": Status=" + s.status + " Target=" + shortUuid + " Delay=" + s.duration + "ms\n"
                out.write(line.toByteArray())
                i++
            }
        }
        Toast.makeText(context, "Saved to Downloads", Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
        Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
