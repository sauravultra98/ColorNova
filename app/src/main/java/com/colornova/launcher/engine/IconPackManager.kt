package com.colornova.launcher.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.palette.graphics.Palette
import com.colornova.launcher.model.IconShape
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.pow

data class IconPackInfo(
    val packageName: String,
    val label: String
)

class IconPackManager(private val context: Context) {

    private val pm: PackageManager = context.packageManager
    private val iconCache = LruCache<String, Bitmap>(420)
    private val badgeColorCache = ConcurrentHashMap<String, Int>()
    private val packComponentMaps = ConcurrentHashMap<String, Map<String, String>>()
    private val packResCache = ConcurrentHashMap<String, Resources>()
    private val bgExecutor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun clearCache() {
        iconCache.evictAll()
        badgeColorCache.clear()
    }

    fun getInstalledIconPacks(): List<IconPackInfo> {
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.anddoes.launcher.THEME",
            "com.gau.go.launcherex.theme"
        )
        val found = LinkedHashMap<String, IconPackInfo>()
        for (action in actions) {
            val intent = Intent(action)
            val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (!found.containsKey(pkg)) {
                    val label = ri.loadLabel(pm)?.toString() ?: pkg
                    found[pkg] = IconPackInfo(pkg, label)
                }
            }
        }
        return found.values.sortedBy { it.label.lowercase() }
    }

    private fun getPackResources(packPackage: String): Resources? {
        packResCache[packPackage]?.let { return it }
        return runCatching { pm.getResourcesForApplication(packPackage) }
            .onSuccess { packResCache[packPackage] = it }
            .getOrNull()
    }

    private fun getComponentMap(packPackage: String): Map<String, String> {
        packComponentMaps[packPackage]?.let { return it }
        val res = getPackResources(packPackage) ?: return emptyMap()
        val map = HashMap<String, String>()
        runCatching {
            val xmlResId = res.getIdentifier("appfilter", "xml", packPackage)
            val parser: XmlPullParser? = when {
                xmlResId != 0 -> res.getXml(xmlResId)
                else -> {
                    val stream = runCatching { res.assets.open("appfilter.xml") }.getOrNull()
                    if (stream != null) {
                        XmlPullParserFactory.newInstance().newPullParser().apply {
                            setInput(InputStreamReader(stream))
                        }
                    } else null
                }
            }
            if (parser != null) {
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "item") {
                        val comp = parser.getAttributeValue(null, "component")
                        val drawable = parser.getAttributeValue(null, "drawable")
                        if (!comp.isNullOrBlank() && !drawable.isNullOrBlank()) {
                            map[comp] = drawable
                        }
                    }
                    event = parser.next()
                }
            }
        }
        packComponentMaps[packPackage] = map
        return map
    }

    fun getPackDrawableNames(packPackage: String): List<String> {
        return getComponentMap(packPackage).values.distinct().sorted()
    }

    fun getIconBitmap(
        componentName: ComponentName,
        shape: IconShape,
        packPackage: String?,
        customDrawableName: String? = null,
        sizePx: Int = 192
    ): Bitmap {
        val safeSize = sizePx.coerceIn(32, 512)
        val cacheKey = "${componentName.flattenToShortString()}|$shape|${packPackage.orEmpty()}|${customDrawableName.orEmpty()}|$safeSize"
        iconCache.get(cacheKey)?.let { return it }

        val packDrawable = if (!packPackage.isNullOrBlank()) {
            loadFromPack(packPackage, componentName, customDrawableName)
        } else null

        val bitmap = if (packDrawable != null) {
            renderShapedBitmap(packDrawable, shape, safeSize, applyMaskOnLegacy = false)
        } else {
            val sysDrawable = runCatching { pm.getActivityIcon(componentName) }
                .getOrElse { pm.defaultActivityIcon }
            renderShapedBitmap(sysDrawable, shape, safeSize, applyMaskOnLegacy = true)
        }

        iconCache.put(cacheKey, bitmap)
        return bitmap
    }

    fun getCustomDrawableBitmap(
        packPackage: String,
        drawableName: String,
        shape: IconShape,
        sizePx: Int = 192
    ): Bitmap? {
        val safeSize = sizePx.coerceIn(32, 512)
        val cacheKey = "custom|$packPackage|$drawableName|$shape|$safeSize"
        iconCache.get(cacheKey)?.let { return it }
        val res = getPackResources(packPackage) ?: return null
        val resId = res.getIdentifier(drawableName, "drawable", packPackage)
        if (resId == 0) return null
        val drawable = runCatching { res.getDrawable(resId, null) }.getOrNull() ?: return null
        val bmp = renderShapedBitmap(drawable, shape, safeSize, applyMaskOnLegacy = false)
        iconCache.put(cacheKey, bmp)
        return bmp
    }

    /**
     * Non-blocking dominant color lookup so AppIconView.bind() never stalls the UI thread.
     */
    fun getCachedOrComputeBadgeColor(
        componentName: ComponentName,
        packPackage: String?,
        onComputed: (Int) -> Unit
    ): Int {
        val key = "${componentName.flattenToShortString()}|${packPackage.orEmpty()}"
        badgeColorCache[key]?.let { return it }
        val fallback = Color.parseColor("#FF3B5C")
        bgExecutor.execute {
            val color = runCatching {
                val bmp = getIconBitmap(componentName, IconShape.SYSTEM, packPackage, null, 72)
                val palette = Palette.from(bmp).generate()
                palette.getVibrantColor(palette.getDominantColor(fallback))
            }.getOrDefault(fallback)
            badgeColorCache[key] = color
            mainHandler.post { onComputed(color) }
        }
        return fallback
    }

    private fun loadFromPack(
        packPackage: String,
        componentName: ComponentName,
        customDrawableName: String?
    ): Drawable? {
        val res = getPackResources(packPackage) ?: return null
        val map = getComponentMap(packPackage)
        val drawableName = customDrawableName?.takeIf { it.isNotBlank() }
            ?: map["ComponentInfo{${componentName.packageName}/${componentName.className}}"]
            ?: map["ComponentInfo{${componentName.packageName}/${componentName.shortClassName}}"]
            ?: return null

        val resId = res.getIdentifier(drawableName, "drawable", packPackage)
        if (resId == 0) return null
        return runCatching { res.getDrawable(resId, null) }.getOrNull()
    }

    private fun renderShapedBitmap(
        drawable: Drawable,
        shape: IconShape,
        sizePx: Int,
        applyMaskOnLegacy: Boolean
    ): Bitmap {
        val safeSize = sizePx.coerceIn(32, 512)
        val out = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val safeDrawable = drawable.constantState?.newDrawable()?.mutate() ?: drawable

        if (shape == IconShape.SYSTEM) {
            runCatching {
                safeDrawable.setBounds(0, 0, safeSize, safeSize)
                safeDrawable.draw(canvas)
            }.onFailure { CrashLogManager.logError("IconPack", "System icon draw failed", it) }
            return out
        }

        val path = buildShapePath(shape, safeSize.toFloat())
        val save = canvas.save()
        canvas.clipPath(path)

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && safeDrawable is AdaptiveIconDrawable) {
                val inset = (safeSize * 0.22f).toInt()
                safeDrawable.background?.let { bg ->
                    bg.setBounds(-inset, -inset, safeSize + inset, safeSize + inset)
                    bg.draw(canvas)
                }
                safeDrawable.foreground?.let { fg ->
                    fg.setBounds(-inset, -inset, safeSize + inset, safeSize + inset)
                    fg.draw(canvas)
                }
            } else {
                if (applyMaskOnLegacy) {
                    canvas.drawColor(Color.parseColor("#F5F7FB"))
                    val pad = (safeSize * 0.14f).toInt()
                    safeDrawable.setBounds(pad, pad, safeSize - pad, safeSize - pad)
                } else {
                    safeDrawable.setBounds(0, 0, safeSize, safeSize)
                }
                safeDrawable.draw(canvas)
            }
        }.onFailure {
            CrashLogManager.logError("IconPack", "Shaped icon draw failed", it)
        }
        canvas.restoreToCount(save)

        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.5f, safeSize * 0.012f)
            color = Color.argb(40, 255, 255, 255)
        }
        canvas.drawPath(path, rimPaint)
        return out
    }

    companion object {
        fun buildShapePath(shape: IconShape, size: Float): Path {
            val path = Path()
            val pad = size * 0.04f
            val left = pad
            val top = pad
            val right = size - pad
            val bottom = size - pad
            val w = right - left
            val r = w / 2f

            when (shape) {
                IconShape.CIRCLE -> path.addCircle(size / 2f, size / 2f, r, Path.Direction.CW)
                IconShape.ROUNDED_SQUARE -> path.addRoundRect(RectF(left, top, right, bottom), w * 0.24f, w * 0.24f, Path.Direction.CW)
                IconShape.COLOROS_PEBBLE -> buildSuperellipse(path, size / 2f, size / 2f, r, 3.4f)
                IconShape.SQUIRCLE -> buildSuperellipse(path, size / 2f, size / 2f, r, 4.2f)
                IconShape.TEARDROP -> {
                    val radii = floatArrayOf(r, r, r, r, w * 0.14f, w * 0.14f, r, r)
                    path.addRoundRect(RectF(left, top, right, bottom), radii, Path.Direction.CW)
                }
                IconShape.SYSTEM -> path.addRect(RectF(0f, 0f, size, size), Path.Direction.CW)
            }
            return path
        }

        private fun buildSuperellipse(path: Path, cx: Float, cy: Float, radius: Float, exponent: Float) {
            val steps = 72
            val invExp = 2.0 / exponent
            for (i in 0 until steps) {
                val theta = (2.0 * Math.PI * i) / steps
                val cosT = kotlin.math.cos(theta)
                val sinT = kotlin.math.sin(theta)
                val x = cx + radius * kotlin.math.sign(cosT).toFloat() * abs(cosT).pow(invExp).toFloat()
                val y = cy + radius * kotlin.math.sign(sinT).toFloat() * abs(sinT).pow(invExp).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
    }
}
