package com.colornova.launcher.model

import android.content.ComponentName
import android.os.UserHandle
import org.json.JSONArray
import org.json.JSONObject

enum class IconShape(val label: String) {
    COLOROS_PEBBLE("ColorOS Pebble"),
    CIRCLE("Circle"),
    SQUIRCLE("Squircle"),
    ROUNDED_SQUARE("Rounded Square"),
    TEARDROP("Teardrop"),
    SYSTEM("System Default")
}

enum class PageTransition(val label: String) {
    COLOROS_SPRING("ColorOS Spring"),
    SIMPLE("Simple"),
    CARD_STACK("Card Stack"),
    CUBE_OUT("Cube Out"),
    CUBE_IN("Cube In"),
    ACCORDION("Accordion"),
    WIPE("Wipe"),
    ZOOM_FADE("Zoom Fade")
}

enum class PageIndicatorStyle(val label: String) {
    COLOROS_PILL("ColorOS Pill"),
    NOVA_LINE("Nova Line"),
    DOTS("Dots"),
    NONE("Hidden")
}

enum class WallpaperScrollMode(val label: String) {
    ON("On"),
    OFF("Off"),
    REVERSE("Reverse")
}

enum class DockStyle(val label: String) {
    COLOROS_PILL("ColorOS Liquid Pill"),
    FULL_GLASS("Full Width Glass"),
    CARD("Floating Card"),
    TRANSPARENT("Transparent")
}

enum class SearchBarPosition(val label: String) {
    ABOVE_DOCK("Above Dock"),
    BELOW_DOCK("Below Dock"),
    TOP_DESKTOP("Top of Desktop"),
    NONE("Hidden")
}

enum class SearchBarStyle(val label: String) {
    LIQUID_GLASS("Liquid Glass"),
    PILL("Solid Pill"),
    ROUNDED("Rounded Card"),
    MINIMAL("Minimal Outline")
}

enum class DrawerLayoutMode(val label: String) {
    VERTICAL_GRID("Vertical Grid"),
    HORIZONTAL_PAGED("Horizontal Paged"),
    LIST("List View")
}

enum class DrawerSearchPosition(val label: String) {
    TOP("Top"),
    BOTTOM("Bottom")
}

enum class FolderStyle(val label: String) {
    GRID("Grid (Standard)"),
    STACK("Stack"),
    FAN("Fan"),
    LINE("Line"),
    LARGE_2X2("ColorOS Large 2×2"),
    LARGE_3X3("ColorOS Large 3×3")
}

enum class FolderWindowStyle(val label: String) {
    COLOROS_IMMERSIVE("ColorOS Immersive Blur"),
    NOVA_CARD("Nova Windowed Card")
}

enum class BadgeStyle(val label: String) {
    DYNAMIC_COUNT("Dynamic Color + Count"),
    COLOR_DOT("Dynamic Color Dot"),
    NUMERIC_DOT("Classic Red Count"),
    NONE("Hidden")
}

enum class BadgePosition(val label: String) {
    TOP_RIGHT("Top Right"),
    TOP_LEFT("Top Left"),
    BOTTOM_RIGHT("Bottom Right")
}

enum class ThemePalette(val label: String) {
    COLOROS_AQUA("ColorOS Aqua"),
    DYNAMIC_MONET("Dynamic Monet"),
    LIQUID_GLASS("Liquid Glass"),
    EMERALD("Oxygen Emerald"),
    AMBER("Sunset Amber"),
    OBSIDIAN("Obsidian Pro")
}

enum class AppearanceMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

enum class GestureAction(val label: String) {
    NONE("None"),
    OPEN_DRAWER("App Drawer"),
    UNIVERSAL_SEARCH("Universal Search"),
    EXPAND_NOTIFICATIONS("Expand Notifications"),
    QUICK_SETTINGS("Quick Settings"),
    LOCK_SCREEN("Lock Screen"),
    RECENTS("Recent Apps"),
    ICON_PULL_DOWN("ColorOS Icon Pull-Down"),
    SMART_SHELF("Smart Shelf (-1 Page)"),
    EDIT_HOME("Home Edit Mode"),
    TOGGLE_DOCK("Toggle Dock"),
    OPEN_SETTINGS("Launcher Settings"),
    LAUNCH_APP("Launch App")
}

