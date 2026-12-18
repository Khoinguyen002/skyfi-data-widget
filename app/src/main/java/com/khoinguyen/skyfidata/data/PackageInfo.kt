package com.khoinguyen.skyfidata.data

/** Gói cước hiện tại của thuê bao SkyFi, đã chuẩn hoá từ API. */
data class PackageInfo(
    val msisdn: String,
    val packageName: String,
    val fromDate: String,
    val toDate: String,
    val remainDataMb: Long,
    val totalDataMb: Long,
    val remainVoice: Long,
    val totalVoice: Long,
    val remainSms: Long,
    val totalSms: Long,
    val isMain: Int,
    val updatedAt: Long
)