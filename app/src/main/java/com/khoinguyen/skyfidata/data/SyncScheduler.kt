package com.khoinguyen.skyfidata.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.khoinguyen.skyfidata.work.RefreshWorker
import java.util.concurrent.TimeUnit

object SyncScheduler {
    private const val PERIODIC_NAME = "skyfi_sync"
    private const val ONE_TIME_NAME = "skyfi_refresh_once"

    private fun constraints(): Constraints =
        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Đăng ký cập nhật nền mỗi 30 phút (WorkManager tối thiểu 15 phút). */
    fun ensurePeriodic(context: Context) {
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES)
            .setConstraints(constraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Cập nhật ngay lập tức (một lần). Không ràng buộc mạng để widget không bị kẹt trạng thái chờ. */
    fun refreshNow(context: Context) {
        val req = OneTimeWorkRequestBuilder<RefreshWorker>()
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(ONE_TIME_NAME, ExistingWorkPolicy.REPLACE, req)
    }
}