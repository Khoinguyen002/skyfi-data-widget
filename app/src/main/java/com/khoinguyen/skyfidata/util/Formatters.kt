package com.khoinguyen.skyfidata.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Fmt {
    /** Mọi nơi hiển thị thống nhất đơn vị MB. */
    fun formatMb(mb: Long): String = "$mb MB"

    /** Tách giá trị và đơn vị cho widget 1x1: 4096 -> ("4096", "MB"). */
    fun splitData(mb: Long): Pair<String, String> = mb.toString() to "MB"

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