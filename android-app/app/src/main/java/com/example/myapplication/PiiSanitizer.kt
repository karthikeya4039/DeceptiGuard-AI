package com.example.myapplication

object PiiSanitizer {
    fun sanitize(rawText: String): String {
        var cleaned = rawText
        cleaned = cleaned.replace(Regex("[a-zA-Z0-9._-]+@[a-zA-Z]{2,}"), "[REDACTED_UPI]")
        cleaned = cleaned.replace(Regex("(?:\\+91[-\\s]?|0)?[6-9]\\d{9}\\b"), "[REDACTED_PHONE]")
        cleaned = cleaned.replace(Regex("\\b[A-Z]{5}\\d{4}[A-Z]\\b"), "[REDACTED_PAN]")
        cleaned = cleaned.replace(Regex("\\b\\d{4}\\s\\d{4}\\s\\d{4}\\b"), "[REDACTED_ID]")
        cleaned = cleaned.replace(Regex("\\b\\d{9,18}\\b"), "[REDACTED_ACCOUNT]")
        cleaned = cleaned.replace(Regex("\\b\\d{4,6}\\b"), "[REDACTED_OTP]")
        return cleaned
    }
}