package com.example.myapplication

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.myapplication.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ThreatEvent(
    val id: Int,
    val title: String,
    val modality: String,
    val time: String,
    val score: Int,
    val severity: String,
    val reasons: List<String>
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DeceptiGuardApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeceptiGuardApp() {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var testInput by remember { mutableStateOf("") }
    var isScanning by remember { mutableStateOf(false) }
    var lastScanResult by remember { mutableStateOf<Triple<Int, String, List<String>>?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var logFilter by remember { mutableStateOf("ALL") }

    val liveSanitizedPreview = remember(testInput) {
        if (testInput.isBlank()) "" else PiiSanitizer.sanitize(testInput)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        val perms = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ShieldBlue)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Text("DeceptiGuard", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Command Center • Live AI Protection", color = Color(0xFFBFDBFE), fontSize = 12.sp)
            }
        },
        bottomBar = {
            NavigationBar(containerColor = CardWhite) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Text("🛡️", fontSize = 18.sp) },
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Text("📋", fontSize = 18.sp) },
                    label = { Text("Log (${ThreatRepository.auditLogs.size})") }
                )
            }
        },
        containerColor = BackgroundGrey
    ) { padding ->
        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Master Protection Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    if (ThreatRepository.masterProtectionOn) "Protection is ON" else "Protection is PAUSED",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = TextDark
                                )
                                Text(
                                    if (ThreatRepository.masterProtectionOn) "Real-time AI & PII Shield active" else "Tap switch to resume monitoring",
                                    fontSize = 12.sp,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = ThreatRepository.masterProtectionOn,
                                onCheckedChange = { ThreatRepository.masterProtectionOn = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = SafeGreen)
                            )
                        }
                    }
                }

                // Interactive Shield Toggles
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        ShieldCard(
                            title = "SMS Shield",
                            active = ThreatRepository.masterProtectionOn && ThreatRepository.smsShieldOn,
                            subtitle = "PII Auto-Redaction",
                            modifier = Modifier
                                .weight(1f)
                                .clickable { ThreatRepository.smsShieldOn = !ThreatRepository.smsShieldOn }
                        )
                        ShieldCard(
                            title = "Link Guard",
                            active = ThreatRepository.masterProtectionOn && ThreatRepository.linkGuardOn,
                            subtitle = "Phishing URL Check",
                            modifier = Modifier
                                .weight(1f)
                                .clickable { ThreatRepository.linkGuardOn = !ThreatRepository.linkGuardOn }
                        )
                    }
                }

                // Live Counters
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatColumn(ThreatRepository.blockedCount.toString(), "Blocked", HighRiskRed)
                            StatColumn(ThreatRepository.totalChecks.toString(), "Checks", ShieldBlue)
                            StatColumn(ThreatRepository.highRiskCount.toString(), "High Risk", SuspiciousAmber)
                        }
                    }
                }

                // Enhanced Live AI Threat Scanner Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Live AI Threat Scanner", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextDark)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(
                                        onClick = {
                                            clipboardManager.getText()?.text?.let {
                                                testInput = it
                                                scanError = null
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("📋 Paste", fontSize = 12.sp, color = ShieldBlue)
                                    }
                                    if (testInput.isNotEmpty()) {
                                        TextButton(
                                            onClick = {
                                                testInput = ""
                                                lastScanResult = null
                                                scanError = null
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Clear", fontSize = 12.sp, color = TextMuted)
                                        }
                                    }
                                }
                            }

                            // Quick Test Scenario Chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SuggestionChip(
                                    onClick = {
                                        testInput = "URGENT: Your SBI KYC is blocked. Click http://bit.ly/kyc or share OTP 918273."
                                        scanError = null
                                    },
                                    label = { Text("🚨 KYC Scam", fontSize = 11.sp) }
                                )
                                SuggestionChip(
                                    onClick = {
                                        testInput = "Rs. 14,500 credited via UPI! Tap http://upi-claim-reward.xyz to accept money."
                                        scanError = null
                                    },
                                    label = { Text("💸 Fake UPI", fontSize = 11.sp) }
                                )
                                SuggestionChip(
                                    onClick = {
                                        testInput = "Electricity power will be disconnected tonight at 9:30 PM. Call 9876543210 immediately."
                                        scanError = null
                                    },
                                    label = { Text("⚡ Bill Threat", fontSize = 11.sp) }
                                )
                                SuggestionChip(
                                    onClick = {
                                        testInput = "Your Amazon package #402-8812 has been delivered to your doorstep."
                                        scanError = null
                                    },
                                    label = { Text("✅ Safe SMS", fontSize = 11.sp) }
                                )
                            }

                            OutlinedTextField(
                                value = testInput,
                                onValueChange = {
                                    testInput = it
                                    scanError = null
                                },
                                placeholder = { Text("Type or paste suspicious SMS / URL here...") },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 4
                            )

                            // Live Privacy Sanitization Preview Box
                            if (liveSanitizedPreview.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(BackgroundGrey, RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        "🔒 On-Device PII Sanitized Payload (Sent to AI):",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ShieldBlue
                                    )
                                    Text(
                                        liveSanitizedPreview,
                                        fontSize = 12.sp,
                                        color = TextDark
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    if (testInput.isBlank() || isScanning) return@Button
                                    isScanning = true
                                    scanError = null
                                    lastScanResult = null
                                    val sanitized = PiiSanitizer.sanitize(testInput)
                                    val isUrl = sanitized.trim().startsWith("http") || sanitized.contains(".xyz") || sanitized.contains("bit.ly")

                                    scope.launch {
                                        val result = analyzeWithBackend(sanitized)
                                        isScanning = false
                                        result.onSuccess { triple ->
                                            val (score, severity, reasons) = triple
                                            lastScanResult = triple
                                            ThreatRepository.recordAnalysis(
                                                sanitizedTitle = "\"$sanitized\"",
                                                modality = if (isUrl) "URL" else "SMS",
                                                score = score,
                                                severity = severity,
                                                reasons = reasons,
                                                triggerOverlay = true
                                            )
                                        }.onFailure { err ->
                                            scanError = "Connection failed: ${err.message}"
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ShieldBlue),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isScanning) "Analyzing with AI..." else "🔍 Scan Message Now", fontWeight = FontWeight.Bold)
                            }

                            // Detailed Result Card (for Safe or Threat scans)
                            lastScanResult?.let { (score, severity, reasons) ->
                                val resultColor = when {
                                    score >= 70 -> HighRiskRed
                                    score >= 40 -> SuspiciousAmber
                                    else -> SafeGreen
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(resultColor.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Verdict: $severity", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = resultColor)
                                        Text("Risk Score: $score/100", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = resultColor)
                                    }
                                    reasons.forEach { reason ->
                                        Text("• $reason", fontSize = 12.sp, color = TextDark)
                                    }
                                }
                            }

                            scanError?.let { err ->
                                Text(err, fontSize = 12.sp, color = HighRiskRed, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        } else {
            // Filterable Forensic Audit Log Tab
            val filteredLogs = ThreatRepository.auditLogs.filter {
                when (logFilter) {
                    "HIGH" -> it.score >= 70
                    "SUSPICIOUS" -> it.score in 40..69
                    "SAFE" -> it.score < 40
                    else -> true
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ALL" to "All", "HIGH" to "High Risk", "SAFE" to "Safe").forEach { (key, label) ->
                                FilterChip(
                                    selected = logFilter == key,
                                    onClick = { logFilter = key },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                        if (ThreatRepository.auditLogs.isNotEmpty()) {
                            TextButton(onClick = { ThreatRepository.clearLogs() }) {
                                Text("Clear", fontSize = 12.sp, color = HighRiskRed)
                            }
                        }
                    }
                }

                items(filteredLogs) { event ->
                    val badgeColor = when {
                        event.score >= 70 -> HighRiskRed
                        event.score >= 40 -> SuspiciousAmber
                        else -> SafeGreen
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { ThreatRepository.activeAlert = event }
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${event.modality} • ${event.time}", fontSize = 11.sp, color = TextMuted)
                                Text(
                                    "${event.severity} (${event.score}%)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor
                                )
                            }
                            Text(event.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextDark)
                            Text(event.reasons.joinToString(" • "), fontSize = 12.sp, color = TextMuted)
                        }
                    }
                }
            }
        }
    }

    // High-Risk Scam Alert Intervention Modal with False-Positive Override
    ThreatRepository.activeAlert?.let { alert ->
        Dialog(onDismissRequest = { ThreatRepository.activeAlert = null }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("⚠️ ${alert.severity} DETECTED", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HighRiskRed)
                    Text("Threat Score: ${alert.score}/100", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextDark)
                    Text(alert.title, fontSize = 13.sp, color = TextMuted)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        alert.reasons.forEach { reason ->
                            Text("• $reason", fontSize = 13.sp, color = TextDark)
                        }
                    }
                    Button(
                        onClick = { ThreatRepository.activeAlert = null },
                        colors = ButtonDefaults.buttonColors(containerColor = HighRiskRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("BLOCK & QUARANTINE", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { ThreatRepository.markEventAsSafe(alert) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mark as Safe (False Positive)", color = TextDark, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ShieldCard(title: String, active: Boolean, subtitle: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextDark)
            Text(
                if (active) "• Active" else "• Paused",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (active) SafeGreen else TextMuted
            )
            Text(subtitle, fontSize = 11.sp, color = TextMuted)
        }
    }
}

@Composable
fun StatColumn(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = color)
        Text(label, fontSize = 12.sp, color = TextMuted)
    }
}

suspend fun analyzeWithBackend(sanitizedText: String): Result<Triple<Int, String, List<String>>> = withContext(Dispatchers.IO) {
    val endpoints = listOf("http://127.0.0.1:8000/analyze/text", "http://10.0.2.2:8000/analyze/text")
    var lastError = "Unknown connection error"

    for (endpoint in endpoints) {
        try {
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                connectTimeout = 4000
                readTimeout = 4000
                doOutput = true
            }
            val payload = JSONObject().apply {
                put("sender", "InAppScanner")
                put("message", sanitizedText)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }

            if (conn.responseCode == 200) {
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val score = json.optInt("threat_score", 0)
                val severity = json.optString("severity", "SAFE")
                val reasonsArray = json.optJSONArray("reasons")
                val reasons = mutableListOf<String>()
                if (reasonsArray != null) {
                    for (i in 0 until reasonsArray.length()) {
                        reasons.add(reasonsArray.getString(i))
                    }
                }
                return@withContext Result.success(Triple(score, severity, reasons))
            } else {
                lastError = "HTTP ${conn.responseCode}"
            }
        } catch (e: Exception) {
            lastError = "${e.javaClass.simpleName}: ${e.message}"
        }
    }
    Result.failure(Exception(lastError))
}