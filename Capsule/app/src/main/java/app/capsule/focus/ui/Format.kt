package app.capsule.focus.ui

import app.capsule.focus.domain.MINUTE_MS
import java.util.Locale

fun durationLabel(ms: Long): String {
    val minutes = ms.coerceAtLeast(0) / MINUTE_MS
    val remainder = minutes % 60
    return when {
        minutes == 0L && ms > 0 -> "<1m"
        minutes < 60 -> "${minutes}m"
        remainder == 0L -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${remainder}m"
    }
}

fun durationPaddedLabel(ms: Long): String {
    val minutes = ms.coerceAtLeast(0) / MINUTE_MS
    val hours = minutes / 60
    val remainder = minutes % 60
    return if (hours == 0L) "${minutes}m"
    else "${hours}h ${remainder.toString().padStart(2, '0')}m"
}

fun colonDurationLabel(ms: Long): String {
    val minutes = ms.coerceAtLeast(0) / MINUTE_MS
    return String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60)
}

fun timerLabel(ms: Long, roundUp: Boolean): String {
    val seconds = (ms.coerceAtLeast(0) + if (roundUp) 999 else 0) / 1_000
    val minutes = seconds / 60
    return if (minutes < 60) String.format(Locale.ROOT, "%02d:%02d", minutes, seconds % 60)
    else String.format(Locale.ROOT, "%d:%02d:%02d", minutes / 60, minutes % 60, seconds % 60)
}

fun scheduleLabel(minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)
