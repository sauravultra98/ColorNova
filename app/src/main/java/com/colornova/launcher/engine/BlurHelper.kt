package com.colornova.launcher.engine

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import com.colornova.launcher.model.AppearanceMode
import com.colornova.launcher.model.LauncherSettings
import com.colornova.launcher.model.ThemePalette

data class PaletteColors(
    val accent: Int,
    val accentSoft: Int,
    val glassFill: Int,
    val glassFillBottom: Int,
    val glassCard: Int,
    val glassCardBottom: Int,
    val glassStroke: Int,
    val dividerColor: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val isDark: Boolean
)

object BlurHelper {

    fun applyRenderEffectBlur(view: View, radiusPx: Float, enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (enabled && radiusPx > 1f) {
                view.setRenderEffect(
                    RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                )
            } else {
                view.setRenderEffect(null)
            }
        }
    }

    fun resolvePalette(context: Context, settings: LauncherSettings): PaletteColors {
        val sysNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val isDark = when (settings.appearanceMode) {
            AppearanceMode.SYSTEM -> sysNight
            AppearanceMode.DARK -> true
            AppearanceMode.LIGHT -> false
        }

        val accent = when (settings.themePalette) {
            ThemePalette.COLOROS_AQUA -> Color.parseColor("#0A84FF")
            ThemePalette.DYNAMIC_MONET -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching { context.getColor(android.R.color.system_accent1_400) }
                        .getOrDefault(Color.parseColor("#0A84FF"))
                } else {
                    Color.parseColor("#0A84FF")
                }
            }
            ThemePalette.LIQUID_GLASS -> Color.parseColor("#47D1FF")
            ThemePalette.EMERALD -> Color.parseColor("#00C896")
            ThemePalette.AMBER -> Color.parseColor("#FF9F0A")
            ThemePalette.OBSIDIAN -> Color.parseColor("#9BA8BC")
        }

        val accentSoft = Color.argb(46, Color.red(accent), Color.green(accent), Color.blue(accent))

        return if (isDark) {
            PaletteColors(
                accent = accent,
                accentSoft = accentSoft,
                glassFill = Color.argb(195, 22, 28, 40),
                glassFillBottom = Color.argb(170, 12, 16, 24),
                glassCard = Color.argb(165, 32, 40, 56),
                glassCardBottom = Color.argb(145, 20, 26, 38),
                glassStroke = Color.argb(64, 255, 255, 255),
                dividerColor = Color.argb(26, 255, 255, 255),
                textPrimary = Color.parseColor("#F6F8FC"),
                textSecondary = Color.parseColor("#9AA7BD"),
                isDark = true
            )
        } else {
            PaletteColors(
                accent = accent,
                accentSoft = accentSoft,
                glassFill = Color.argb(214, 248, 250, 255),
                glassFillBottom = Color.argb(192, 232, 238, 248),
                glassCard = Color.argb(210, 255, 255, 255),
                glassCardBottom = Color.argb(180, 240, 245, 252),
                glassStroke = Color.argb(140, 255, 255, 255),
                dividerColor = Color.argb(24, 15, 23, 42),
                textPrimary = Color.parseColor("#0F172A"),
                textSecondary = Color.parseColor("#5B677D"),
                isDark = false
            )
        }
    }

    fun createGlassDrawable(
        fillColor: Int,
        strokeColor: Int,
        cornerRadiusPx: Float,
        strokeWidthPx: Int = 2
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = cornerRadiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
    }

    fun createLiquidGlassCard(
        topColor: Int,
        bottomColor: Int,
        strokeColor: Int,
        cornerRadiusPx: Float,
        strokeWidthPx: Int = 2
    ): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(topColor, bottomColor)
    ).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = cornerRadiusPx
        if (strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
    }
}
