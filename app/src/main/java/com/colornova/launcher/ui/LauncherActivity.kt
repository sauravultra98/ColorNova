package com.colornova.launcher.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.CrashLogManager
import com.colornova.launcher.engine.GestureActionExecutor
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SpringPhysicsEngine
import com.colornova.launcher.engine.WidgetHostHelper
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.BuiltInWidgetType
import com.colornova.launcher.model.DesktopItem
import com.colornova.launcher.model.DockEntry
import com.colornova.launcher.model.FolderStyle
import com.colornova.launcher.model.GestureAction
import com.colornova.launcher.model.LauncherSettings
import com.colornova.launcher.model.PageTransition
import com.colornova.launcher.model.SearchBarPosition
import com.colornova.launcher.model.SearchBarStyle
import com.colornova.launcher.model.StatusBarTintStyle
import com.colornova.launcher.service.LauncherNotificationListener
import com.colornova.launcher.ui.settings.LauncherSettingsActivity
import com.colornova.launcher.ui.views.AppDrawerOverlay
import com.colornova.launcher.ui.views.ContextPopupOverlay
import com.colornova.launcher.ui.views.DesktopPageGridView
import com.colornova.launcher.ui.views.DesktopPageTransformer
import com.colornova.launcher.ui.views.DockView
import com.colornova.launcher.ui.views.FluidCloudView
import com.colornova.launcher.ui.views.FolderOverlayView
import com.colornova.launcher.ui.views.IconPullDownOverlay
import com.colornova.launcher.ui.views.PageIndicatorView
import com.colornova.launcher.ui.views.PopupMenuItem
import com.colornova.launcher.ui.views.RecentsRamOverlay
import com.colornova.launcher.ui.views.SmartShelfView
import com.colornova.launcher.ui.views.UniversalSearchOverlay
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

class LauncherActivity : AppCompatActivity(), GestureActionExecutor.HostCallbacks {

    private lateinit var rootFrame: FrameLayout
    private lateinit var statusBarTintView: View
    private lateinit var desktopLayer: LinearLayout
    private lateinit var fluidCloud: FluidCloudView
    private lateinit var topSearchSlot: FrameLayout
    private lateinit var desktopPager: ViewPager2
    private lateinit var pageIndicator: PageIndicatorView
    private lateinit var aboveDockSearchSlot: FrameLayout
    private lateinit var dockView: DockView
    private lateinit var belowDockSearchSlot: FrameLayout
    private lateinit var editModeToolbar: LinearLayout

    private lateinit var appDrawerOverlay: AppDrawerOverlay
    private lateinit var folderOverlay: FolderOverlayView
    private lateinit var iconPullDownOverlay: IconPullDownOverlay
    private lateinit var searchOverlay: UniversalSearchOverlay
    private lateinit var recentsOverlay: RecentsRamOverlay
    private lateinit var contextPopupOverlay: ContextPopupOverlay

    private lateinit var widgetHostHelper: WidgetHostHelper
    private lateinit var wallpaperManager: WallpaperManager
    private val wallpaperExecutor = Executors.newSingleThreadExecutor()

    private var desktopItems: MutableList<DesktopItem> = mutableListOf()
    private var dockEntries: MutableList<DockEntry> = mutableListOf()
    private var smartShelfView: SmartShelfView? = null

    private var editMode = false
    private var resizingWidgetId: String? = null
    private var pendingWidgetInfo: AppWidgetProviderInfo? = null
    private var lastHomeIntentMs = 0L
    private var lastWallpaperX = -1f
    private var lastBlurBehindPx = -1
    private var pendingWidgetId: Int = -1

