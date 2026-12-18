package com.khoinguyen.skyfidata.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.khoinguyen.skyfidata.MainActivity
import com.khoinguyen.skyfidata.R
import com.khoinguyen.skyfidata.data.Prefs
import com.khoinguyen.skyfidata.data.SyncScheduler
import com.khoinguyen.skyfidata.util.Fmt

/** Widget 1x1 gọn: chỉ hiện số data còn lại + đơn vị + thanh progress mảnh. */
class SkyFiSmallWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { render(context, appWidgetManager, it) }
        if (Prefs.getMsisdn(context) != null) SyncScheduler.ensurePeriodic(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            SyncScheduler.refreshNow(context)
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.khoinguyen.skyfidata.action.WIDGET_REFRESH"

        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, SkyFiSmallWidgetProvider::class.java))
            ids.forEach { render(context, mgr, it) }
        }

        private fun render(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_skyfi_1x1)
            val pkg = Prefs.getPackage(context)
            val err = Prefs.getLastError(context)
            val msisdn = Prefs.getMsisdn(context)

            if (pkg == null) {
                views.setTextViewText(R.id.w1Value, "—")
                views.setTextViewText(
                    R.id.w1Unit,
                    when {
                        msisdn == null -> "SkyFi"
                        err != null -> "Lỗi"
                        else -> "SkyFi"
                    }
                )
                views.setTextColor(R.id.w1Value, context.getColor(R.color.accent))
                views.setViewVisibility(R.id.w1Progress, View.GONE)
            } else {
                val (value, unit) = Fmt.splitData(pkg.remainDataMb)
                views.setTextViewText(R.id.w1Value, value)
                views.setTextViewText(R.id.w1Unit, unit)
                val low = pkg.totalDataMb > 0 && pkg.remainDataMb <= 500
                views.setTextColor(R.id.w1Value, context.getColor(if (low) R.color.warn else R.color.accent))
                val permille = if (pkg.totalDataMb > 0) {
                    ((pkg.remainDataMb.toDouble() / pkg.totalDataMb) * 1000).toInt().coerceIn(0, 1000)
                } else 0
                views.setViewVisibility(R.id.w1Progress, View.VISIBLE)
                views.setProgressBar(R.id.w1Progress, 1000, permille, false)
            }

            val openIntent = Intent(context, MainActivity::class.java)
            val openPi = PendingIntent.getActivity(
                context, 2, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, openPi)

            if (msisdn != null) {
                val refreshIntent = Intent(context, SkyFiSmallWidgetProvider::class.java).setAction(ACTION_WIDGET_REFRESH)
                val refreshPi = PendingIntent.getBroadcast(
                    context, 3, refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.w1Refresh, refreshPi)
            } else {
                views.setOnClickPendingIntent(R.id.w1Refresh, openPi)
            }

            mgr.updateAppWidget(widgetId, views)
        }
    }
}