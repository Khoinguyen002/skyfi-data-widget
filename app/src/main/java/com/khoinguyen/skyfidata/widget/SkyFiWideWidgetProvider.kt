package com.khoinguyen.skyfidata.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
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
 * Widget 2x1 (2 cột x 1 hàng, dạng ngang), style Token Studio:
 * trái là vòng tròn tiến độ + số MB còn lại, phải là đếm ngược ngày reset data.
 * Chạm widget = làm mới ngay. Toàn bộ vẽ bằng Canvas thành bitmap.
 */
class SkyFiWideWidgetProvider : AppWidgetProvider() {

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
            val ids = mgr.getAppWidgetIds(ComponentName(context, SkyFiWideWidgetProvider::class.java))
            ids.forEach { render(context, mgr, it, refreshing = true) }
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.khoinguyen.skyfidata.action.WIDGET_REFRESH"

        private const val SPINNER_DP = 30f

        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, SkyFiWideWidgetProvider::class.java))
            ids.forEach { render(context, mgr, it) }
        }

        private fun render(context: Context, mgr: AppWidgetManager, widgetId: Int, refreshing: Boolean = false) {
            val views = RemoteViews(context.packageName, R.layout.widget_skyfi_2x1)
            val pkg = Prefs.getPackage(context)
            val err = Prefs.getLastError(context)
            val msisdn = Prefs.getMsisdn(context)

            val density = context.resources.displayMetrics.density
            val opts = mgr.getAppWidgetOptions(widgetId)
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 140
            val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).takeIf { it > 0 } ?: 66
            val cwDp = wDp.coerceIn(100, 320)
            val chDp = hDp.coerceIn(44, 140)
            val pxW = (cwDp * density).toInt().coerceIn(200, 1000)
            val pxH = (chDp * density).toInt().coerceIn(96, 480)

            // Vòng tròn đồng tâm với đầu bo tròn bên trái của card (tâm = h/2)
            val ringCx = pxH / 2f
            val bitmap = drawWide(
                context = context,
                pxW = pxW,
                pxH = pxH,
                ringCx = ringCx,
                pkg = pkg,
                hasError = err != null,
                hasMsisdn = msisdn != null,
                refreshing = refreshing
            )
            views.setImageViewBitmap(R.id.w2Image, bitmap)
            views.setViewVisibility(R.id.w2Spinner, if (refreshing) View.VISIBLE else View.GONE)
            // Đặt spinner đúng tâm vòng tròn theo chiều ngang
            val spinnerHalf = SPINNER_DP * density / 2f
            val spinnerLeft = (ringCx - spinnerHalf).coerceAtLeast(0f).toInt()
            views.setViewPadding(R.id.w2SpinnerHolder, spinnerLeft, 0, 0, 0)

            val desc = when {
                refreshing -> context.getString(R.string.widget_desc_refreshing)
                pkg != null -> {
                    val reset = Fmt.resetInfo(pkg.toDate)
                    context.getString(
                        R.string.widget_desc_reset_format,
                        Fmt.formatMb(pkg.remainDataMb), Fmt.formatMb(pkg.totalDataMb),
                        reset?.countdown ?: "—", reset?.date ?: "—"
                    ) + if (err != null) {
                        context.getString(R.string.widget_desc_error_suffix)
                    } else ""
                }
                msisdn == null -> context.getString(R.string.widget_desc_no_number)
                err != null -> context.getString(R.string.widget_desc_error)
                else -> context.getString(R.string.widget_desc_no_data)
            }
            views.setContentDescription(R.id.widgetRoot, desc)

            val openIntent = Intent(context, MainActivity::class.java)
            val openPi = PendingIntent.getActivity(
                context, 5, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (msisdn != null) {
                // Trái (vòng tròn) = làm mới, phải (đếm ngược) = mở app
                val refreshIntent = Intent(context, SkyFiWideWidgetProvider::class.java).setAction(ACTION_WIDGET_REFRESH)
                val refreshPi = PendingIntent.getBroadcast(
                    context, 4, refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widgetRoot, refreshPi)
                views.setOnClickPendingIntent(R.id.w2Image, refreshPi)
                views.setOnClickPendingIntent(R.id.w2RefreshZone, refreshPi)
                views.setOnClickPendingIntent(R.id.w2OpenZone, openPi)
            } else {
                views.setOnClickPendingIntent(R.id.widgetRoot, openPi)
                views.setOnClickPendingIntent(R.id.w2Image, openPi)
                views.setOnClickPendingIntent(R.id.w2RefreshZone, openPi)
                views.setOnClickPendingIntent(R.id.w2OpenZone, openPi)
            }

            mgr.updateAppWidget(widgetId, views)
        }

        private fun drawWide(
            context: Context,
            pxW: Int,
            pxH: Int,
            ringCx: Float,
            pkg: PackageInfo?,
            hasError: Boolean,
            hasMsisdn: Boolean,
            refreshing: Boolean
        ): Bitmap {
            val palette = WidgetPalette.from(context)
            val w = pxW.toFloat()
            val h = pxH.toFloat()
            val cy = h / 2f
            val size = h
            val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)

            val low = pkg != null && Fmt.isLowData(pkg.remainDataMb, pkg.totalDataMb)
            val fraction = if (pkg != null && pkg.totalDataMb > 0) {
                (pkg.remainDataMb.toDouble() / pkg.totalDataMb).coerceIn(0.0, 1.0).toFloat()
            } else 0f

            // 1. Card ngang bo tròn kiểu capsule: bán kính góc = nửa chiều cao card → đồng đều 4 góc
            val margin = size * 0.03f
            val card = RectF(margin, margin, w - margin, h - margin)
            val corner = (h - 2f * margin) / 2f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w, h,
                    intArrayOf(palette.bgTop, palette.bgMid, palette.bgEdge),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawRoundRect(card, corner, corner, bgPaint)

            // Clip vòng + glow + chữ trong card để không lem ra ngoài viền
            val cardPath = Path().apply { addRoundRect(card, corner, corner, Path.Direction.CW) }
            c.save()
            c.clipPath(cardPath)

            // 2. Vòng tròn tiến độ bên trái, đồng tâm với đầu capsule bên trái
            val ringR = h * 0.383f
            val stroke = h * 0.07f
            val oval = RectF(ringCx - ringR, cy - ringR, ringCx + ringR, cy + ringR)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                color = palette.track
            }
            c.drawCircle(ringCx, cy, ringR, trackPaint)

            val colors = if (low) intArrayOf(palette.warnLight, palette.warn, palette.warnLight) else intArrayOf(palette.accent, palette.bronze, palette.accent)
            val sweep = SweepGradient(ringCx, cy, colors, floatArrayOf(0f, 0.5f, 1f)).apply {
                val m = Matrix()
                m.postRotate(-90f, ringCx, cy)
                setLocalMatrix(m)
            }

            // Đang tải: vòng + chữ cũ mờ đi (không biến mất), spinner native quay ở tâm vòng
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
            val valueSize = if (value.length >= 4) h * 0.21f else h * 0.25f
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
                textAlign = Paint.Align.CENTER
                textSize = h * 0.095f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                letterSpacing = 0.12f
                alpha = if (refreshing) 110 else 255
            }
            drawCentered(c, value, ringCx, cy - h * 0.065f, valuePaint)
            drawCentered(c, unit, ringCx, cy + h * 0.14f, unitPaint)

            // 4. Khối đếm ngược reset bên phải
            val reset = pkg?.let { Fmt.resetInfo(it.toDate) }
            val countText: String
            val dateText: String
            if (pkg != null) {
                countText = reset?.countdown ?: "—"
                dateText = (reset?.date ?: "—") + when {
                    hasError -> context.getString(R.string.widget_error_suffix)
                    low -> context.getString(R.string.widget_low_suffix)
                    else -> ""
                }
            } else {
                countText = "—"
                dateText = when {
                    !hasMsisdn -> context.getString(R.string.widget_enter_number)
                    hasError -> context.getString(R.string.widget_error_update)
                    else -> context.getString(R.string.no_data)
                }
            }

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.muted
                alpha = if (refreshing) 110 else 255
                textAlign = Paint.Align.LEFT
                textSize = h * 0.10f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                letterSpacing = 0.16f
            }
            val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (low) palette.warnLight else palette.accent
                alpha = if (refreshing) 110 else 255
                textAlign = Paint.Align.LEFT
                textSize = if (countText.length > 5) h * 0.175f else h * 0.235f
                typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
                fontFeatureSettings = "tnum"
            }
            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (pkg != null && hasError) palette.warnLight else palette.muted
                alpha = if (refreshing) 110 else 255
                textAlign = Paint.Align.LEFT
                textSize = h * 0.115f
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                letterSpacing = 0.03f
            }

            val textLeft = ringCx + ringR + stroke * 0.5f + h * 0.085f
            val maxTextW = (w - margin * 2f - textLeft).coerceAtLeast(h * 0.4f)

            val labelH = h * 0.12f
            val countH = h * 0.25f
            val dateH = h * 0.13f
            val gap1 = h * 0.035f
            val gap2 = h * 0.02f
            val blockH = labelH + gap1 + countH + gap2 + dateH
            val top = cy - blockH / 2f

            drawFitLeft(c, context.getString(R.string.widget_reset_label), textLeft, top + labelH / 2f, labelPaint, maxTextW)
            drawFitLeft(c, countText, textLeft, top + labelH + gap1 + countH / 2f, countPaint, maxTextW)
            drawFitLeft(c, dateText, textLeft, top + labelH + gap1 + countH + gap2 + dateH / 2f, datePaint, maxTextW)

            c.restore()
            drawCardBorder(c, card, corner, size, palette)
            return bmp
        }

        /** Viền card vẽ sau cùng, nằm trọn bên trong mép card, không bị ring/glow đè. */
        private fun drawCardBorder(
            c: Canvas, card: RectF, corner: Float, size: Float, palette: WidgetPalette
        ) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = size * 0.012f
                color = palette.border
            }
            val inset = borderPaint.strokeWidth / 2f
            val rect = RectF(card.left + inset, card.top + inset, card.right - inset, card.bottom - inset)
            c.drawRoundRect(rect, corner - inset, corner - inset, borderPaint)
        }

        private fun drawCentered(c: Canvas, text: String, cx: Float, centerY: Float, paint: Paint) {
            val fm = paint.fontMetrics
            c.drawText(text, cx, centerY - (fm.ascent + fm.descent) / 2f, paint)
        }

        /** Vẽ chữ canh trái, tự thu nhỏ nếu dài hơn maxWidth. */
        private fun drawFitLeft(c: Canvas, text: String, x: Float, centerY: Float, paint: Paint, maxWidth: Float) {
            val original = paint.textSize
            val measured = paint.measureText(text)
            if (measured > maxWidth && measured > 0f) {
                paint.textSize = original * (maxWidth / measured) * 0.98f
            }
            val fm = paint.fontMetrics
            c.drawText(text, x, centerY - (fm.ascent + fm.descent) / 2f, paint)
            paint.textSize = original
        }
    }
}