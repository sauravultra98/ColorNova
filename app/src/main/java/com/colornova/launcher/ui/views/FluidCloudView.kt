package com.colornova.launcher.ui.views

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.os.BatteryManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SpringPhysicsEngine
import com.colornova.launcher.service.LauncherNotificationListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FluidCloudView(context: Context) : FrameLayout(context) {

    private val pillContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private val compactRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val dotIndicator = FrameLayout(context)
    private val appIconPreview = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }
    private val titleText = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = Typeface.DEFAULT_BOLD
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val subtitleText = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        visibility = GONE
    }

    private val expandedActionsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        visibility = GONE
    }

    private var expanded = false
    var onOpenAppPackage: ((String) -> Unit)? = null
    var onOpenSearch: (() -> Unit)? = null
    var onOpenRecents: (() -> Unit)? = null
    var onOpenSettings: (() -> Unit)? = null

    init {
        val dp = resources.displayMetrics.density
        val padH = (14 * dp).toInt()
        val padV = (7 * dp).toInt()
        pillContainer.setPadding(padH, padV, padH, padV)

        val dotSz = (8 * dp).toInt()
        compactRow.addView(dotIndicator, LinearLayout.LayoutParams(dotSz, dotSz).apply {
            marginEnd = (8 * dp).toInt()
        })
        val iconSz = (18 * dp).toInt()
        compactRow.addView(appIconPreview, LinearLayout.LayoutParams(iconSz, iconSz).apply {
            marginEnd = (8 * dp).toInt()
            visibility = GONE
        })
        compactRow.addView(titleText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        pillContainer.addView(compactRow)
        pillContainer.addView(subtitleText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = (2 * dp).toInt()
        })
        pillContainer.addView(expandedActionsRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = (8 * dp).toInt()
        })

        addView(pillContainer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        setOnClickListener {
            toggleExpanded()
        }
    }

    fun refresh(palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val settings = ColorNovaApp.instance.prefsStore.settings
        visibility = if (settings.enableFluidCloud) VISIBLE else GONE
        if (!settings.enableFluidCloud) return

        pillContainer.background = BlurHelper.createLiquidGlassCard(
            Color.argb(220, 22, 27, 38),
            Color.argb(205, 12, 15, 22),
            palette.glassStroke,
            24f * dp
        )
        titleText.setTextColor(Color.WHITE)
        subtitleText.setTextColor(Color.parseColor("#B6C2D4"))

        val alert = LauncherNotificationListener.latestAlert
        val battery = readBatteryState()

        expandedActionsRow.removeAllViews()
        if (alert != null) {
            appIconPreview.visibility = VISIBLE
            runCatching {
                appIconPreview.setImageDrawable(context.packageManager.getApplicationIcon(alert.packageName))
            }
            dotIndicator.background = BlurHelper.createGlassDrawable(
                if (alert.isMedia) Color.parseColor("#00E676") else palette.accent,
                Color.TRANSPARENT,
                4f * dp,
                0
            )
            titleText.text = alert.title
            subtitleText.text = alert.subtitle.ifBlank { "Live Fluid Cloud Alert" }
            subtitleText.visibility = if (expanded) VISIBLE else GONE

            addChip("Open App", palette.accent) {
                onOpenAppPackage?.invoke(alert.packageName)
            }
        } else {
            appIconPreview.visibility = GONE
            dotIndicator.background = BlurHelper.createGlassDrawable(
                if (battery.second) Color.parseColor("#00E676") else palette.accent,
                Color.TRANSPARENT,
                4f * dp,
                0
            )
            val dateStr = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date())
            titleText.text = if (battery.second) {
                "Charging ${battery.first}%  •  $dateStr"
            } else {
                "$dateStr  •  ${battery.first}%"
            }
            subtitleText.text = "ColorOS 17 × Nova Fluid Cloud"
            subtitleText.visibility = if (expanded) VISIBLE else GONE
        }

        addChip("Search", Color.argb(65, 255, 255, 255)) {
            onOpenSearch?.invoke()
        }
        addChip("Recents", Color.argb(65, 255, 255, 255)) {
            onOpenRecents?.invoke()
        }
        addChip("Settings", Color.argb(65, 255, 255, 255)) {
            onOpenSettings?.invoke()
        }
        expandedActionsRow.visibility = if (expanded) VISIBLE else GONE
    }

    private fun addChip(label: String, bgColor: Int, onClick: () -> Unit) {
        val dp = resources.displayMetrics.density
        val chip = TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding((10 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt())
            background = BlurHelper.createGlassDrawable(bgColor, Color.argb(60, 255, 255, 255), 14f * dp, 1)
            setOnClickListener {
                expanded = false
                onClick()
            }
        }
        expandedActionsRow.addView(chip, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            marginEnd = (6 * dp).toInt()
        })
    }

    private fun toggleExpanded() {
        expanded = !expanded
        val settings = ColorNovaApp.instance.prefsStore.settings
        val palette = BlurHelper.resolvePalette(context, settings)
        refresh(palette)
        if (settings.enableParallelSpringAnimations) {
            pillContainer.scaleX = 0.92f
            pillContainer.scaleY = 0.92f
            SpringPhysicsEngine.springTo(pillContainer, DynamicAnimation.SCALE_X, 1f, 520f, 0.72f)
            SpringPhysicsEngine.springTo(pillContainer, DynamicAnimation.SCALE_Y, 1f, 520f, 0.72f)
        }
    }

    private fun readBatteryState(): Pair<Int, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 100
        return pct to charging
    }
}
