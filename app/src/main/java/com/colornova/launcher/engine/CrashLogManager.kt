package com.colornova.launcher.engine

import android.content.Context
import android.os.Build
import com.colornova.launcher.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashLogManager {

    private const val PREF_STORE_LOGS = "store_crash_logs_enabled"
    private const val MAX_FILE_BYTES = 120_000L

    private lateinit var appContext: Context
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    @Volatile
    var storeLogsEnabled: Boolean = true
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences("colornova_diag_prefs", Context.MODE_PRIVATE)
        storeLogsEnabled = prefs.getBoolean(PREF_STORE_LOGS, true)
        installUncaughtHandler()
        logEvent("App", "Process started (v${BuildConfig.VERSION_NAME} code ${BuildConfig.VERSION_CODE}, ${Build.MODEL}, Android ${Build.VERSION.RELEASE} / ${Build.DISPLAY})")
    }

    fun setStoreLogsEnabled(enabled: Boolean) {
        storeLogsEnabled = enabled
        if (::appContext.isInitialized) {
            appContext.getSharedPreferences("colornova_diag_prefs", Context.MODE_PRIVATE)
                .edit()
                .putBoolean(PREF_STORE_LOGS, enabled)
                .apply()
        }
    }

    private fun logsDir(): File = File(appContext.filesDir, "logs").apply { mkdirs() }
    private fun crashFile(): File = File(logsDir(), "crash_history.log")
    private fun eventsFile(): File = File(logsDir(), "runtime_events.log")

    private fun installUncaughtHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (storeLogsEnabled) {
                runCatching {
                    val sw = StringWriter()
                    throwable.printStackTrace(PrintWriter(sw))
                    val entry = buildString {
                        append("========================================\n")
                        append("CRASH @ ${now()}\n")
                        append("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n")
                        append("Device: ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n")
                        append("Build: ${Build.DISPLAY}\n")
                        append("Thread: ${thread.name}\n\n")
                        append(sw.toString())
                        append("\n")
                    }
                    appendBounded(crashFile(), entry)
                }
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun logEvent(tag: String, message: String) {
        if (!::appContext.isInitialized || !storeLogsEnabled) return
        runCatching {
            appendBounded(eventsFile(), "${now()} [$tag] $message\n")
        }
    }

    fun logError(tag: String, message: String, throwable: Throwable? = null) {
        if (!::appContext.isInitialized || !storeLogsEnabled) return
        runCatching {
            val stack = if (throwable != null) {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                "\n$sw"
            } else ""
            appendBounded(eventsFile(), "${now()} [ERROR/$tag] $message$stack\n")
        }
    }

    fun hasCrashLogs(): Boolean {
        if (!::appContext.isInitialized) return false
        val f = crashFile()
        return f.exists() && f.length() > 0L
    }

    fun readFullLogReport(): String {
        if (!::appContext.isInitialized) return "Log manager not initialized."
        val crashes = runCatching { crashFile().takeIf { it.exists() }?.readText() }.getOrNull().orEmpty()
        val events = runCatching { eventsFile().takeIf { it.exists() }?.readText() }.getOrNull().orEmpty()
        return buildString {
            append("ColorNova Launcher Diagnostic Report\n")
            append("App: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})\n")
            append("Device: ${Build.MANUFACTURER} ${Build.MODEL}\n")
            append("OS: Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n")
            append("ROM Build: ${Build.DISPLAY}\n")
            append("Generated: ${now()}\n\n")
            append("--- CRASH HISTORY ---\n")
            append(crashes.ifBlank { "(No uncaught crashes recorded)\n" })
            append("\n--- RUNTIME EVENTS ---\n")
            append(events.ifBlank { "(No runtime events recorded)\n" })
        }
    }

    fun clearAllLogs() {
        if (!::appContext.isInitialized) return
        runCatching { crashFile().delete() }
        runCatching { eventsFile().delete() }
    }

    private fun appendBounded(file: File, text: String) {
        synchronized(this) {
            if (file.exists() && file.length() > MAX_FILE_BYTES) {
                val existing = runCatching { file.readText() }.getOrDefault("")
                val trimmed = existing.takeLast((MAX_FILE_BYTES / 2).toInt())
                file.writeText("--- truncated older logs ---\n$trimmed")
            }
            file.appendText(text)
        }
    }

    private fun now(): String = synchronized(dateFmt) { dateFmt.format(Date()) }
}
