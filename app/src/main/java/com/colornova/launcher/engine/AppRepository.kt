package com.colornova.launcher.engine

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import com.colornova.launcher.data.LauncherPrefsStore
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.DesktopItem
import com.colornova.launcher.model.DockEntry
import com.colornova.launcher.model.FolderStyle
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

class AppRepository(
    private val context: Context,
    private val prefsStore: LauncherPrefsStore
) {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    var allApps: List<AppInfo> = emptyList()
        private set

    private val byKey = HashMap<String, AppInfo>()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) {
            reloadApps()
        }

        override fun onPackageAdded(packageName: String?, user: UserHandle?) {
            reloadApps()
        }

        override fun onPackageChanged(packageName: String?, user: UserHandle?) {
            reloadApps()
        }

        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            reloadApps()
        }

        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            reloadApps()
        }
    }

    init {
        launcherApps.registerCallback(callback)
        reloadApps()
    }

    fun addOnAppsChangedListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeOnAppsChangedListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun reloadApps() {
        executor.execute {
            val loaded = mutableListOf<AppInfo>()
            val map = HashMap<String, AppInfo>()
            val profiles = userManager.userProfiles
            for (user in profiles) {
                val activities: List<LauncherActivityInfo> =
                    runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList())
                for (info in activities) {
                    val pkg = info.componentName.packageName
                    if (pkg == context.packageName) continue
                    val appFlags = info.applicationInfo.flags
                    val isSystem = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val installTime = runCatching {
                        context.packageManager.getPackageInfo(pkg, 0).firstInstallTime
                    }.getOrDefault(0L)
                    val app = AppInfo(
                        packageName = pkg,
                        activityName = info.componentName.className,
                        originalLabel = info.label?.toString() ?: pkg,
                        userHandle = user,
                        isSystemApp = isSystem,
                        installTime = installTime
                    )
                    loaded.add(app)
                    map[app.componentKey] = app
                }
            }
            loaded.sortBy { it.originalLabel.lowercase() }
            allApps = loaded
            synchronized(byKey) {
                byKey.clear()
                byKey.putAll(map)
            }
            ensureDefaultLayoutIfNeeded(loaded)
            mainHandler.post {
                listeners.forEach { it() }
            }
        }
    }

    fun findByKey(componentKey: String?): AppInfo? {
        if (componentKey.isNullOrBlank()) return null
        synchronized(byKey) {
            return byKey[componentKey]
        }
    }

    fun getDisplayLabel(app: AppInfo): String {
        return prefsStore.settings.customLabels[app.componentKey]?.takeIf { it.isNotBlank() }
            ?: app.originalLabel
    }

    fun getVisibleDrawerApps(): List<AppInfo> {
        val hidden = prefsStore.settings.hiddenApps
        return allApps
            .filter { !hidden.contains(it.componentKey) }
            .sortedBy { getDisplayLabel(it).lowercase() }
    }

    fun getSuggestedApps(limit: Int = 4): List<AppInfo> {
        val counts = prefsStore.loadLaunchCounts()
        val visible = getVisibleDrawerApps()
        if (counts.isEmpty()) return visible.take(limit)
        return visible.sortedByDescending { counts[it.componentKey] ?: 0 }.take(limit)
    }

    fun getAppShortcuts(app: AppInfo): List<ShortcutInfo> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return emptyList()
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        return runCatching {
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(app.packageName)
                setActivity(app.componentName)
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            }
            launcherApps.getShortcuts(query, app.userHandle).orEmpty().take(5)
        }.getOrDefault(emptyList())
    }

    fun startShortcut(shortcut: ShortcutInfo, sourceBounds: android.graphics.Rect? = null): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return false
        return runCatching {
            launcherApps.startShortcut(shortcut, sourceBounds, null)
            true
        }.getOrDefault(false)
    }

    private fun ensureDefaultLayoutIfNeeded(apps: List<AppInfo>) {
        if (prefsStore.hasInitializedLayout() || apps.isEmpty()) return

        val settings = prefsStore.settings
        val dockKeywords = listOf("dialer", "phone", "contacts", "messaging", "sms", "mms", "chrome", "browser", "camera")
        val dockPicked = mutableListOf<AppInfo>()
        for (kw in dockKeywords) {
            if (dockPicked.size >= settings.dockCols) break
            val match = apps.firstOrNull { app ->
                !dockPicked.contains(app) &&
                    (app.packageName.lowercase().contains(kw) || app.originalLabel.lowercase().contains(kw))
            }
            if (match != null) dockPicked.add(match)
        }
        for (app in apps) {
            if (dockPicked.size >= settings.dockCols) break
            if (!dockPicked.contains(app)) dockPicked.add(app)
        }

        val dockEntries = dockPicked.mapIndexed { idx, app ->
            DockEntry(
                id = UUID.randomUUID().toString(),
                page = 0,
                slot = idx,
                componentKey = app.componentKey
            )
        }
        prefsStore.saveDockEntries(dockEntries)

        // Populate page 0 with ColorOS Flux Clock Widget + Large 2x2 Folder + popular apps
        val desktopItems = mutableListOf<DesktopItem>()
        desktopItems.add(
            DesktopItem.BuiltInWidget(
                id = UUID.randomUUID().toString(),
                page = 0,
                cellX = 0,
                cellY = 0,
                spanX = settings.desktopCols.coerceAtMost(4),
                spanY = 2,
                widgetType = com.colornova.launcher.model.BuiltInWidgetType.FLUX_CLOCK
            )
        )
        val remaining = apps.filterNot { dockPicked.contains(it) }
        val folderApps = remaining.take(6)
        if (folderApps.size >= 3) {
            desktopItems.add(
                DesktopItem.Folder(
                    id = UUID.randomUUID().toString(),
                    page = 0,
                    cellX = 0,
                    cellY = 2,
                    spanX = 2,
                    spanY = 2,
                    title = "Essential",
                    children = folderApps.map { it.componentKey }.toMutableList(),
                    folderStyle = FolderStyle.LARGE_2X2
                )
            )
        }

        val singles = remaining.drop(folderApps.size).take(6)
        var x = 2
        var y = 2
        for (app in singles) {
            desktopItems.add(
                DesktopItem.AppShortcut(
                    id = UUID.randomUUID().toString(),
                    page = 0,
                    cellX = x,
                    cellY = y,
                    componentKey = app.componentKey
                )
            )
            x++
            if (x >= settings.desktopCols) {
                x = 0
                y++
            }
        }
        prefsStore.saveDesktopItems(desktopItems)
        prefsStore.markLayoutInitialized()
    }
}
