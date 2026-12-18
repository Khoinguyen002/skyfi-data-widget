package com.khoinguyen.skyfidata.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * API nội bộ của app SkyFi (không cần đăng nhập):
 * GET https://bss-api.skyfi.pro/api/bss/app/get-current-package/{msisdn}
 * msisdn dạng 1298765432 (không có 0 đầu, không có 84).
 */
object SkyFiApi {
    private const val BASE = "https://bss-api.skyfi.pro/api/bss/app/get-current-package/"

    suspend fun fetchPackage(msisdn: String): Result<PackageInfo> = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(BASE + msisdn).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SkyFiDataWidget/1.0")
            }
            try {
                val httpCode = conn.responseCode
                val stream = if (httpCode in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (httpCode !in 200..299) {
                    return@withContext Result.failure(IOException("HTTP $httpCode"))
                }
                val json = JSONObject(body)
                val apiCode = json.optInt("code", -1)
                val message = json.optString("message", "")
                if (apiCode != 200) {
                    return@withContext Result.failure(IOException(message.ifBlank { "Lỗi API ($apiCode)" }))
                }
                val arr = json.optJSONArray("result")
                if (arr == null || arr.length() == 0) {
                    return@withContext Result.failure(IOException("Không tìm thấy gói cước cho số này"))
                }

                // Ưu tiên gói chính (is_main = 1), nếu không có thì lấy phần tử đầu.
                var chosen: JSONObject? = null
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (o.optInt("is_main", 0) == 1) {
                        chosen = o
                        break
                    }
                    if (chosen == null) chosen = o
                }
                val o = chosen ?: return@withContext Result.failure(IOException("Không có dữ liệu gói cước"))

                Result.success(
                    PackageInfo(
                        msisdn = msisdn,
                        packageName = o.optString("packageName").ifBlank { o.optString("name") },
                        fromDate = o.optString("fromDate"),
                        toDate = o.optString("toDate"),
                        remainDataMb = o.optString("remainData").toDoubleOrNull()?.toLong() ?: 0L,
                        totalDataMb = o.optString("totalData").toDoubleOrNull()?.toLong() ?: 0L,
                        remainVoice = o.optString("remainVoice").toDoubleOrNull()?.toLong() ?: 0L,
                        totalVoice = o.optString("totalVoice").toDoubleOrNull()?.toLong() ?: 0L,
                        remainSms = o.optString("remainSms").toDoubleOrNull()?.toLong() ?: 0L,
                        totalSms = o.optString("totalSms").toDoubleOrNull()?.toLong() ?: 0L,
                        isMain = o.optInt("is_main", 0),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "Lỗi mạng", e))
        }
    }
}