package com.khoinguyen.skyfidata.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ResetInfo(val countdown: String, val date: String)

object Fmt {
    private val viLocale = Locale("vi", "VN")

    /** Số có dấu phân cách nghìn kiểu Việt: 3698 -> "3.698". */
    fun grouped(value: Long): String = String.format(viLocale, "%,d", value)

    /** Mọi nơi hiển thị thống nhất đơn vị MB. */
    fun formatMb(mb: Long): String = "${grouped(mb)} MB"

    /** Sắp hết: còn <= 500 MB và đã dùng một phần gói (gói đầy 100% không cảnh báo). */
    fun isLowData(remainMb: Long, totalMb: Long): Boolean =
        totalMb > 0 && remainMb in 0..500 && remainMb < totalMb

    /** Tách giá trị và đơn vị cho widget: 4096 -> ("4.096", "MB"). */
    fun splitData(mb: Long): Pair<String, String> = grouped(mb) to "MB"

    private fun parseApiDateTime(raw: String): Date? = try {
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).parse(raw)
    } catch (e: Exception) {
        null
    }

    /**
     * Đếm ngược tới mốc reset (toDate của API).
     * Ví dụ: còn 29 ngày 5 giờ -> countdown "29 ngày", date "17/01/2027".
     */
    fun resetInfo(toDate: String, now: Long = System.currentTimeMillis()): ResetInfo? {
        if (toDate.isBlank()) return null
        val d = parseApiDateTime(toDate) ?: return null
        val diff = d.time - now
        val text = when {
            diff <= 0L -> "hôm nay"
            diff >= 86_400_000L -> "${diff / 86_400_000L} ngày"
            diff >= 3_600_000L -> "${diff / 3_600_000L} giờ"
            else -> "${(diff / 60_000L).coerceAtLeast(1L)} phút"
        }
        val date = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(d)
        return ResetInfo(text, date)
    }

    fun prettyDateTime(raw: String): String {
        if (raw.isBlank()) return "—"
        val d = parseApiDateTime(raw) ?: return raw
        return SimpleDateFormat("HH:mm dd/MM/yyyy", Locale.US).format(d)
    }

    fun prettyTime(ts: Long): String {
        if (ts <= 0L) return "—"
        return SimpleDateFormat("HH:mm dd/MM", Locale.US).format(Date(ts))
    }
}