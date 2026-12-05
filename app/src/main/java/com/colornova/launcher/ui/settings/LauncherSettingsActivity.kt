package com.colornova.launcher.ui.settings

import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.colornova.launcher.BuildConfig
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.R
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.CrashLogManager
import com.colornova.launcher.engine.OtaReleaseInfo
import com.colornova.launcher.engine.OtaUpdater
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.model.AppearanceMode
import com.colornova.launcher.model.BadgePosition
import com.colornova.launcher.model.BadgeStyle
import com.colornova.launcher.model.DockStyle
import com.colornova.launcher.model.DrawerLayoutMode
import com.colornova.launcher.model.DrawerSearchPosition
import com.colornova.launcher.model.FolderStyle
import com.colornova.launcher.model.FolderWindowStyle
import com.colornova.launcher.model.GestureAction
import com.colornova.launcher.model.IconShape
import com.colornova.launcher.model.PageIndicatorStyle
import com.colornova.launcher.model.PageTransition
import com.colornova.launcher.model.RecentsMode
import com.colornova.launcher.model.RecentsStyle
import com.colornova.launcher.model.SearchBarPosition
import com.colornova.launcher.model.SearchBarStyle
import com.colornova.launcher.model.StatusBarTintStyle
import com.colornova.launcher.model.ThemePalette
import com.colornova.launcher.model.ThemeStyle
import com.colornova.launcher.model.WallpaperScrollMode
import com.colornova.launcher.service.LauncherAccessibilityService
import com.colornova.launcher.service.LauncherNotificationListener
import java.util.Locale
import kotlin.math.roundToInt

class LauncherSettingsActivity : AppCompatActivity() {

    private enum class SettingsTab(val title: String) {
        SETUP_OTA("Setup & OTA"),
        COLOROS_17("ColorOS 17"),
        HOME_DOCK("Home & Dock"),
        DRAWER_FOLDERS("Drawer & Folders"),
        LOOK_BADGES("Look & Badges"),
        GESTURES_RAM("Gestures & RAM"),
        BACKUP("Backup")
    }

    private lateinit var rootContainer: LinearLayout
    private lateinit var headerSlot: LinearLayout
    private lateinit var tabBarScroll: HorizontalScrollView
    private lateinit var tabBarRow: LinearLayout
    private lateinit var contentScroll: ScrollView
    private lateinit var tabContentColumn: LinearLayout

    private var activeTab: SettingsTab = SettingsTab.SETUP_OTA

    private var latestOtaInfo: OtaReleaseInfo? = null
    private var otaStatusMessage: String = "Tap to check GitHub Releases for updates"
    private var otaChecking: Boolean = false
    private var otaDownloading: Boolean = false
    private var otaProgressPct: Int = 0
    private var otaProgressLabel: String = ""

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri ?: return@registerForActivityResult
        runCatching {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(ColorNovaApp.instance.prefsStore.exportBackupJson().toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(this, "Backup exported successfully", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, "Export failed: ${it.message}", Toast.LENGTH_LONG).show()
        }
    }

    private val exportLogsLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri ?: return@registerForActivityResult
        runCatching {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(CrashLogManager.readFullLogReport().toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(this, "Crash & runtime logs saved", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, "Save failed: ${it.message}", Toast.LENGTH_LONG).show()
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@registerForActivityResult
        runCatching {
            val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val ok = ColorNovaApp.instance.prefsStore.importBackupJson(text)
            if (ok) {
                Toast.makeText(this, "Backup restored!", Toast.LENGTH_SHORT).show()
                rebuildUi()
            } else {
                Toast.makeText(this, "Invalid ColorNova backup file", Toast.LENGTH_LONG).show()
            }
        }.onFailure {
            Toast.makeText(this, "Import failed: ${it.message}", Toast.LENGTH_LONG).show()
        }
    }

    private val defaultHomeRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        rebuildUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        headerSlot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        tabBarScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        tabBarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tabBarScroll.addView(tabBarRow)

        contentScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
        }
        tabContentColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        contentScroll.addView(tabContentColumn)

        rootContainer.addView(headerSlot, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        rootContainer.addView(contentScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))
        rootContainer.addView(tabBarScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        setContentView(rootContainer)

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val dp = resources.displayMetrics.density
            val hPad = (16 * dp).toInt()
            rootContainer.setPadding(0, sys.top + (10 * dp).toInt(), 0, sys.bottom)
            headerSlot.setPadding(hPad, 0, hPad, (10 * dp).toInt())
            tabBarRow.setPadding(hPad, (10 * dp).toInt(), hPad, (12 * dp).toInt())
            tabContentColumn.setPadding(hPad, (4 * dp).toInt(), hPad, (16 * dp).toInt())
            insets
        }

