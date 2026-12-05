package com.colornova.launcher.ui.views

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SpringPhysicsEngine
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.RecentsStyle
import com.colornova.launcher.service.LauncherAccessibilityService
import java.util.Locale
import kotlin.math.abs

/**
 * ColorNova Recents & Live RAM Overview Overlay:
 * Supports both Overlap Stack Cards (ColorOS style) and Compact App Grid,
 * alongside Used/Free RAM breakdown, background memory cleanup, and System Recents shortcut.
 */
class RecentsRamOverlay(context: Context) : FrameLayout(context) {

    private val sheet = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val headerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val titleView = TextView(context).apply {
        text = "Recent Apps"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        typeface = Typeface.DEFAULT_BOLD
    }

    private val systemRecentsBtn = TextView(context).apply {
        text = "System Recents →"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
    }

    private val ramCard = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val ramStatsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val ramTitleText = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = Typeface.DEFAULT_BOLD
    }

    private val ramPercentBadge = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
    }

    private val ramProgressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100
    }

    private val ramDetailText = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
    }

    private val ramButtonsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    // Overlap card carousel
    private val overlapRecycler = RecyclerView(context).apply {
        clipToPadding = false
        clipChildren = false
        overScrollMode = View.OVER_SCROLL_NEVER
    }

    // Compact Grid fallback
    private val appsScroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
    }
    private val appsGrid = GridLayout(context).apply {
        columnCount = 4
    }

    private val usageHintBtn = TextView(context).apply {
        text = "Grant Usage Access for live recent-app order →"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        gravity = Gravity.CENTER
        visibility = GONE
    }

    var onLaunchApp: ((AppInfo, View) -> Unit)? = null
    var onDismissed: (() -> Unit)? = null

    private var overlapItemDecorAdded = false

    init {
        visibility = GONE
        setBackgroundColor(Color.argb(165, 8, 12, 18))
        setOnClickListener { hide() }

        val dp = resources.displayMetrics.density
        sheet.setOnClickListener { /* absorb */ }
        val pad = (18 * dp).toInt()
        sheet.setPadding(pad, pad, pad, (20 * dp).toInt())

        headerRow.addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(systemRecentsBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        sheet.addView(headerRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (12 * dp).toInt() })

        // RAM Monitor Card
        ramStatsRow.addView(ramTitleText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        ramStatsRow.addView(ramPercentBadge)
        ramCard.addView(ramStatsRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8 * dp).toInt() })
        ramCard.addView(ramProgressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (8 * dp).toInt()
        ).apply { bottomMargin = (8 * dp).toInt() })
        ramCard.addView(ramDetailText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (10 * dp).toInt() })
        ramCard.addView(ramButtonsRow)

        sheet.addView(ramCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (14 * dp).toInt() })

        // Overlap Cards + Grid container
        val contentSlot = FrameLayout(context)
        overlapRecycler.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        overlapRecycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                updateOverlapCardTransforms(rv)
            }
        })
        contentSlot.addView(overlapRecycler, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        appsScroll.addView(appsGrid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        contentSlot.addView(appsScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        sheet.addView(contentSlot, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        sheet.addView(usageHintBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (10 * dp).toInt() })

        val lp = LayoutParams(
            LayoutParams.MATCH_PARENT,
            (resources.displayMetrics.heightPixels * 0.78f).toInt(),
            Gravity.BOTTOM
        ).apply {
            val m = (12 * dp).toInt()
            setMargins(m, m, m, (20 * dp).toInt())
        }
        addView(sheet, lp)
    }

    fun show(palette: PaletteColors) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val dp = resources.displayMetrics.density

        sheet.background = BlurHelper.createLiquidGlassCard(
            palette.glassFill,
            palette.glassFillBottom,
            palette.glassStroke,
            28f * dp
        )
        titleView.setTextColor(palette.textPrimary)

        systemRecentsBtn.setTextColor(palette.accent)
        systemRecentsBtn.setPadding((12 * dp).toInt(), (6 * dp).toInt(), (12 * dp).toInt(), (6 * dp).toInt())
        systemRecentsBtn.background = BlurHelper.createGlassDrawable(palette.accentSoft, palette.accent, 14f * dp, 1)
        systemRecentsBtn.setOnClickListener {
            hide()
            val acc = LauncherAccessibilityService.instance
            if (acc == null || !acc.openRecents()) {
                Toast.makeText(context, "Enable ColorNova Accessibility for System Recents", Toast.LENGTH_SHORT).show()
                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }

        if (settings.showRamInRecents) {
            ramCard.visibility = VISIBLE
            ramCard.background = BlurHelper.createLiquidGlassCard(
                palette.glassCard,
                palette.glassCardBottom,
                palette.glassStroke,
                20f * dp
            )
            val p = (14 * dp).toInt()
            ramCard.setPadding(p, p, p, p)
            refreshRamStats(palette)
        } else {
            ramCard.visibility = GONE
        }

        populateRecentApps(palette)

        visibility = VISIBLE
        alpha = 0f
        sheet.translationY = 140f * dp
        if (settings.enableParallelSpringAnimations) {
            SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 1f, 480f, 0.95f)
            SpringPhysicsEngine.springTo(sheet, DynamicAnimation.TRANSLATION_Y, 0f, settings.springStiffness, settings.springDamping)
        } else {
            alpha = 1f
            sheet.translationY = 0f
        }
    }

    fun hide() {
        if (visibility != VISIBLE) return
        val settings = ColorNovaApp.instance.prefsStore.settings
        if (settings.enableParallelSpringAnimations) {
            SpringPhysicsEngine.springTo(sheet, DynamicAnimation.TRANSLATION_Y, 120f * resources.displayMetrics.density, 520f, 0.95f)
            SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 0f, 520f, 0.95f) {
                visibility = GONE
                onDismissed?.invoke()
            }
        } else {
            visibility = GONE
            onDismissed?.invoke()
        }
    }

    private fun refreshRamStats(palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalBytes = memInfo.totalMem.coerceAtLeast(1L)
        val availBytes = memInfo.availMem.coerceIn(0L, totalBytes)
        val usedBytes = totalBytes - availBytes

        val totalGb = totalBytes / (1024.0 * 1024.0 * 1024.0)
        val usedGb = usedBytes / (1024.0 * 1024.0 * 1024.0)
        val freeGb = availBytes / (1024.0 * 1024.0 * 1024.0)
        val pct = ((usedBytes * 100.0) / totalBytes).toInt().coerceIn(0, 100)

        ramTitleText.text = "System Memory (RAM)"
        ramTitleText.setTextColor(palette.textPrimary)

        ramPercentBadge.text = "$pct% Used"
        ramPercentBadge.setTextColor(if (pct > 82) Color.parseColor("#FF5252") else palette.accent)

        ramProgressBar.progress = pct
        ramProgressBar.progressTintList = android.content.res.ColorStateList.valueOf(
            if (pct > 82) Color.parseColor("#FF5252") else palette.accent
        )
        ramProgressBar.progressBackgroundTintList = android.content.res.ColorStateList.valueOf(
            Color.argb(45, 255, 255, 255)
        )

        ramDetailText.text = String.format(
            Locale.getDefault(),
            "Used: %.2f GB   •   Free: %.2f GB   •   Total: %.1f GB",
            usedGb, freeGb, totalGb
        )
        ramDetailText.setTextColor(palette.textSecondary)

        ramButtonsRow.removeAllViews()
        val freeBtn = TextView(context).apply {
            text = "Clean RAM"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 14f * dp
                setColor(palette.accent)
            }
            setOnClickListener { cleanBackgroundRam(palette) }
        }
        ramButtonsRow.addView(freeBtn)
    }

    private fun cleanBackgroundRam(palette: PaletteColors) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val before = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        val repo = ColorNovaApp.instance.appRepository
        for (app in repo.allApps) {
            if (app.packageName != context.packageName) {
                runCatching { am.killBackgroundProcesses(app.packageName) }
            }
        }
        postDelayed({
            val after = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
            val freedMb = ((after - before) / (1024L * 1024L)).coerceAtLeast(0L)
            refreshRamStats(palette)
            Toast.makeText(
                context,
                if (freedMb > 5) "Freed ~${freedMb} MB RAM" else "Background memory trimmed",
                Toast.LENGTH_SHORT
            ).show()
        }, 250L)
    }

    private fun populateRecentApps(palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val repo = ColorNovaApp.instance.appRepository
        val settings = ColorNovaApp.instance.prefsStore.settings

        val recentApps = queryRecentAppsFromUsageStats()
        if (recentApps.isEmpty()) {
            usageHintBtn.visibility = VISIBLE
            usageHintBtn.setTextColor(palette.accent)
            usageHintBtn.setOnClickListener {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        } else {
            usageHintBtn.visibility = GONE
        }

        val list = (if (recentApps.isNotEmpty()) recentApps else repo.getSuggestedApps(12)).toMutableList()

        if (settings.recentsStyle == RecentsStyle.OVERLAP_CARDS) {
            appsScroll.visibility = GONE
            overlapRecycler.visibility = VISIBLE
            val sidePad = (36 * dp).toInt()
            overlapRecycler.setPadding(sidePad, (8 * dp).toInt(), sidePad, (8 * dp).toInt())
            if (!overlapItemDecorAdded) {
                overlapItemDecorAdded = true
                overlapRecycler.addItemDecoration(object : RecyclerView.ItemDecoration() {
                    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                        val pos = parent.getChildAdapterPosition(view)
                        if (pos > 0) {
                            outRect.left = -(44 * dp).toInt()
                        }
                    }
                })
            }
            overlapRecycler.adapter = OverlapCardsAdapter(list, palette)
            overlapRecycler.post { updateOverlapCardTransforms(overlapRecycler) }
        } else {
            overlapRecycler.visibility = GONE
            appsScroll.visibility = VISIBLE
            appsGrid.removeAllViews()
            list.take(16).forEachIndexed { idx, app ->
                val icon = AppIconView(context).apply {
                    bind(app, repo.getDisplayLabel(app), settings, palette, showLabel = true, iconScale = 0.92f)
                    onIconClick = {
                        hide()
                        onLaunchApp?.invoke(app, this)
                    }
                }
                val glp = GridLayout.LayoutParams(
                    GridLayout.spec(idx / 4, 1f),
                    GridLayout.spec(idx % 4, 1f)
                ).apply {
                    width = 0
                    height = (88 * dp).toInt()
                }
                appsGrid.addView(icon, glp)
            }
        }
    }

    private fun updateOverlapCardTransforms(rv: RecyclerView) {
        val center = rv.width / 2f
        if (center <= 0f) return
        for (i in 0 until rv.childCount) {
            val child = rv.getChildAt(i)
            val childCenter = (child.left + child.right) / 2f
            val distNorm = (abs(center - childCenter) / center).coerceIn(0f, 1.2f)
            val scale = 1f - 0.14f * distNorm
            child.scaleX = scale
            child.scaleY = scale
            child.alpha = (1f - 0.25f * distNorm).coerceIn(0.6f, 1f)
            child.elevation = (1f - distNorm) * 24f
        }
    }

    private inner class OverlapCardsAdapter(
        private val items: MutableList<AppInfo>,
        private val palette: PaletteColors
    ) : RecyclerView.Adapter<OverlapCardsAdapter.CardVH>() {

        inner class CardVH(val container: LinearLayout) : RecyclerView.ViewHolder(container)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CardVH {
            val dp = resources.displayMetrics.density
            val w = (210 * dp).toInt()
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            return CardVH(card)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: CardVH, position: Int) {
            val app = items[position]
            val dp = resources.displayMetrics.density
            val repo = ColorNovaApp.instance.appRepository
            val settings = ColorNovaApp.instance.prefsStore.settings
            val iconMgr = ColorNovaApp.instance.iconPackManager
            val effPack = settings.customIconPacks[app.componentKey]?.takeIf { it.isNotBlank() } ?: settings.iconPackPackage
            val label = repo.getDisplayLabel(app)

            val card = holder.container
            card.removeAllViews()
            card.setPadding((14 * dp).toInt(), (14 * dp).toInt(), (14 * dp).toInt(), (14 * dp).toInt())
            card.background = BlurHelper.createLiquidGlassCard(
                palette.glassCard,
                palette.glassCardBottom,
                palette.glassStroke,
                24f * dp
            )

            // Header row: small icon + app name + close pill
            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val smallIcon = ImageView(context).apply {
                setImageBitmap(iconMgr.getIconBitmap(app.componentName, settings.iconShape, effPack, settings.customIconDrawables[app.componentKey], 96))
            }
            val smallSz = (28 * dp).toInt()
            header.addView(smallIcon, LinearLayout.LayoutParams(smallSz, smallSz).apply { marginEnd = (8 * dp).toInt() })
            header.addView(TextView(context).apply {
                text = label
                setTextColor(palette.textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val closeBtn = TextView(context).apply {
                text = "✕"
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                val s = (24 * dp).toInt()
                layoutParams = LinearLayout.LayoutParams(s, s)
                background = BlurHelper.createGlassDrawable(Color.argb(50, 255, 255, 255), Color.TRANSPARENT, 12f * dp, 0)
                setOnClickListener {
                    runCatching {
                        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                        am.killBackgroundProcesses(app.packageName)
                    }
                    val idx = holder.bindingAdapterPosition
                    if (idx in items.indices) {
                        items.removeAt(idx)
                        notifyItemRemoved(idx)
                        if (settings.showRamInRecents) refreshRamStats(palette)
                    }
                }
            }
            header.addView(closeBtn)
            card.addView(header, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * dp).toInt() })

            // Preview body surface
            val previewSurface = FrameLayout(context).apply {
                background = BlurHelper.createLiquidGlassCard(
                    Color.argb(65, Color.red(palette.accent), Color.green(palette.accent), Color.blue(palette.accent)),
                    Color.argb(30, 10, 14, 24),
                    palette.glassStroke,
                    18f * dp
                )
            }
            val heroIcon = ImageView(context).apply {
                setImageBitmap(iconMgr.getIconBitmap(app.componentName, settings.iconShape, effPack, settings.customIconDrawables[app.componentKey], 192))
            }
            val heroSz = (68 * dp).toInt()
            previewSurface.addView(heroIcon, LayoutParams(heroSz, heroSz, Gravity.CENTER))
            previewSurface.addView(TextView(context).apply {
                text = "Tap to resume"
                setTextColor(palette.textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = (14 * dp).toInt()
            })

            card.addView(previewSurface, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ))

            card.setOnClickListener {
                hide()
                onLaunchApp?.invoke(app, heroIcon)
            }
        }
    }

    private fun queryRecentAppsFromUsageStats(): List<AppInfo> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
        val now = System.currentTimeMillis()
        val stats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 1000L * 60 * 60 * 24, now)
        }.getOrNull().orEmpty()
        if (stats.isEmpty()) return emptyList()

        val repo = ColorNovaApp.instance.appRepository
        val byPkg = repo.allApps.associateBy { it.packageName }
        return stats
            .filter { it.lastTimeUsed > 0 && it.packageName != context.packageName }
            .sortedByDescending { it.lastTimeUsed }
            .mapNotNull { byPkg[it.packageName] }
            .distinctBy { it.componentKey }
            .take(16)
    }
}
