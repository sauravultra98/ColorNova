package com.colornova.launcher.engine

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.model.GestureAction
import com.colornova.launcher.model.RecentsMode
import com.colornova.launcher.service.LauncherAccessibilityService
import com.colornova.launcher.service.LauncherDeviceAdminReceiver
import com.colornova.launcher.ui.settings.LauncherSettingsActivity

object GestureActionExecutor {

    interface HostCallbacks {
        fun openAppDrawer()
        fun openUniversalSearch()
        fun openIconPullDown()
        fun openSmartShelf()
        fun openRecentsOverview()
        fun enterEditHomeMode()
        fun toggleDockVisibility()
        fun launchAppByKey(componentKey: String)
    }

    fun execute(
        context: Context,
        action: GestureAction,
        appKey: String?,
        callbacks: HostCallbacks
    ) {
        when (action) {
            GestureAction.NONE -> Unit
            GestureAction.OPEN_DRAWER -> callbacks.openAppDrawer()
            GestureAction.UNIVERSAL_SEARCH -> callbacks.openUniversalSearch()
            GestureAction.ICON_PULL_DOWN -> callbacks.openIconPullDown()
            GestureAction.SMART_SHELF -> callbacks.openSmartShelf()
            GestureAction.EDIT_HOME -> callbacks.enterEditHomeMode()
            GestureAction.TOGGLE_DOCK -> callbacks.toggleDockVisibility()
            GestureAction.OPEN_SETTINGS -> {
                context.startActivity(Intent(context, LauncherSettingsActivity::class.java))
            }
            GestureAction.LAUNCH_APP -> {
                if (!appKey.isNullOrBlank()) {
                    callbacks.launchAppByKey(appKey)
                }
            }
            GestureAction.EXPAND_NOTIFICATIONS -> {
                val acc = LauncherAccessibilityService.instance
                if (acc != null && acc.expandNotifications()) return
                if (!expandStatusBarReflective(context, "expandNotificationsPanel")) {
                    promptAccessibility(context)
                }
            }
            GestureAction.QUICK_SETTINGS -> {
                val acc = LauncherAccessibilityService.instance
                if (acc != null && acc.expandQuickSettings()) return
                if (!expandStatusBarReflective(context, "expandSettingsPanel")) {
                    promptAccessibility(context)
                }
            }
            GestureAction.RECENTS -> {
                val mode = ColorNovaApp.instance.prefsStore.settings.recentsMode
                if (mode == RecentsMode.COLORNOVA_RAM_OVERVIEW) {
                    callbacks.openRecentsOverview()
                } else {
                    val acc = LauncherAccessibilityService.instance
                    if (acc == null || !acc.openRecents()) {
                        promptAccessibility(context)
                    }
                }
            }
            GestureAction.LOCK_SCREEN -> {
                val acc = LauncherAccessibilityService.instance
                if (acc != null && acc.lockScreen()) return
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                val admin = ComponentName(context, LauncherDeviceAdminReceiver::class.java)
                if (dpm.isAdminActive(admin)) {
                    dpm.lockNow()
                } else {
                    promptAccessibility(context)
                }
            }
        }
    }

    @SuppressLint("WrongConstant")
    private fun expandStatusBarReflective(context: Context, methodName: String): Boolean {
        return runCatching {
            val sbService = context.getSystemService("statusbar") ?: return false
            val clazz = Class.forName("android.app.StatusBarManager")
            val method = clazz.getMethod(methodName)
            method.invoke(sbService)
            true
        }.getOrDefault(false)
    }

    private fun promptAccessibility(context: Context) {
        Toast.makeText(
            context,
            "Enable 'ColorNova Gesture Actions' in Accessibility for Lock/Shade/Recents",
            Toast.LENGTH_LONG
        ).show()
        runCatching {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
