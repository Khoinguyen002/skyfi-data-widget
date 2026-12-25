package com.khoinguyen.skyfidata.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.khoinguyen.skyfidata.MainActivity
import com.khoinguyen.skyfidata.R
import com.khoinguyen.skyfidata.data.Prefs
import com.khoinguyen.skyfidata.data.SyncScheduler
import com.khoinguyen.skyfidata.util.Fmt

class SkyFiWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { render(context, appWidgetManager, it) }
        if (Prefs.getMsisdn(context) != null) SyncScheduler.ensurePeriodic(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            // Hiện trạng thái đang tải ngay; worker vẽ lại khi xong
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, SkyFiWidgetProvider::class.java))
            ids.forEach { render(context, mgr, it, refreshing = true) }
            SyncScheduler.refreshNow(context)
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.khoinguyen.skyfidata.action.WIDGET_REFRESH"

        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, SkyFiWidgetProvider::class.java))
            ids.forEach { render(context, mgr, it) }
            SkyFiSmallWidgetProvider.updateAll(context)
            SkyFiWideWidgetProvider.updateAll(context)
        }

        private fun render(
            context: Context,
            mgr: AppWidgetManager,
            widgetId: Int,
            refreshing: Boolean = false
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_skyfi)
            val pkg = Prefs.getPackage(context)
            val err = Prefs.getLastError(context)
            val msisdn = Prefs.getMsisdn(context)

            if (pkg == null) {
                views.setTextViewText(R.id.widgetPackage, "SkyFi Data")
                views.setTextViewText(R.id.widgetRemain, "—")
                views.setTextViewText(
                    R.id.widgetSub,
                    when {
                        msisdn == null -> "Mở app để nhập số SkyFi"
                        err != null -> "Lỗi: $err"
                        else -> "Chưa có dữ liệu"
                    }
                )
                // Indeterminate chỉ khi đang tải thật, không quay mãi ở trạng thái trống/lỗi
                views.setProgressBar(R.id.widgetProgress, 1000, 0, refreshing)
                views.setTextViewText(
                    R.id.widgetFooter,
                    if (refreshing) "Đang làm mới…" else "Chạm để mở app"
                )
                views.setTextColor(R.id.widgetRemain, context.getColor(R.color.accent))
            } else {
                views.setTextViewText(R.id.widgetPackage, pkg.packageName.ifBlank { "SkyFi" })
                views.setTextViewText(R.id.widgetRemain, Fmt.formatMb(pkg.remainDataMb))
                val used = (pkg.totalDataMb - pkg.remainDataMb).coerceAtLeast(0)
                val low = Fmt.isLowData(pkg.remainDataMb, pkg.totalDataMb)
                views.setTextViewText(
                    R.id.widgetSub,
                    "Tổng ${Fmt.formatMb(pkg.totalDataMb)} • đã dùng ${Fmt.formatMb(used)}" +
                        if (low) " • sắp hết data" else ""
                )
                val permille = if (pkg.totalDataMb > 0) {
                    ((pkg.remainDataMb.toDouble() / pkg.totalDataMb) * 1000).toInt().coerceIn(0, 1000)
                } else 0
                views.setProgressBar(R.id.widgetProgress, 1000, permille, refreshing)
                views.setTextColor(R.id.widgetRemain, context.getColor(if (low) R.color.warn else R.color.accent))
                val footer = if (refreshing) {
                    "Đang làm mới…"
                } else if (err != null) {
                    "Lỗi cập nhật • Hạn ${Fmt.prettyDateTime(pkg.toDate)}"
                } else {
                    "Hạn ${Fmt.prettyDateTime(pkg.toDate)} • Cập nhật ${Fmt.prettyTime(pkg.updatedAt)}"
                }
                views.setTextViewText(R.id.widgetFooter, footer)
            }

            val openIntent = Intent(context, MainActivity::class.java)
            val openPi = PendingIntent.getActivity(
                context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, openPi)

            if (msisdn != null) {
                val refreshIntent = Intent(context, SkyFiWidgetProvider::class.java).setAction(ACTION_WIDGET_REFRESH)
                val refreshPi = PendingIntent.getBroadcast(
                    context, 1, refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widgetRefresh, refreshPi)
            } else {
                views.setOnClickPendingIntent(R.id.widgetRefresh, openPi)
            }

            // Icon refresh mờ đi trong lúc tải để thấy đã nhận chạm
            views.setInt(
                R.id.widgetRefresh, "setColorFilter",
                if (refreshing) 0xFF55555F.toInt() else 0xFF8F8F9D.toInt()
            )

            mgr.updateAppWidget(widgetId, views)
        }
    }
}