package com.colornova.launcher.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import com.colornova.launcher.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class OtaReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkName: String,
    val apkUrl: String,
    val changelog: String,
    val publishedAt: String
) {
    val isUpdateAvailable: Boolean
        get() = versionCode > BuildConfig.VERSION_CODE
}

object OtaUpdater {

    private const val UPDATE_JSON_URL =
        "https://github.com/sauravultra98/ColorNova/releases/download/latest/update.json"
    private const val RELEASES_API_URL =
        "https://api.github.com/repos/sauravultra98/ColorNova/releases/latest"

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun checkForUpdate(
        onSuccess: (OtaReleaseInfo) -> Unit,
        onError: (String) -> Unit
    ) {
        executor.execute {
            val result = runCatching {
                fetchUpdateJson() ?: fetchFromGitHubApi()
                ?: throw IllegalStateException("No OTA metadata found on GitHub Releases")
            }
            mainHandler.post {
                result.onSuccess(onSuccess)
                    .onFailure { onError(it.message ?: "Failed to check for updates") }
            }
        }
    }

    private fun fetchUpdateJson(): OtaReleaseInfo? {
        return runCatching {
            val conn = (URL(UPDATE_JSON_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(body)
            OtaReleaseInfo(
                versionCode = obj.optInt("versionCode", 0),
                versionName = obj.optString("versionName", "0.0.0"),
                apkName = obj.optString("apkName", "ColorNovaLauncher.apk"),
                apkUrl = obj.optString("apkUrl"),
                changelog = obj.optString("changelog", ""),
                publishedAt = obj.optString("publishedAt", "")
            ).takeIf { it.apkUrl.isNotBlank() }
        }.getOrNull()
    }

    private fun fetchFromGitHubApi(): OtaReleaseInfo? {
        return runCatching {
            val conn = (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            if (conn.responseCode !in 200..299) return null
            val obj = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val assets = obj.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name")
                if (name.endsWith(".apk")) {
                    val verMatch = Regex("""v(\d+\.\d+\.\d+)""").find(name)?.groupValues?.getOrNull(1)
                    return OtaReleaseInfo(
                        versionCode = if (verMatch != null && verMatch != BuildConfig.VERSION_NAME) BuildConfig.VERSION_CODE + 1 else BuildConfig.VERSION_CODE,
                        versionName = verMatch ?: obj.optString("tag_name", "latest"),
                        apkName = name,
                        apkUrl = a.optString("browser_download_url"),
                        changelog = obj.optString("body", ""),
                        publishedAt = obj.optString("published_at", "")
                    )
                }
            }
            null
        }.getOrNull()
    }

    fun downloadAndInstall(
        context: Context,
        release: OtaReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onReadyToInstall: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        executor.execute {
            val res = runCatching {
                val dir = File(context.cacheDir, "ota").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val outFile = File(dir, release.apkName.ifBlank { "ColorNova-update.apk" })

                val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                }
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("HTTP ${conn.responseCode} while downloading APK")
                }

                val total = conn.contentLengthLong
                var downloaded = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val snap = downloaded
                            mainHandler.post { onProgress(snap, total) }
                        }
                    }
                }
                outFile
            }
            mainHandler.post {
                res.onSuccess { file ->
                    onReadyToInstall(file)
                    launchApkInstaller(context, file)
                }.onFailure { err ->
                    onError(err.message ?: "Download failed")
                }
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
