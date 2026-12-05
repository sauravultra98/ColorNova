package com.colornova.launcher.ui.views

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.model.BuiltInWidgetType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BuiltInWidgetView(context: Context) : FrameLayout(context) {

    var onOpenSearch: (() -> Unit)? = null
    var onOpenSettings: (() -> Unit)? = null
    var onWidgetLongClick: (() -> Unit)? = null

    fun bind(type: BuiltInWidgetType, palette: PaletteColors) {
        removeAllViews()
        val dp = resources.displayMetrics.density
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = BlurHelper.createLiquidGlassCard(
                palette.glassCard,
                palette.glassCardBottom,
                palette.glassStroke,
                24f * dp
            )
            val p = (16 * dp).toInt()
            setPadding(p, (12 * dp).toInt(), p, (12 * dp).toInt())
        }

        when (type) {
            BuiltInWidgetType.FLUX_CLOCK -> buildFluxClock(card, palette)
            BuiltInWidgetType.RAM_MONITOR -> buildRamMonitor(card, palette)
            BuiltInWidgetType.GLASS_SEARCH -> buildGlassSearch(card, palette)
            BuiltInWidgetType.QUICK_NOTE -> buildQuickNote(card, palette)
        }

        card.setOnLongClickListener {
            onWidgetLongClick?.invoke()
            true
        }
        val m = (4 * dp).toInt()
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            setMargins(m, m, m, m)
        })
    }

    private fun buildFluxClock(card: LinearLayout, palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val clockTv = TextView(context).apply {
            text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 42f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val battery = readBatteryState()
        val batChip = TextView(context).apply {
            text = if (battery.second) "⚡ ${battery.first}%" else "${battery.first}%"
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
            background = BlurHelper.createGlassDrawable(palette.accentSoft, Color.TRANSPARENT, 14f * dp, 0)
        }
        topRow.addView(clockTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(batChip)

        val dateTv = TextView(context).apply {
            text = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        card.addView(topRow)
        card.addView(dateTv)

        card.setOnClickListener {
            runCatching {
                context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    private fun buildRamMonitor(card: LinearLayout, palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRam = memInfo.totalMem.coerceAtLeast(1L)
        val usedRam = (totalRam - memInfo.availMem).coerceAtLeast(0L)
        val ramPct = ((usedRam * 100.0) / totalRam).toInt().coerceIn(0, 100)

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(context).apply {
            text = "Memory (RAM)"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val cleanBtn = TextView(context).apply {
            text = "Clean"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding((10 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 12f * dp
                setColor(palette.accent)
            }
            setOnClickListener {
                val before = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
                for (app in ColorNovaApp.instance.appRepository.allApps) {
                    if (app.packageName != context.packageName) {
                        runCatching { am.killBackgroundProcesses(app.packageName) }
                    }
                }
                postDelayed({
                    val after = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
                    val freed = ((after - before) / (1024L * 1024L)).coerceAtLeast(0L)
                    Toast.makeText(context, if (freed > 4) "Freed ~${freed} MB RAM" else "RAM trimmed", Toast.LENGTH_SHORT).show()
                    bind(BuiltInWidgetType.RAM_MONITOR, palette)
                }, 220L)
            }
        }
        headerRow.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(cleanBtn)

        val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = ramPct
            progressTintList = android.content.res.ColorStateList.valueOf(palette.accent)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.argb(40, 255, 255, 255))
        }
        val detailTv = TextView(context).apply {
            text = String.format(
                Locale.getDefault(),
                "Used: %.1f GB  •  Free: %.1f GB (%d%%)",
                usedRam / (1024.0 * 1024.0 * 1024.0),
                memInfo.availMem / (1024.0 * 1024.0 * 1024.0),
                ramPct
            )
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }

        val stat = StatFs(Environment.getDataDirectory().path)
        val storageTv = TextView(context).apply {
            text = String.format(
                Locale.getDefault(),
                "Storage Free: %.1f / %.1f GB",
                stat.availableBytes / (1024.0 * 1024.0 * 1024.0),
                stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
            )
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        }

        card.addView(headerRow)
        card.addView(bar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, (6 * dp).toInt()
        ).apply { topMargin = (8 * dp).toInt(); bottomMargin = (6 * dp).toInt() })
        card.addView(detailTv)
        card.addView(storageTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (2 * dp).toInt() })
    }

    private fun buildGlassSearch(card: LinearLayout, palette: PaletteColors) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val label = TextView(context).apply {
            text = "Search apps, shortcuts, math…"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        }
        val bat = readBatteryState()
        val chip = TextView(context).apply {
            text = "${bat.first}%"
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
        }
        row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(chip)
        card.addView(row)
        card.setOnClickListener { onOpenSearch?.invoke() }
    }

    private fun buildQuickNote(card: LinearLayout, palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val titleTv = TextView(context).apply {
            text = "Quick Note"
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val note = ColorNovaApp.instance.prefsStore.loadQuickNote().ifBlank {
            "Tap to write a note or open Smart Shelf…"
        }
        val bodyTv = TextView(context).apply {
            text = note
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
        }
        card.addView(titleTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (6 * dp).toInt() })
        card.addView(bodyTv)
        card.setOnClickListener {
            val input = android.widget.EditText(context).apply {
                setText(ColorNovaApp.instance.prefsStore.loadQuickNote())
            }
            android.app.AlertDialog.Builder(context)
                .setTitle("Edit Quick Note")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    ColorNovaApp.instance.prefsStore.saveQuickNote(input.text?.toString().orEmpty())
                    bind(BuiltInWidgetType.QUICK_NOTE, palette)
                }
                .setNegativeButton("Cancel", null)
                .show()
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
