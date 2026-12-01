package com.example.myapplication

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!ThreatRepository.masterProtectionOn || !ThreatRepository.smsShieldOn) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        val fullBody = messages.joinToString("") { it.messageBody ?: "" }
        val sender = messages.firstOrNull()?.originatingAddress ?: "Unknown"

        if (fullBody.isBlank()) return

        val sanitizedMessage = PiiSanitizer.sanitize(fullBody)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val url = URL("http://10.0.2.2:8000/analyze/text")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 5000
                    readTimeout = 5000
                    doOutput = true
                }

                val payload = JSONObject().apply {
                    put("sender", sender)
                    put("message", sanitizedMessage)
                }

                conn.outputStream.use { it.write(payload.toString().toByteArray()) }

                if (conn.responseCode == 200) {
                    val responseText = conn.inputStream.bufferedReader().readText()
                    val json = JSONObject(responseText)
                    val score = json.optInt("threat_score", 0)
                    val severity = json.optString("severity", "SAFE")
                    val reasonsJson = json.optJSONArray("reasons")
                    val reasons = mutableListOf<String>()
                    if (reasonsJson != null) {
                        for (i in 0 until reasonsJson.length()) {
                            reasons.add(reasonsJson.getString(i))
                        }
                    }

                    CoroutineScope(Dispatchers.Main).launch {
                        ThreatRepository.recordAnalysis(
                            sanitizedTitle = "\"$sanitizedMessage\"",
                            modality = "SMS",
                            score = score,
                            severity = severity,
                            reasons = reasons,
                            triggerOverlay = true
                        )
                    }

                    if (score >= 40) {
                        showThreatNotification(context, sender, severity, score, reasons.firstOrNull() ?: "Suspicious pattern detected")
                    }
                }
            } catch (_: Exception) {
                // Backend offline fallback
            }
        }
    }

    private fun showThreatNotification(context: Context, sender: String, severity: String, score: Int, reason: String) {
        val channelId = "deceptiguard_alerts"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Scam Alerts", NotificationManager.IMPORTANCE_HIGH)
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("⚠️ $severity ($score% Risk) from $sender")
            .setContentText(reason)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(System.currentTimeMillis().toInt(), notification)
    }
}