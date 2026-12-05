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
import com.colornova.launcher.model.ThemeStyle
import kotlin.math.abs
import kotlin.math.roundToInt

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

    private val appliedBlurMap = java.util.WeakHashMap<View, Float>()

    fun applyRenderEffectBlur(view: View, radiusPx: Float, enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val target = if (enabled && radiusPx > 2f) ((radiusPx / 4f).roundToInt() * 4f).coerceIn(4f, 96f) else 0f
        val prev = appliedBlurMap[view] ?: -1f
        if (abs(prev - target) < 3.5f) return
        appliedBlurMap[view] = target
        if (target > 0f) {
            view.setRenderEffect(RenderEffect.createBlurEffect(target, target, Shader.TileMode.CLAMP))
        } else {
            view.setRenderEffect(null)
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

        val useMonet = settings.useMaterialDynamicColors ||
            settings.themePalette == ThemePalette.DYNAMIC_MONET ||
            settings.themeStyle == ThemeStyle.MATERIAL_YOU

        val accent = if (useMonet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { context.getColor(android.R.color.system_accent1_400) }
                .getOrDefault(Color.parseColor("#0A84FF"))
        } else {
            when (settings.themePalette) {
                ThemePalette.COLOROS_AQUA -> Color.parseColor("#0A84FF")
                ThemePalette.DYNAMIC_MONET -> Color.parseColor("#0A84FF")
                ThemePalette.LIQUID_GLASS -> Color.parseColor("#47D1FF")
                ThemePalette.EMERALD -> Color.parseColor("#00C896")
                ThemePalette.AMBER -> Color.parseColor("#FF9F0A")
                ThemePalette.OBSIDIAN -> Color.parseColor("#9BA8BC")
            }
        }

        val accentSoft = Color.argb(48, Color.red(accent), Color.green(accent), Color.blue(accent))
        val op = settings.glassOpacity.coerceIn(60, 255)
        val strokeAlpha = if (!settings.showGlassBorders) 0 else if (isDark) 64 else 140

        if (settings.themeStyle == ThemeStyle.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val surfTop = runCatching {
                context.getColor(if (isDark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_50)
            }.getOrDefault(if (isDark) Color.rgb(24, 28, 36) else Color.rgb(245, 247, 252))
            val surfCard = runCatching {
                context.getColor(if (isDark) android.R.color.system_neutral1_800 else android.R.color.system_neutral1_10)
            }.getOrDefault(if (isDark) Color.rgb(34, 40, 52) else Color.WHITE)

            return PaletteColors(
                accent = accent,
                accentSoft = accentSoft,
                glassFill = Color.argb(op, Color.red(surfTop), Color.green(surfTop), Color.blue(surfTop)),
                glassFillBottom = Color.argb((op - 15).coerceAtLeast(50), Color.red(surfTop), Color.green(surfTop), Color.blue(surfTop)),
                glassCard = Color.argb(op, Color.red(surfCard), Color.green(surfCard), Color.blue(surfCard)),
                glassCardBottom = Color.argb((op - 12).coerceAtLeast(50), Color.red(surfCard), Color.green(surfCard), Color.blue(surfCard)),
                glassStroke = Color.argb(strokeAlpha, Color.red(accent), Color.green(accent), Color.blue(accent)),
                dividerColor = Color.argb(28, if (isDark) 255 else 15, if (isDark) 255 else 23, if (isDark) 255 else 42),
                textPrimary = if (isDark) Color.parseColor("#F6F8FC") else Color.parseColor("#0F172A"),
                textSecondary = if (isDark) Color.parseColor("#A4B0C4") else Color.parseColor("#546177"),
                isDark = isDark
            )
        }

        val cardAlpha = when (settings.themeStyle) {
            ThemeStyle.FROSTED_BLUR -> (op - 32).coerceAtLeast(55)
            ThemeStyle.PURE_MINIMAL -> (op - 55).coerceAtLeast(45)
            else -> op
        }

        return if (isDark) {
            PaletteColors(
                accent = accent,
                accentSoft = accentSoft,
                glassFill = Color.argb(op, 22, 28, 40),
                glassFillBottom = Color.argb((op - 20).coerceAtLeast(40), 12, 16, 24),
                glassCard = Color.argb(cardAlpha, 32, 40, 56),
                glassCardBottom = Color.argb((cardAlpha - 18).coerceAtLeast(40), 20, 26, 38),
                glassStroke = Color.argb(strokeAlpha, 255, 255, 255),
                dividerColor = Color.argb(26, 255, 255, 255),
                textPrimary = Color.parseColor("#F6F8FC"),
                textSecondary = Color.parseColor("#9AA7BD"),
                isDark = true
            )
        } else {
            PaletteColors(
                accent = accent,
                accentSoft = accentSoft,
                glassFill = Color.argb(op.coerceAtLeast(180), 248, 250, 255),
                glassFillBottom = Color.argb((op - 16).coerceAtLeast(155), 232, 238, 248),
                glassCard = Color.argb(cardAlpha.coerceAtLeast(170), 255, 255, 255),
                glassCardBottom = Color.argb((cardAlpha - 18).coerceAtLeast(145), 240, 245, 252),
                glassStroke = Color.argb(strokeAlpha, 255, 255, 255),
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
        if (strokeWidthPx > 0 && Color.alpha(strokeColor) > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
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
        if (strokeWidthPx > 0 && Color.alpha(strokeColor) > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }
}
