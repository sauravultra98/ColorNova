package com.colornova.launcher

import android.app.Application
import com.colornova.launcher.data.LauncherPrefsStore
import com.colornova.launcher.engine.AppRepository
import com.colornova.launcher.engine.CrashLogManager
import com.colornova.launcher.engine.IconPackManager

class ColorNovaApp : Application() {

    lateinit var prefsStore: LauncherPrefsStore
        private set
    lateinit var appRepository: AppRepository
        private set
    lateinit var iconPackManager: IconPackManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        CrashLogManager.init(this)
        prefsStore = LauncherPrefsStore(this)
        iconPackManager = IconPackManager(this)
        appRepository = AppRepository(this, prefsStore)
    }

    companion object {
        @Volatile
        lateinit var instance: ColorNovaApp
            private set
    }
}