enum class RecentsMode(val label: String) {
    COLORNOVA_RAM_OVERVIEW("ColorNova Recents + RAM Monitor"),
    SYSTEM_RECENTS_ONLY("System Recents Only")
}

enum class RecentsStyle(val label: String) {
    OVERLAP_CARDS("Overlap Stack Cards (ColorOS)"),
    GRID("Compact App Grid")
}

enum class ThemeStyle(val label: String) {
    COLOROS_LIQUID_GLASS("ColorOS Liquid Glass"),
    MATERIAL_YOU("Material You (Tonal)"),
    FROSTED_BLUR("Frosted Blur Glass"),
    PURE_MINIMAL("Pure Minimal")
}

enum class StatusBarTintStyle(val label: String) {
    GRADIENT("Smooth Fade Gradient"),
    SOLID("Uniform Translucent Bar"),
    FROSTED("Frosted Glass Strip")
}

enum class BuiltInWidgetType(val label: String, val defaultSpanX: Int, val defaultSpanY: Int) {
    FLUX_CLOCK("ColorOS Flux Clock & Date (4×2)", 4, 2),
    RAM_MONITOR("Live RAM & Storage Glass Card (4×2)", 4, 2),
    GLASS_SEARCH("ColorOS Search & Battery Pill (4×1)", 4, 1),
    QUICK_NOTE("Liquid Glass Quick Note (4×2)", 4, 2)
}

data class AppInfo(
    val packageName: String,
    val activityName: String,
    val originalLabel: String,
    val userHandle: UserHandle,
    val isSystemApp: Boolean = false,
    val installTime: Long = 0L
) {
    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)

    val componentKey: String
        get() = "$packageName/$activityName"
}

sealed class DesktopItem {
    abstract val id: String
    abstract var page: Int
    abstract var cellX: Int
    abstract var cellY: Int
    abstract var spanX: Int
    abstract var spanY: Int

    data class AppShortcut(
        override val id: String,
        override var page: Int,
        override var cellX: Int,
        override var cellY: Int,
        override var spanX: Int = 1,
        override var spanY: Int = 1,
        val componentKey: String,
        var customLabel: String? = null,
        var swipeUpAction: GestureAction = GestureAction.NONE,
        var swipeUpAppKey: String? = null
    ) : DesktopItem()

    data class Folder(
        override val id: String,
        override var page: Int,
        override var cellX: Int,
        override var cellY: Int,
        override var spanX: Int = 1,
        override var spanY: Int = 1,
        var title: String = "Folder",
        val children: MutableList<String> = mutableListOf(),
        var folderStyle: FolderStyle = FolderStyle.GRID,
        var swipeUpAction: GestureAction = GestureAction.NONE,
        var swipeUpAppKey: String? = null,
        var customIconPack: String? = null,
        var customIconDrawable: String? = null
    ) : DesktopItem()

    data class Widget(
        override val id: String,
        override var page: Int,
        override var cellX: Int,
        override var cellY: Int,
        override var spanX: Int = 4,
        override var spanY: Int = 2,
        val appWidgetId: Int,
        val providerComponent: String
    ) : DesktopItem()

