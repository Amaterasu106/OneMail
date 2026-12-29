package com.onemail.app.ui.components

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
private val MONTH_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val FULL_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd/yy", Locale.getDefault())

fun formatEmailTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val zdt = Instant.ofEpochMilli(epochMs).atZone(zone)
    val msgDate = zdt.toLocalDate()
    val today = LocalDate.now(zone)

    return when {
        msgDate == today -> TIME_FMT.format(zdt)
        msgDate == today.minusDays(1) -> "Yesterday"
        msgDate.year == today.year -> MONTH_DAY_FMT.format(zdt)
        else -> FULL_DATE_FMT.format(zdt)
    }
}

fun formatByteSize(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun extractInitials(name: String, email: String): String {
    val source = name.ifBlank { email.substringBefore("@") }.trim()
    if (source.isBlank()) return "?"
    val parts = source.split(Regex("\\s+")).filter { it.isNotBlank() }
    return if (parts.size >= 2) {
        "${parts.first().first().uppercaseChar()}${parts.last().first().uppercaseChar()}"
    } else {
        source.take(2).uppercase()
    }
}
