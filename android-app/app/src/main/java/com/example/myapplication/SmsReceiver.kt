package com.example.myapplication

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        ThreatRepository.init(appContext)

        Log.d(
            "DeceptiGuardSms",
            "onReceive action=${intent.action} master=${ThreatRepository.masterProtectionOn} sms=${ThreatRepository.smsShieldOn}"
        )

        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!ThreatRepository.masterProtectionOn || !ThreatRepository.smsShieldOn) {
            Log.d("DeceptiGuardSms", "Skipped because protection toggle is OFF")
            return
        }

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val fullBody = messages.joinToString("") { it.messageBody ?: "" }
        val sender = messages.firstOrNull()?.originatingAddress ?: "Unknown"

        Log.d("DeceptiGuardSms", "Sender=$sender Body=$fullBody")
        if (fullBody.isBlank()) return

        val pendingResult = goAsync()
        val sanitizedMessage = PiiSanitizer.sanitize(fullBody)
        val baseUrl = ThreatRepository.backendUrl

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            var conn: HttpURLConnection? = null
            try {
                val targetUrl = "${baseUrl.trimEnd('/')}/analyze/text"
                Log.d("DeceptiGuardSms", "Posting to $targetUrl")

                val url = URL(targetUrl)
                conn = (url.openConnection() as HttpURLConnection).apply {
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

                val code = conn.responseCode
                Log.d("DeceptiGuardSms", "Backend response code=$code")

                if (code == 200) {
                    val responseText = conn.inputStream.bufferedReader().readText()
                    Log.d("DeceptiGuardSms", "Backend response=$responseText")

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

                    ThreatRepository.recordAnalysis(
                        sanitizedTitle = "\"$sanitizedMessage\"",
                        modality = "SMS",
                        score = score,
                        severity = severity,
                        reasons = reasons,
                        triggerOverlay = true
                    )
                    Log.d("DeceptiGuardSms", "Recorded analysis score=$score severity=$severity")

                    if (score >= 40) {
                        showThreatNotification(
                            context = appContext,
                            sender = sender,
                            severity = severity,
                            score = score,
                            reason = reasons.firstOrNull() ?: "Suspicious pattern detected"
                        )
                    }
                } else {
                    Log.e("DeceptiGuardSms", "Backend returned HTTP $code")
                }
            } catch (e: Exception) {
                Log.e("DeceptiGuardSms", "SMS analysis failed", e)
            } finally {
                conn?.disconnect()
                pendingResult.finish()
            }
        }
    }

    private fun showThreatNotification(
        context: Context,
        sender: String,
        severity: String,
        score: Int,
        reason: String
    ) {
        val channelId = "deceptiguard_alerts"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Scam Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("$severity Alert ($score/100) from $sender")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(System.currentTimeMillis().toInt(), notification)
    }
}