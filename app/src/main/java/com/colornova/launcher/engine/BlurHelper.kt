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
    val glassFill: Int,
    val glassCard: Int,
    val glassStroke: Int,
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
            ThemePalette.COLOROS_AQUA -> Color.parseColor("#0091FF")
            ThemePalette.DYNAMIC_MONET -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching { context.getColor(android.R.color.system_accent1_400) }
                        .getOrDefault(Color.parseColor("#0091FF"))
                } else {
                    Color.parseColor("#0091FF")
                }
            }
            ThemePalette.LIQUID_GLASS -> Color.parseColor("#5CD6FF")
            ThemePalette.EMERALD -> Color.parseColor("#00C896")
            ThemePalette.AMBER -> Color.parseColor("#FF9500")
            ThemePalette.OBSIDIAN -> Color.parseColor("#A4B2C8")
        }

        return if (isDark) {
            PaletteColors(
                accent = accent,
                glassFill = Color.argb(175, 18, 23, 32),
                glassCard = Color.argb(150, 28, 35, 48),
                glassStroke = Color.argb(56, 255, 255, 255),
                textPrimary = Color.parseColor("#F5F8FF"),
                textSecondary = Color.parseColor("#AAB6C8"),
                isDark = true
            )
        } else {
            PaletteColors(
                accent = accent,
                glassFill = Color.argb(196, 242, 246, 252),
                glassCard = Color.argb(178, 255, 255, 255),
                glassStroke = Color.argb(120, 255, 255, 255),
                textPrimary = Color.parseColor("#111722"),
                textSecondary = Color.parseColor("#556175"),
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
        setStroke(strokeWidthPx, strokeColor)
    }
}
