package com.example.timetolearn.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatHoursMinutes(totalMinutes: Long): String {
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return String.format(Locale.getDefault(), "%02dH %02dM", hours, minutes)
}

fun formatDateTime(epochMillis: Long): String {
    val formatter = SimpleDateFormat("dd-MM-yy HH:mm", Locale.getDefault())
    return formatter.format(Date(epochMillis))
}

fun formatElapsed(elapsedMillis: Long): String {
    val safeElapsedMillis = elapsedMillis.coerceAtLeast(0L)
    val totalSeconds = safeElapsedMillis / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val centiseconds = (safeElapsedMillis % 1000L) / 10L
    return String.format(Locale.getDefault(), "%02d:%02d:%02d.%02d", hours, minutes, seconds, centiseconds)
}
