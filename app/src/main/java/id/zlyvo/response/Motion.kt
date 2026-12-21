package id.zlyvo.response

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun formatTimestamp(timestamp: Long): String {
    val zone = ZoneId.systemDefault()
    val dateTime = Instant.ofEpochMilli(timestamp).atZone(zone)
    return if (dateTime.toLocalDate() == LocalDate.now(zone)) {
        dateTime.format(DateTimeFormatter.ofPattern("HH:mm"))
    } else {
        dateTime.format(DateTimeFormatter.ofPattern("dd MMM HH:mm"))
    }
}

internal fun compactCount(n: Int): String {
    if (n < 1000) return n.toString()
    var unit = 1000L
    for (suffix in listOf("K", "M", "B")) {
        val tenths = (n * 10L + unit / 2) / unit
        if (tenths < 10000) {
            val decimal = if (tenths % 10 == 0L) "" else ".${tenths % 10}"
            return "${tenths / 10}$decimal$suffix"
        }
        unit *= 1000
    }
    return n.toString()
}
