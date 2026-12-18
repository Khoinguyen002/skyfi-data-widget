package com.khoinguyen.skyfidata.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.khoinguyen.skyfidata.data.Prefs
import com.khoinguyen.skyfidata.data.SkyFiApi
import com.khoinguyen.skyfidata.notify.Notifier
import com.khoinguyen.skyfidata.widget.SkyFiWidgetProvider

class RefreshWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val msisdn = Prefs.getMsisdn(ctx) ?: return Result.success()

        SkyFiApi.fetchPackage(msisdn)
            .onSuccess { pkg ->
                Prefs.savePackage(ctx, pkg)
                Prefs.setLastError(ctx, null)
                Notifier.maybeNotifyLowData(ctx, pkg)
            }
            .onFailure { e ->
                Prefs.setLastError(ctx, e.message ?: "Lỗi không xác định")
            }

        Prefs.setLastTry(ctx, System.currentTimeMillis())
        SkyFiWidgetProvider.updateAll(ctx)
        return Result.success()
    }
}