    data class BuiltInWidget(
        override val id: String,
        override var page: Int,
        override var cellX: Int,
        override var cellY: Int,
        override var spanX: Int = 4,
        override var spanY: Int = 2,
        val widgetType: BuiltInWidgetType
    ) : DesktopItem()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("page", page)
        put("cellX", cellX)
        put("cellY", cellY)
        put("spanX", spanX)
        put("spanY", spanY)
        when (this@DesktopItem) {
            is AppShortcut -> {
                put("type", "app")
                put("componentKey", componentKey)
                put("customLabel", customLabel ?: JSONObject.NULL)
                put("swipeUpAction", swipeUpAction.name)
                put("swipeUpAppKey", swipeUpAppKey ?: JSONObject.NULL)
            }
            is Folder -> {
                put("type", "folder")
                put("title", title)
                put("folderStyle", folderStyle.name)
                put("swipeUpAction", swipeUpAction.name)
                put("swipeUpAppKey", swipeUpAppKey ?: JSONObject.NULL)
                put("customIconPack", customIconPack ?: JSONObject.NULL)
                put("customIconDrawable", customIconDrawable ?: JSONObject.NULL)
                put("children", JSONArray(children))
            }
            is Widget -> {
                put("type", "widget")
                put("appWidgetId", appWidgetId)
                put("providerComponent", providerComponent)
            }
            is BuiltInWidget -> {
                put("type", "builtin_widget")
                put("widgetType", widgetType.name)
            }
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): DesktopItem? {
            val id = obj.optString("id")
            if (id.isBlank()) return null
            val page = obj.optInt("page", 0)
            val cellX = obj.optInt("cellX", 0)
            val cellY = obj.optInt("cellY", 0)
            val spanX = obj.optInt("spanX", 1)
            val spanY = obj.optInt("spanY", 1)
            return when (obj.optString("type")) {
                "app" -> AppShortcut(
                    id = id,
                    page = page,
                    cellX = cellX,
                    cellY = cellY,
                    spanX = spanX,
                    spanY = spanY,
                    componentKey = obj.optString("componentKey"),
                    customLabel = obj.optString("customLabel").takeIf { it.isNotEmpty() && it != "null" },
                    swipeUpAction = safeEnum(obj.optString("swipeUpAction"), GestureAction.NONE),
                    swipeUpAppKey = obj.optString("swipeUpAppKey").takeIf { it.isNotEmpty() && it != "null" }
                )
                "folder" -> {
                    val arr = obj.optJSONArray("children") ?: JSONArray()
                    val list = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        arr.optString(i)?.takeIf { it.isNotBlank() }?.let { list.add(it) }
                    }
                    Folder(
                        id = id,
                        page = page,
                        cellX = cellX,
                        cellY = cellY,
                        spanX = spanX,
                        spanY = spanY,
                        title = obj.optString("title", "Folder"),
                        children = list,
                        folderStyle = safeEnum(obj.optString("folderStyle"), FolderStyle.GRID),
                        swipeUpAction = safeEnum(obj.optString("swipeUpAction"), GestureAction.NONE),
                        swipeUpAppKey = obj.optString("swipeUpAppKey").takeIf { it.isNotEmpty() && it != "null" },
                        customIconPack = obj.optString("customIconPack").takeIf { it.isNotEmpty() && it != "null" },
                        customIconDrawable = obj.optString("customIconDrawable").takeIf { it.isNotEmpty() && it != "null" }
                    )
                }
                "widget" -> Widget(
                    id = id,
                    page = page,
                    cellX = cellX,
                    cellY = cellY,
                    spanX = spanX,
                    spanY = spanY,
                    appWidgetId = obj.optInt("appWidgetId", -1),
                    providerComponent = obj.optString("providerComponent")
                )
                "builtin_widget" -> BuiltInWidget(
                    id = id,
                    page = page,
                    cellX = cellX,
                    cellY = cellY,
                    spanX = spanX,
                    spanY = spanY,
                    widgetType = safeEnum(obj.optString("widgetType"), BuiltInWidgetType.FLUX_CLOCK)
                )
                else -> null
            }
        }
    }
}

data class DockEntry(
    val id: String,
    var page: Int,
    var slot: Int,
    val componentKey: String? = null,
    val folderTitle: String? = null,
    val folderChildren: MutableList<String> = mutableListOf(),
    var folderStyle: FolderStyle = FolderStyle.GRID,
    var swipeUpAction: GestureAction = GestureAction.NONE,
    var swipeUpAppKey: String? = null,
    var customIconPack: String? = null,
    var customIconDrawable: String? = null
) {
    val isFolder: Boolean get() = componentKey == null

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("page", page)
        put("slot", slot)
        put("componentKey", componentKey ?: JSONObject.NULL)
        put("folderTitle", folderTitle ?: JSONObject.NULL)
        put("folderChildren", JSONArray(folderChildren))
        put("folderStyle", folderStyle.name)
        put("swipeUpAction", swipeUpAction.name)
        put("swipeUpAppKey", swipeUpAppKey ?: JSONObject.NULL)
        put("customIconPack", customIconPack ?: JSONObject.NULL)
        put("customIconDrawable", customIconDrawable ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(obj: JSONObject): DockEntry? {
            val id = obj.optString("id")
            if (id.isBlank()) return null
            val arr = obj.optJSONArray("folderChildren") ?: JSONArray()
            val children = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                arr.optString(i)?.takeIf { it.isNotBlank() }?.let { children.add(it) }
            }
            return DockEntry(
                id = id,
                page = obj.optInt("page", 0),
                slot = obj.optInt("slot", 0),
                componentKey = obj.optString("componentKey").takeIf { it.isNotEmpty() && it != "null" },
                folderTitle = obj.optString("folderTitle").takeIf { it.isNotEmpty() && it != "null" },
                folderChildren = children,
                folderStyle = safeEnum(obj.optString("folderStyle"), FolderStyle.GRID),
                swipeUpAction = safeEnum(obj.optString("swipeUpAction"), GestureAction.NONE),
                swipeUpAppKey = obj.optString("swipeUpAppKey").takeIf { it.isNotEmpty() && it != "null" },
                customIconPack = obj.optString("customIconPack").takeIf { it.isNotEmpty() && it != "null" },
                customIconDrawable = obj.optString("customIconDrawable").takeIf { it.isNotEmpty() && it != "null" }
            )
        }
    }
}

