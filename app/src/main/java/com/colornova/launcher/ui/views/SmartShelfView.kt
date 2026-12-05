package com.colornova.launcher.ui.views

import android.app.ActivityManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Environment
import android.os.StatFs
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.model.AppInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SmartShelfView(context: Context) : ScrollView(context) {

    private val contentColumn = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val clockView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        setTextColor(Color.WHITE)
    }

    private val dateView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(Color.parseColor("#C8D4E6"))
    }

    private val searchPrompt = TextView(context).apply {
        text = "Search apps, shortcuts, math, web…"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
    }

    private val suggestedGrid = GridLayout(context).apply {
        columnCount = 4
    }

    private val telemetryText = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    }

    private val noteInput = EditText(context).apply {
        hint = "Write a quick note on your ColorOS Shelf…"
        setHintTextColor(Color.argb(140, 220, 230, 245))
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        background = null
        minLines = 3
        gravity = Gravity.TOP or Gravity.START
    }

    var onOpenSearch: (() -> Unit)? = null
    var onLaunchApp: ((AppInfo, View) -> Unit)? = null
    var onOpenSettings: (() -> Unit)? = null

    init {
        isVerticalScrollBarEnabled = false
        val dp = resources.displayMetrics.density
        val padH = (20 * dp).toInt()
        val padTop = (64 * dp).toInt()
        val padBottom = (40 * dp).toInt()
        contentColumn.setPadding(padH, padTop, padH, padBottom)

        contentColumn.addView(clockView)
        contentColumn.addView(dateView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (18 * dp).toInt() })

        contentColumn.addView(searchPrompt, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (14 * dp).toInt() })

        val prefs = ColorNovaApp.instance.prefsStore
        noteInput.setText(prefs.loadQuickNote())
        noteInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                prefs.saveQuickNote(s?.toString().orEmpty())
            }
        })

        addView(contentColumn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun refresh(palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val settings = ColorNovaApp.instance.prefsStore.settings

        clockView.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        dateView.text = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())

        searchPrompt.background = BlurHelper.createGlassDrawable(palette.glassCard, palette.glassStroke, 20f * dp)
        searchPrompt.setTextColor(palette.textSecondary)
        searchPrompt.setPadding((16 * dp).toInt(), (13 * dp).toInt(), (16 * dp).toInt(), (13 * dp).toInt())
        searchPrompt.setOnClickListener { onOpenSearch?.invoke() }

        // Rebuild cards cleanly after clock/date/searchPrompt
        while (contentColumn.childCount > 3) {
            contentColumn.removeViewAt(3)
        }

        // 1. Suggested Apps Glass Card
        val appsCard = createGlassCard("Suggested Apps", palette)
        suggestedGrid.removeAllViews()
        val suggested = ColorNovaApp.instance.appRepository.getSuggestedApps(4)
        for (app in suggested) {
            val icon = AppIconView(context).apply {
                bind(
                    app = app,
                    displayLabel = ColorNovaApp.instance.appRepository.getDisplayLabel(app),
                    settings = settings,
                    palette = palette,
                    showLabel = true,
                    iconScale = 0.92f
                )
                onIconClick = { onLaunchApp?.invoke(app, this) }
            }
            val lp = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED, 1f),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            ).apply {
                width = 0
                height = (86 * dp).toInt()
            }
            suggestedGrid.addView(icon, lp)
        }
        appsCard.addView(suggestedGrid)
        contentColumn.addView(appsCard)

        // 2. Device Telemetry Card
        val sysCard = createGlassCard("Device Status", palette)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val availRamGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeStorageGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalStorageGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)

        telemetryText.text = String.format(
            Locale.getDefault(),
            "Free RAM: %.1f / %.1f GB\nAvailable Storage: %.1f / %.1f GB",
            availRamGb, totalRamGb, freeStorageGb, totalStorageGb
        )
        telemetryText.setTextColor(palette.textPrimary)
        sysCard.addView(telemetryText)
        contentColumn.addView(sysCard)

        // 3. Quick Notes Card
        val noteCard = createGlassCard("Quick Notes", palette)
        noteInput.setTextColor(palette.textPrimary)
        noteInput.setHintTextColor(palette.textSecondary)
        noteCard.addView(noteInput)
        contentColumn.addView(noteCard)

        // 4. Launcher Settings Shortcut
        val settingsBtn = TextView(context).apply {
            text = "Open ColorNova Settings →"
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding((16 * dp).toInt(), (14 * dp).toInt(), (16 * dp).toInt(), (14 * dp).toInt())
            background = BlurHelper.createGlassDrawable(palette.glassCard, palette.glassStroke, 18f * dp)
            setOnClickListener { onOpenSettings?.invoke() }
        }
        contentColumn.addView(settingsBtn)
    }

    private fun createGlassCard(title: String, palette: PaletteColors): LinearLayout {
        val dp = resources.displayMetrics.density
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = BlurHelper.createGlassDrawable(palette.glassCard, palette.glassStroke, 20f * dp)
            val p = (16 * dp).toInt()
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (14 * dp).toInt()
            }
            val header = TextView(context).apply {
                text = title
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
            }
            addView(header, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * dp).toInt()
            })
        }
    }
}
