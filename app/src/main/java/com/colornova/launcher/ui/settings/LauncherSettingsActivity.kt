package com.colornova.launcher.ui.settings

import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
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
import com.colornova.launcher.model.LauncherSettings
import com.colornova.launcher.model.PageIndicatorStyle
import com.colornova.launcher.model.PageTransition
import com.colornova.launcher.model.SearchBarPosition
import com.colornova.launcher.model.SearchBarStyle
import com.colornova.launcher.model.ThemePalette
import com.colornova.launcher.model.WallpaperScrollMode
import com.colornova.launcher.service.LauncherAccessibilityService
import com.colornova.launcher.service.LauncherNotificationListener
import kotlin.math.roundToInt

class LauncherSettingsActivity : AppCompatActivity() {

    private lateinit var rootScroll: ScrollView
    private lateinit var contentColumn: LinearLayout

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

        rootScroll = ScrollView(this)
        contentColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        rootScroll.addView(contentColumn)
        setContentView(rootScroll)

        ViewCompat.setOnApplyWindowInsetsListener(rootScroll) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val dp = resources.displayMetrics.density
            val p = (16 * dp).toInt()
            contentColumn.setPadding(p, sys.top + p, p, sys.bottom + p)
            insets
        }

        rebuildUi()
    }

    override fun onResume() {
        super.onResume()
        rebuildUi()
    }

    private fun rebuildUi() {
        val prefs = ColorNovaApp.instance.prefsStore
        val s = prefs.settings
        val palette = BlurHelper.resolvePalette(this, s)
        val dp = resources.displayMetrics.density

        rootScroll.setBackgroundColor(if (palette.isDark) Color.parseColor("#0B0F17") else Color.parseColor("#EEF2F9"))
        contentColumn.removeAllViews()

        // Title Header
        contentColumn.addView(TextView(this).apply {
            text = "ColorNova Settings"
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
        })
        contentColumn.addView(TextView(this).apply {
            text = "ColorOS 17 Luminous Physics × Nova Power Customization"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (18 * dp).toInt() })

        // 1. System Integration
        addSection("System & ColorOS 17 Setup", palette) { card ->
            val isDefault = isDefaultLauncher()
            addActionRow(
                card,
                "Default Home Launcher",
                if (isDefault) "Active — ColorNova is your Home app" else "Tap to set ColorNova as default Home",
                palette
            ) { promptDefaultLauncher() }

            val accEnabled = LauncherAccessibilityService.isEnabled(this)
            addActionRow(
                card,
                "Gesture Actions Service",
                if (accEnabled) "Enabled (Lock Screen, Notifications, Recents)" else "Tap to enable Accessibility service",
                palette
            ) {
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }

            val notifEnabled = LauncherNotificationListener.isEnabled(this)
            addActionRow(
                card,
                "Badges & Fluid Cloud Listener",
                if (notifEnabled) "Enabled — Live notification badges & Fluid Cloud active" else "Tap to grant Notification Access",
                palette
            ) {
                runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }
        }

        // 2. ColorOS 17 Animations & Experience
        addSection("ColorOS 17 Animations & Luminous UI", palette) { card ->
            addToggleRow(card, "Parallel Interruptible Springs", "Physics-based app, drawer, folder & edit animations", s.enableParallelSpringAnimations, palette) { v ->
                prefs.updateSettings { it.enableParallelSpringAnimations = v }
            }
            addSliderRow(card, "Spring Stiffness", s.springStiffness.toInt(), 150, 900, palette) { v ->
                prefs.updateSettings { it.springStiffness = v.toFloat() }
            }
            addSliderRow(card, "Spring Damping (%)", (s.springDamping * 100).roundToInt(), 50, 100, palette) { v ->
                prefs.updateSettings { it.springDamping = v / 100f }
            }
            addToggleRow(card, "Luminous RenderEffect Blur", "Real-time frosted backdrop blur (Android 12–17)", s.enableLuminousBlur, palette) { v ->
                prefs.updateSettings { it.enableLuminousBlur = v }
            }
            addSliderRow(card, "Backdrop Blur Radius", s.blurRadius.toInt(), 8, 90, palette) { v ->
                prefs.updateSettings { it.blurRadius = v.toFloat() }
            }
            addToggleRow(card, "Wallpaper Depth Zoom", "Subtle zoom-out when opening drawer, folder, or search", s.enableWallpaperZoom, palette) { v ->
                prefs.updateSettings { it.enableWallpaperZoom = v }
            }
            addToggleRow(card, "Fluid Cloud Live Pill", "Top dynamic capsule for media, alerts & battery", s.enableFluidCloud, palette) { v ->
                prefs.updateSettings { it.enableFluidCloud = v }
            }
            addToggleRow(card, "Smart Shelf (-1 Page)", "Swipe right on home for Flux clock, telemetry & notes", s.enableSmartShelf, palette) { v ->
                prefs.updateSettings { it.enableSmartShelf = v }
            }
            addToggleRow(card, "Edge Icon Pull-Down", "Swipe down lower outer edges for one-handed reach", s.enableIconPullDown, palette) { v ->
                prefs.updateSettings { it.enableIconPullDown = v }
            }
        }

        // 3. Desktop & Grid (Nova)
        addSection("Home Screen & Grid (Nova)", palette) { card ->
            addSliderRow(card, "Desktop Columns", s.desktopCols, 3, 10, palette) { v ->
                prefs.updateSettings { it.desktopCols = v }
            }
            addSliderRow(card, "Desktop Rows", s.desktopRows, 4, 12, palette) { v ->
                prefs.updateSettings { it.desktopRows = v }
            }
            addSliderRow(card, "Desktop Padding (dp)", s.desktopPaddingDp, 0, 28, palette) { v ->
                prefs.updateSettings { it.desktopPaddingDp = v }
            }
            addSliderRow(card, "Icon Size (%)", (s.desktopIconScale * 100).roundToInt(), 70, 140, palette) { v ->
                prefs.updateSettings { it.desktopIconScale = v / 100f }
            }
            addEnumRow(card, "Scroll Transition Effect", s.pageTransition.label, PageTransition.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.pageTransition = chosen }
                rebuildUi()
            }
            addEnumRow(card, "Page Indicator Style", s.pageIndicatorStyle.label, PageIndicatorStyle.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.pageIndicatorStyle = chosen }
                rebuildUi()
            }
            addEnumRow(card, "Wallpaper Scrolling", s.wallpaperScrollMode.label, WallpaperScrollMode.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.wallpaperScrollMode = chosen }
                rebuildUi()
            }
            addToggleRow(card, "Show Desktop Labels", "Display app & folder names on home pages", s.showDesktopLabels, palette) { v ->
                prefs.updateSettings { it.showDesktopLabels = v }
            }
            addToggleRow(card, "Lock Desktop", "Prevent accidental layout modifications", s.lockDesktop, palette) { v ->
                prefs.updateSettings { it.lockDesktop = v }
            }
        }

        // 4. Dock & Search Bar
        addSection("Dock & Search Bar", palette) { card ->
            addToggleRow(card, "Enable Dock", "Show bottom shortcut dock across home pages", s.dockEnabled, palette) { v ->
                prefs.updateSettings { it.dockEnabled = v }
            }
            addSliderRow(card, "Dock Pages", s.dockPages, 1, 5, palette) { v ->
                prefs.updateSettings { it.dockPages = v }
            }
            addSliderRow(card, "Dock Icons per Page", s.dockCols, 3, 8, palette) { v ->
                prefs.updateSettings { it.dockCols = v }
            }
            addEnumRow(card, "Dock Style", s.dockStyle.label, DockStyle.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.dockStyle = chosen }
                rebuildUi()
            }
            addToggleRow(card, "Dock Icon Labels", "Show app names below dock icons", s.dockShowLabels, palette) { v ->
                prefs.updateSettings { it.dockShowLabels = v }
            }
            addEnumRow(card, "Search Bar Position", s.searchBarPosition.label, SearchBarPosition.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.searchBarPosition = chosen }
                rebuildUi()
            }
            addEnumRow(card, "Search Bar Style", s.searchBarStyle.label, SearchBarStyle.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.searchBarStyle = chosen }
                rebuildUi()
            }
        }

        // 5. App Drawer (Nova)
        addSection("App Drawer (Nova)", palette) { card ->
            addEnumRow(card, "Drawer Layout", s.drawerLayout.label, DrawerLayoutMode.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.drawerLayout = chosen }
                rebuildUi()
            }
            addSliderRow(card, "Drawer Columns", s.drawerCols, 3, 8, palette) { v ->
                prefs.updateSettings { it.drawerCols = v }
            }
            addEnumRow(card, "Drawer Search Position", s.drawerSearchPosition.label, DrawerSearchPosition.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.drawerSearchPosition = chosen }
                rebuildUi()
            }
            addSliderRow(card, "Background Opacity", s.drawerBackgroundAlpha, 80, 255, palette) { v ->
                prefs.updateSettings { it.drawerBackgroundAlpha = v }
            }
            addToggleRow(card, "Suggested Apps Row", "Frequently used apps row at top of drawer", s.drawerShowSuggestions, palette) { v ->
                prefs.updateSettings { it.drawerShowSuggestions = v }
            }
            addToggleRow(card, "Custom Drawer Tabs", "Filter apps into custom category tabs", s.drawerTabsEnabled, palette) { v ->
                prefs.updateSettings { it.drawerTabsEnabled = v }
            }
            addToggleRow(card, "A–Z Fast Scroller", "Quick jump alphabet bar on right edge", s.drawerFastScroll, palette) { v ->
                prefs.updateSettings { it.drawerFastScroll = v }
            }
            addActionRow(card, "Hidden Apps (${s.hiddenApps.size})", "Tap to unhide or hide apps from drawer", palette) {
                promptManageHiddenApps()
            }
        }

        // 6. Folders
        addSection("Folders (ColorOS Large + Nova)", palette) { card ->
            addEnumRow(card, "Default Folder Style", s.defaultFolderStyle.label, FolderStyle.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.defaultFolderStyle = chosen }
                rebuildUi()
            }
            addEnumRow(card, "Folder Window Style", s.folderWindowStyle.label, FolderWindowStyle.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.folderWindowStyle = chosen }
                rebuildUi()
            }
            addSliderRow(card, "Expanded Folder Columns", s.folderGridCols, 2, 5, palette) { v ->
                prefs.updateSettings { it.folderGridCols = v }
            }
        }

        // 7. Look & Feel / Icon Packs
        addSection("Look & Feel • Icon Packs", palette) { card ->
            val currentPackLabel = if (s.iconPackPackage.isNullOrBlank()) {
                "System Icons"
            } else {
                ColorNovaApp.instance.iconPackManager.getInstalledIconPacks()
                    .firstOrNull { it.packageName == s.iconPackPackage }?.label ?: s.iconPackPackage!!
            }
            addActionRow(card, "Icon Pack", currentPackLabel, palette) { promptIconPackPicker() }
            addEnumRow(card, "Adaptive Icon Shape", s.iconShape.label, IconShape.entries, { it.label }, palette) { chosen ->
                ColorNovaApp.instance.iconPackManager.clearCache()
                prefs.updateSettings { it.iconShape = chosen }
                rebuildUi()
            }
            addEnumRow(card, "Theme Palette", s.themePalette.label, ThemePalette.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.themePalette = chosen }
                rebuildUi()
            }
            addEnumRow(card, "Appearance Mode", s.appearanceMode.label, AppearanceMode.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.appearanceMode = chosen }
                rebuildUi()
            }
            addToggleRow(card, "Single-Line App Labels", "Truncate long names cleanly to 1 line", s.iconLabelSingleLine, palette) { v ->
                prefs.updateSettings { it.iconLabelSingleLine = v }
            }
            addToggleRow(card, "Label Drop Shadow", "Improve icon label readability on bright wallpapers", s.iconLabelShadow, palette) { v ->
                prefs.updateSettings { it.iconLabelShadow = v }
            }
        }

        // 8. Gestures & Inputs
        addSection("Gestures & Inputs", palette) { card ->
            addGestureRow(card, "Double Tap", s.doubleTapAction, palette) { a, k ->
                prefs.updateSettings { it.doubleTapAction = a; it.doubleTapAppKey = k }
            }
            addGestureRow(card, "Swipe Up (Desktop)", s.swipeUpDesktopAction, palette) { a, k ->
                prefs.updateSettings { it.swipeUpDesktopAction = a; it.swipeUpDesktopAppKey = k }
            }
            addGestureRow(card, "Swipe Down (Desktop)", s.swipeDownDesktopAction, palette) { a, k ->
                prefs.updateSettings { it.swipeDownDesktopAction = a; it.swipeDownDesktopAppKey = k }
            }
            addGestureRow(card, "Two-Finger Swipe Up", s.twoFingerSwipeUpAction, palette) { a, k ->
                prefs.updateSettings { it.twoFingerSwipeUpAction = a; it.twoFingerSwipeUpAppKey = k }
            }
            addGestureRow(card, "Two-Finger Swipe Down", s.twoFingerSwipeDownAction, palette) { a, k ->
                prefs.updateSettings { it.twoFingerSwipeDownAction = a; it.twoFingerSwipeDownAppKey = k }
            }
            addGestureRow(card, "Pinch In", s.pinchInAction, palette) { a, _ ->
                prefs.updateSettings { it.pinchInAction = a }
            }
            addGestureRow(card, "Pinch Out", s.pinchOutAction, palette) { a, _ ->
                prefs.updateSettings { it.pinchOutAction = a }
            }
            addGestureRow(card, "Home Button (on Default Page)", s.homeButtonAction, palette) { a, _ ->
                prefs.updateSettings { it.homeButtonAction = a }
            }
        }

        // 9. Notification Badges
        addSection("Notification Badges", palette) { card ->
            addEnumRow(card, "Badge Style", s.badgeStyle.label, BadgeStyle.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.badgeStyle = chosen }
                rebuildUi()
            }
            addEnumRow(card, "Badge Corner", s.badgePosition.label, BadgePosition.entries, { it.label }, palette) { chosen ->
                prefs.updateSettings { it.badgePosition = chosen }
                rebuildUi()
            }
        }

        // 10. Backup & Restore
        addSection("Backup & Restore", palette) { card ->
            addActionRow(card, "Export Launcher Backup (.json)", "Save all home screens, folders, dock & settings", palette) {
                exportLauncher.launch("ColorNova-backup.json")
            }
            addActionRow(card, "Restore Launcher Backup (.json)", "Import previously saved ColorNova layout & settings", palette) {
                importLauncher.launch(arrayOf("application/json", "*/*"))
            }
            addActionRow(card, "Reset Home Layout to Default", "Repopulate default ColorOS Large Folder & Dock", palette) {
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
                defaultHomeRoleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                return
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

    private fun addSection(title: String, palette: PaletteColors, builder: (LinearLayout) -> Unit) {
        val dp = resources.displayMetrics.density
        contentColumn.addView(TextView(this).apply {
            text = title.uppercase()
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = (8 * dp).toInt()
            bottomMargin = (8 * dp).toInt()
            marginStart = (4 * dp).toInt()
        })

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = BlurHelper.createGlassDrawable(palette.glassCard, palette.glassStroke, 20f * dp)
            val p = (14 * dp).toInt()
            setPadding(p, (6 * dp).toInt(), p, (6 * dp).toInt())
        }
        builder(card)
        contentColumn.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (14 * dp).toInt() })
    }

    private fun addToggleRow(
        card: LinearLayout,
        title: String,
        subtitle: String,
        initial: Boolean,
        palette: PaletteColors,
        onToggle: (Boolean) -> Unit
    ) {
        val dp = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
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
        val sw = Switch(this).apply {
            isChecked = initial
            setOnCheckedChangeListener { _, checked -> onToggle(checked) }
        }
        row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = (12 * dp).toInt()
        })
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        card.addView(row)
    }

    private fun addSliderRow(
        card: LinearLayout,
        title: String,
        current: Int,
        min: Int,
        max: Int,
        palette: PaletteColors,
        onCommit: (Int) -> Unit
    ) {
        val dp = resources.displayMetrics.density
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val titleTv = TextView(this).apply {
            text = title
            setTextColor(palette.textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val valTv = TextView(this).apply {
            text = current.toString()
            setTextColor(palette.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
        }
        header.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(valTv)

        val seek = SeekBar(this).apply {
            this.max = (max - min).coerceAtLeast(1)
            this.progress = (current - min).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + p
                    valTv.text = v.toString()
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
        ).apply { topMargin = (4 * dp).toInt() })
        card.addView(col)
    }

    private fun addActionRow(
        card: LinearLayout,
        title: String,
        subtitle: String,
        palette: PaletteColors,
        onClick: () -> Unit
    ) {
        val dp = resources.displayMetrics.density
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (11 * dp).toInt(), 0, (11 * dp).toInt())
            setOnClickListener { onClick() }
        }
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
        card.addView(col)
    }

    private fun <T> addEnumRow(
        card: LinearLayout,
        title: String,
        currentLabel: String,
        entries: List<T>,
        labelOf: (T) -> String,
        palette: PaletteColors,
        onPicked: (T) -> Unit
    ) {
        addActionRow(card, title, currentLabel, palette) {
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
        card: LinearLayout,
        title: String,
        current: GestureAction,
        palette: PaletteColors,
        onPicked: (GestureAction, String?) -> Unit
    ) {
        addActionRow(card, title, current.label, palette) {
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
