package com.colornova.launcher

import android.app.Application
import com.colornova.launcher.data.LauncherPrefsStore
import com.colornova.launcher.engine.AppRepository
import com.colornova.launcher.engine.IconPackManager
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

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
        installCrashLogger()
        prefsStore = LauncherPrefsStore(this)
        iconPackManager = IconPackManager(this)
        appRepository = AppRepository(this, prefsStore)
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                File(filesDir, "last_crash.txt").writeText(
                    "Thread: ${thread.name}\nTime: ${System.currentTimeMillis()}\n\n$sw"
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun readLastCrashLog(): String? {
        val file = File(filesDir, "last_crash.txt")
        return if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
    }

    fun clearLastCrashLog() {
        runCatching { File(filesDir, "last_crash.txt").delete() }
    }

    companion object {
        @Volatile
        lateinit var instance: ColorNovaApp
            private set
    }
}
