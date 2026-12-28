package app.sankalp.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun duration(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
}

private val clockFormat = DateTimeFormatter.ofPattern("h:mm a")
private val stampFormat = DateTimeFormatter.ofPattern("d MMM, h:mm a")

fun clockTime(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    .format(clockFormat)

fun timeStamp(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    .format(stampFormat)

fun span(millis: Long): String {
    val minutes = millis.coerceAtLeast(0) / 60_000
    return when {
        minutes == 0L -> "<1m"
        minutes < 2880 -> duration(minutes.toInt())
        minutes % 1440 < 60 -> "${minutes / 1440}d"
        else -> "${minutes / 1440}d ${minutes % 1440 / 60}h"
    }
}
