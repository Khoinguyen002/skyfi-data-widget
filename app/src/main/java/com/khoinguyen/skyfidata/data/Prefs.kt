package com.khoinguyen.skyfidata.data

import android.content.Context
import org.json.JSONObject

/** Lưu số thuê bao, kết quả gần nhất và trạng thái đồng bộ vào SharedPreferences. */
object Prefs {
    private const val FILE = "skyfi_prefs"
    private const val KEY_MSISDN = "msisdn"
    private const val KEY_PKG = "pkg_json"
    private const val KEY_LAST_ERROR = "last_error"
    private const val KEY_LAST_TRY = "last_try"
    private const val KEY_ALERT_KEY = "alert_key"

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun getMsisdn(c: Context): String? =
        sp(c).getString(KEY_MSISDN, null)?.takeIf { it.isNotBlank() }

    fun setMsisdn(c: Context, value: String) {
        sp(c).edit().putString(KEY_MSISDN, value).apply()
    }

    fun getPackage(c: Context): PackageInfo? {
        val raw = sp(c).getString(KEY_PKG, null) ?: return null
        return try {
            val o = JSONObject(raw)
            PackageInfo(
                msisdn = o.optString("msisdn"),
                packageName = o.optString("packageName"),
                fromDate = o.optString("fromDate"),
                toDate = o.optString("toDate"),
                remainDataMb = o.optLong("remainDataMb"),
                totalDataMb = o.optLong("totalDataMb"),
                remainVoice = o.optLong("remainVoice"),
                totalVoice = o.optLong("totalVoice"),
                remainSms = o.optLong("remainSms"),
                totalSms = o.optLong("totalSms"),
                isMain = o.optInt("isMain"),
                updatedAt = o.optLong("updatedAt")
            )
        } catch (e: Exception) {
            null
        }
    }

    fun savePackage(c: Context, p: PackageInfo) {
        val o = JSONObject()
            .put("msisdn", p.msisdn)
            .put("packageName", p.packageName)
            .put("fromDate", p.fromDate)
            .put("toDate", p.toDate)
            .put("remainDataMb", p.remainDataMb)
            .put("totalDataMb", p.totalDataMb)
            .put("remainVoice", p.remainVoice)
            .put("totalVoice", p.totalVoice)
            .put("remainSms", p.remainSms)
            .put("totalSms", p.totalSms)
            .put("isMain", p.isMain)
            .put("updatedAt", p.updatedAt)
        sp(c).edit().putString(KEY_PKG, o.toString()).apply()
    }

    fun getLastError(c: Context): String? =
        sp(c).getString(KEY_LAST_ERROR, null)?.takeIf { it.isNotBlank() }

    fun setLastError(c: Context, msg: String?) {
        val e = sp(c).edit()
        if (msg == null) e.remove(KEY_LAST_ERROR) else e.putString(KEY_LAST_ERROR, msg)
        e.apply()
    }

    fun getLastTry(c: Context): Long = sp(c).getLong(KEY_LAST_TRY, 0L)

    fun setLastTry(c: Context, ts: Long) {
        sp(c).edit().putLong(KEY_LAST_TRY, ts).apply()
    }

    fun getAlertKey(c: Context): String? = sp(c).getString(KEY_ALERT_KEY, null)

    fun setAlertKey(c: Context, key: String?) {
        val e = sp(c).edit()
        if (key == null) e.remove(KEY_ALERT_KEY) else e.putString(KEY_ALERT_KEY, key)
        e.apply()
    }
}