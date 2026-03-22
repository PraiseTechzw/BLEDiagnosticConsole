package com.praisetechzw.meterprobe.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimestampUtils {
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())

    fun Long.toReadableTimestamp(): String {
        return dateFormat.format(Date(this))
    }

    fun Long.toRelativeSeconds(): String {
        val now = System.currentTimeMillis()
        val diff = (now - this) / 1000
        return if (diff < 1) "Just now" else "${diff}s ago"
    }
}
