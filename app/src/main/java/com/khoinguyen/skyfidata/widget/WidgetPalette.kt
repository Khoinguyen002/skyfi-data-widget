package com.khoinguyen.skyfidata.widget

import android.content.Context
import com.khoinguyen.skyfidata.R

/**
 * Palette duy nhất cho widget vẽ Canvas, đọc từ color tokens
 * (values/colors.xml + values-night/colors.xml) nên tự theo light/dark.
 */
data class WidgetPalette(
    val bgTop: Int,
    val bgMid: Int,
    val bgEdge: Int,
    val border: Int,
    val track: Int,
    val accentLight: Int,
    val accent: Int,
    val bronze: Int,
    val text: Int,
    val muted: Int,
    val warnLight: Int,
    val warn: Int
) {
    companion object {
        fun from(context: Context) = WidgetPalette(
            bgTop = context.getColor(R.color.bg_top),
            bgMid = context.getColor(R.color.bg_mid),
            bgEdge = context.getColor(R.color.bg_edge),
            border = context.getColor(R.color.widget_stroke),
            track = context.getColor(R.color.track),
            accentLight = context.getColor(R.color.accent_light),
            accent = context.getColor(R.color.accent),
            bronze = context.getColor(R.color.bronze),
            text = context.getColor(R.color.text_primary),
            muted = context.getColor(R.color.text_secondary),
            warnLight = context.getColor(R.color.warn),
            warn = context.getColor(R.color.warn_strong)
        )
    }
}
