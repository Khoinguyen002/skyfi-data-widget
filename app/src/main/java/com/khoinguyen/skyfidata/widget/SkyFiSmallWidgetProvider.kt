package com.khoinguyen.skyfidata.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.view.View
import android.widget.RemoteViews
import com.khoinguyen.skyfidata.MainActivity
import com.khoinguyen.skyfidata.R
import com.khoinguyen.skyfidata.data.PackageInfo
import com.khoinguyen.skyfidata.data.Prefs
import com.khoinguyen.skyfidata.data.SyncScheduler
import com.khoinguyen.skyfidata.util.Fmt

/**
 * Widget 1x1 hình tròn, style Token Studio: nền tối gradient, vòng tiến độ
 * champagne -> bronze, số MB còn lại ở giữa. Toàn bộ được vẽ bằng Canvas
 * thành bitmap rồi đưa vào ImageView (RemoteViews không hỗ trợ custom view).
 * Chạm widget = làm mới ngay; chưa cấu hình số thì mở app.
 */
class SkyFiSmallWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { render(context, appWidgetManager, it) }
        if (Prefs.getMsisdn(context) != null) SyncScheduler.ensurePeriodic(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        render(context, appWidgetManager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            SyncScheduler.refreshNow(context)
            // Hiện trạng thái đang tải ngay lập tức; worker sẽ vẽ lại khi xong.
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, SkyFiSmallWidgetProvider::class.java))
            ids.forEach { render(context, mgr, it, refreshing = true) }
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.khoinguyen.skyfidata.action.WIDGET_REFRESH"

        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, SkyFiSmallWidgetProvider::class.java))
            ids.forEach { render(context, mgr, it) }
        }

        private fun render(context: Context, mgr: AppWidgetManager, widgetId: Int, refreshing: Boolean = false) {
            val views = RemoteViews(context.packageName, R.layout.widget_skyfi_1x1)
            val pkg = Prefs.getPackage(context)
            val err = Prefs.getLastError(context)
            val msisdn = Prefs.getMsisdn(context)

            val density = context.resources.displayMetrics.density
            val opts = mgr.getAppWidgetOptions(widgetId)
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val sideDp = minOf(if (wDp > 0) wDp else 66, if (hDp > 0) hDp else 66)
                .coerceIn(44, 160)
            val px = (sideDp * density).toInt().coerceIn(96, 512)

            val bitmap = drawCircle(context, px, pkg, err != null, msisdn != null, refreshing)
            views.setImageViewBitmap(R.id.w1Image, bitmap)
            // Spinner indeterminate thật (ProgressBar native, launcher tự xoay)
            views.setViewVisibility(R.id.w1Spinner, if (refreshing) View.VISIBLE else View.GONE)

            val desc = when {
                refreshing -> context.getString(R.string.widget_desc_refreshing)
                pkg != null && err != null -> context.getString(
                    R.string.widget_desc_remain_error_format,
                    Fmt.formatMb(pkg.remainDataMb), Fmt.formatMb(pkg.totalDataMb)
                )
                pkg != null -> context.getString(
                    R.string.widget_desc_remain_format,
                    Fmt.formatMb(pkg.remainDataMb), Fmt.formatMb(pkg.totalDataMb),
                    pkg.packageName
                )
                msisdn == null -> context.getString(R.string.widget_desc_no_number)
                err != null -> context.getString(R.string.widget_desc_error)
                else -> context.getString(R.string.widget_desc_no_data)
            }
            views.setContentDescription(R.id.widgetRoot, desc)

            if (msisdn != null && err == null) {
                // Chạm widget = làm mới ngay; đang lỗi thì chạm mở app để xử lý
                val refreshIntent = Intent(context, SkyFiSmallWidgetProvider::class.java).setAction(ACTION_WIDGET_REFRESH)
                val refreshPi = PendingIntent.getBroadcast(
                    context, 3, refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widgetRoot, refreshPi)
                views.setOnClickPendingIntent(R.id.w1Image, refreshPi)
            } else {
                // Chưa có số thì mở app để nhập
                val openIntent = Intent(context, MainActivity::class.java)
                val openPi = PendingIntent.getActivity(
                    context, 2, openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widgetRoot, openPi)
                views.setOnClickPendingIntent(R.id.w1Image, openPi)
            }

            mgr.updateAppWidget(widgetId, views)
        }

        private fun drawCircle(
            context: Context,
            px: Int,
            pkg: PackageInfo?,
            hasError: Boolean,
            hasMsisdn: Boolean,
            refreshing: Boolean
        ): Bitmap {
            val palette = WidgetPalette.from(context)
            val size = px.toFloat()
            val cx = size / 2f
            val cy = size / 2f
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)

            val low = pkg != null && Fmt.isLowData(pkg.remainDataMb, pkg.totalDataMb)
            val fraction = if (pkg != null && pkg.totalDataMb > 0) {
                (pkg.remainDataMb.toDouble() / pkg.totalDataMb).coerceIn(0.0, 1.0).toFloat()
            } else 0f

            // 1. Nền tròn: radial gradient tối kiểu Token Studio + viền mảnh
            val bgRadius = size * 0.485f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy * 0.82f, bgRadius * 1.15f,
                    intArrayOf(palette.bgTop, palette.bgMid, palette.bgEdge),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawCircle(cx, cy, bgRadius, bgPaint)

            // Clip vòng + glow + chữ trong hình tròn để không lem ra ngoài viền
            val bgPath = Path().apply { addCircle(cx, cy, bgRadius, Path.Direction.CW) }
            c.save()
            c.clipPath(bgPath)

            // 2. Vòng track
            val ringRadius = size * 0.395f
            val stroke = size * 0.072f
            val oval = RectF(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                color = palette.track
            }
            c.drawCircle(cx, cy, ringRadius, trackPaint)

            // 3. Vòng tiến độ: sweep gradient champagne -> bronze (hoặc đỏ khi sắp hết)
            val colors = if (low) {
                intArrayOf(palette.warnLight, palette.warn, palette.warnLight)
            } else {
                intArrayOf(palette.accent, palette.bronze, palette.accent)
            }
            val sweep = SweepGradient(cx, cy, colors, floatArrayOf(0f, 0.5f, 1f)).apply {
                val m = Matrix()
                m.postRotate(-90f, cx, cy)
                setLocalMatrix(m)
            }

            // Đang tải: vòng + chữ cũ mờ đi (không biến mất), spinner native nằm giữa
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                shader = sweep
                alpha = if (refreshing) 70 else 255
            }

            // Vòng nét sắc, không glow để không bị "lem" ra ngoài
            if (pkg != null && fraction > 0f) {
                val sweepAngle = 360f * fraction
                c.drawArc(oval, -90f, sweepAngle, false, arcPaint)
            }

            // 4. Text giữa vòng (đơn vị luôn là MB)
            val value: String
            val unit: String
            if (pkg != null) {
                val data = Fmt.splitData(pkg.remainDataMb)
                value = data.first
                unit = data.second
            } else {
                value = "—"
                unit = when {
                    !hasMsisdn -> "SkyFi"
                    hasError -> context.getString(R.string.widget_error_short)
                    else -> "SkyFi"
                }
            }

            val valueColor = when {
                pkg == null -> palette.muted
                low -> palette.warnLight
                else -> palette.text
            }
            val unitColor = when {
                hasError -> palette.warnLight
                pkg == null -> palette.muted
                low -> palette.warnLight
                else -> palette.accent
            }

            val valueSize = if (value.length >= 4) size * 0.225f else size * 0.265f
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = valueColor
                textAlign = Paint.Align.CENTER
                textSize = valueSize
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                fontFeatureSettings = "tnum"
                alpha = if (refreshing) 110 else 255
            }
            val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = unitColor
                alpha = if (refreshing) 110 else 255
                textAlign = Paint.Align.CENTER
                textSize = size * 0.098f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                letterSpacing = 0.12f
            }

            val vFm = valuePaint.fontMetrics
            val vCenterY = cy - size * 0.065f
            c.drawText(value, cx, vCenterY - (vFm.ascent + vFm.descent) / 2f, valuePaint)

            val uFm = unitPaint.fontMetrics
            val uCenterY = cy + size * 0.135f
            c.drawText(unit, cx, uCenterY - (uFm.ascent + uFm.descent) / 2f, unitPaint)

            // Data cũ + lỗi cập nhật: chấm đỏ phía trên để không trông như data mới
            if (pkg != null && hasError && !refreshing) {
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.warnLight }
                c.drawCircle(cx, cy - size * 0.315f, size * 0.032f, dotPaint)
            }

            c.restore()
            drawBorder(c, cx, cy, bgRadius, size, palette)
            return bmp
        }

        /** Viền mảnh vẽ sau cùng để luôn sắc nét, không bị glow/vòng đè lên. */
        private fun drawBorder(
            c: Canvas, cx: Float, cy: Float, bgRadius: Float, size: Float,
            palette: WidgetPalette
        ) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = size * 0.012f
                color = palette.border
            }
            c.drawCircle(cx, cy, bgRadius - borderPaint.strokeWidth / 2f, borderPaint)
        }
    }
}