data class DrawerTab(
    val id: String,
    var name: String,
    val componentKeys: MutableList<String> = mutableListOf()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("componentKeys", JSONArray(componentKeys))
    }

    companion object {
        fun fromJson(obj: JSONObject): DrawerTab? {
            val id = obj.optString("id")
            if (id.isBlank()) return null
            val arr = obj.optJSONArray("componentKeys") ?: JSONArray()
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                arr.optString(i)?.takeIf { it.isNotBlank() }?.let { list.add(it) }
            }
            return DrawerTab(id = id, name = obj.optString("name", "Tab"), componentKeys = list)
        }
    }
}

data class LauncherSettings(
    // ColorOS 17 Animations & Experience
    var enableParallelSpringAnimations: Boolean = true,
    var springStiffness: Float = 420f,
    var springDamping: Float = 0.82f,
    var enableLuminousBlur: Boolean = true,
    var blurRadius: Float = 48f,
    var enableWallpaperZoom: Boolean = true,
    var enableFluidCloud: Boolean = true,
    var enableSmartShelf: Boolean = true,
    var enableIconPullDown: Boolean = true,

    // Desktop & Grid (Nova)
    var desktopPagesCount: Int = 2,
    var defaultHomePage: Int = 0,
    var desktopRows: Int = 6,
    var desktopCols: Int = 4,
    var subgridSnap: Boolean = false,
    var desktopPaddingDp: Int = 12,
    var infiniteScroll: Boolean = false,
    var wallpaperScrollMode: WallpaperScrollMode = WallpaperScrollMode.ON,
    var pageTransition: PageTransition = PageTransition.COLOROS_SPRING,
    var pageIndicatorStyle: PageIndicatorStyle = PageIndicatorStyle.COLOROS_PILL,
    var lockDesktop: Boolean = false,
    var showDesktopLabels: Boolean = true,
    var desktopIconScale: Float = 1.0f,

    // Dock & Search Bar (Nova + ColorOS)
    var dockEnabled: Boolean = true,
    var dockPages: Int = 1,
    var dockCols: Int = 4,
    var dockStyle: DockStyle = DockStyle.COLOROS_PILL,
    var dockShowLabels: Boolean = false,
    var dockIconScale: Float = 1.0f,
    var searchBarPosition: SearchBarPosition = SearchBarPosition.ABOVE_DOCK,
    var searchBarStyle: SearchBarStyle = SearchBarStyle.LIQUID_GLASS,

    // App Drawer (Nova + ColorOS 17)
    var drawerLayout: DrawerLayoutMode = DrawerLayoutMode.VERTICAL_GRID,
    var drawerCols: Int = 5,
    var drawerShowSuggestions: Boolean = true,
    var drawerSearchPosition: DrawerSearchPosition = DrawerSearchPosition.BOTTOM,
    var drawerBackgroundAlpha: Int = 95,
    var drawerBlur: Boolean = true,
    var drawerFastScroll: Boolean = true,
    var drawerTabsEnabled: Boolean = true,

    // Folders (ColorOS Large + Nova)
    var defaultFolderStyle: FolderStyle = FolderStyle.LARGE_2X2,
    var folderWindowStyle: FolderWindowStyle = FolderWindowStyle.COLOROS_IMMERSIVE,
    var folderGridCols: Int = 3,

    // Look & Feel / Icon Pack / Themes
    var iconPackPackage: String? = null,
    var iconShape: IconShape = IconShape.COLOROS_PEBBLE,
    var iconLabelSingleLine: Boolean = true,
    var iconLabelShadow: Boolean = true,
    var themeStyle: ThemeStyle = ThemeStyle.COLOROS_LIQUID_GLASS,
    var themePalette: ThemePalette = ThemePalette.COLOROS_AQUA,
    var appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    var useMaterialDynamicColors: Boolean = false,
    var showGlassBorders: Boolean = true,
    var glassOpacity: Int = 185,

    // Status Bar Background Tint
    var statusBarBlueEnabled: Boolean = false,
    var statusBarTintStyle: StatusBarTintStyle = StatusBarTintStyle.GRADIENT,
    var statusBarTintColorHex: String = "#0A84FF",
    var statusBarTintIntensity: Int = 60,

    // Gestures (Nova + ColorOS)
    var doubleTapAction: GestureAction = GestureAction.LOCK_SCREEN,
    var doubleTapAppKey: String? = null,
    var swipeUpDesktopAction: GestureAction = GestureAction.OPEN_DRAWER,
    var swipeUpDesktopAppKey: String? = null,
    var swipeDownDesktopAction: GestureAction = GestureAction.EXPAND_NOTIFICATIONS,
    var swipeDownDesktopAppKey: String? = null,
    var twoFingerSwipeUpAction: GestureAction = GestureAction.OPEN_SETTINGS,
    var twoFingerSwipeUpAppKey: String? = null,
    var twoFingerSwipeDownAction: GestureAction = GestureAction.UNIVERSAL_SEARCH,
    var twoFingerSwipeDownAppKey: String? = null,
    var pinchInAction: GestureAction = GestureAction.EDIT_HOME,
    var pinchOutAction: GestureAction = GestureAction.ICON_PULL_DOWN,
    var homeButtonAction: GestureAction = GestureAction.UNIVERSAL_SEARCH,

    // Badges
    var badgeStyle: BadgeStyle = BadgeStyle.DYNAMIC_COUNT,
    var badgePosition: BadgePosition = BadgePosition.TOP_RIGHT,

    // Recents & Memory
    var recentsMode: RecentsMode = RecentsMode.COLORNOVA_RAM_OVERVIEW,
    var recentsStyle: RecentsStyle = RecentsStyle.OVERLAP_CARDS,
    var showRamInRecents: Boolean = true,

    // Hidden & Custom overrides
    var hiddenApps: MutableSet<String> = mutableSetOf(),
    var customLabels: MutableMap<String, String> = mutableMapOf(),
    var customIconDrawables: MutableMap<String, String> = mutableMapOf(),
    var customIconPacks: MutableMap<String, String> = mutableMapOf()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enableParallelSpringAnimations", enableParallelSpringAnimations)
        put("springStiffness", springStiffness.toDouble())
        put("springDamping", springDamping.toDouble())
        put("enableLuminousBlur", enableLuminousBlur)
        put("blurRadius", blurRadius.toDouble())
        put("enableWallpaperZoom", enableWallpaperZoom)
        put("enableFluidCloud", enableFluidCloud)
        put("enableSmartShelf", enableSmartShelf)
        put("enableIconPullDown", enableIconPullDown)

        put("desktopPagesCount", desktopPagesCount)
        put("defaultHomePage", defaultHomePage)
        put("desktopRows", desktopRows)
        put("desktopCols", desktopCols)
        put("subgridSnap", subgridSnap)
        put("desktopPaddingDp", desktopPaddingDp)
        put("infiniteScroll", infiniteScroll)
        put("wallpaperScrollMode", wallpaperScrollMode.name)
        put("pageTransition", pageTransition.name)
        put("pageIndicatorStyle", pageIndicatorStyle.name)
        put("lockDesktop", lockDesktop)
        put("showDesktopLabels", showDesktopLabels)
        put("desktopIconScale", desktopIconScale.toDouble())

        put("dockEnabled", dockEnabled)
        put("dockPages", dockPages)
        put("dockCols", dockCols)
        put("dockStyle", dockStyle.name)
        put("dockShowLabels", dockShowLabels)
        put("dockIconScale", dockIconScale.toDouble())
        put("searchBarPosition", searchBarPosition.name)
        put("searchBarStyle", searchBarStyle.name)

        put("drawerLayout", drawerLayout.name)
        put("drawerCols", drawerCols)
        put("drawerShowSuggestions", drawerShowSuggestions)
        put("drawerSearchPosition", drawerSearchPosition.name)
        put("drawerBackgroundAlpha", drawerBackgroundAlpha)
        put("drawerBlur", drawerBlur)
        put("drawerFastScroll", drawerFastScroll)
        put("drawerTabsEnabled", drawerTabsEnabled)

        put("defaultFolderStyle", defaultFolderStyle.name)
        put("folderWindowStyle", folderWindowStyle.name)
        put("folderGridCols", folderGridCols)

        put("iconPackPackage", iconPackPackage ?: JSONObject.NULL)
        put("iconShape", iconShape.name)
        put("iconLabelSingleLine", iconLabelSingleLine)
        put("iconLabelShadow", iconLabelShadow)
        put("themeStyle", themeStyle.name)
        put("themePalette", themePalette.name)
        put("appearanceMode", appearanceMode.name)
        put("useMaterialDynamicColors", useMaterialDynamicColors)
        put("showGlassBorders", showGlassBorders)
        put("glassOpacity", glassOpacity)

        put("statusBarBlueEnabled", statusBarBlueEnabled)
        put("statusBarTintStyle", statusBarTintStyle.name)
        put("statusBarTintColorHex", statusBarTintColorHex)
        put("statusBarTintIntensity", statusBarTintIntensity)

        put("doubleTapAction", doubleTapAction.name)
        put("doubleTapAppKey", doubleTapAppKey ?: JSONObject.NULL)
        put("swipeUpDesktopAction", swipeUpDesktopAction.name)
        put("swipeUpDesktopAppKey", swipeUpDesktopAppKey ?: JSONObject.NULL)
        put("swipeDownDesktopAction", swipeDownDesktopAction.name)
        put("swipeDownDesktopAppKey", swipeDownDesktopAppKey ?: JSONObject.NULL)
        put("twoFingerSwipeUpAction", twoFingerSwipeUpAction.name)
        put("twoFingerSwipeUpAppKey", twoFingerSwipeUpAppKey ?: JSONObject.NULL)
        put("twoFingerSwipeDownAction", twoFingerSwipeDownAction.name)
        put("twoFingerSwipeDownAppKey", twoFingerSwipeDownAppKey ?: JSONObject.NULL)
        put("pinchInAction", pinchInAction.name)
        put("pinchOutAction", pinchOutAction.name)
        put("homeButtonAction", homeButtonAction.name)

        put("badgeStyle", badgeStyle.name)
        put("badgePosition", badgePosition.name)

        put("recentsMode", recentsMode.name)
        put("recentsStyle", recentsStyle.name)
        put("showRamInRecents", showRamInRecents)

        put("hiddenApps", JSONArray(hiddenApps.toList()))
        put("customLabels", JSONObject(customLabels as Map<*, *>))
        put("customIconDrawables", JSONObject(customIconDrawables as Map<*, *>))
        put("customIconPacks", JSONObject(customIconPacks as Map<*, *>))
    }

    companion object {
        fun fromJson(obj: JSONObject): LauncherSettings {
            val s = LauncherSettings()
            s.enableParallelSpringAnimations = obj.optBoolean("enableParallelSpringAnimations", s.enableParallelSpringAnimations)
            s.springStiffness = obj.optDouble("springStiffness", s.springStiffness.toDouble()).toFloat()
            s.springDamping = obj.optDouble("springDamping", s.springDamping.toDouble()).toFloat()
            s.enableLuminousBlur = obj.optBoolean("enableLuminousBlur", s.enableLuminousBlur)
            s.blurRadius = obj.optDouble("blurRadius", s.blurRadius.toDouble()).toFloat()
            s.enableWallpaperZoom = obj.optBoolean("enableWallpaperZoom", s.enableWallpaperZoom)
            s.enableFluidCloud = obj.optBoolean("enableFluidCloud", s.enableFluidCloud)
            s.enableSmartShelf = obj.optBoolean("enableSmartShelf", s.enableSmartShelf)
            s.enableIconPullDown = obj.optBoolean("enableIconPullDown", s.enableIconPullDown)

            s.desktopPagesCount = obj.optInt("desktopPagesCount", s.desktopPagesCount).coerceIn(1, 9)
            s.defaultHomePage = obj.optInt("defaultHomePage", s.defaultHomePage).coerceIn(0, s.desktopPagesCount - 1)
            s.desktopRows = obj.optInt("desktopRows", s.desktopRows).coerceIn(4, 12)
            s.desktopCols = obj.optInt("desktopCols", s.desktopCols).coerceIn(3, 10)
            s.subgridSnap = obj.optBoolean("subgridSnap", s.subgridSnap)
            s.desktopPaddingDp = obj.optInt("desktopPaddingDp", s.desktopPaddingDp).coerceIn(0, 32)
            s.infiniteScroll = obj.optBoolean("infiniteScroll", s.infiniteScroll)
            s.wallpaperScrollMode = safeEnum(obj.optString("wallpaperScrollMode"), s.wallpaperScrollMode)
            s.pageTransition = safeEnum(obj.optString("pageTransition"), s.pageTransition)
            s.pageIndicatorStyle = safeEnum(obj.optString("pageIndicatorStyle"), s.pageIndicatorStyle)
            s.lockDesktop = obj.optBoolean("lockDesktop", s.lockDesktop)
            s.showDesktopLabels = obj.optBoolean("showDesktopLabels", s.showDesktopLabels)
            s.desktopIconScale = obj.optDouble("desktopIconScale", s.desktopIconScale.toDouble()).toFloat().coerceIn(0.65f, 1.45f)

            s.dockEnabled = obj.optBoolean("dockEnabled", s.dockEnabled)
            s.dockPages = obj.optInt("dockPages", s.dockPages).coerceIn(1, 5)
            s.dockCols = obj.optInt("dockCols", s.dockCols).coerceIn(3, 8)
            s.dockStyle = safeEnum(obj.optString("dockStyle"), s.dockStyle)
            s.dockShowLabels = obj.optBoolean("dockShowLabels", s.dockShowLabels)
            s.dockIconScale = obj.optDouble("dockIconScale", s.dockIconScale.toDouble()).toFloat().coerceIn(0.65f, 1.45f)
            s.searchBarPosition = safeEnum(obj.optString("searchBarPosition"), s.searchBarPosition)
            s.searchBarStyle = safeEnum(obj.optString("searchBarStyle"), s.searchBarStyle)

            s.drawerLayout = safeEnum(obj.optString("drawerLayout"), s.drawerLayout)
            s.drawerCols = obj.optInt("drawerCols", s.drawerCols).coerceIn(3, 8)
            s.drawerShowSuggestions = obj.optBoolean("drawerShowSuggestions", s.drawerShowSuggestions)
            s.drawerSearchPosition = safeEnum(obj.optString("drawerSearchPosition"), s.drawerSearchPosition)
            s.drawerBackgroundAlpha = obj.optInt("drawerBackgroundAlpha", s.drawerBackgroundAlpha).coerceIn(30, 255)
            s.drawerBlur = obj.optBoolean("drawerBlur", s.drawerBlur)
            s.drawerFastScroll = obj.optBoolean("drawerFastScroll", s.drawerFastScroll)
            s.drawerTabsEnabled = obj.optBoolean("drawerTabsEnabled", s.drawerTabsEnabled)

            s.defaultFolderStyle = safeEnum(obj.optString("defaultFolderStyle"), s.defaultFolderStyle)
            s.folderWindowStyle = safeEnum(obj.optString("folderWindowStyle"), s.folderWindowStyle)
            s.folderGridCols = obj.optInt("folderGridCols", s.folderGridCols).coerceIn(2, 5)

            s.iconPackPackage = obj.optString("iconPackPackage").takeIf { it.isNotEmpty() && it != "null" }
            s.iconShape = safeEnum(obj.optString("iconShape"), s.iconShape)
            s.iconLabelSingleLine = obj.optBoolean("iconLabelSingleLine", s.iconLabelSingleLine)
            s.iconLabelShadow = obj.optBoolean("iconLabelShadow", s.iconLabelShadow)
            s.themeStyle = safeEnum(obj.optString("themeStyle"), s.themeStyle)
            s.themePalette = safeEnum(obj.optString("themePalette"), s.themePalette)
            s.appearanceMode = safeEnum(obj.optString("appearanceMode"), s.appearanceMode)
            s.useMaterialDynamicColors = obj.optBoolean("useMaterialDynamicColors", s.useMaterialDynamicColors)
            s.showGlassBorders = obj.optBoolean("showGlassBorders", s.showGlassBorders)
            s.glassOpacity = obj.optInt("glassOpacity", s.glassOpacity).coerceIn(60, 255)

            s.statusBarBlueEnabled = obj.optBoolean("statusBarBlueEnabled", s.statusBarBlueEnabled)
            s.statusBarTintStyle = safeEnum(obj.optString("statusBarTintStyle"), s.statusBarTintStyle)
            s.statusBarTintColorHex = obj.optString("statusBarTintColorHex", s.statusBarTintColorHex).ifBlank { "#0A84FF" }
            s.statusBarTintIntensity = obj.optInt("statusBarTintIntensity", s.statusBarTintIntensity).coerceIn(0, 100)

            s.doubleTapAction = safeEnum(obj.optString("doubleTapAction"), s.doubleTapAction)
            s.doubleTapAppKey = obj.optString("doubleTapAppKey").takeIf { it.isNotEmpty() && it != "null" }
            s.swipeUpDesktopAction = safeEnum(obj.optString("swipeUpDesktopAction"), s.swipeUpDesktopAction)
            s.swipeUpDesktopAppKey = obj.optString("swipeUpDesktopAppKey").takeIf { it.isNotEmpty() && it != "null" }
            s.swipeDownDesktopAction = safeEnum(obj.optString("swipeDownDesktopAction"), s.swipeDownDesktopAction)
            s.swipeDownDesktopAppKey = obj.optString("swipeDownDesktopAppKey").takeIf { it.isNotEmpty() && it != "null" }
            s.twoFingerSwipeUpAction = safeEnum(obj.optString("twoFingerSwipeUpAction"), s.twoFingerSwipeUpAction)
            s.twoFingerSwipeUpAppKey = obj.optString("twoFingerSwipeUpAppKey").takeIf { it.isNotEmpty() && it != "null" }
            s.twoFingerSwipeDownAction = safeEnum(obj.optString("twoFingerSwipeDownAction"), s.twoFingerSwipeDownAction)
            s.twoFingerSwipeDownAppKey = obj.optString("twoFingerSwipeDownAppKey").takeIf { it.isNotEmpty() && it != "null" }
            s.pinchInAction = safeEnum(obj.optString("pinchInAction"), s.pinchInAction)
            s.pinchOutAction = safeEnum(obj.optString("pinchOutAction"), s.pinchOutAction)
            s.homeButtonAction = safeEnum(obj.optString("homeButtonAction"), s.homeButtonAction)

            s.badgeStyle = safeEnum(obj.optString("badgeStyle"), s.badgeStyle)
            s.badgePosition = safeEnum(obj.optString("badgePosition"), s.badgePosition)

            s.recentsMode = safeEnum(obj.optString("recentsMode"), s.recentsMode)
            s.recentsStyle = safeEnum(obj.optString("recentsStyle"), s.recentsStyle)
            s.showRamInRecents = obj.optBoolean("showRamInRecents", s.showRamInRecents)

            obj.optJSONArray("hiddenApps")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i)?.takeIf { it.isNotBlank() }?.let { s.hiddenApps.add(it) }
                }
            }
            obj.optJSONObject("customLabels")?.let { mapObj ->
                mapObj.keys().forEach { k ->
                    s.customLabels[k] = mapObj.optString(k)
                }
            }
            obj.optJSONObject("customIconDrawables")?.let { mapObj ->
                mapObj.keys().forEach { k ->
                    s.customIconDrawables[k] = mapObj.optString(k)
                }
            }
            obj.optJSONObject("customIconPacks")?.let { mapObj ->
                mapObj.keys().forEach { k ->
                    s.customIconPacks[k] = mapObj.optString(k)
                }
            }
            return s
        }
    }
}

private inline fun <reified T : Enum<T>> safeEnum(name: String?, fallback: T): T {
    if (name.isNullOrBlank()) return fallback
    return runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
}
