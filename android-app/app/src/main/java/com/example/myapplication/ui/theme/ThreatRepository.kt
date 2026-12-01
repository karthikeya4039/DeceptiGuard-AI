package com.example.myapplication

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ThreatRepository {
    var masterProtectionOn by mutableStateOf(true)
    var smsShieldOn by mutableStateOf(true)
    var linkGuardOn by mutableStateOf(true)

    var totalChecks by mutableIntStateOf(4)
    var blockedCount by mutableIntStateOf(2)
    var highRiskCount by mutableIntStateOf(2)

    var activeAlert by mutableStateOf<ThreatEvent?>(null)

    val auditLogs = mutableStateListOf(
        ThreatEvent(1, "\"Your KYC expires today, share [REDACTED_OTP]\"", "SMS", "10:42", 92, "HIGH RISK", listOf("Asks you to share an OTP", "Urgent account suspension threat")),
        ThreatEvent(2, "sbi-kyc-update.xyz", "URL", "10:15", 85, "HIGH RISK", listOf("Lookalike banking domain", "High-risk .xyz TLD")),
        ThreatEvent(3, "\"Payment Successful\" no UTR", "Screen", "Yesterday", 58, "SUSPICIOUS", listOf("Missing valid 12-digit UPI UTR reference")),
        ThreatEvent(4, "\"Dinner at 8? See you\"", "SMS", "Mon", 8, "SAFE", listOf("No malicious indicators found"))
    )

    fun recordAnalysis(
        sanitizedTitle: String,
        modality: String,
        score: Int,
        severity: String,
        reasons: List<String>,
        triggerOverlay: Boolean = true
    ) {
        val currentTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val event = ThreatEvent(
            id = (auditLogs.maxOfOrNull { it.id } ?: 0) + 1,
            title = sanitizedTitle,
            modality = modality,
            time = currentTime,
            score = score,
            severity = severity,
            reasons = reasons.ifEmpty { listOf("Analyzed by DeceptiGuard AI") }
        )

        auditLogs.add(0, event)
        totalChecks += 1
        if (score >= 70) {
            highRiskCount += 1
            blockedCount += 1
        } else if (score >= 40) {
            blockedCount += 1
        }

        if (triggerOverlay && score >= 40) {
            activeAlert = event
        }
    }

    fun markEventAsSafe(event: ThreatEvent) {
        val idx = auditLogs.indexOfFirst { it.id == event.id }
        if (idx != -1) {
            if (event.score >= 70 && highRiskCount > 0) highRiskCount -= 1
            if (event.score >= 40 && blockedCount > 0) blockedCount -= 1
            auditLogs[idx] = event.copy(
                score = 5,
                severity = "SAFE",
                reasons = listOf("Marked as safe by user")
            )
        }
        activeAlert = null
    }

    fun clearLogs() {
        auditLogs.clear()
        totalChecks = 0
        blockedCount = 0
        highRiskCount = 0
    }
}