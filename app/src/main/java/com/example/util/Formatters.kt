package com.example.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

object Formatters {
    const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    const val HOUR_MILLIS = 60L * 60L * 1000L
    const val MINUTE_MILLIS = 60L * 1000L

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024.0 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        val df = if (index == 0) DecimalFormat("#0") else DecimalFormat("#0.#")
        return "${df.format(value)} ${units[index]}"
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "Unknown date"
        val formatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        return formatter.format(Date(millis))
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "Never"
        val formatter = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
        return formatter.format(Date(millis))
    }

    fun formatRelativeTime(
        millis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        if (millis <= 0L) return ""
        val diff = (nowMillis - millis).coerceAtLeast(0L)
        return when {
            diff < MINUTE_MILLIS -> "Just now"
            diff < HOUR_MILLIS -> "${diff / MINUTE_MILLIS}m ago"
            diff < DAY_MILLIS -> "${diff / HOUR_MILLIS}h ago"
            diff < 7L * DAY_MILLIS -> "${diff / DAY_MILLIS}d ago"
            else -> formatDate(millis)
        }
    }

    fun formatCountdown(
        expiresAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        isFavourite: Boolean = false,
        isPermanent: Boolean = false
    ): String {
        if (isPermanent) return "Saved permanently"
        if (isFavourite) return "Protected (Favourite)"
        val remaining = expiresAtMillis - nowMillis
        if (remaining <= 0L) return "Expired"
        val days = remaining / DAY_MILLIS
        val hours = (remaining % DAY_MILLIS) / HOUR_MILLIS
        val minutes = (remaining % HOUR_MILLIS) / MINUTE_MILLIS
        return when {
            days > 0L -> "${days}d ${hours}h left"
            hours > 0L -> "${hours}h ${minutes}m left"
            else -> "${max(1L, minutes)}m left"
        }
    }

    fun expiryFraction(
        savedAtMillis: Long,
        expiresAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Float {
        val total = (expiresAtMillis - savedAtMillis).coerceAtLeast(1L)
        val remaining = (expiresAtMillis - nowMillis).coerceIn(0L, total)
        return remaining.toFloat() / total.toFloat()
    }

    fun isExpiringSoon(
        expiresAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        isFavourite: Boolean = false,
        isPermanent: Boolean = false
    ): Boolean {
        if (isFavourite || isPermanent) return false
        val remaining = expiresAtMillis - nowMillis
        return remaining in 1L..DAY_MILLIS
    }

    fun mimeExtension(name: String, mimeType: String): String {
        val dot = name.lastIndexOf('.')
        if (dot in 1 until name.lastIndex) {
            return name.substring(dot + 1).uppercase(Locale.getDefault()).take(5)
        }
        return mimeType.substringAfter('/', "FILE").uppercase(Locale.getDefault()).take(5)
    }

    fun safeFileName(raw: String, fallbackExt: String): String {
        val ext = raw.substringAfterLast('.', "").lowercase(Locale.getDefault()).takeIf {
            raw.contains('.') && it.matches(Regex("[a-z0-9]{1,6}"))
        } ?: fallbackExt.lowercase(Locale.getDefault())
        val baseRaw = if (raw.contains('.')) raw.substringBeforeLast('.') else raw
        val base = baseRaw
            .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '-', '.')
            .ifEmpty { "status_${System.currentTimeMillis()}" }
        return "$base.$ext"
    }
}