        rebuildUi()
        triggerOtaCheck(silent = true)
    }

    override fun onResume() {
        super.onResume()
        rebuildUi()
    }

    private fun triggerOtaCheck(silent: Boolean) {
        if (otaChecking || otaDownloading) return
        otaChecking = true
        otaStatusMessage = "Checking GitHub Releases…"
        if (!silent) rebuildUi()

        OtaUpdater.checkForUpdate(
            onSuccess = { info ->
                otaChecking = false
                latestOtaInfo = info
                otaStatusMessage = if (info.isUpdateAvailable) {
                    "Update available: v${info.versionName}"
                } else {
                    "Up to date (v${BuildConfig.VERSION_NAME})"
                }
                rebuildUi()
            },
            onError = { err ->
                otaChecking = false
                otaStatusMessage = if (silent) "Current: v${BuildConfig.VERSION_NAME} • Tap to check OTA" else "Check failed: $err"
                rebuildUi()
            }
        )
    }

    private fun startOtaDownload(info: OtaReleaseInfo) {
        if (otaDownloading) return
        otaDownloading = true
        otaProgressPct = 0
        otaProgressLabel = "Starting download…"
        rebuildUi()

        OtaUpdater.downloadAndInstall(
            context = this,
            release = info,
            onProgress = { downloaded, total ->
                val pct = if (total > 0) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                otaProgressPct = pct
                val dlMb = downloaded / (1024.0 * 1024.0)
                val totMb = if (total > 0) total / (1024.0 * 1024.0) else 0.0
                otaProgressLabel = if (total > 0) {
                    String.format(Locale.getDefault(), "Downloading %.1f / %.1f MB (%d%%)", dlMb, totMb, pct)
                } else {
                    String.format(Locale.getDefault(), "Downloading %.1f MB…", dlMb)
                }
                rebuildUi()
            },
            onReadyToInstall = {
                otaDownloading = false
                otaProgressPct = 100
                otaProgressLabel = "Launching installer…"
                rebuildUi()
            },
            onError = { err ->
                otaDownloading = false
                otaProgressLabel = ""
                Toast.makeText(this, "OTA download failed: $err", Toast.LENGTH_LONG).show()
                rebuildUi()
            }
        )
    }

    private fun rebuildUi() {
        val prefs = ColorNovaApp.instance.prefsStore
        val s = prefs.settings
        val palette = BlurHelper.resolvePalette(this, s)
        val dp = resources.displayMetrics.density

        rootContainer.setBackgroundColor(if (palette.isDark) Color.parseColor("#0A0E16") else Color.parseColor("#EDF2F9"))

        // Top Compact Hero Strip
        headerSlot.removeAllViews()
        val heroRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val appIcon = ImageView(this).apply { setImageResource(R.mipmap.ic_launcher) }
        val iconSz = (42 * dp).toInt()
        heroRow.addView(appIcon, LinearLayout.LayoutParams(iconSz, iconSz).apply { marginEnd = (12 * dp).toInt() })

        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(TextView(this).apply {
            text = "ColorNova Settings"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(this).apply {
            text = "v${BuildConfig.VERSION_NAME} • ColorOS 17 × Nova"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        })
        heroRow.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val ota = latestOtaInfo
        if (ota != null && ota.isUpdateAvailable) {
            val badge = TextView(this).apply {
                text = "Update v${ota.versionName}"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding((10 * dp).toInt(), (5 * dp).toInt(), (10 * dp).toInt(), (5 * dp).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 14f * dp
                    setColor(palette.accent)
                }
                setOnClickListener {
                    activeTab = SettingsTab.SETUP_OTA
                    rebuildUi()
                    showOtaDialog(ota)
                }
            }
            heroRow.addView(badge)
        }
        headerSlot.addView(heroRow)

        // Floating Pill Tabs
        tabBarRow.removeAllViews()
        for (tab in SettingsTab.entries) {
            val selected = tab == activeTab
            val chip = TextView(this).apply {
                text = tab.title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) Color.WHITE else palette.textSecondary)
                setPadding((16 * dp).toInt(), (9 * dp).toInt(), (16 * dp).toInt(), (9 * dp).toInt())
                background = if (selected) {
                    GradientDrawable().apply {
                        cornerRadius = 18f * dp
                        setColor(palette.accent)
                    }
                } else {
                    BlurHelper.createLiquidGlassCard(
                        palette.glassCard,
                        palette.glassCardBottom,
                        palette.glassStroke,
                        18f * dp
                    )
                }
                setOnClickListener {
                    activeTab = tab
                    contentScroll.scrollTo(0, 0)
                    rebuildUi()
                }
            }
            tabBarRow.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * dp).toInt() })
        }

        // Selected Tab Panel (Clean unified glass surface per tab)
        tabContentColumn.removeAllViews()
        val panel = createTabPanel(palette)
        when (activeTab) {
            SettingsTab.SETUP_OTA -> buildSetupAndOtaTab(panel, palette)
            SettingsTab.COLOROS_17 -> buildColorOs17Tab(panel, palette)
            SettingsTab.HOME_DOCK -> buildHomeAndDockTab(panel, palette)
            SettingsTab.DRAWER_FOLDERS -> buildDrawerAndFoldersTab(panel, palette)
            SettingsTab.LOOK_BADGES -> buildLookAndBadgesTab(panel, palette)
            SettingsTab.GESTURES_RAM -> buildGesturesAndRamTab(panel, palette)
            SettingsTab.BACKUP -> buildBackupTab(panel, palette)
        }
        tabContentColumn.addView(panel)
    }

    private fun createTabPanel(palette: PaletteColors): LinearLayout {
        val dp = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = BlurHelper.createLiquidGlassCard(
                palette.glassCard,
                palette.glassCardBottom,
                palette.glassStroke,
                24f * dp
            )
            val p = (16 * dp).toInt()
            setPadding(p, (8 * dp).toInt(), p, (8 * dp).toInt())
        }
    }

    private fun buildSetupAndOtaTab(panel: LinearLayout, palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        val isDefault = isDefaultLauncher()
        addActionRow(
            panel,
            "Default Home Launcher",
            if (isDefault) "Active — ColorNova is your Home app" else "Tap to set ColorNova as default Home",
            palette
        ) { promptDefaultLauncher() }

        val accEnabled = LauncherAccessibilityService.isEnabled(this)
        addActionRow(
            panel,
            "Gesture Actions Service",
            if (accEnabled) "Enabled (Lock Screen, Notifications, Recents)" else "Tap to enable Accessibility service",
            palette
        ) { runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }

        val notifEnabled = LauncherNotificationListener.isEnabled(this)
        addActionRow(
            panel,
            "Badges & Fluid Cloud Listener",
            if (notifEnabled) "Enabled — Live badges & Fluid Cloud active" else "Tap to grant Notification Access",
            palette
        ) { runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }

        addGroupLabel(panel, "OTA SOFTWARE UPDATE", palette)
        val ota = latestOtaInfo
        val otaTitle = if (ota != null && ota.isUpdateAvailable) {
            "Update Available: v${ota.versionName}"
        } else {
            "Check for Updates (v${BuildConfig.VERSION_NAME})"
        }
        addActionRow(panel, otaTitle, otaStatusMessage, palette) {
            if (ota != null && ota.isUpdateAvailable) showOtaDialog(ota) else triggerOtaCheck(silent = false)
        }

        if (otaDownloading) {
            val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = otaProgressPct
                progressTintList = android.content.res.ColorStateList.valueOf(palette.accent)
            }
            panel.addView(bar, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (6 * dp).toInt()
            ).apply { topMargin = (4 * dp).toInt(); bottomMargin = (4 * dp).toInt() })
            panel.addView(TextView(this).apply {
                text = otaProgressLabel
                setTextColor(palette.accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
        } else if (ota != null && ota.isUpdateAvailable) {
            val btn = TextView(this).apply {
                text = "Download & Install v${ota.versionName}"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 16f * dp
                    setColor(palette.accent)
                }
                setOnClickListener { showOtaDialog(ota) }
            }
            panel.addView(btn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * dp).toInt(); bottomMargin = (8 * dp).toInt() })
        }

        addGroupLabel(panel, "CRASH & RUNTIME LOGS", palette)
        addToggleRow(
            panel,
            "Store Crash & Runtime Logs",
            "Automatically save crash stacktraces & events for troubleshooting",
            CrashLogManager.storeLogsEnabled,
            palette
        ) { enabled ->
            CrashLogManager.setStoreLogsEnabled(enabled)
        }
        val crashSummary = if (CrashLogManager.hasCrashLogs()) {
            "Crash log recorded — tap to view, share, or export"
        } else {
            "No crashes recorded — view runtime diagnostic events"
        }
        addActionRow(panel, "View Saved Logs", crashSummary, palette) {
            showLogsViewerDialog()
        }
        addActionRow(panel, "Share Log Report", "Send full crash & runtime logs via Share sheet", palette) {
            shareLogsText()
        }
        addActionRow(panel, "Export Logs to File (.txt)", "Save ColorNova-crash-logs.txt to device storage", palette) {
            exportLogsLauncher.launch("ColorNova-crash-logs.txt")
        }
    }

    private fun showLogsViewerDialog() {
        val report = CrashLogManager.readFullLogReport()
        val scroll = ScrollView(this)
        val tv = TextView(this).apply {
            text = report
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            val p = (16 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
            setTextIsSelectable(true)
        }
        scroll.addView(tv)
        AlertDialog.Builder(this)
            .setTitle("ColorNova Crash & Runtime Logs")
            .setView(scroll)
            .setPositiveButton("Share") { _, _ -> shareLogsText() }
            .setNeutralButton("Export .txt") { _, _ -> exportLogsLauncher.launch("ColorNova-crash-logs.txt") }
            .setNegativeButton("Clear") { _, _ ->
                CrashLogManager.clearAllLogs()
                Toast.makeText(this, "Logs cleared", Toast.LENGTH_SHORT).show()
                rebuildUi()
            }
            .show()
    }

    private fun shareLogsText() {
        val report = CrashLogManager.readFullLogReport()
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "ColorNova Launcher Crash Logs")
                putExtra(Intent.EXTRA_TEXT, report)
            }
            startActivity(Intent.createChooser(intent, "Share ColorNova Logs"))
        }.onFailure {
            Toast.makeText(this, "Could not open share sheet: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildColorOs17Tab(panel: LinearLayout, palette: PaletteColors) {
        val prefs = ColorNovaApp.instance.prefsStore
        val s = prefs.settings
        addToggleRow(panel, "Parallel Interruptible Springs", "Physics-based app, drawer, folder & edit animations", s.enableParallelSpringAnimations, palette) { v ->
            prefs.updateSettings { it.enableParallelSpringAnimations = v }
        }
        addSliderRow(panel, "Spring Stiffness", s.springStiffness.toInt(), 150, 900, palette) { v ->
            prefs.updateSettings { it.springStiffness = v.toFloat() }
        }
        addSliderRow(panel, "Spring Damping (%)", (s.springDamping * 100).roundToInt(), 50, 100, palette) { v ->
            prefs.updateSettings { it.springDamping = v / 100f }
        }
        addToggleRow(panel, "Luminous RenderEffect Blur", "Real-time frosted backdrop blur (Android 12–17)", s.enableLuminousBlur, palette) { v ->
            prefs.updateSettings { it.enableLuminousBlur = v }
        }
        addSliderRow(panel, "Backdrop Blur Radius", s.blurRadius.toInt(), 8, 90, palette) { v ->
            prefs.updateSettings { it.blurRadius = v.toFloat() }
        }
        addToggleRow(panel, "Wallpaper Depth Zoom", "Subtle zoom-out when opening drawer, folder, or search", s.enableWallpaperZoom, palette) { v ->
            prefs.updateSettings { it.enableWallpaperZoom = v }
        }
        addToggleRow(panel, "Fluid Cloud Live Pill", "Top dynamic capsule for media, alerts & battery", s.enableFluidCloud, palette) { v ->
            prefs.updateSettings { it.enableFluidCloud = v }
        }
        addToggleRow(panel, "Smart Shelf (-1 Page)", "Swipe right on home for Flux clock, telemetry & notes", s.enableSmartShelf, palette) { v ->
            prefs.updateSettings { it.enableSmartShelf = v }
        }
        addToggleRow(panel, "Edge Icon Pull-Down", "Swipe down lower outer edges for one-handed reach", s.enableIconPullDown, palette) { v ->
            prefs.updateSettings { it.enableIconPullDown = v }
        }
    }

    private fun buildHomeAndDockTab(panel: LinearLayout, palette: PaletteColors) {
        val prefs = ColorNovaApp.instance.prefsStore
        val s = prefs.settings
        addSliderRow(panel, "Desktop Columns", s.desktopCols, 3, 10, palette) { v ->
            prefs.updateSettings { it.desktopCols = v }
        }
        addSliderRow(panel, "Desktop Rows", s.desktopRows, 4, 12, palette) { v ->
            prefs.updateSettings { it.desktopRows = v }
        }
        addSliderRow(panel, "Desktop Padding (dp)", s.desktopPaddingDp, 0, 28, palette) { v ->
            prefs.updateSettings { it.desktopPaddingDp = v }
        }
        addSliderRow(panel, "Icon Size (%)", (s.desktopIconScale * 100).roundToInt(), 70, 140, palette) { v ->
            prefs.updateSettings { it.desktopIconScale = v / 100f }
        }
        addEnumRow(panel, "Scroll Transition Effect", s.pageTransition.label, PageTransition.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.pageTransition = chosen }
            rebuildUi()
        }
        addEnumRow(panel, "Page Indicator Style", s.pageIndicatorStyle.label, PageIndicatorStyle.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.pageIndicatorStyle = chosen }
            rebuildUi()
        }
        addEnumRow(panel, "Wallpaper Scrolling", s.wallpaperScrollMode.label, WallpaperScrollMode.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.wallpaperScrollMode = chosen }
            rebuildUi()
        }
        addToggleRow(panel, "Show Desktop Labels", "Display app & folder names on home pages", s.showDesktopLabels, palette) { v ->
            prefs.updateSettings { it.showDesktopLabels = v }
        }
        addToggleRow(panel, "Lock Desktop", "Prevent accidental layout modifications", s.lockDesktop, palette) { v ->
            prefs.updateSettings { it.lockDesktop = v }
        }

        addGroupLabel(panel, "DOCK & SEARCH BAR", palette)
        addToggleRow(panel, "Enable Dock", "Show bottom shortcut dock across home pages", s.dockEnabled, palette) { v ->
            prefs.updateSettings { it.dockEnabled = v }
        }
        addSliderRow(panel, "Dock Pages", s.dockPages, 1, 5, palette) { v ->
            prefs.updateSettings { it.dockPages = v }
        }
        addSliderRow(panel, "Dock Icons per Page", s.dockCols, 3, 8, palette) { v ->
            prefs.updateSettings { it.dockCols = v }
        }
        addEnumRow(panel, "Dock Style", s.dockStyle.label, DockStyle.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.dockStyle = chosen }
            rebuildUi()
        }
        addToggleRow(panel, "Dock Icon Labels", "Show app names below dock icons", s.dockShowLabels, palette) { v ->
            prefs.updateSettings { it.dockShowLabels = v }
        }
        addEnumRow(panel, "Search Bar Position", s.searchBarPosition.label, SearchBarPosition.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.searchBarPosition = chosen }
            rebuildUi()
        }
        addEnumRow(panel, "Search Bar Style", s.searchBarStyle.label, SearchBarStyle.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.searchBarStyle = chosen }
            rebuildUi()
        }
    }

    private fun buildDrawerAndFoldersTab(panel: LinearLayout, palette: PaletteColors) {
        val prefs = ColorNovaApp.instance.prefsStore
        val s = prefs.settings
        addEnumRow(panel, "Drawer Layout", s.drawerLayout.label, DrawerLayoutMode.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.drawerLayout = chosen }
            rebuildUi()
        }
        addSliderRow(panel, "Drawer Columns", s.drawerCols, 3, 8, palette) { v ->
            prefs.updateSettings { it.drawerCols = v }
        }
        addEnumRow(panel, "Drawer Search Position", s.drawerSearchPosition.label, DrawerSearchPosition.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.drawerSearchPosition = chosen }
            rebuildUi()
        }
        addSliderRow(panel, "Background Tint Opacity", s.drawerBackgroundAlpha, 30, 255, palette) { v ->
            prefs.updateSettings { it.drawerBackgroundAlpha = v }
        }
        addToggleRow(panel, "Suggested Apps Row", "Frequently used apps row at top of drawer", s.drawerShowSuggestions, palette) { v ->
            prefs.updateSettings { it.drawerShowSuggestions = v }
        }
        addToggleRow(panel, "Custom Drawer Tabs", "Filter apps into custom category tabs", s.drawerTabsEnabled, palette) { v ->
            prefs.updateSettings { it.drawerTabsEnabled = v }
        }
        addToggleRow(panel, "A–Z Fast Scroller", "Quick jump alphabet bar on right edge", s.drawerFastScroll, palette) { v ->
            prefs.updateSettings { it.drawerFastScroll = v }
        }
        addActionRow(panel, "Hidden Apps (${s.hiddenApps.size})", "Tap to unhide or hide apps from drawer", palette) {
            promptManageHiddenApps()
        }

        addGroupLabel(panel, "FOLDERS (COLOROS LARGE + NOVA)", palette)
        addEnumRow(panel, "Default Folder Style", s.defaultFolderStyle.label, FolderStyle.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.defaultFolderStyle = chosen }
            rebuildUi()
        }
        addEnumRow(panel, "Folder Window Style", s.folderWindowStyle.label, FolderWindowStyle.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.folderWindowStyle = chosen }
            rebuildUi()
        }
        addSliderRow(panel, "Expanded Folder Columns", s.folderGridCols, 2, 5, palette) { v ->
            prefs.updateSettings { it.folderGridCols = v }
        }
    }

    private fun buildLookAndBadgesTab(panel: LinearLayout, palette: PaletteColors) {
        val prefs = ColorNovaApp.instance.prefsStore
        val s = prefs.settings
        val currentPackLabel = if (s.iconPackPackage.isNullOrBlank()) {
            "System Icons"
        } else {
            ColorNovaApp.instance.iconPackManager.getInstalledIconPacks()
                .firstOrNull { it.packageName == s.iconPackPackage }?.label ?: s.iconPackPackage!!
        }
        addActionRow(panel, "Icon Pack", currentPackLabel, palette) { promptIconPackPicker() }
        addEnumRow(panel, "Adaptive Icon Shape", s.iconShape.label, IconShape.entries, { it.label }, palette) { chosen ->
            ColorNovaApp.instance.iconPackManager.clearCache()
            prefs.updateSettings { it.iconShape = chosen }
            rebuildUi()
        }

        addGroupLabel(panel, "THEMES, MATERIAL & BLUR", palette)
        addEnumRow(panel, "Theme Style", s.themeStyle.label, ThemeStyle.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.themeStyle = chosen }
            rebuildUi()
        }
        addEnumRow(panel, "Theme Palette", s.themePalette.label, ThemePalette.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.themePalette = chosen }
            rebuildUi()
        }
        addEnumRow(panel, "Appearance Mode", s.appearanceMode.label, AppearanceMode.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.appearanceMode = chosen }
            rebuildUi()
        }
        addToggleRow(panel, "Material You Dynamic Accent", "Use Android wallpaper Monet accent across launcher UI", s.useMaterialDynamicColors, palette) { v ->
            prefs.updateSettings { it.useMaterialDynamicColors = v }
            rebuildUi()
        }
        addToggleRow(panel, "Luminous Glass Borders", "Show specular white rim highlights on glass cards", s.showGlassBorders, palette) { v ->
            prefs.updateSettings { it.showGlassBorders = v }
            rebuildUi()
        }
        addSliderRow(panel, "Glass Surface Opacity", s.glassOpacity, 60, 255, palette) { v ->
            prefs.updateSettings { it.glassOpacity = v }
            rebuildUi()
        }

        addGroupLabel(panel, "STATUS BAR BACKGROUND & TINT", palette)
        addToggleRow(panel, "Status Bar Background Tint", "Enable translucent, gradient, or frosted tint behind status bar", s.statusBarBlueEnabled, palette) { v ->
            prefs.updateSettings { it.statusBarBlueEnabled = v }
        }
        addEnumRow(panel, "Status Bar Tint Style", s.statusBarTintStyle.label, StatusBarTintStyle.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings {
                it.statusBarTintStyle = chosen
                it.statusBarBlueEnabled = true
            }
            rebuildUi()
        }
        val sbPresets = listOf(
            "ColorOS Blue" to "#0A84FF",
            "Wallpaper Accent" to "WALLPAPER",
            "Deep Sapphire" to "#0044AA",
            "Ocean Cyan" to "#00B4D8",
            "Indigo Night" to "#3B38A0",
            "Dark Scrim" to "#111827"
        )
        val curSbName = sbPresets.firstOrNull { it.second.equals(s.statusBarTintColorHex, ignoreCase = true) }?.first ?: s.statusBarTintColorHex
        addActionRow(panel, "Status Bar Tint Color", curSbName, palette) {
            val names = sbPresets.map { it.first }.toTypedArray()
            val idx = sbPresets.indexOfFirst { it.second.equals(s.statusBarTintColorHex, ignoreCase = true) }.coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle("Status Bar Tint Color")
                .setSingleChoiceItems(names, idx) { d, chosenIdx ->
                    d.dismiss()
                    prefs.updateSettings {
                        it.statusBarTintColorHex = sbPresets[chosenIdx].second
                        it.statusBarBlueEnabled = true
                    }
                    rebuildUi()
                }
                .show()
        }
        addSliderRow(panel, "Status Bar Transparency / Intensity (%)", s.statusBarTintIntensity, 0, 100, palette) { v ->
            prefs.updateSettings { it.statusBarTintIntensity = v }
        }

        addGroupLabel(panel, "LABELS & NOTIFICATION BADGES", palette)
        addToggleRow(panel, "Single-Line App Labels", "Truncate long names cleanly to 1 line", s.iconLabelSingleLine, palette) { v ->
            prefs.updateSettings { it.iconLabelSingleLine = v }
        }
        addToggleRow(panel, "Label Drop Shadow", "Improve icon label readability on bright wallpapers", s.iconLabelShadow, palette) { v ->
            prefs.updateSettings { it.iconLabelShadow = v }
        }
        addEnumRow(panel, "Badge Style", s.badgeStyle.label, BadgeStyle.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.badgeStyle = chosen }
            rebuildUi()
        }
        addEnumRow(panel, "Badge Corner", s.badgePosition.label, BadgePosition.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.badgePosition = chosen }
            rebuildUi()
        }
    }

    private fun buildGesturesAndRamTab(panel: LinearLayout, palette: PaletteColors) {
        val prefs = ColorNovaApp.instance.prefsStore
        val s = prefs.settings
        addEnumRow(panel, "Recents Action Mode", s.recentsMode.label, RecentsMode.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.recentsMode = chosen }
            rebuildUi()
        }
        addEnumRow(panel, "Recents Layout Style", s.recentsStyle.label, RecentsStyle.entries, { it.label }, palette) { chosen ->
            prefs.updateSettings { it.recentsStyle = chosen }
            rebuildUi()
        }
        addToggleRow(panel, "Show Free & Used RAM Bar in Recents", "Display live RAM usage bar & background RAM cleaner in Recents", s.showRamInRecents, palette) { v ->
            prefs.updateSettings { it.showRamInRecents = v }
        }
        addActionRow(panel, "Usage Access Permission", "Allow live recent-app ordering inside ColorNova Recents", palette) {
            runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        }

        addGroupLabel(panel, "HOME GESTURES", palette)
        addGestureRow(panel, "Double Tap", s.doubleTapAction, palette) { a, k ->
            prefs.updateSettings { it.doubleTapAction = a; it.doubleTapAppKey = k }
        }
        addGestureRow(panel, "Swipe Up (Desktop)", s.swipeUpDesktopAction, palette) { a, k ->
            prefs.updateSettings { it.swipeUpDesktopAction = a; it.swipeUpDesktopAppKey = k }
        }
        addGestureRow(panel, "Swipe Down (Desktop)", s.swipeDownDesktopAction, palette) { a, k ->
            prefs.updateSettings { it.swipeDownDesktopAction = a; it.swipeDownDesktopAppKey = k }
        }
        addGestureRow(panel, "Two-Finger Swipe Up", s.twoFingerSwipeUpAction, palette) { a, k ->
            prefs.updateSettings { it.twoFingerSwipeUpAction = a; it.twoFingerSwipeUpAppKey = k }
        }
        addGestureRow(panel, "Two-Finger Swipe Down", s.twoFingerSwipeDownAction, palette) { a, k ->
            prefs.updateSettings { it.twoFingerSwipeDownAction = a; it.twoFingerSwipeDownAppKey = k }
        }
        addGestureRow(panel, "Pinch In", s.pinchInAction, palette) { a, _ ->
            prefs.updateSettings { it.pinchInAction = a }
        }
        addGestureRow(panel, "Pinch Out", s.pinchOutAction, palette) { a, _ ->
            prefs.updateSettings { it.pinchOutAction = a }
        }
        addGestureRow(panel, "Home Button (on Default Page)", s.homeButtonAction, palette) { a, _ ->
            prefs.updateSettings { it.homeButtonAction = a }
        }
    }

    private fun buildBackupTab(panel: LinearLayout, palette: PaletteColors) {
        val prefs = ColorNovaApp.instance.prefsStore
        addActionRow(panel, "Export Launcher Backup (.json)", "Save all home screens, folders, dock & settings", palette) {
            exportLauncher.launch("ColorNova-backup.json")
        }
        addActionRow(panel, "Restore Launcher Backup (.json)", "Import previously saved ColorNova layout & settings", palette) {
            importLauncher.launch(arrayOf("application/json", "*/*"))
        }
        addActionRow(panel, "Reset Home Layout to Default", "Repopulate default ColorOS Large Folder & Dock", palette) {
            AlertDialog.Builder(this)
                .setTitle("Reset Home Layout?")
                .setMessage("Your desktop pages and dock will be restored to defaults.")
                .setPositiveButton("Reset") { _, _ ->
                    prefs.resetLayoutToDefault()
                    ColorNovaApp.instance.appRepository.reloadApps()
                    Toast.makeText(this, "Home layout reset", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showOtaDialog(info: OtaReleaseInfo) {
        val msg = buildString {
            append("New Version: v${info.versionName} (code ${info.versionCode})\n")
            if (info.changelog.isNotBlank()) {
                append("\nChangelog:\n")
                append(info.changelog)
            }
        }
        AlertDialog.Builder(this)
            .setTitle("ColorNova OTA Update")
            .setMessage(msg)
            .setPositiveButton("Download & Install") { _, _ -> startOtaDownload(info) }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun isDefaultLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val res = packageManager.resolveActivity(intent, 0)
        return res?.activityInfo?.packageName == packageName
    }

    private fun promptDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                val ok = runCatching {
                    defaultHomeRoleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                }.isSuccess
                if (ok) return
            }
        }
        runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
    }

    private fun promptIconPackPicker() {
        val packs = ColorNovaApp.instance.iconPackManager.getInstalledIconPacks()
        val labels = mutableListOf("System Icons (Default)")
        labels.addAll(packs.map { it.label })
        val currentPkg = ColorNovaApp.instance.prefsStore.settings.iconPackPackage
        val selected = if (currentPkg == null) 0 else (packs.indexOfFirst { it.packageName == currentPkg } + 1).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("Select Icon Pack")
            .setSingleChoiceItems(labels.toTypedArray(), selected) { dialog, idx ->
                val pkg = if (idx == 0) null else packs[idx - 1].packageName
                ColorNovaApp.instance.iconPackManager.clearCache()
                ColorNovaApp.instance.prefsStore.updateSettings { it.iconPackPackage = pkg }
                dialog.dismiss()
                rebuildUi()
            }
            .show()
    }

    private fun promptManageHiddenApps() {
        val repo = ColorNovaApp.instance.appRepository
        val prefs = ColorNovaApp.instance.prefsStore
        val apps = repo.allApps
        val labels = apps.map { repo.getDisplayLabel(it) }.toTypedArray()
        val hidden = prefs.settings.hiddenApps
        val checked = BooleanArray(apps.size) { hidden.contains(apps[it].componentKey) }

        AlertDialog.Builder(this)
            .setTitle("Hidden Apps (Checked = Hidden)")
            .setMultiChoiceItems(labels, checked) { _, idx, isChecked ->
                val key = apps[idx].componentKey
                if (isChecked) hidden.add(key) else hidden.remove(key)
            }
            .setPositiveButton("Save") { _, _ ->
                prefs.updateSettings { it.hiddenApps = hidden }
                rebuildUi()
            }
            .show()
    }

    private fun addGroupLabel(panel: LinearLayout, title: String, palette: PaletteColors) {
        val dp = resources.displayMetrics.density
        maybeAddDivider(panel, palette)
        panel.addView(TextView(this).apply {
            text = title
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setPadding(0, (14 * dp).toInt(), 0, (4 * dp).toInt())
        })
    }

    private fun maybeAddDivider(panel: LinearLayout, palette: PaletteColors) {
        if (panel.childCount > 0) {
            panel.addView(View(this).apply {
                setBackgroundColor(palette.dividerColor)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        }
    }

    private fun addToggleRow(
        panel: LinearLayout,
        title: String,
        subtitle: String,
        initial: Boolean,
        palette: PaletteColors,
        onToggle: (Boolean) -> Unit
    ) {
        maybeAddDivider(panel, palette)
        val dp = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (12 * dp).toInt(), 0, (12 * dp).toInt())
        }
        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(this).apply {
            text = title
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        })
        textCol.addView(TextView(this).apply {
            text = subtitle
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        })

        var state = initial
        val trackW = (46 * dp).toInt()
        val trackH = (26 * dp).toInt()
        val thumbSz = (20 * dp).toInt()
        val track = FrameLayout(this)
        val thumb = View(this)

        fun styleSwitch() {
            track.background = GradientDrawable().apply {
                cornerRadius = trackH / 2f
                setColor(if (state) palette.accent else Color.argb(70, 140, 155, 180))
            }
            thumb.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
            val lp = FrameLayout.LayoutParams(thumbSz, thumbSz, Gravity.CENTER_VERTICAL or if (state) Gravity.END else Gravity.START).apply {
                val m = (3 * dp).toInt()
                setMargins(m, 0, m, 0)
            }
            thumb.layoutParams = lp
        }
        track.addView(thumb)
        styleSwitch()

        row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = (12 * dp).toInt()
        })
        row.addView(track, LinearLayout.LayoutParams(trackW, trackH))
        row.setOnClickListener {
            state = !state
            styleSwitch()
            onToggle(state)
        }
        panel.addView(row)
    }

    private fun addSliderRow(
        panel: LinearLayout,
        title: String,
        current: Int,
        min: Int,
        max: Int,
        palette: PaletteColors,
        onCommit: (Int) -> Unit
    ) {
        maybeAddDivider(panel, palette)
        val dp = resources.displayMetrics.density
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (12 * dp).toInt(), 0, (12 * dp).toInt())
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(this).apply {
            text = title
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val valTv = TextView(this).apply {
            text = current.toString()
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding((10 * dp).toInt(), (3 * dp).toInt(), (10 * dp).toInt(), (3 * dp).toInt())
            background = BlurHelper.createGlassDrawable(palette.accentSoft, Color.TRANSPARENT, 12f * dp, 0)
        }
        header.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(valTv)

        val seek = SeekBar(this).apply {
            this.max = (max - min).coerceAtLeast(1)
            this.progress = (current - min).coerceIn(0, this.max)
            progressTintList = android.content.res.ColorStateList.valueOf(palette.accent)
            thumbTintList = android.content.res.ColorStateList.valueOf(palette.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    valTv.text = (min + p).toString()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    onCommit(min + (sb?.progress ?: 0))
                }
            })
        }
        col.addView(header)
        col.addView(seek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (6 * dp).toInt() })
        panel.addView(col)
    }

    private fun addActionRow(
        panel: LinearLayout,
        title: String,
        subtitle: String,
        palette: PaletteColors,
        onClick: () -> Unit
    ) {
        maybeAddDivider(panel, palette)
        val dp = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (12 * dp).toInt(), 0, (12 * dp).toInt())
            setOnClickListener { onClick() }
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = title
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        })
        col.addView(TextView(this).apply {
            text = subtitle
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        })
        val chevron = TextView(this).apply {
            text = "›"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        }
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(chevron)
        panel.addView(row)
    }

    private fun <T> addEnumRow(
        panel: LinearLayout,
        title: String,
        currentLabel: String,
        entries: List<T>,
        labelOf: (T) -> String,
        palette: PaletteColors,
        onPicked: (T) -> Unit
    ) {
        addActionRow(panel, title, currentLabel, palette) {
            val labels = entries.map(labelOf).toTypedArray()
            val curIdx = labels.indexOf(currentLabel).coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, curIdx) { d, i ->
                    d.dismiss()
                    onPicked(entries[i])
                }
                .show()
        }
    }

    private fun addGestureRow(
        panel: LinearLayout,
        title: String,
        current: GestureAction,
        palette: PaletteColors,
        onPicked: (GestureAction, String?) -> Unit
    ) {
        addActionRow(panel, title, current.label, palette) {
            val actions = GestureAction.entries
            val labels = actions.map { it.label }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, actions.indexOf(current)) { d, idx ->
                    d.dismiss()
                    val picked = actions[idx]
                    if (picked == GestureAction.LAUNCH_APP) {
                        val repo = ColorNovaApp.instance.appRepository
                        val apps = repo.allApps
                        val appLabels = apps.map { repo.getDisplayLabel(it) }.toTypedArray()
                        AlertDialog.Builder(this)
                            .setTitle("Select App")
                            .setItems(appLabels) { _, appIdx ->
                                onPicked(GestureAction.LAUNCH_APP, apps[appIdx].componentKey)
                                rebuildUi()
                            }
                            .show()
                    } else {
                        onPicked(picked, null)
                        rebuildUi()
                    }
                }
                .show()
        }
    }
}
