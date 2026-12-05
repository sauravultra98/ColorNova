package com.colornova.launcher.data

import android.content.Context
import android.content.SharedPreferences
import com.colornova.launcher.model.DesktopItem
import com.colornova.launcher.model.DockEntry
import com.colornova.launcher.model.DrawerTab
import com.colornova.launcher.model.LauncherSettings
import org.json.JSONArray
import org.json.JSONObject

class LauncherPrefsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("colornova_launcher_prefs", Context.MODE_PRIVATE)

    @Volatile
    var settings: LauncherSettings = loadSettings()
        private set

    private val listeners = mutableSetOf<() -> Unit>()

    fun addOnSettingsChangedListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeOnSettingsChangedListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun updateSettings(block: (LauncherSettings) -> Unit) {
        block(settings)
        saveSettings(settings)
        listeners.forEach { it() }
    }

    fun replaceSettings(newSettings: LauncherSettings) {
        settings = newSettings
        saveSettings(newSettings)
        listeners.forEach { it() }
    }

    private fun loadSettings(): LauncherSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return LauncherSettings()
        return runCatching { LauncherSettings.fromJson(JSONObject(raw)) }
            .getOrDefault(LauncherSettings())
    }

    private fun saveSettings(s: LauncherSettings) {
        prefs.edit().putString(KEY_SETTINGS, s.toJson().toString()).apply()
    }

    fun loadDesktopItems(): MutableList<DesktopItem> {
        val raw = prefs.getString(KEY_DESKTOP_ITEMS, null) ?: return mutableListOf()
        val list = mutableListOf<DesktopItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                DesktopItem.fromJson(arr.getJSONObject(i))?.let { list.add(it) }
            }
        }
        return list
    }

    fun saveDesktopItems(items: List<DesktopItem>) {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_DESKTOP_ITEMS, arr.toString()).apply()
    }

    fun hasInitializedLayout(): Boolean = prefs.getBoolean(KEY_LAYOUT_INITIALIZED, false)

    fun markLayoutInitialized() {
        prefs.edit().putBoolean(KEY_LAYOUT_INITIALIZED, true).apply()
    }

    fun loadDockEntries(): MutableList<DockEntry> {
        val raw = prefs.getString(KEY_DOCK_ENTRIES, null) ?: return mutableListOf()
        val list = mutableListOf<DockEntry>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                DockEntry.fromJson(arr.getJSONObject(i))?.let { list.add(it) }
            }
        }
        return list
    }

    fun saveDockEntries(entries: List<DockEntry>) {
        val arr = JSONArray()
        entries.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_DOCK_ENTRIES, arr.toString()).apply()
    }

    fun loadDrawerTabs(): MutableList<DrawerTab> {
        val raw = prefs.getString(KEY_DRAWER_TABS, null) ?: return mutableListOf()
        val list = mutableListOf<DrawerTab>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                DrawerTab.fromJson(arr.getJSONObject(i))?.let { list.add(it) }
            }
        }
        return list
    }

    fun saveDrawerTabs(tabs: List<DrawerTab>) {
        val arr = JSONArray()
        tabs.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_DRAWER_TABS, arr.toString()).apply()
    }

    fun loadLaunchCounts(): MutableMap<String, Int> {
        val raw = prefs.getString(KEY_LAUNCH_COUNTS, null) ?: return mutableMapOf()
        val map = mutableMapOf<String, Int>()
        runCatching {
            val obj = JSONObject(raw)
            obj.keys().forEach { k -> map[k] = obj.optInt(k, 0) }
        }
        return map
    }

    fun incrementLaunchCount(componentKey: String) {
        val counts = loadLaunchCounts()
        counts[componentKey] = (counts[componentKey] ?: 0) + 1
        prefs.edit().putString(KEY_LAUNCH_COUNTS, JSONObject(counts as Map<*, *>).toString()).apply()
    }

    fun loadQuickNote(): String = prefs.getString(KEY_QUICK_NOTE, "") ?: ""

    fun saveQuickNote(note: String) {
        prefs.edit().putString(KEY_QUICK_NOTE, note).apply()
    }

    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("backupVersion", 1)
        root.put("app", "ColorNovaLauncher")
        root.put("exportedAt", System.currentTimeMillis())
        root.put("settings", settings.toJson())
        root.put("desktopItems", JSONArray().apply { loadDesktopItems().forEach { put(it.toJson()) } })
        root.put("dockEntries", JSONArray().apply { loadDockEntries().forEach { put(it.toJson()) } })
        root.put("drawerTabs", JSONArray().apply { loadDrawerTabs().forEach { put(it.toJson()) } })
        return root.toString(2)
    }

    fun importBackupJson(json: String): Boolean {
        return runCatching {
            val root = JSONObject(json)
            if (root.optString("app") != "ColorNovaLauncher") return false
            root.optJSONObject("settings")?.let {
                replaceSettings(LauncherSettings.fromJson(it))
            }
            root.optJSONArray("desktopItems")?.let { arr ->
                val list = mutableListOf<DesktopItem>()
                for (i in 0 until arr.length()) {
                    DesktopItem.fromJson(arr.getJSONObject(i))?.let { list.add(it) }
                }
                saveDesktopItems(list)
                markLayoutInitialized()
            }
            root.optJSONArray("dockEntries")?.let { arr ->
                val list = mutableListOf<DockEntry>()
                for (i in 0 until arr.length()) {
                    DockEntry.fromJson(arr.getJSONObject(i))?.let { list.add(it) }
                }
                saveDockEntries(list)
            }
            root.optJSONArray("drawerTabs")?.let { arr ->
                val list = mutableListOf<DrawerTab>()
                for (i in 0 until arr.length()) {
                    DrawerTab.fromJson(arr.getJSONObject(i))?.let { list.add(it) }
                }
                saveDrawerTabs(list)
            }
            true
        }.getOrDefault(false)
    }

    fun resetLayoutToDefault() {
        prefs.edit()
            .remove(KEY_DESKTOP_ITEMS)
            .remove(KEY_DOCK_ENTRIES)
            .putBoolean(KEY_LAYOUT_INITIALIZED, false)
            .apply()
    }

    companion object {
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_DESKTOP_ITEMS = "desktop_items_json"
        private const val KEY_DOCK_ENTRIES = "dock_entries_json"
        private const val KEY_DRAWER_TABS = "drawer_tabs_json"
        private const val KEY_LAUNCH_COUNTS = "launch_counts_json"
        private const val KEY_LAYOUT_INITIALIZED = "layout_initialized"
        private const val KEY_QUICK_NOTE = "shelf_quick_note"
    }
}
