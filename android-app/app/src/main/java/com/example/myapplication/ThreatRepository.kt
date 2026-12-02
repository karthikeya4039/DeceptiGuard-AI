package com.example.myapplication

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ThreatRepository {
    private const val PREFS_NAME = "deceptiguard_prefs"
    private const val KEY_LOGS = "audit_logs_json"
    private const val KEY_MASTER = "master_protection_on"
    private const val KEY_SMS_SHIELD = "sms_shield_on"
    private const val KEY_LINK_GUARD = "link_guard_on"
    private const val KEY_BACKEND_URL = "backend_url"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private var prefs: SharedPreferences? = null
    private var nextId = 5

    var masterProtectionOn by mutableStateOf(true)
        private set
    var smsShieldOn by mutableStateOf(true)
        private set
    var linkGuardOn by mutableStateOf(true)
        private set
    var backendUrl by mutableStateOf("http://127.0.0.1:8000")
        private set

    val auditLogs = mutableStateListOf(
        ThreatEvent(
            id = 1,
            title = "\"Your KYC expires today, share [REDACTED_OTP]\"",
            modality = "SMS",
            time = "10:42 AM",
            score = 92,
            severity = "HIGH RISK",
            reasons = listOf("Urgent KYC threat", "OTP harvesting pattern")
        ),
        ThreatEvent(
            id = 2,
            title = "http://sbi-kyc-update-verify.xyz/login",
            modality = "URL",
            time = "10:15 AM",
            score = 88,
            severity = "CRITICAL",
            reasons = listOf("Lookalike bank domain", "High-risk .xyz TLD")
        ),
        ThreatEvent(
            id = 3,
            title = "\"Congratulations! Claim Rs 25,000 UPI cashback\"",
            modality = "SMS",
            time = "09:50 AM",
            score = 64,
            severity = "SUSPICIOUS",
            reasons = listOf("Unsolicited reward lure", "UPI bait wording")
        ),
        ThreatEvent(
            id = 4,
            title = "\"Your electricity bill for Nov is generated\"",
            modality = "SMS",
            time = "08:30 AM",
            score = 8,
            severity = "SAFE",
            reasons = listOf("Routine billing notification")
        )
    )

    var activeAlert by mutableStateOf<ThreatEvent?>(null)

    var totalChecks by mutableIntStateOf(4)
        private set

    var blockedCount by mutableIntStateOf(2)
        private set

    var highRiskCount by mutableIntStateOf(2)
        private set

    fun init(context: Context) {
        synchronized(lock) {
            if (prefs != null) return
            val appPrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = appPrefs

            val savedMaster = appPrefs.getBoolean(KEY_MASTER, true)
            val savedSms = appPrefs.getBoolean(KEY_SMS_SHIELD, true)
            val savedLink = appPrefs.getBoolean(KEY_LINK_GUARD, true)
            val savedUrl = appPrefs.getString(KEY_BACKEND_URL, "http://127.0.0.1:8000") ?: "http://127.0.0.1:8000"
            val savedJson = appPrefs.getString(KEY_LOGS, null)

            runOnMain {
                masterProtectionOn = savedMaster
                smsShieldOn = savedSms
                linkGuardOn = savedLink
                backendUrl = savedUrl

                if (!savedJson.isNullOrBlank()) {
                    loadFromJson(savedJson)
                } else {
                    recalculateStats()
                    saveToPrefs()
                }
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun setMasterProtection(enabled: Boolean) {
        runOnMain {
            masterProtectionOn = enabled
            prefs?.edit()?.putBoolean(KEY_MASTER, enabled)?.apply()
        }
    }

    fun setSmsShield(enabled: Boolean) {
        runOnMain {
            smsShieldOn = enabled
            prefs?.edit()?.putBoolean(KEY_SMS_SHIELD, enabled)?.apply()
        }
    }

    fun setLinkGuard(enabled: Boolean) {
        runOnMain {
            linkGuardOn = enabled
            prefs?.edit()?.putBoolean(KEY_LINK_GUARD, enabled)?.apply()
        }
    }

    fun updateBackendUrl(url: String) {
        val clean = url.trim().ifBlank { "http://127.0.0.1:8000" }
        runOnMain {
            backendUrl = clean
            prefs?.edit()?.putString(KEY_BACKEND_URL, clean)?.apply()
        }
    }

    fun recordAnalysis(
        sanitizedTitle: String,
        modality: String,
        score: Int,
        severity: String,
        reasons: List<String>,
        triggerOverlay: Boolean = true
    ) {
        runOnMain {
            val cleanReasons = reasons.ifEmpty { listOf("No major risk indicators found") }
            val timeString = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            val event = ThreatEvent(
                id = nextId++,
                title = sanitizedTitle,
                modality = modality,
                time = timeString,
                score = score.coerceIn(0, 100),
                severity = severity,
                reasons = cleanReasons
            )

            auditLogs.add(0, event)
            if (triggerOverlay && event.score >= 70) {
                activeAlert = event
            }

            recalculateStats()
            saveToPrefs()
        }
    }

    fun markEventAsSafe(event: ThreatEvent) {
        runOnMain {
            val index = auditLogs.indexOfFirst { it.id == event.id }
            if (index != -1) {
                auditLogs[index] = event.copy(
                    score = 5,
                    severity = "SAFE",
                    reasons = listOf("Marked safe by user (false-positive override)")
                )
            }
            if (activeAlert?.id == event.id) {
                activeAlert = null
            }
            recalculateStats()
            saveToPrefs()
        }
    }

    fun clearLogs() {
        runOnMain {
            auditLogs.clear()
            activeAlert = null
            nextId = 1
            recalculateStats()
            saveToPrefs()
        }
    }

    private fun recalculateStats() {
        totalChecks = auditLogs.size
        highRiskCount = auditLogs.count { it.score >= 70 }
        blockedCount = auditLogs.count { it.score >= 70 || it.severity.equals("BLOCKED", ignoreCase = true) }
    }

    private fun saveToPrefs() {
        val array = JSONArray()
        auditLogs.forEach { event ->
            val obj = JSONObject().apply {
                put("id", event.id)
                put("title", event.title)
                put("modality", event.modality)
                put("time", event.time)
                put("score", event.score)
                put("severity", event.severity)
                put("reasons", JSONArray(event.reasons))
            }
            array.put(obj)
        }
        prefs?.edit()?.putString(KEY_LOGS, array.toString())?.commit()
    }

    private fun loadFromJson(jsonString: String) {
        try {
            val array = JSONArray(jsonString)
            val restored = mutableListOf<ThreatEvent>()
            var maxId = 0

            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optInt("id", i + 1)
                if (id > maxId) maxId = id

                val reasonsArray = obj.optJSONArray("reasons")
                val reasons = mutableListOf<String>()
                if (reasonsArray != null) {
                    for (j in 0 until reasonsArray.length()) {
                        reasons.add(reasonsArray.getString(j))
                    }
                }

                restored.add(
                    ThreatEvent(
                        id = id,
                        title = obj.optString("title", ""),
                        modality = obj.optString("modality", "SMS"),
                        time = obj.optString("time", ""),
                        score = obj.optInt("score", 0),
                        severity = obj.optString("severity", "SAFE"),
                        reasons = reasons.ifEmpty { listOf("No details") }
                    )
                )
            }

            auditLogs.clear()
            auditLogs.addAll(restored)
            nextId = maxId + 1
            recalculateStats()
        } catch (_: Exception) {
            auditLogs.clear()
            recalculateStats()
        }
    }
}