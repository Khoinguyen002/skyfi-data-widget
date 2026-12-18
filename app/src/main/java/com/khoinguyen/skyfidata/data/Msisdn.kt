package com.khoinguyen.skyfidata.data

/**
 * Chuẩn hoá số nhập tay về đúng định dạng API SkyFi cần:
 * bỏ dấu cách/ký tự lạ, bỏ tiền tố +84/84, bỏ số 0 đầu.
 * Ví dụ: "+84 129 876 5432" -> "1298765432", "01298765432" -> "1298765432".
 */
fun normalizeMsisdn(raw: String): String? {
    var s = raw.filter { it.isDigit() }
    if (s.length > 9 && s.startsWith("84")) s = s.substring(2)
    if (s.startsWith("0")) s = s.substring(1)
    return if (s.length in 8..11) s else null
}