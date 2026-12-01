package com.example.myapplication

object PiiSanitizer {
    fun sanitize(rawText: String): String {
        var cleaned = rawText
        cleaned = cleaned.replace(Regex("\\b\\d{4,6}\\b"), "[REDACTED_OTP]")
        cleaned = cleaned.replace(Regex("\\b[6-9]\\d{9}\\b"), "[REDACTED_PHONE]")
        cleaned = cleaned.replace(Regex("\\b\\d{9,18}\\b"), "[REDACTED_ACCOUNT]")
        return cleaned
    }
}