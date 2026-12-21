package com.andrerinas.openheadunit.moto.theme

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.utils.Settings

/**
 * Shared motorcycle palette. The same colour roles are used by dashboard, player, radio and
 * headset screens so changing a skin never leaves one Moto sub-screen in an unrelated theme.
 */
internal data class MotoSkinPalette(
    val background: Int,
    val panel: Int,
    val panelRaised: Int,
    val border: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val accentText: Int
 ) {
    fun controlBackground(
        context: Context,
        fillColor: Int = panel,
        cornerRadiusDp: Float = 14f
    ): StateListDrawable {
        val density = context.resources.displayMetrics.density
        fun shape(fill: Int, stroke: Int, strokeDp: Int) = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = cornerRadiusDp * density
            setStroke((strokeDp * density).toInt().coerceAtLeast(1), stroke)
        }

        return StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_pressed),
                shape(panelRaised, accent, 3)
            )
            addState(
                intArrayOf(android.R.attr.state_focused),
                shape(panelRaised, accent, 3)
            )
            addState(
                intArrayOf(android.R.attr.state_selected),
                shape(panelRaised, accent, 2)
            )
            addState(
                intArrayOf(),
                shape(fillColor, border, 1)
            )
        }
    }

    companion object {
        fun load(context: Context): MotoSkinPalette =
            when (App.provide(context).settings.motoSkin) {
                Settings.MotoSkin.SUNLIGHT -> MotoSkinPalette(
                    background = Color.rgb(0, 0, 0),
                    panel = Color.rgb(18, 18, 18),
                    panelRaised = Color.rgb(38, 38, 38),
                    border = Color.rgb(255, 255, 255),
                    text = Color.rgb(255, 255, 255),
                    muted = Color.rgb(232, 232, 232),
                    accent = Color.rgb(255, 235, 0),
                    accentText = Color.rgb(0, 0, 0)
                )
                Settings.MotoSkin.NIGHT -> MotoSkinPalette(
                    background = Color.rgb(7, 0, 0),
                    panel = Color.rgb(25, 5, 6),
                    panelRaised = Color.rgb(42, 9, 12),
                    border = Color.rgb(112, 42, 46),
                    text = Color.rgb(255, 232, 232),
                    muted = Color.rgb(190, 132, 135),
                    accent = Color.rgb(255, 76, 82),
                    accentText = Color.rgb(20, 0, 0)
                )
                Settings.MotoSkin.MONOCHROME -> MotoSkinPalette(
                    background = Color.rgb(0, 0, 0),
                    panel = Color.rgb(16, 16, 16),
                    panelRaised = Color.rgb(34, 34, 34),
                    border = Color.rgb(230, 230, 230),
                    text = Color.rgb(255, 255, 255),
                    muted = Color.rgb(208, 208, 208),
                    accent = Color.rgb(255, 255, 255),
                    accentText = Color.rgb(0, 0, 0)
                )
                Settings.MotoSkin.DARK -> MotoSkinPalette(
                    background = Color.rgb(8, 13, 18),
                    panel = Color.rgb(21, 32, 43),
                    panelRaised = Color.rgb(39, 55, 68),
                    border = Color.rgb(64, 82, 98),
                    text = Color.rgb(255, 255, 255),
                    muted = Color.rgb(164, 179, 191),
                    accent = Color.rgb(255, 194, 71),
                    accentText = Color.rgb(0, 0, 0)
                )
            }
    }
}
