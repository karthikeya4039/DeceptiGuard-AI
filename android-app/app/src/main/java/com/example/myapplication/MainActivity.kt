package com.example.myapplication

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val AppShieldBlue = Color(0xFF0F294A)
private val AppShieldAccent = Color(0xFF2563EB)
private val AppBackgroundGrey = Color(0xFFF4F6F9)
private val AppCardWhite = Color(0xFFFFFFFF)
private val AppBorderSubtle = Color(0xFFE2E8F0)
private val AppTextDark = Color(0xFF0F172A)
private val AppTextMuted = Color(0xFF64748B)
private val AppSafeGreen = Color(0xFF15803D)
private val AppSuspiciousAmber = Color(0xFFB45309)
private val AppHighRiskRed = Color(0xFFDC2626)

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
        enableEdgeToEdge()
        setContent {
            DeceptiGuardApp()
        }
    }
}

@Composable
fun DeceptiGuardApp() {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var testInput by remember { mutableStateOf("") }
    var isScanning by remember { mutableStateOf(false) }
    var lastScanResult by remember { mutableStateOf<Triple<Int, String, List<String>>?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var logFilter by remember { mutableStateOf("ALL") }
    var activeBackendUrl by remember { mutableStateOf("http://127.0.0.1:8000") }
    var showServerDialog by remember { mutableStateOf(false) }
    var customServerUrl by remember { mutableStateOf(activeBackendUrl) }

    val liveSanitizedPreview = remember(testInput) {
        if (testInput.isBlank()) "" else PiiSanitizer.sanitize(testInput)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(context) {
        ThreatRepository.init(context)
    }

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
                    .background(AppShieldBlue)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "DG",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column {
                            Text(
                                text = "DeceptiGuard",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Threat Defense & PII Shield",
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        modifier = Modifier.clickable {
                            customServerUrl = activeBackendUrl
                            showServerDialog = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF4ADE80))
                            )
                            Text(
                                text = "Endpoint",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = AppCardWhite,
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (selectedTab == 0) AppShieldBlue else AppTextMuted)
                        )
                    },
                    label = { Text("Overview", maxLines = 1, softWrap = false) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (selectedTab == 1) AppShieldBlue else AppTextMuted)
                        )
                    },
                    label = {
                        Text(
                            text = "Audit Log (${ThreatRepository.auditLogs.size})",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        },
        containerColor = AppBackgroundGrey
    ) { padding ->
        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        color = AppCardWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AppBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            ) {
                                Text(
                                    text = if (ThreatRepository.masterProtectionOn) {
                                        "Background Protection Active"
                                    } else {
                                        "Background Protection Paused"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = AppTextDark,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (ThreatRepository.masterProtectionOn) {
                                        "SMS & URL telemetry monitored in real time"
                                    } else {
                                        "Incoming message interception is suspended"
                                    },
                                    fontSize = 12.sp,
                                    color = AppTextMuted
                                )
                            }
                            Switch(
                                checked = ThreatRepository.masterProtectionOn,
                                onCheckedChange = { ThreatRepository.setMasterProtection(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = AppSafeGreen
                                )
                            )
                        }
                    }
                }

                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ShieldModuleCard(
                            title = "SMS Shield",
                            subtitle = "PII redaction & scoring",
                            badgeText = "SMS",
                            active = ThreatRepository.masterProtectionOn && ThreatRepository.smsShieldOn,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { ThreatRepository.setSmsShield(!ThreatRepository.smsShieldOn) }
                        )
                        ShieldModuleCard(
                            title = "Link Guard",
                            subtitle = "Domain & URL inspection",
                            badgeText = "URL",
                            active = ThreatRepository.masterProtectionOn && ThreatRepository.linkGuardOn,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { ThreatRepository.setLinkGuard(!ThreatRepository.linkGuardOn) }
                        )
                    }
                }

                item {
                    Surface(
                        color = AppCardWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AppBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp, horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            MetricItem(ThreatRepository.blockedCount.toString(), "Blocked", AppHighRiskRed)
                            MetricItem(ThreatRepository.totalChecks.toString(), "Scanned", AppShieldBlue)
                            MetricItem(ThreatRepository.highRiskCount.toString(), "High Risk", AppSuspiciousAmber)
                        }
                    }
                }

                item {
                    Surface(
                        color = AppCardWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AppBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Threat Payload Analyzer",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = AppTextDark,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = {
                                            clipboardManager.getText()?.text?.let {
                                                testInput = it
                                                scanError = null
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Paste",
                                            fontSize = 12.sp,
                                            color = AppShieldAccent,
                                            maxLines = 1,
                                            softWrap = false
                                        )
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
                                            Text(
                                                text = "Clear",
                                                fontSize = 12.sp,
                                                color = AppTextMuted,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SuggestionChip(
                                    onClick = {
                                        testInput = "URGENT: Your SBI KYC is blocked. Click http://bit.ly/kyc or share OTP 918273."
                                        scanError = null
                                    },
                                    label = { Text("KYC Scam", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                                )
                                SuggestionChip(
                                    onClick = {
                                        testInput = "Rs. 14,500 credited via UPI! Tap http://upi-claim-reward.xyz to accept money."
                                        scanError = null
                                    },
                                    label = { Text("UPI Lure", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                                )
                                SuggestionChip(
                                    onClick = {
                                        testInput = "Electricity power will be disconnected tonight at 9:30 PM. Call 9876543210 immediately."
                                        scanError = null
                                    },
                                    label = { Text("Utility Threat", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                                )
                                SuggestionChip(
                                    onClick = {
                                        testInput = "Your Amazon package #402-8812 has been delivered to your doorstep."
                                        scanError = null
                                    },
                                    label = { Text("Benign SMS", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                                )
                            }

                            OutlinedTextField(
                                value = testInput,
                                onValueChange = {
                                    testInput = it
                                    scanError = null
                                },
                                placeholder = { Text("Enter SMS body or URL to inspect...", fontSize = 13.sp) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                maxLines = 4
                            )

                            if (liveSanitizedPreview.isNotBlank()) {
                                Surface(
                                    color = AppBackgroundGrey,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, AppBorderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "Sanitized Outbound Payload",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AppShieldAccent
                                        )
                                        Text(
                                            text = liveSanitizedPreview,
                                            fontSize = 12.sp,
                                            color = AppTextDark
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    if (testInput.isBlank() || isScanning) return@Button
                                    isScanning = true
                                    scanError = null
                                    lastScanResult = null
                                    val isUrl = liveSanitizedPreview.trim().startsWith("http") ||
                                            liveSanitizedPreview.contains(".xyz") ||
                                            liveSanitizedPreview.contains("bit.ly")

                                    scope.launch {
                                        val result = analyzeWithBackend(liveSanitizedPreview, activeBackendUrl)
                                        isScanning = false
                                        result.onSuccess { triple ->
                                            val (score, severity, reasons) = triple
                                            lastScanResult = triple
                                            ThreatRepository.recordAnalysis(
                                                sanitizedTitle = "\"$liveSanitizedPreview\"",
                                                modality = if (isUrl) "URL" else "SMS",
                                                score = score,
                                                severity = severity,
                                                reasons = reasons,
                                                triggerOverlay = true
                                            )
                                        }.onFailure { err ->
                                            scanError = "Request failed: ${err.message}"
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AppShieldBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                if (isScanning) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Analyzing Payload...", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                } else {
                                    Text("Analyze Payload", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                            }

                            lastScanResult?.let { (score, severity, reasons) ->
                                val resultColor = when {
                                    score >= 70 -> AppHighRiskRed
                                    score >= 40 -> AppSuspiciousAmber
                                    else -> AppSafeGreen
                                }
                                Surface(
                                    color = resultColor.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, resultColor.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = severity,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = resultColor
                                            )
                                            Text(
                                                text = "$score / 100",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = resultColor
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { (score.coerceIn(0, 100)) / 100f },
                                            color = resultColor,
                                            trackColor = resultColor.copy(alpha = 0.16f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                        )
                                        reasons.forEach { reason ->
                                            Text("• $reason", fontSize = 12.sp, color = AppTextDark)
                                        }
                                    }
                                }
                            }

                            scanError?.let { err ->
                                Text(err, fontSize = 12.sp, color = AppHighRiskRed, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        } else {
            val filteredLogs = ThreatRepository.auditLogs.filter {
                when (logFilter) {
                    "HIGH" -> it.score >= 70
                    "SAFE" -> it.score < 40
                    else -> true
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ALL" to "All", "HIGH" to "High Risk", "SAFE" to "Safe").forEach { (key, label) ->
                                FilterChip(
                                    selected = logFilter == key,
                                    onClick = { logFilter = key },
                                    label = { Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                        if (ThreatRepository.auditLogs.isNotEmpty()) {
                            TextButton(onClick = { ThreatRepository.clearLogs() }) {
                                Text("Clear All", fontSize = 12.sp, color = AppHighRiskRed, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                if (filteredLogs.isEmpty()) {
                    item {
                        Surface(
                            color = AppCardWhite,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, AppBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "No matching threat events",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = AppTextDark
                                )
                                Text(
                                    text = "Run a payload scan or switch filter tabs to view records.",
                                    fontSize = 12.sp,
                                    color = AppTextMuted
                                )
                            }
                        }
                    }
                }

                items(filteredLogs, key = { it.id }) { event ->
                    val badgeColor = when {
                        event.score >= 70 -> AppHighRiskRed
                        event.score >= 40 -> AppSuspiciousAmber
                        else -> AppSafeGreen
                    }
                    Surface(
                        color = AppCardWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AppBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { ThreatRepository.activeAlert = event }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${event.modality} • ${event.time}", fontSize = 11.sp, color = AppTextMuted)
                                Surface(
                                    color = badgeColor.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "${event.severity} (${event.score})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(event.title, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = AppTextDark)
                            Text(event.reasons.joinToString(" • "), fontSize = 12.sp, color = AppTextMuted)
                        }
                    }
                }
            }
        }
    }

    if (showServerDialog) {
        Dialog(onDismissRequest = { showServerDialog = false }) {
            Surface(
                color = AppCardWhite,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, AppBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Backend Endpoint", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AppTextDark)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { customServerUrl = "http://127.0.0.1:8000" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("USB (127.0.0.1)", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { customServerUrl = "http://10.0.2.2:8000" },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Emulator", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                    }
                    OutlinedTextField(
                        value = customServerUrl,
                        onValueChange = { customServerUrl = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (customServerUrl.isNotBlank()) {
                                activeBackendUrl = customServerUrl.trim()
                            }
                            showServerDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AppShieldBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Endpoint", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    ThreatRepository.activeAlert?.let { alert ->
        Dialog(onDismissRequest = { ThreatRepository.activeAlert = null }) {
            Surface(
                color = AppCardWhite,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, AppBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${alert.severity} (${alert.score}/100)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = AppHighRiskRed
                    )
                    Text(alert.title, fontSize = 13.sp, color = AppTextDark)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        alert.reasons.forEach { reason ->
                            Text("• $reason", fontSize = 12.sp, color = AppTextMuted)
                        }
                    }
                    Button(
                        onClick = { ThreatRepository.activeAlert = null },
                        colors = ButtonDefaults.buttonColors(containerColor = AppHighRiskRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Acknowledge & Block", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { ThreatRepository.markEventAsSafe(alert) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mark as Safe", color = AppTextDark, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ShieldModuleCard(
    title: String,
    subtitle: String,
    badgeText: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AppCardWhite,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (active) AppBorderSubtle else AppBorderSubtle.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (active) AppShieldAccent.copy(alpha = 0.12f) else AppBackgroundGrey,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active) AppShieldAccent else AppTextMuted,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = if (active) "Active" else "Paused",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) AppSafeGreen else AppTextMuted
                )
            }
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = AppTextDark, maxLines = 1, softWrap = false)
            Text(subtitle, fontSize = 11.sp, color = AppTextMuted, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun MetricItem(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = color)
        Text(label, fontSize = 12.sp, color = AppTextMuted)
    }
}

suspend fun analyzeWithBackend(
    sanitizedText: String,
    baseUrl: String
): Result<Triple<Int, String, List<String>>> = withContext(Dispatchers.IO) {
    val cleanBase = baseUrl.trimEnd('/')
    var conn: HttpURLConnection? = null
    try {
        val url = URL("$cleanBase/analyze/text")
        conn = (url.openConnection() as HttpURLConnection).apply {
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
            Result.success(Triple(score, severity, reasons))
        } else {
            Result.failure(Exception("HTTP ${conn.responseCode}"))
        }
    } catch (e: Exception) {
        Result.failure(Exception("${e.javaClass.simpleName}: ${e.message}"))
    } finally {
        conn?.disconnect()
    }
}