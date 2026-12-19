package com.khoinguyen.skyfidata.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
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
 * Widget 1x2 (1 cột x 2 hàng, dạng dọc), style Token Studio:
 * trên là vòng tròn tiến độ + số MB còn lại, dưới là đếm ngược ngày reset data.
 * Chạm widget = làm mới ngay. Toàn bộ vẽ bằng Canvas thành bitmap.
 */
class SkyFiTallWidgetProvider : AppWidgetProvider() {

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
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, SkyFiTallWidgetProvider::class.java))
            ids.forEach { render(context, mgr, it, refreshing = true) }
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.khoinguyen.skyfidata.action.WIDGET_REFRESH"

        // Token Studio palette
        private const val BG_TOP = 0xFF23242C.toInt()
        private const val BG_MID = 0xFF16161B.toInt()
        private const val BG_EDGE = 0xFF0F0F13.toInt()
        private const val BORDER = 0x1FFFFFFF
        private const val TRACK = 0xFF2B2C35.toInt()
        private const val ACCENT = 0xFFCABCA5.toInt()
        private const val BRONZE = 0xFFB6945F.toInt()
        private const val TEXT = 0xFFFBFBFE.toInt()
        private const val MUTED = 0xFF8F8F9D.toInt()
        private const val WARN_LIGHT = 0xFFFF667F.toInt()
        private const val WARN = 0xFFFF2357.toInt()

        /** Tâm vòng tròn cách mép trên widget 35dp (khớp layout_marginTop=20dp + spinner 30dp). */
        private const val RING_CENTER_DP = 35f
        private const val SPINNER_SIZE_DP = 30f

        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, SkyFiTallWidgetProvider::class.java))
            ids.forEach { render(context, mgr, it) }
        }

        private fun render(context: Context, mgr: AppWidgetManager, widgetId: Int, refreshing: Boolean = false) {
            val views = RemoteViews(context.packageName, R.layout.widget_skyfi_1x2)
            val pkg = Prefs.getPackage(context)
            val err = Prefs.getLastError(context)
            val msisdn = Prefs.getMsisdn(context)

            val density = context.resources.displayMetrics.density
            val opts = mgr.getAppWidgetOptions(widgetId)
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 66
            val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).takeIf { it > 0 } ?: 132
            val cwDp = wDp.coerceIn(44, 120)
            val chDp = hDp.coerceIn(96, 260)
            val pxW = (cwDp * density).toInt().coerceIn(96, 480)
            val pxH = (chDp * density).toInt().coerceIn(200, 900)

            val bitmap = drawTall(
                pxW = pxW,
                pxH = pxH,
                ringCy = RING_CENTER_DP * density,
                pkg = pkg,
                hasError = err != null,
                hasMsisdn = msisdn != null,
                refreshing = refreshing
            )
            views.setImageViewBitmap(R.id.w2Image, bitmap)
            views.setViewVisibility(R.id.w2Spinner, if (refreshing) View.VISIBLE else View.GONE)

            val desc = when {
                refreshing -> "SkyFi Data: đang làm mới"
                pkg != null -> {
                    val reset = Fmt.resetInfo(pkg.toDate)
                    "Còn ${Fmt.formatMb(pkg.remainDataMb)} / ${Fmt.formatMb(pkg.totalDataMb)}, reset ${reset?.countdown ?: "—"} (${reset?.date ?: "—"})"
                }
                msisdn == null -> "SkyFi Data: chưa cấu hình số"
                err != null -> "SkyFi Data: lỗi cập nhật"
                else -> "SkyFi Data: chưa có dữ liệu"
            }
            views.setContentDescription(R.id.widgetRoot, desc)

            if (msisdn != null) {
                val refreshIntent = Intent(context, SkyFiTallWidgetProvider::class.java).setAction(ACTION_WIDGET_REFRESH)
                val refreshPi = PendingIntent.getBroadcast(
                    context, 4, refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widgetRoot, refreshPi)
                views.setOnClickPendingIntent(R.id.w2Image, refreshPi)
            } else {
                val openIntent = Intent(context, MainActivity::class.java)
                val openPi = PendingIntent.getActivity(
                    context, 5, openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widgetRoot, openPi)
                views.setOnClickPendingIntent(R.id.w2Image, openPi)
            }

            mgr.updateAppWidget(widgetId, views)
        }

        private fun drawTall(
            pxW: Int,
            pxH: Int,
            ringCy: Float,
            pkg: PackageInfo?,
            hasError: Boolean,
            hasMsisdn: Boolean,
            refreshing: Boolean
        ): Bitmap {
            val w = pxW.toFloat()
            val h = pxH.toFloat()
            val cx = w / 2f
            val size = w
            val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)

            val low = pkg != null && pkg.totalDataMb > 0 && pkg.remainDataMb <= 500
            val fraction = if (pkg != null && pkg.totalDataMb > 0) {
                (pkg.remainDataMb.toDouble() / pkg.totalDataMb).coerceIn(0.0, 1.0).toFloat()
            } else 0f

            // 1. Card dọc bo tròn, nền gradient tối kiểu Token Studio + viền mảnh
            val margin = size * 0.03f
            val card = RectF(margin, margin, w - margin, h - margin)
            val corner = size * 0.42f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf(BG_TOP, BG_MID, BG_EDGE),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawRoundRect(card, corner, corner, bgPaint)

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = size * 0.012f
                color = BORDER
            }
            c.drawRoundRect(card, corner, corner, borderPaint)

            // 2. Vòng tròn tiến độ ở trên
            val ringR = size * 0.345f
            val stroke = size * 0.07f
            val oval = RectF(cx - ringR, ringCy - ringR, cx + ringR, ringCy + ringR)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                color = TRACK
            }
            c.drawCircle(cx, ringCy, ringR, trackPaint)

            val colors = if (low) intArrayOf(WARN_LIGHT, WARN, WARN_LIGHT) else intArrayOf(ACCENT, BRONZE, ACCENT)
            val sweep = SweepGradient(cx, ringCy, colors, floatArrayOf(0f, 0.5f, 1f)).apply {
                val m = Matrix()
                m.postRotate(-90f, cx, ringCy)
                setLocalMatrix(m)
            }

            // Đang tải: vòng cũ mờ đi, không vẽ chữ; spinner native quay ở tâm vòng
            if (refreshing) {
                if (pkg != null && fraction > 0f) {
                    val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = stroke
                        strokeCap = Paint.Cap.ROUND
                        shader = sweep
                        alpha = 70
                    }
                    c.drawArc(oval, -90f, 360f * fraction, false, dimPaint)
                }
                return bmp
            }

            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                shader = sweep
            }
            val glowPaint = Paint(arcPaint).apply {
                strokeWidth = stroke * 1.8f
                alpha = 70
                maskFilter = BlurMaskFilter(stroke * 0.85f, BlurMaskFilter.Blur.NORMAL)
            }
            if (pkg != null && fraction > 0f) {
                val sweepAngle = 360f * fraction
                c.drawArc(oval, -90f, sweepAngle, false, glowPaint)
                c.drawArc(oval, -90f, sweepAngle, false, arcPaint)
            }

            // 3. Số MB giữa vòng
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
                    hasError -> "Lỗi"
                    else -> "SkyFi"
                }
            }
            val valueColor = when {
                pkg == null -> MUTED
                low -> WARN_LIGHT
                else -> TEXT
            }
            val unitColor = when {
                pkg == null && hasError -> WARN_LIGHT
                pkg == null -> MUTED
                low -> WARN_LIGHT
                else -> ACCENT
            }
            val valueSize = if (value.length >= 4) size * 0.215f else size * 0.255f
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = valueColor
                textAlign = Paint.Align.CENTER
                textSize = valueSize
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            }
            val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = unitColor
                textAlign = Paint.Align.CENTER
                textSize = size * 0.095f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                letterSpacing = 0.12f
            }
            drawCentered(c, value, cx, ringCy - size * 0.065f, valuePaint)
            drawCentered(c, unit, cx, ringCy + size * 0.135f, unitPaint)

            // 4. Khối đếm ngược reset ở dưới vòng
            val reset = pkg?.let { Fmt.resetInfo(it.toDate) }
            val countText: String
            val dateText: String
            if (pkg != null) {
                countText = reset?.countdown ?: "—"
                dateText = reset?.date ?: "—"
            } else {
                countText = "—"
                dateText = when {
                    !hasMsisdn -> "Mở app để nhập số"
                    hasError -> "Lỗi cập nhật"
                    else -> "Chưa có dữ liệu"
                }
            }

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = MUTED
                textAlign = Paint.Align.CENTER
                textSize = size * 0.082f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                letterSpacing = 0.18f
            }
            val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (low) WARN_LIGHT else ACCENT
                textAlign = Paint.Align.CENTER
                textSize = if (countText.length > 5) size * 0.14f else size * 0.175f
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            }
            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = MUTED
                textAlign = Paint.Align.CENTER
                textSize = if (dateText.length > 10) size * 0.078f else size * 0.088f
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                letterSpacing = 0.04f
            }

            val labelH = size * 0.10f
            val countH = size * 0.20f
            val dateH = size * 0.11f
            val gap1 = size * 0.05f
            val gap2 = size * 0.03f
            val blockH = labelH + gap1 + countH + gap2 + dateH

            val regionTop = ringCy + ringR + stroke * 0.5f + size * 0.10f
            val regionBottom = h - margin
            val top = regionTop + ((regionBottom - regionTop) - blockH).coerceAtLeast(0f) / 2f

            drawCentered(c, "RESET SAU", cx, top + labelH / 2f, labelPaint)
            drawCentered(c, countText, cx, top + labelH + gap1 + countH / 2f, countPaint)
            drawCentered(c, dateText, cx, top + labelH + gap1 + countH + gap2 + dateH / 2f, datePaint)

            return bmp
        }

        private fun drawCentered(c: Canvas, text: String, cx: Float, centerY: Float, paint: Paint) {
            val fm = paint.fontMetrics
            c.drawText(text, cx, centerY - (fm.ascent + fm.descent) / 2f, paint)
        }
    }
}