    private var topInset = 0
    private var bottomInset = 0

    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val info = pendingWidgetInfo
        val id = pendingWidgetId
        pendingWidgetInfo = null
        pendingWidgetId = -1
        if (result.resultCode == Activity.RESULT_OK && info != null && id > 0) {
            finalizeWidgetPlacement(id, info)
        } else if (id > 0) {
            widgetHostHelper.deleteId(id)
        }
    }

    private val configureWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val info = pendingWidgetInfo
        val id = pendingWidgetId
        pendingWidgetInfo = null
        pendingWidgetId = -1
        if (result.resultCode == Activity.RESULT_OK && info != null && id > 0) {
            insertWidgetOnDesktop(id, info)
        } else if (id > 0) {
            widgetHostHelper.deleteId(id)
        }
    }

    private val prefsListener = {
        runOnUiThread {
            if (!isDestroyed && !isFinishing) {
                reloadAllUi()
            }
        }
    }

    private val appsChangedListener = {
        runOnUiThread {
            if (!isDestroyed && !isFinishing) {
                reloadAllUi()
                if (appDrawerOverlay.isOpen()) {
                    appDrawerOverlay.reloadData()
                } else {
                    appDrawerOverlay.invalidateData()
                }
            }
        }
    }

    private val notificationListener = {
        runOnUiThread {
            if (!isDestroyed && !isFinishing) {
                val settings = ColorNovaApp.instance.prefsStore.settings
                val palette = BlurHelper.resolvePalette(this, settings)
                fluidCloud.refresh(palette)
                dockView.bind(dockEntries, settings, palette)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLogManager.logEvent("LauncherActivity", "onCreate start")
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        wallpaperManager = WallpaperManager.getInstance(this)
        widgetHostHelper = WidgetHostHelper(this)

        buildHierarchy()
        setContentView(rootFrame)

        ViewCompat.setOnApplyWindowInsetsListener(rootFrame) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topInset = sys.top
            bottomInset = sys.bottom
            applySystemBarInsets()
            insets
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    contextPopupOverlay.visibility == View.VISIBLE -> contextPopupOverlay.hide()
                    recentsOverlay.visibility == View.VISIBLE -> recentsOverlay.hide()
                    searchOverlay.visibility == View.VISIBLE -> searchOverlay.hide()
                    iconPullDownOverlay.visibility == View.VISIBLE -> iconPullDownOverlay.hide()
                    folderOverlay.visibility == View.VISIBLE -> folderOverlay.hide()
                    appDrawerOverlay.isOpen() -> appDrawerOverlay.closeWithSpring()
                    resizingWidgetId != null -> {
                        resizingWidgetId = null
                        refreshDesktopAdapter()
                    }
                    editMode -> setEditMode(false)
                    else -> jumpToDefaultHomePage()
                }
            }
        })

        val app = ColorNovaApp.instance
        app.prefsStore.addOnSettingsChangedListener(prefsListener)
        app.appRepository.addOnAppsChangedListener(appsChangedListener)
        LauncherNotificationListener.addListener(notificationListener)

        loadPersistedLayout()
        reloadAllUi()
        jumpToDefaultHomePage(smooth = false)
        CrashLogManager.logEvent("LauncherActivity", "onCreate complete (apps=${app.appRepository.allApps.size})")
    }

    override fun onStart() {
        super.onStart()
        widgetHostHelper.startListening()
    }

    override fun onResume() {
        super.onResume()
        val settings = ColorNovaApp.instance.prefsStore.settings
        SpringPhysicsEngine.restoreDesktopFromAppReturn(desktopLayer, settings)
        fluidCloud.refresh(BlurHelper.resolvePalette(this, settings))
    }

    override fun onStop() {
        super.onStop()
        widgetHostHelper.stopListening()
    }

    override fun onDestroy() {
        val app = ColorNovaApp.instance
        app.prefsStore.removeOnSettingsChangedListener(prefsListener)
        app.appRepository.removeOnAppsChangedListener(appsChangedListener)
        LauncherNotificationListener.removeListener(notificationListener)
        wallpaperExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!::recentsOverlay.isInitialized) return
        if (Intent.ACTION_MAIN == intent.action) {
            val now = SystemClock.uptimeMillis()
            if (now - lastHomeIntentMs < 280L) {
                return
            }
            lastHomeIntentMs = now
            CrashLogManager.logEvent("LauncherActivity", "onNewIntent HOME")
            val wasHomeAlready =
                contextPopupOverlay.visibility != View.VISIBLE &&
                    recentsOverlay.visibility != View.VISIBLE &&
                    searchOverlay.visibility != View.VISIBLE &&
                    folderOverlay.visibility != View.VISIBLE &&
                    iconPullDownOverlay.visibility != View.VISIBLE &&
                    !appDrawerOverlay.isOpen() &&
                    !editMode &&
                    isOnDefaultPage()

            contextPopupOverlay.hide()
            recentsOverlay.hide()
            searchOverlay.hide()
            folderOverlay.hide()
            iconPullDownOverlay.hide()
            if (appDrawerOverlay.isOpen()) appDrawerOverlay.closeWithSpring()
            if (editMode) setEditMode(false)

            if (wasHomeAlready) {
                val settings = ColorNovaApp.instance.prefsStore.settings
                GestureActionExecutor.execute(this, settings.homeButtonAction, null, this)
            } else {
                jumpToDefaultHomePage(smooth = true)
            }
        }
    }

    private fun buildHierarchy() {
        val dp = resources.displayMetrics.density

        rootFrame = GestureRootFrameLayout(this)

        desktopLayer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        fluidCloud = FluidCloudView(this).apply {
            onOpenAppPackage = { pkg ->
                val app = ColorNovaApp.instance.appRepository.allApps.firstOrNull { it.packageName == pkg }
                if (app != null) {
                    launchApp(app, this)
                }
            }
            onOpenSearch = { openUniversalSearch() }
            onOpenRecents = { openRecentsOverview() }
            onOpenSettings = { startActivity(Intent(this@LauncherActivity, LauncherSettingsActivity::class.java)) }
        }

        topSearchSlot = FrameLayout(this)
        aboveDockSearchSlot = FrameLayout(this)
        belowDockSearchSlot = FrameLayout(this)

        desktopPager = ViewPager2(this).apply {
            isSaveEnabled = false
            offscreenPageLimit = 2
            setPageTransformer(DesktopPageTransformer { ColorNovaApp.instance.prefsStore.settings.pageTransition })
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
                    val settings = ColorNovaApp.instance.prefsStore.settings
                    val shelfOffset = if (settings.enableSmartShelf) 1 else 0
                    val homePos = (position - shelfOffset).coerceAtLeast(0)
                    pageIndicator.setPosition(homePos, if (position < shelfOffset) 0f else positionOffset)
                    updateWallpaperOffset(position, positionOffset)
                }
            })
        }

        pageIndicator = PageIndicatorView(this)

        dockView = DockView(this).apply {
            onLaunchApp = { app, v -> launchApp(app, v) }
            onOpenFolder = { folder -> openFolderOverlay(folder) }
            onEntryLongClick = { entry, v -> showDockEntryMenu(entry, v) }
            onSwipeUpEntry = { action, appKey ->
                GestureActionExecutor.execute(this@LauncherActivity, action, appKey, this@LauncherActivity)
            }
            onEmptySlotClick = { page, slot -> promptPickAppForDock(page, slot) }
        }

        editModeToolbar = buildEditModeToolbar()
        editModeToolbar.visibility = View.GONE

        desktopLayer.addView(fluidCloud, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (6 * dp).toInt() })
        desktopLayer.addView(topSearchSlot, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        desktopLayer.addView(desktopPager, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))
        desktopLayer.addView(pageIndicator, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (18 * dp).toInt()
        ))
        desktopLayer.addView(aboveDockSearchSlot, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        desktopLayer.addView(dockView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (84 * dp).toInt()
        ))
        desktopLayer.addView(belowDockSearchSlot, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        desktopLayer.addView(editModeToolbar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        rootFrame.addView(desktopLayer, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        appDrawerOverlay = AppDrawerOverlay(this).apply {
            onLaunchApp = { app, v ->
                closeWithSpring()
                launchApp(app, v)
            }
            onAppLongClick = { app, _ -> showDrawerAppContextMenu(app) }
            onDrawerProgressChanged = { progress -> applyOverlayDepthEffect(progress) }
            onDrawerClosed = { dismissDepthIfNoOtherOverlay() }
        }
        rootFrame.addView(appDrawerOverlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        folderOverlay = FolderOverlayView(this).apply {
            onLaunchApp = { app, v -> launchApp(app, v) }
            onFolderUpdated = { folder ->
                saveDesktopItems()
                refreshDesktopAdapter()
                dockView.bind(dockEntries, ColorNovaApp.instance.prefsStore.settings, currentPalette())
            }
            onRemoveChild = { folder, key ->
                folder.children.remove(key)
                saveDesktopItems()
                refreshDesktopAdapter()
            }
            onAddAppsToFolder = { folder -> promptAddAppsToFolder(folder) }
            onDismissed = { dismissDepthIfNoOtherOverlay() }
        }
        rootFrame.addView(folderOverlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        iconPullDownOverlay = IconPullDownOverlay(this).apply {
            onLaunchApp = { app, v -> launchApp(app, v) }
            onDismissed = { dismissDepthIfNoOtherOverlay() }
        }
        rootFrame.addView(iconPullDownOverlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        searchOverlay = UniversalSearchOverlay(this).apply {
            onLaunchApp = { app, v -> launchApp(app, v) }
            onExecuteAction = { action ->
                GestureActionExecutor.execute(this@LauncherActivity, action, null, this@LauncherActivity)
            }
            onDismissed = { dismissDepthIfNoOtherOverlay() }
        }
        rootFrame.addView(searchOverlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        recentsOverlay = RecentsRamOverlay(this).apply {
            onLaunchApp = { app, v -> launchApp(app, v) }
            onDismissed = { dismissDepthIfNoOtherOverlay() }
        }
        rootFrame.addView(recentsOverlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        contextPopupOverlay = ContextPopupOverlay(this).apply {
            onDismissed = { dismissDepthIfNoOtherOverlay() }
        }
        rootFrame.addView(contextPopupOverlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        statusBarTintView = View(this).apply {
            visibility = View.GONE
        }
        rootFrame.addView(statusBarTintView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            0,
            Gravity.TOP
        ))
    }

    private fun buildEditModeToolbar(): LinearLayout {
        val dp = resources.displayMetrics.density
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
        }
        fun actionBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding((10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt())
            background = BlurHelper.createGlassDrawable(Color.argb(150, 26, 34, 48), Color.argb(80, 255, 255, 255), 14f * dp)
            setOnClickListener { onClick() }
        }
        fun btnLp() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = (6 * dp).toInt()
        }
        bar.addView(actionBtn("Wallpapers") {
            runCatching { startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) }
        }, btnLp())
        bar.addView(actionBtn("+ Widget") { promptAddWidget() }, btnLp())
        bar.addView(actionBtn("Pages") { promptManagePages() }, btnLp())
        bar.addView(actionBtn("Effects") { promptPickTransition() }, btnLp())
        bar.addView(actionBtn("Settings") {
            setEditMode(false)
            startActivity(Intent(this, LauncherSettingsActivity::class.java))
        }, btnLp())
        bar.addView(actionBtn("Done") { setEditMode(false) }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        return bar
    }

    private fun applySystemBarInsets() {
        val dp = resources.displayMetrics.density
        desktopLayer.setPadding(
            0,
            topInset + (6 * dp).toInt(),
            0,
            bottomInset + (8 * dp).toInt()
        )
        updateStatusBarTint(ColorNovaApp.instance.prefsStore.settings)
    }

    private fun updateStatusBarTint(settings: LauncherSettings) {
        if (!::statusBarTintView.isInitialized) return
        if (!settings.statusBarBlueEnabled || topInset <= 0 || settings.statusBarTintIntensity <= 0) {
            statusBarTintView.visibility = View.GONE
            return
        }
        val baseColor = if (settings.statusBarTintColorHex.equals("WALLPAPER", ignoreCase = true)) {
            currentPalette().accent
        } else {
            runCatching { Color.parseColor(settings.statusBarTintColorHex) }
                .getOrDefault(Color.parseColor("#0A84FF"))
        }
        val alpha = (settings.statusBarTintIntensity * 255 / 100).coerceIn(0, 255)
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)

        when (settings.statusBarTintStyle) {
            StatusBarTintStyle.GRADIENT -> {
                val topC = Color.argb(alpha, r, g, b)
                val midC = Color.argb((alpha * 0.72f).toInt().coerceIn(0, 255), r, g, b)
                val botC = Color.argb((alpha * 0.25f).toInt().coerceIn(0, 255), r, g, b)
                statusBarTintView.background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(topC, midC, botC)
                )
            }
            StatusBarTintStyle.SOLID -> {
                statusBarTintView.background = android.graphics.drawable.ColorDrawable(
                    Color.argb(alpha, r, g, b)
                )
            }
            StatusBarTintStyle.FROSTED -> {
                val topC = Color.argb(alpha, (r + 36).coerceAtMost(255), (g + 36).coerceAtMost(255), (b + 36).coerceAtMost(255))
                val botC = Color.argb((alpha * 0.68f).toInt().coerceIn(0, 255), r, g, b)
                val layers = arrayOf<android.graphics.drawable.Drawable>(
                    android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(topC, botC)
                    ),
                    android.graphics.drawable.GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        setStroke(1, Color.argb((alpha * 0.45f).toInt().coerceIn(18, 120), 255, 255, 255))
                    }
                )
                statusBarTintView.background = android.graphics.drawable.LayerDrawable(layers)
            }
        }
        statusBarTintView.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            topInset,
            Gravity.TOP
        )
        statusBarTintView.visibility = View.VISIBLE
    }

    private fun loadPersistedLayout() {
        val prefs = ColorNovaApp.instance.prefsStore
        desktopItems = prefs.loadDesktopItems()
        dockEntries = prefs.loadDockEntries()
    }

    private fun saveDesktopItems() {
        ColorNovaApp.instance.prefsStore.saveDesktopItems(desktopItems)
    }

    private fun saveDockEntries() {
        ColorNovaApp.instance.prefsStore.saveDockEntries(dockEntries)
    }

    private fun currentPalette(): PaletteColors =
        BlurHelper.resolvePalette(this, ColorNovaApp.instance.prefsStore.settings)

    private fun reloadAllUi() {
        loadPersistedLayout()
        val settings = ColorNovaApp.instance.prefsStore.settings
        val palette = currentPalette()

        updateStatusBarTint(settings)
        fluidCloud.refresh(palette)
        rebuildSearchBars(settings, palette)
        refreshDesktopAdapter()
        pageIndicator.configure(settings.desktopPagesCount, settings.pageIndicatorStyle, palette.accent)
        dockView.bind(dockEntries, settings, palette)
        if (::appDrawerOverlay.isInitialized) {
            if (appDrawerOverlay.isOpen()) {
                appDrawerOverlay.reloadData()
            } else {
                appDrawerOverlay.invalidateData()
            }
        }
    }

    private fun rebuildSearchBars(settings: LauncherSettings, palette: PaletteColors) {
        topSearchSlot.removeAllViews()
        aboveDockSearchSlot.removeAllViews()
        belowDockSearchSlot.removeAllViews()

        if (settings.searchBarPosition == SearchBarPosition.NONE) return
        val dp = resources.displayMetrics.density
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = (16 * dp).toInt()
            val padV = (12 * dp).toInt()
            setPadding(padH, padV, padH, padV)
            background = when (settings.searchBarStyle) {
                SearchBarStyle.LIQUID_GLASS -> BlurHelper.createLiquidGlassCard(
                    palette.glassFill, palette.glassFillBottom, palette.glassStroke, 24f * dp
                )
                SearchBarStyle.PILL -> BlurHelper.createGlassDrawable(palette.glassCard, Color.TRANSPARENT, 24f * dp, 0)
                SearchBarStyle.ROUNDED -> BlurHelper.createLiquidGlassCard(
                    palette.glassCard, palette.glassCardBottom, palette.glassStroke, 16f * dp
                )
                SearchBarStyle.MINIMAL -> BlurHelper.createGlassDrawable(Color.TRANSPARENT, palette.glassStroke, 24f * dp, 2)
            }
            setOnClickListener { openUniversalSearch() }
        }
        val icon = ImageView(this).apply {
            setImageResource(com.colornova.launcher.R.drawable.ic_search)
            setColorFilter(palette.textPrimary)
        }
        val label = TextView(this).apply {
            text = "Search apps, shortcuts, math…"
            setTextColor(palette.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        }
        val sz = (18 * dp).toInt()
        bar.addView(icon, LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (10 * dp).toInt() })
        bar.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val slotLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins((16 * dp).toInt(), (6 * dp).toInt(), (16 * dp).toInt(), (6 * dp).toInt())
        }
        when (settings.searchBarPosition) {
            SearchBarPosition.TOP_DESKTOP -> topSearchSlot.addView(bar, slotLp)
            SearchBarPosition.ABOVE_DOCK -> aboveDockSearchSlot.addView(bar, slotLp)
            SearchBarPosition.BELOW_DOCK -> belowDockSearchSlot.addView(bar, slotLp)
            SearchBarPosition.NONE -> Unit
        }
    }

    private fun refreshDesktopAdapter() {
        val applyUpdate = {
            if (!isDestroyed && !isFinishing) {
                runCatching {
                    if (desktopPager.isFakeDragging) desktopPager.endFakeDrag()
                    val settings = ColorNovaApp.instance.prefsStore.settings
                    val palette = currentPalette()
                    val prevPage = desktopPager.currentItem
                    val adapter = DesktopPagerAdapter(settings, palette)
                    desktopPager.adapter = adapter
                    val maxPage = (adapter.itemCount - 1).coerceAtLeast(0)
                    desktopPager.setCurrentItem(prevPage.coerceIn(0, maxPage), false)
                }.onFailure {
                    CrashLogManager.logError("DesktopPager", "Failed refreshing desktop adapter", it)
                }
            }
        }
        if (desktopPager.isInLayout) {
            desktopPager.post { applyUpdate() }
        } else {
            applyUpdate()
        }
    }

    private fun applyOverlayDepthEffect(progress: Float) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val p = progress.coerceIn(0f, 1f)
        if (settings.enableLuminousBlur) {
            BlurHelper.applyRenderEffectBlur(desktopLayer, settings.blurRadius * p, p > 0.25f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    val canCrossBlur = windowManager.isCrossWindowBlurEnabled
                    val targetBlur = if (canCrossBlur && p > 0.15f) {
                        (((settings.blurRadius * 1.4f * p) / 16f).roundToInt() * 16).coerceIn(16, 80)
                    } else 0
                    if (targetBlur != lastBlurBehindPx) {
                        lastBlurBehindPx = targetBlur
                        val lp = window.attributes
                        if (targetBlur > 0) {
                            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                            lp.blurBehindRadius = targetBlur
                        } else {
                            lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                            lp.blurBehindRadius = 0
                        }
                        window.attributes = lp
                    }
                }
            }
        } else {
            BlurHelper.applyRenderEffectBlur(desktopLayer, 0f, false)
            if (lastBlurBehindPx > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                lastBlurBehindPx = 0
                runCatching {
                    val lp = window.attributes
                    lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    lp.blurBehindRadius = 0
                    window.attributes = lp
                }
            }
        }
        if (settings.enableWallpaperZoom) {
            val scale = 1f - 0.05f * p
            desktopLayer.scaleX = scale
            desktopLayer.scaleY = scale
        }
    }

    private fun updateWallpaperOffset(position: Int, offset: Float) {
        val token = rootFrame.windowToken ?: return
        val settings = ColorNovaApp.instance.prefsStore.settings
        val totalPages = settings.desktopPagesCount + if (settings.enableSmartShelf) 1 else 0
        if (totalPages <= 1) return
        val raw = ((position + offset) / (totalPages - 1)).coerceIn(0f, 1f)
        val xOffset = when (settings.wallpaperScrollMode) {
            com.colornova.launcher.model.WallpaperScrollMode.ON -> raw
            com.colornova.launcher.model.WallpaperScrollMode.OFF -> 0.5f
            com.colornova.launcher.model.WallpaperScrollMode.REVERSE -> 1f - raw
        }
        if (abs(xOffset - lastWallpaperX) < 0.02f) return
        lastWallpaperX = xOffset
        wallpaperExecutor.execute {
            runCatching {
                wallpaperManager.setWallpaperOffsets(token, xOffset, 0.5f)
            }
        }
    }

    private fun isOnDefaultPage(): Boolean {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val target = settings.defaultHomePage + if (settings.enableSmartShelf) 1 else 0
        return desktopPager.currentItem == target
    }

    private fun jumpToDefaultHomePage(smooth: Boolean = true) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val target = (settings.defaultHomePage + if (settings.enableSmartShelf) 1 else 0)
            .coerceIn(0, (desktopPager.adapter?.itemCount ?: 1) - 1)
        desktopPager.setCurrentItem(target, smooth)
    }

    private fun currentDesktopPageIndex(): Int {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val shelfOffset = if (settings.enableSmartShelf) 1 else 0
        return (desktopPager.currentItem - shelfOffset).coerceAtLeast(0)
    }

    private fun setEditMode(enabled: Boolean) {
        editMode = enabled
        editModeToolbar.visibility = if (enabled) View.VISIBLE else View.GONE
        val settings = ColorNovaApp.instance.prefsStore.settings
        val targetScale = if (enabled) 0.88f else 1f
        if (settings.enableParallelSpringAnimations) {
            SpringPhysicsEngine.springTo(desktopPager, DynamicAnimation.SCALE_X, targetScale, settings.springStiffness, settings.springDamping)
            SpringPhysicsEngine.springTo(desktopPager, DynamicAnimation.SCALE_Y, targetScale, settings.springStiffness, settings.springDamping)
        } else {
            desktopPager.scaleX = targetScale
            desktopPager.scaleY = targetScale
        }
        refreshDesktopAdapter()
    }

    private fun launchApp(app: AppInfo, sourceView: View?) {
        ColorNovaApp.instance.prefsStore.incrementLaunchCount(app.componentKey)
        SpringPhysicsEngine.launchWithColorOSAnimation(
            context = this,
            sourceView = sourceView,
            componentName = app.componentName,
            userHandle = app.userHandle,
            fallbackIntent = null,
            desktopRoot = desktopLayer,
            settings = ColorNovaApp.instance.prefsStore.settings
        )
    }

    private fun openFolderOverlay(folder: DesktopItem.Folder) {
        applyOverlayDepthEffect(1f)
        folderOverlay.show(folder, currentPalette())
    }

    // GestureActionExecutor.HostCallbacks
    override fun openAppDrawer() = appDrawerOverlay.openWithSpring()

    override fun openUniversalSearch() {
        applyOverlayDepthEffect(1f)
        searchOverlay.show()
    }

    override fun openIconPullDown() {
        val page = currentDesktopPageIndex()
        val repo = ColorNovaApp.instance.appRepository
        val pageApps = mutableListOf<AppInfo>()
        for (item in desktopItems.filter { it.page == page }) {
            when (item) {
                is DesktopItem.AppShortcut -> repo.findByKey(item.componentKey)?.let { pageApps.add(it) }
                is DesktopItem.Folder -> item.children.mapNotNull { repo.findByKey(it) }.forEach { pageApps.add(it) }
                is DesktopItem.Widget, is DesktopItem.BuiltInWidget -> Unit
            }
        }
        dockEntries.mapNotNull { repo.findByKey(it.componentKey) }.forEach { pageApps.add(it) }
        if (pageApps.isEmpty()) {
            pageApps.addAll(repo.getSuggestedApps(12))
        }
        applyOverlayDepthEffect(0.85f)
        iconPullDownOverlay.show(pageApps, currentPalette())
    }

    override fun openSmartShelf() {
        if (ColorNovaApp.instance.prefsStore.settings.enableSmartShelf) {
            desktopPager.setCurrentItem(0, true)
        } else {
            Toast.makeText(this, "Enable Smart Shelf in ColorNova Settings", Toast.LENGTH_SHORT).show()
        }
    }

    override fun openRecentsOverview() {
        applyOverlayDepthEffect(0.9f)
        recentsOverlay.show(currentPalette())
    }

    override fun enterEditHomeMode() = setEditMode(!editMode)

    override fun toggleDockVisibility() {
        ColorNovaApp.instance.prefsStore.updateSettings { it.dockEnabled = !it.dockEnabled }
    }

    override fun launchAppByKey(componentKey: String) {
        val app = ColorNovaApp.instance.appRepository.findByKey(componentKey) ?: return
        launchApp(app, null)
    }

    // --- Context Menus & Editors ---

    private fun resolveAppIconBitmap(app: AppInfo): android.graphics.Bitmap {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val pack = settings.customIconPacks[app.componentKey]?.takeIf { it.isNotBlank() }
            ?: settings.iconPackPackage
        val customDrawable = settings.customIconDrawables[app.componentKey]
        return ColorNovaApp.instance.iconPackManager.getIconBitmap(
            componentName = app.componentName,
            shape = settings.iconShape,
            packPackage = pack,
            customDrawableName = customDrawable,
            sizePx = 192
        )
    }

    private fun dismissDepthIfNoOtherOverlay() {
        val anyOpen = folderOverlay.visibility == View.VISIBLE ||
            searchOverlay.visibility == View.VISIBLE ||
            iconPullDownOverlay.visibility == View.VISIBLE ||
            recentsOverlay.visibility == View.VISIBLE ||
            appDrawerOverlay.isOpen()
        if (!anyOpen) applyOverlayDepthEffect(0f)
    }

    private fun showDesktopItemMenu(item: DesktopItem, anchor: View) {
        val repo = ColorNovaApp.instance.appRepository
        val palette = currentPalette()
        when (item) {
            is DesktopItem.AppShortcut -> {
                val app = repo.findByKey(item.componentKey) ?: return
                val shortcuts = repo.getAppShortcuts(app)
                val menuItems = mutableListOf<PopupMenuItem>()
                shortcuts.take(4).forEach { sc ->
                    menuItems.add(
                        PopupMenuItem(
                            label = (sc.shortLabel ?: sc.longLabel ?: "Shortcut").toString(),
                            iconGlyph = "⚡",
                            iconDrawable = ContextPopupOverlay.loadShortcutIcon(this, sc),
                            onClick = { repo.startShortcut(sc) }
                        )
                    )
                }
                val hasShortcuts = shortcuts.isNotEmpty()
                menuItems.add(
                    PopupMenuItem(
                        label = "Edit & Customize",
                        iconGlyph = "✎",
                        hasChevron = true,
                        isDividerBefore = hasShortcuts,
                        onClick = { showEditDesktopAppDialog(item, app) }
                    )
                )
                menuItems.add(
                    PopupMenuItem(
                        label = "Change Icon",
                        iconGlyph = "◈",
                        onClick = { promptPickIconFromPack(app) }
                    )
                )
                menuItems.add(
                    PopupMenuItem(
                        label = "Add to Folder",
                        iconGlyph = "▣",
                        onClick = { promptAddAppToFolder(app, sourceDesktopItem = item) }
                    )
                )
                menuItems.add(
                    PopupMenuItem(
                        label = "Move Page / Cell",
                        iconGlyph = "⇄",
                        onClick = { promptMoveDesktopItem(item) }
                    )
                )
                menuItems.add(
                    PopupMenuItem(
                        label = "App info",
                        iconGlyph = "ⓘ",
                        isDividerBefore = true,
                        onClick = { openAppInfo(app.packageName) }
                    )
                )
                menuItems.add(
                    PopupMenuItem(
                        label = "Remove",
                        iconGlyph = "✕",
                        onClick = {
                            desktopItems.removeAll { it.id == item.id }
                            saveDesktopItems()
                            refreshDesktopAdapter()
                        }
                    )
                )
                menuItems.add(
                    PopupMenuItem(
                        label = "Uninstall",
                        iconGlyph = "🗑",
                        isDestructive = true,
                        isDividerBefore = true,
                        onClick = { uninstallApp(app.packageName) }
                    )
                )
                applyOverlayDepthEffect(0.85f)
                contextPopupOverlay.show(
                    title = item.customLabel ?: repo.getDisplayLabel(app),
                    iconBitmap = resolveAppIconBitmap(app),
                    items = menuItems,
                    palette = palette
                )
            }
            is DesktopItem.Folder -> {
                val settings = ColorNovaApp.instance.prefsStore.settings
                val folderBmp = if (!item.customIconPack.isNullOrBlank() && !item.customIconDrawable.isNullOrBlank()) {
                    ColorNovaApp.instance.iconPackManager.getCustomDrawableBitmap(
                        item.customIconPack!!, item.customIconDrawable!!, settings.iconShape, 192
                    )
                } else null
                val menuItems = listOf(
                    PopupMenuItem("Open Folder", "▤") { openFolderOverlay(item) },
                    PopupMenuItem("Rename Folder", "✎") { promptRenameFolder(item) },
                    PopupMenuItem("Change Folder Icon", "◈", hasChevron = true) {
                        promptPickIconVisual("Choose Folder Icon") { packPkg, drawableName ->
                            item.customIconPack = packPkg
                            item.customIconDrawable = drawableName
                            if (item.folderStyle == FolderStyle.LARGE_2X2 || item.folderStyle == FolderStyle.LARGE_3X3) {
                                item.folderStyle = FolderStyle.GRID
                                item.spanX = 1
                                item.spanY = 1
                            }
                            saveDesktopItems()
                            refreshDesktopAdapter()
                        }
                    },
                    PopupMenuItem("Folder Style (${item.folderStyle.label})", "⊞") { promptFolderStyle(item) },
                    PopupMenuItem("Add Apps to Folder", "+") { promptAddAppsToFolder(item) },
                    PopupMenuItem("Swipe-Up (${item.swipeUpAction.label})", "↑") {
                        promptSwipeActionPicker(item.swipeUpAction, item.swipeUpAppKey) { a, k ->
                            item.swipeUpAction = a
                            item.swipeUpAppKey = k
                            saveDesktopItems()
                            refreshDesktopAdapter()
                        }
                    },
                    PopupMenuItem("Reset Folder Icon", "↺", isDividerBefore = true) {
                        item.customIconPack = null
                        item.customIconDrawable = null
                        saveDesktopItems()
                        refreshDesktopAdapter()
                    },
                    PopupMenuItem("Delete Folder", "🗑", isDestructive = true, isDividerBefore = true) {
                        desktopItems.removeAll { it.id == item.id }
                        saveDesktopItems()
                        refreshDesktopAdapter()
                    }
                )
                applyOverlayDepthEffect(0.85f)
                contextPopupOverlay.show(item.title, folderBmp, menuItems, palette)
            }
            is DesktopItem.Widget -> {
                val menuItems = listOf(
                    PopupMenuItem("Resize Widget", "⤢", isAccent = true) {
                        resizingWidgetId = if (resizingWidgetId == item.id) null else item.id
                        refreshDesktopAdapter()
                    },
                    PopupMenuItem("Remove Widget", "🗑", isDestructive = true, isDividerBefore = true) {
                        widgetHostHelper.deleteId(item.appWidgetId)
                        desktopItems.removeAll { it.id == item.id }
                        saveDesktopItems()
                        refreshDesktopAdapter()
                    }
                )
                applyOverlayDepthEffect(0.85f)
                contextPopupOverlay.show("Widget", null, menuItems, palette)
            }
            is DesktopItem.BuiltInWidget -> {
                val menuItems = listOf(
                    PopupMenuItem("Resize Widget", "⤢", isAccent = true) {
                        resizingWidgetId = if (resizingWidgetId == item.id) null else item.id
                        refreshDesktopAdapter()
                    },
                    PopupMenuItem("Remove Widget", "🗑", isDestructive = true, isDividerBefore = true) {
                        desktopItems.removeAll { it.id == item.id }
                        saveDesktopItems()
                        refreshDesktopAdapter()
                    }
                )
                applyOverlayDepthEffect(0.85f)
                contextPopupOverlay.show(item.widgetType.label, null, menuItems, palette)
            }
        }
    }

    private fun showDrawerAppContextMenu(app: AppInfo) {
        val repo = ColorNovaApp.instance.appRepository
        val palette = currentPalette()
        val shortcuts = repo.getAppShortcuts(app)
        val menuItems = mutableListOf<PopupMenuItem>()
        shortcuts.take(4).forEach { sc ->
            menuItems.add(
                PopupMenuItem(
                    label = (sc.shortLabel ?: sc.longLabel ?: "Shortcut").toString(),
                    iconGlyph = "⚡",
                    iconDrawable = ContextPopupOverlay.loadShortcutIcon(this, sc),
                    onClick = {
                        appDrawerOverlay.closeWithSpring()
                        repo.startShortcut(sc)
                    }
                )
            )
        }
        menuItems.add(
            PopupMenuItem("Add to Home", "⊞", isDividerBefore = shortcuts.isNotEmpty()) {
                addAppToCurrentPage(app)
                appDrawerOverlay.closeWithSpring()
            }
        )
        menuItems.add(PopupMenuItem("Add to Folder", "▣") { promptAddAppToFolder(app, sourceDesktopItem = null) })
        menuItems.add(
            PopupMenuItem("Add to Dock", "▬") {
                addAppToDock(app)
                appDrawerOverlay.closeWithSpring()
            }
        )
        menuItems.add(PopupMenuItem("Rename App", "✎", isDividerBefore = true) { promptRenameGlobalApp(app) })
        menuItems.add(PopupMenuItem("Change Icon", "◈") { promptPickIconFromPack(app) })
        menuItems.add(
            PopupMenuItem("Reset Icon & Label", "↺") {
                ColorNovaApp.instance.prefsStore.updateSettings {
                    it.customLabels.remove(app.componentKey)
                    it.customIconDrawables.remove(app.componentKey)
                    it.customIconPacks.remove(app.componentKey)
                }
                ColorNovaApp.instance.iconPackManager.clearCache()
                appDrawerOverlay.reloadData()
            }
        )
        menuItems.add(
            PopupMenuItem("Hide from Drawer", "◌") {
                ColorNovaApp.instance.prefsStore.updateSettings {
                    it.hiddenApps.add(app.componentKey)
                }
                appDrawerOverlay.reloadData()
            }
        )
        menuItems.add(PopupMenuItem("App info", "ⓘ", isDividerBefore = true) { openAppInfo(app.packageName) })
        menuItems.add(PopupMenuItem("Uninstall", "🗑", isDestructive = true, isDividerBefore = true) { uninstallApp(app.packageName) })

        applyOverlayDepthEffect(0.85f)
        contextPopupOverlay.show(
            title = repo.getDisplayLabel(app),
            iconBitmap = resolveAppIconBitmap(app),
            items = menuItems,
            palette = palette
        )
    }

    private fun showDockEntryMenu(entry: DockEntry, anchor: View) {
        val repo = ColorNovaApp.instance.appRepository
        val palette = currentPalette()
        if (entry.isFolder) {
            val menuItems = listOf(
                PopupMenuItem("Change Folder Icon", "◈", hasChevron = true) {
                    promptPickIconVisual("Choose Dock Folder Icon") { packPkg, drawableName ->
                        entry.customIconPack = packPkg
                        entry.customIconDrawable = drawableName
                        saveDockEntries()
                        dockView.bind(dockEntries, ColorNovaApp.instance.prefsStore.settings, currentPalette())
                    }
                },
                PopupMenuItem("Reset Folder Icon", "↺") {
                    entry.customIconPack = null
                    entry.customIconDrawable = null
                    saveDockEntries()
                    dockView.bind(dockEntries, ColorNovaApp.instance.prefsStore.settings, currentPalette())
                },
                PopupMenuItem("Swipe-Up (${entry.swipeUpAction.label})", "↑") {
                    promptSwipeActionPicker(entry.swipeUpAction, entry.swipeUpAppKey) { a, k ->
                        entry.swipeUpAction = a
                        entry.swipeUpAppKey = k
                        saveDockEntries()
                        dockView.bind(dockEntries, ColorNovaApp.instance.prefsStore.settings, currentPalette())
                    }
                },
                PopupMenuItem("Remove from Dock", "✕", isDestructive = true, isDividerBefore = true) {
                    dockEntries.removeAll { it.id == entry.id }
                    saveDockEntries()
                    dockView.bind(dockEntries, ColorNovaApp.instance.prefsStore.settings, currentPalette())
                }
            )
            applyOverlayDepthEffect(0.85f)
            contextPopupOverlay.show(entry.folderTitle ?: "Dock Folder", null, menuItems, palette)
            return
        }

        val app = repo.findByKey(entry.componentKey)
        val menuItems = mutableListOf<PopupMenuItem>()
        if (app != null) {
            repo.getAppShortcuts(app).take(3).forEach { sc ->
                menuItems.add(
                    PopupMenuItem(
                        label = (sc.shortLabel ?: sc.longLabel ?: "Shortcut").toString(),
                        iconGlyph = "⚡",
                        iconDrawable = ContextPopupOverlay.loadShortcutIcon(this, sc),
                        onClick = { repo.startShortcut(sc) }
                    )
                )
            }
            menuItems.add(PopupMenuItem("Rename App", "✎", isDividerBefore = menuItems.isNotEmpty()) { promptRenameGlobalApp(app) })
            menuItems.add(PopupMenuItem("Change Icon", "◈") { promptPickIconFromPack(app) })
        }
        menuItems.add(
            PopupMenuItem("Swipe-Up (${entry.swipeUpAction.label})", "↑") {
                promptSwipeActionPicker(entry.swipeUpAction, entry.swipeUpAppKey) { a, k ->
                    entry.swipeUpAction = a
                    entry.swipeUpAppKey = k
                    saveDockEntries()
                    dockView.bind(dockEntries, ColorNovaApp.instance.prefsStore.settings, currentPalette())
                }
            }
        )
        menuItems.add(PopupMenuItem("Replace App", "⇄") { promptPickAppForDock(entry.page, entry.slot) })
        if (app != null) {
            menuItems.add(PopupMenuItem("App info", "ⓘ", isDividerBefore = true) { openAppInfo(app.packageName) })
        }
        menuItems.add(
            PopupMenuItem("Remove from Dock", "✕") {
                dockEntries.removeAll { it.id == entry.id }
                saveDockEntries()
                dockView.bind(dockEntries, ColorNovaApp.instance.prefsStore.settings, currentPalette())
            }
        )
        if (app != null) {
            menuItems.add(PopupMenuItem("Uninstall", "🗑", isDestructive = true, isDividerBefore = true) { uninstallApp(app.packageName) })
        }
        applyOverlayDepthEffect(0.85f)
        contextPopupOverlay.show(
            title = app?.let { repo.getDisplayLabel(it) } ?: "Dock Item",
            iconBitmap = app?.let { resolveAppIconBitmap(it) },
            items = menuItems,
            palette = palette
        )
    }

    private fun promptAddAppToFolder(app: AppInfo, sourceDesktopItem: DesktopItem.AppShortcut?) {
        val folders = desktopItems.filterIsInstance<DesktopItem.Folder>()
        val labels = mutableListOf("+ Create New Folder")
        folders.forEach { labels.add("📁 ${it.title} (${it.children.size} apps)") }

        AlertDialog.Builder(this)
            .setTitle("Add \"${ColorNovaApp.instance.appRepository.getDisplayLabel(app)}\" to Folder")
            .setItems(labels.toTypedArray()) { _, idx ->
                if (idx == 0) {
                    if (sourceDesktopItem != null) {
                        convertAppIntoFolder(sourceDesktopItem)
                    } else {
                        val page = currentDesktopPageIndex()
                        val free = findFreeCell(page, 1, 1)
                        if (free == null) {
                            Toast.makeText(this, "No free space on this page", Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        val defaultStyle = ColorNovaApp.instance.prefsStore.settings.defaultFolderStyle
                        val isLarge = defaultStyle == FolderStyle.LARGE_2X2 || defaultStyle == FolderStyle.LARGE_3X3
                        val folder = DesktopItem.Folder(
                            id = UUID.randomUUID().toString(),
                            page = page,
                            cellX = free.first,
                            cellY = free.second,
                            spanX = if (isLarge) 2 else 1,
                            spanY = if (isLarge) 2 else 1,
                            title = "Folder",
                            children = mutableListOf(app.componentKey),
                            folderStyle = defaultStyle
                        )
                        desktopItems.add(folder)
                        saveDesktopItems()
                        refreshDesktopAdapter()
                    }
                } else {
                    val targetFolder = folders[idx - 1]
                    if (!targetFolder.children.contains(app.componentKey)) {
                        targetFolder.children.add(app.componentKey)
                    }
                    if (sourceDesktopItem != null) {
                        desktopItems.removeAll { it.id == sourceDesktopItem.id }
                    }
                    saveDesktopItems()
                    refreshDesktopAdapter()
                    Toast.makeText(this, "Added to ${targetFolder.title}", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun showEditDesktopAppDialog(item: DesktopItem.AppShortcut, app: AppInfo) {
        val opts = arrayOf(
            "Rename / Custom Label",
            "Change Icon from Icon Pack",
            "Swipe-Up Action (${item.swipeUpAction.label})",
            "Reset Overrides"
        )
        AlertDialog.Builder(this)
            .setTitle("Edit Shortcut")
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> {
                        val input = EditText(this).apply {
                            setText(item.customLabel ?: ColorNovaApp.instance.appRepository.getDisplayLabel(app))
                        }
                        AlertDialog.Builder(this)
                            .setTitle("Rename Shortcut")
                            .setView(input)
                            .setPositiveButton("Save") { _, _ ->
                                item.customLabel = input.text?.toString()?.trim()
                                saveDesktopItems()
                                refreshDesktopAdapter()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                    1 -> promptPickIconFromPack(app)
                    2 -> promptSwipeActionPicker(item.swipeUpAction, item.swipeUpAppKey) { a, k ->
                        item.swipeUpAction = a
                        item.swipeUpAppKey = k
                        saveDesktopItems()
                        refreshDesktopAdapter()
                    }
                    3 -> {
                        item.customLabel = null
                        item.swipeUpAction = GestureAction.NONE
                        item.swipeUpAppKey = null
                        ColorNovaApp.instance.prefsStore.updateSettings {
                            it.customLabels.remove(app.componentKey)
                            it.customIconDrawables.remove(app.componentKey)
                            it.customIconPacks.remove(app.componentKey)
                        }
                        ColorNovaApp.instance.iconPackManager.clearCache()
                        saveDesktopItems()
                        refreshDesktopAdapter()
                    }
                }
            }
            .show()
    }

    private fun promptRenameGlobalApp(app: AppInfo) {
        val input = EditText(this).apply {
            setText(ColorNovaApp.instance.appRepository.getDisplayLabel(app))
        }
        AlertDialog.Builder(this)
            .setTitle("Rename App")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val txt = input.text?.toString()?.trim().orEmpty()
                ColorNovaApp.instance.prefsStore.updateSettings {
                    if (txt.isNotEmpty()) it.customLabels[app.componentKey] = txt
                }
                if (appDrawerOverlay.isOpen()) appDrawerOverlay.reloadData()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun promptPickIconFromPack(app: AppInfo) {
        promptPickIconVisual("Pick Icon for ${ColorNovaApp.instance.appRepository.getDisplayLabel(app)}") { packPkg, drawableName ->
            ColorNovaApp.instance.prefsStore.updateSettings {
                it.customIconPacks[app.componentKey] = packPkg
                it.customIconDrawables[app.componentKey] = drawableName
            }
            ColorNovaApp.instance.iconPackManager.clearCache()
            refreshDesktopAdapter()
            if (appDrawerOverlay.isOpen()) appDrawerOverlay.reloadData()
        }
    }

    private fun promptPickIconVisual(title: String, onPicked: (packPackage: String, drawableName: String) -> Unit) {
        val mgr = ColorNovaApp.instance.iconPackManager
        val packs = mgr.getInstalledIconPacks()
        if (packs.isEmpty()) {
            Toast.makeText(this, "No icon packs installed (install an ADW/Nova icon pack first)", Toast.LENGTH_LONG).show()
            return
        }
        val labels = packs.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select Icon Pack")
            .setItems(labels) { _, idx ->
                val chosenPack = packs[idx]
                showVisualDrawableGridDialog(title, chosenPack.packageName, onPicked)
            }
            .show()
    }

    private fun showVisualDrawableGridDialog(
        title: String,
        packPackage: String,
        onPicked: (packPackage: String, drawableName: String) -> Unit
    ) {
        val mgr = ColorNovaApp.instance.iconPackManager
        val allNames = mgr.getPackDrawableNames(packPackage)
        if (allNames.isEmpty()) {
            Toast.makeText(this, "No icon entries found in this icon pack", Toast.LENGTH_SHORT).show()
            return
        }

        val dp = resources.displayMetrics.density
        val settings = ColorNovaApp.instance.prefsStore.settings
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (12 * dp).toInt()
            setPadding(p, p, p, p)
        }
        val filterInput = EditText(this).apply {
            hint = "Filter icons (e.g. camera, phone, chrome)…"
            isSingleLine = true
        }
        container.addView(filterInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8 * dp).toInt() })

        var filteredNames = allNames.take(160)
        val gridRv = RecyclerView(this).apply {
            layoutManager = androidx.recyclerview.widget.GridLayoutManager(this@LauncherActivity, 4)
        }
        container.addView(gridRv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (380 * dp).toInt()
        ))

        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(container)
            .setNegativeButton("Cancel", null)
            .create()

        fun bindGrid(names: List<String>) {
            gridRv.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                    val iv = ImageView(this@LauncherActivity).apply {
                        val sz = (64 * dp).toInt()
                        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sz)
                        val pad = (8 * dp).toInt()
                        setPadding(pad, pad, pad, pad)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    return object : RecyclerView.ViewHolder(iv) {}
                }

                override fun getItemCount(): Int = names.size

                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    val name = names[position]
                    val iv = holder.itemView as ImageView
                    val bmp = mgr.getCustomDrawableBitmap(packPackage, name, settings.iconShape, 128)
                    iv.setImageBitmap(bmp)
                    iv.setOnClickListener {
                        dialog.dismiss()
                        onPicked(packPackage, name)
                    }
                }
            }
        }

        bindGrid(filteredNames)
        filterInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) {
                val q = s?.toString()?.trim()?.lowercase().orEmpty()
                filteredNames = if (q.isEmpty()) allNames.take(160) else allNames.filter { it.lowercase().contains(q) }.take(160)
                bindGrid(filteredNames)
            }
        })

        dialog.show()
    }

    private fun promptSwipeActionPicker(
        current: GestureAction,
        currentAppKey: String?,
        onPicked: (GestureAction, String?) -> Unit
    ) {
        val actions = GestureAction.entries
        val labels = actions.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Swipe-Up Action")
            .setSingleChoiceItems(labels, actions.indexOf(current)) { dialog, idx ->
                val picked = actions[idx]
                dialog.dismiss()
                if (picked == GestureAction.LAUNCH_APP) {
                    promptPickSingleApp("Select App to Launch") { app ->
                        onPicked(GestureAction.LAUNCH_APP, app.componentKey)
                    }
                } else {
                    onPicked(picked, null)
                }
            }
            .show()
    }

    private fun promptPickSingleApp(title: String, onPicked: (AppInfo) -> Unit) {
        val repo = ColorNovaApp.instance.appRepository
        val apps = repo.allApps
        val labels = apps.map { repo.getDisplayLabel(it) }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels) { _, idx -> onPicked(apps[idx]) }
            .show()
    }

    private fun promptPickAppForDock(page: Int, slot: Int) {
        promptPickSingleApp("Place App in Dock") { app ->
            dockEntries.removeAll { it.page == page && it.slot == slot }
            dockEntries.add(DockEntry(UUID.randomUUID().toString(), page, slot, app.componentKey))
            saveDockEntries()
            dockView.bind(dockEntries, ColorNovaApp.instance.prefsStore.settings, currentPalette())
        }
    }

    private fun addAppToDock(app: AppInfo) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        for (p in 0 until settings.dockPages) {
            for (s in 0 until settings.dockCols) {
                if (dockEntries.none { it.page == p && it.slot == s }) {
                    dockEntries.add(DockEntry(UUID.randomUUID().toString(), p, s, app.componentKey))
                    saveDockEntries()
                    dockView.bind(dockEntries, settings, currentPalette())
                    return
                }
            }
        }
        Toast.makeText(this, "Dock is full (long-press a slot to replace)", Toast.LENGTH_SHORT).show()
    }

    private fun addAppToCurrentPage(app: AppInfo) {
        val page = currentDesktopPageIndex()
        val cell = findFreeCell(page, 1, 1)
        if (cell == null) {
            Toast.makeText(this, "No free space on this page", Toast.LENGTH_SHORT).show()
            return
        }
        desktopItems.add(
            DesktopItem.AppShortcut(
                id = UUID.randomUUID().toString(),
                page = page,
                cellX = cell.first,
                cellY = cell.second,
                componentKey = app.componentKey
            )
        )
        saveDesktopItems()
        refreshDesktopAdapter()
    }

    private fun promptMoveDesktopItem(item: DesktopItem) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val pageLabels = (0 until settings.desktopPagesCount).map { "Page ${it + 1}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Move to Page")
            .setItems(pageLabels) { _, targetPage ->
                val free = findFreeCell(targetPage, item.spanX, item.spanY, ignoreId = item.id)
                if (free != null) {
                    item.page = targetPage
                    item.cellX = free.first
                    item.cellY = free.second
                    saveDesktopItems()
                    refreshDesktopAdapter()
                } else {
                    Toast.makeText(this, "No free cell on Page ${targetPage + 1}", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun convertAppIntoFolder(item: DesktopItem.AppShortcut) {
        val defaultStyle = ColorNovaApp.instance.prefsStore.settings.defaultFolderStyle
        val isLarge = defaultStyle == FolderStyle.LARGE_2X2 || defaultStyle == FolderStyle.LARGE_3X3
        val folder = DesktopItem.Folder(
            id = UUID.randomUUID().toString(),
            page = item.page,
            cellX = item.cellX,
            cellY = item.cellY,
            spanX = if (isLarge) 2 else 1,
            spanY = if (isLarge) 2 else 1,
            title = "Folder",
            children = mutableListOf(item.componentKey),
            folderStyle = defaultStyle
        )
        desktopItems.removeAll { it.id == item.id }
        desktopItems.add(folder)
        saveDesktopItems()
        refreshDesktopAdapter()
        promptAddAppsToFolder(folder)
    }

    private fun promptRenameFolder(folder: DesktopItem.Folder) {
        val input = EditText(this).apply { setText(folder.title) }
        AlertDialog.Builder(this)
            .setTitle("Rename Folder")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val txt = input.text?.toString()?.trim().orEmpty()
                if (txt.isNotEmpty()) {
                    folder.title = txt
                    saveDesktopItems()
                    refreshDesktopAdapter()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun promptFolderStyle(folder: DesktopItem.Folder) {
        val styles = FolderStyle.entries
        val labels = styles.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Folder Style")
            .setSingleChoiceItems(labels, styles.indexOf(folder.folderStyle)) { dialog, idx ->
                val chosen = styles[idx]
                folder.folderStyle = chosen
                if (chosen == FolderStyle.LARGE_2X2 || chosen == FolderStyle.LARGE_3X3) {
                    folder.spanX = 2
                    folder.spanY = 2
                } else {
                    folder.spanX = 1
                    folder.spanY = 1
                }
                saveDesktopItems()
                refreshDesktopAdapter()
                dialog.dismiss()
            }
            .show()
    }

    private fun promptAddAppsToFolder(folder: DesktopItem.Folder) {
        val repo = ColorNovaApp.instance.appRepository
        val apps = repo.allApps
        val labels = apps.map { repo.getDisplayLabel(it) }.toTypedArray()
        val checked = BooleanArray(apps.size) { folder.children.contains(apps[it].componentKey) }
        AlertDialog.Builder(this)
            .setTitle("Apps in \"${folder.title}\"")
            .setMultiChoiceItems(labels, checked) { _, idx, isChecked ->
                val key = apps[idx].componentKey
                if (isChecked && !folder.children.contains(key)) {
                    folder.children.add(key)
                } else if (!isChecked) {
                    folder.children.remove(key)
                }
            }
            .setPositiveButton("Save") { _, _ ->
                saveDesktopItems()
                refreshDesktopAdapter()
                if (folderOverlay.visibility == View.VISIBLE) {
                    folderOverlay.show(folder, currentPalette())
                }
            }
            .show()
    }

    private fun promptManagePages() {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val curPage = currentDesktopPageIndex()
        AlertDialog.Builder(this)
            .setTitle("Desktop Pages (${settings.desktopPagesCount})")
            .setItems(
                arrayOf(
                    "Add New Page",
                    "Set Page ${curPage + 1} as Default Home",
                    "Remove Last Page"
                )
            ) { _, which ->
                when (which) {
                    0 -> ColorNovaApp.instance.prefsStore.updateSettings {
                        if (it.desktopPagesCount < 9) it.desktopPagesCount++
                    }
                    1 -> ColorNovaApp.instance.prefsStore.updateSettings {
                        it.defaultHomePage = curPage.coerceIn(0, it.desktopPagesCount - 1)
                    }
                    2 -> ColorNovaApp.instance.prefsStore.updateSettings {
                        if (it.desktopPagesCount > 1) {
                            val removed = it.desktopPagesCount - 1
                            desktopItems.removeAll { item -> item.page >= removed }
                            saveDesktopItems()
                            it.desktopPagesCount--
                            it.defaultHomePage = it.defaultHomePage.coerceAtMost(it.desktopPagesCount - 1)
                        }
                    }
                }
            }
            .show()
    }

    private fun promptPickTransition() {
        val list = PageTransition.entries
        val cur = ColorNovaApp.instance.prefsStore.settings.pageTransition
        AlertDialog.Builder(this)
            .setTitle("Desktop Scroll Effect")
            .setSingleChoiceItems(list.map { it.label }.toTypedArray(), list.indexOf(cur)) { dialog, idx ->
                ColorNovaApp.instance.prefsStore.updateSettings { it.pageTransition = list[idx] }
                dialog.dismiss()
            }
            .show()
    }

    private fun promptAddWidget() {
        val builtIns = BuiltInWidgetType.entries
        val providers = widgetHostHelper.getInstalledProviders()
        val pm = packageManager

        val labels = mutableListOf<String>()
        builtIns.forEach { labels.add("✨ ColorNova — ${it.label}") }
        providers.forEach { info ->
            val appName = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
            }.getOrDefault(info.provider.packageName)
            labels.add("$appName — ${info.loadLabel(pm)}")
        }

        if (labels.isEmpty()) {
            Toast.makeText(this, "No widgets available", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Add Widget")
            .setItems(labels.toTypedArray()) { _, idx ->
                if (idx < builtIns.size) {
                    insertBuiltInWidgetOnDesktop(builtIns[idx])
                } else {
                    val info = providers[idx - builtIns.size]
                    val id = widgetHostHelper.allocateId()
                    if (widgetHostHelper.bindWidgetIfAllowed(id, info)) {
                        finalizeWidgetPlacement(id, info)
                    } else {
                        pendingWidgetId = id
                        pendingWidgetInfo = info
                        runCatching {
                            bindWidgetLauncher.launch(widgetHostHelper.createBindIntent(id, info))
                        }.onFailure { err ->
                            CrashLogManager.logError("Widget", "Failed launching widget bind", err)
                            widgetHostHelper.deleteId(id)
                            Toast.makeText(this, "Could not bind widget on this device", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .show()
    }

    private fun insertBuiltInWidgetOnDesktop(type: BuiltInWidgetType) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val page = currentDesktopPageIndex()
        val spanX = type.defaultSpanX.coerceIn(1, settings.desktopCols)
        val spanY = type.defaultSpanY.coerceIn(1, settings.desktopRows)
        val cell = findFreeCell(page, spanX, spanY) ?: (0 to 0)
        desktopItems.add(
            DesktopItem.BuiltInWidget(
                id = UUID.randomUUID().toString(),
                page = page,
                cellX = cell.first,
                cellY = cell.second,
                spanX = spanX,
                spanY = spanY,
                widgetType = type
            )
        )
        saveDesktopItems()
        refreshDesktopAdapter()
        setEditMode(false)
    }

    private fun finalizeWidgetPlacement(appWidgetId: Int, info: AppWidgetProviderInfo) {
        if (info.configure != null) {
            pendingWidgetId = appWidgetId
            pendingWidgetInfo = info
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                component = info.configure
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            runCatching { configureWidgetLauncher.launch(intent) }
                .onFailure { insertWidgetOnDesktop(appWidgetId, info) }
        } else {
            insertWidgetOnDesktop(appWidgetId, info)
        }
    }

    private fun insertWidgetOnDesktop(appWidgetId: Int, info: AppWidgetProviderInfo) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val page = currentDesktopPageIndex()
        val spanX = settings.desktopCols.coerceAtMost(4)
        val spanY = 2.coerceAtMost(settings.desktopRows)
        val cell = findFreeCell(page, spanX, spanY) ?: (0 to 0)
        desktopItems.add(
            DesktopItem.Widget(
                id = UUID.randomUUID().toString(),
                page = page,
                cellX = cell.first,
                cellY = cell.second,
                spanX = spanX,
                spanY = spanY,
                appWidgetId = appWidgetId,
                providerComponent = info.provider.flattenToString()
            )
        )
        saveDesktopItems()
        refreshDesktopAdapter()
        setEditMode(false)
    }

    private fun findFreeCell(page: Int, spanX: Int, spanY: Int, ignoreId: String? = null): Pair<Int, Int>? {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val cols = settings.desktopCols
        val rows = settings.desktopRows
        val occupied = Array(cols) { BooleanArray(rows) }
        for (it in desktopItems) {
            if (it.page != page || it.id == ignoreId) continue
            for (x in it.cellX until (it.cellX + it.spanX).coerceAtMost(cols)) {
                for (y in it.cellY until (it.cellY + it.spanY).coerceAtMost(rows)) {
                    if (x in 0 until cols && y in 0 until rows) occupied[x][y] = true
                }
            }
        }
        for (y in 0..rows - spanY) {
            for (x in 0..cols - spanX) {
                var ok = true
                for (dx in 0 until spanX) {
                    for (dy in 0 until spanY) {
                        if (occupied[x + dx][y + dy]) ok = false
                    }
                }
                if (ok) return x to y
            }
        }
        return null
    }

    private fun openAppInfo(pkg: String) {
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$pkg")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    private fun uninstallApp(pkg: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    // --- Desktop Pager Adapter ---

    private inner class DesktopPagerAdapter(
        private val settings: LauncherSettings,
        private val palette: PaletteColors
    ) : RecyclerView.Adapter<DesktopPagerAdapter.VH>() {

        inner class VH(val container: FrameLayout) : RecyclerView.ViewHolder(container)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val container = FrameLayout(this@LauncherActivity).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            return VH(container)
        }

        override fun getItemCount(): Int =
            settings.desktopPagesCount + if (settings.enableSmartShelf) 1 else 0

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.container.removeAllViews()
            val shelfOffset = if (settings.enableSmartShelf) 1 else 0
            if (settings.enableSmartShelf && position == 0) {
                val shelf = SmartShelfView(this@LauncherActivity).apply {
                    onOpenSearch = { openUniversalSearch() }
                    onLaunchApp = { app, v -> launchApp(app, v) }
                    onOpenSettings = {
                        startActivity(Intent(this@LauncherActivity, LauncherSettingsActivity::class.java))
                    }
                    refresh(palette)
                }
                smartShelfView = shelf
                holder.container.addView(shelf, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ))
                return
            }

            val pageIdx = position - shelfOffset
            val pageGrid = DesktopPageGridView(this@LauncherActivity).apply {
                onLaunchApp = { app, v -> launchApp(app, v) }
                onOpenFolder = { folder -> openFolderOverlay(folder) }
                onOpenSearch = { openUniversalSearch() }
                onOpenSettings = {
                    startActivity(Intent(this@LauncherActivity, LauncherSettingsActivity::class.java))
                }
                onItemLongClick = { item, v -> showDesktopItemMenu(item, v) }
                onSwipeUpItem = { action, appKey ->
                    GestureActionExecutor.execute(this@LauncherActivity, action, appKey, this@LauncherActivity)
                }
                onWidgetResizeRequested = { w, dx, dy ->
                    w.spanX = (w.spanX + dx).coerceIn(1, settings.desktopCols - w.cellX)
                    w.spanY = (w.spanY + dy).coerceIn(1, settings.desktopRows - w.cellY)
                    saveDesktopItems()
                    refreshDesktopAdapter()
                }
                onWidgetDeleteRequested = { w ->
                    if (w is DesktopItem.Widget) {
                        widgetHostHelper.deleteId(w.appWidgetId)
                    }
                    desktopItems.removeAll { it.id == w.id }
                    resizingWidgetId = null
                    saveDesktopItems()
                    refreshDesktopAdapter()
                }
                bind(
                    pageIndex = pageIdx,
                    items = desktopItems.filter { it.page == pageIdx },
                    settings = settings,
                    palette = palette,
                    widgetHostHelper = widgetHostHelper,
                    editMode = editMode,
                    resizingWidgetId = resizingWidgetId
                )
            }
            holder.container.addView(pageGrid, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
    }

    // --- Root Gesture Detector (Interruptible Drawer Drag, Double-Tap, 2-Finger Swipes, Pinch, Edge Icon Pull-Down) ---

    private inner class GestureRootFrameLayout(context: android.content.Context) : FrameLayout(context) {
        private var startX = 0f
        private var startY = 0f
        private var trackingVerticalDrag = false
        private var twoFingerStartY = 0f
        private var twoFingerActive = false
        private var velocityTracker: VelocityTracker? = null

        private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                val s = ColorNovaApp.instance.prefsStore.settings
                GestureActionExecutor.execute(this@LauncherActivity, s.doubleTapAction, s.doubleTapAppKey, this@LauncherActivity)
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (!appDrawerOverlay.isOpen() &&
                    contextPopupOverlay.visibility != View.VISIBLE &&
                    folderOverlay.visibility != View.VISIBLE &&
                    searchOverlay.visibility != View.VISIBLE
                ) {
                    setEditMode(!editMode)
                }
            }
        })

        private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleEnd(detector: ScaleGestureDetector) {
                val s = ColorNovaApp.instance.prefsStore.settings
                if (detector.scaleFactor < 0.88f) {
                    GestureActionExecutor.execute(this@LauncherActivity, s.pinchInAction, null, this@LauncherActivity)
                } else if (detector.scaleFactor > 1.14f) {
                    GestureActionExecutor.execute(this@LauncherActivity, s.pinchOutAction, null, this@LauncherActivity)
                }
            }
        })

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (appDrawerOverlay.isOpen() ||
                contextPopupOverlay.visibility == View.VISIBLE ||
                folderOverlay.visibility == View.VISIBLE ||
                searchOverlay.visibility == View.VISIBLE ||
                iconPullDownOverlay.visibility == View.VISIBLE ||
                recentsOverlay.visibility == View.VISIBLE
            ) {
                return false
            }

            gestureDetector.onTouchEvent(ev)
            scaleDetector.onTouchEvent(ev)

            if (ev.pointerCount >= 2) {
                if (!twoFingerActive) {
                    twoFingerActive = true
                    twoFingerStartY = (ev.getY(0) + ev.getY(1)) / 2f
                } else if (ev.actionMasked == MotionEvent.ACTION_MOVE) {
                    val curY = (ev.getY(0) + ev.getY(1)) / 2f
                    val dy = curY - twoFingerStartY
                    val dp = resources.displayMetrics.density
                    if (dy < -48 * dp) {
                        twoFingerActive = false
                        val s = ColorNovaApp.instance.prefsStore.settings
                        GestureActionExecutor.execute(this@LauncherActivity, s.twoFingerSwipeUpAction, s.twoFingerSwipeUpAppKey, this@LauncherActivity)
                        return true
                    } else if (dy > 48 * dp) {
                        twoFingerActive = false
                        val s = ColorNovaApp.instance.prefsStore.settings
                        GestureActionExecutor.execute(this@LauncherActivity, s.twoFingerSwipeDownAction, s.twoFingerSwipeDownAppKey, this@LauncherActivity)
                        return true
                    }
                }
                return false
            }

            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = ev.rawX
                    startY = ev.rawY
                    trackingVerticalDrag = false
                    twoFingerActive = false
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                }
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(ev)
                    val dx = ev.rawX - startX
                    val dy = ev.rawY - startY
                    val dp = resources.displayMetrics.density
                    if (!trackingVerticalDrag && abs(dy) > 22 * dp && abs(dy) > abs(dx) * 1.45f) {
                        val s = ColorNovaApp.instance.prefsStore.settings
                        if (dy < 0 && s.swipeUpDesktopAction == GestureAction.OPEN_DRAWER) {
                            trackingVerticalDrag = true
                            return true
                        }
                        if (dy < 0) {
                            GestureActionExecutor.execute(this@LauncherActivity, s.swipeUpDesktopAction, s.swipeUpDesktopAppKey, this@LauncherActivity)
                            return true
                        }
                        if (dy > 0) {
                            // ColorOS Edge Pull-Down check along lower outer edges
                            val w = width.toFloat()
                            val h = height.toFloat()
                            if (s.enableIconPullDown && startY > h * 0.52f && (startX < w * 0.22f || startX > w * 0.78f)) {
                                openIconPullDown()
                            } else {
                                GestureActionExecutor.execute(this@LauncherActivity, s.swipeDownDesktopAction, s.swipeDownDesktopAppKey, this@LauncherActivity)
                            }
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    twoFingerActive = false
                }
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            gestureDetector.onTouchEvent(event)
            scaleDetector.onTouchEvent(event)
            velocityTracker?.addMovement(event)

            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (trackingVerticalDrag) {
                        val dy = startY - event.rawY
                        val threshold = resources.displayMetrics.heightPixels * 0.55f
                        appDrawerOverlay.setDragProgress((dy / threshold).coerceIn(0f, 1f))
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (trackingVerticalDrag) {
                        trackingVerticalDrag = false
                        velocityTracker?.computeCurrentVelocity(1000)
                        val vy = velocityTracker?.yVelocity ?: 0f
                        val dy = startY - event.rawY
                        val threshold = resources.displayMetrics.heightPixels * 0.16f
                        if (dy > threshold || vy < -850f) {
                            appDrawerOverlay.openWithSpring(vy)
                        } else {
                            appDrawerOverlay.closeWithSpring(vy)
                        }
                        velocityTracker?.recycle()
                        velocityTracker = null
                        return true
                    }
                    velocityTracker?.recycle()
                    velocityTracker = null
                }
            }
            return true
        }
    }
}
