package com.colornova.launcher.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

class LauncherDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
    }
}
