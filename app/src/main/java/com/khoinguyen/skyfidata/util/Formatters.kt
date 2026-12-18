package com.khoinguyen.skyfidata.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Fmt {
    fun formatMb(mb: Long): String {
        if (mb >= 1024) {
            return if (mb % 1024 == 0L) "${mb / 1024} GB"
            else String.format(Locale.US, "%.2f GB", mb / 1024.0)
        }
        return "$mb MB"
    }

    fun prettyDateTime(raw: String): String {
        if (raw.isBlank()) return "—"
        return try {
            val d = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).parse(raw) ?: return raw
            SimpleDateFormat("HH:mm dd/MM/yyyy", Locale.US).format(d)
        } catch (e: Exception) {
            raw
        }
    }

    fun prettyTime(ts: Long): String {
        if (ts <= 0L) return "—"
        return SimpleDateFormat("HH:mm dd/MM", Locale.US).format(Date(ts))
    }
}