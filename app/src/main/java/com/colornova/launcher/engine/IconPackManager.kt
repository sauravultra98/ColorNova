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
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.palette.graphics.Palette
import com.colornova.launcher.model.IconShape
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.pow

data class IconPackInfo(
    val packageName: String,
    val label: String
)

class IconPackManager(private val context: Context) {

    private val pm: PackageManager = context.packageManager
    private val iconCache = LruCache<String, Bitmap>(250)
    private val badgeColorCache = ConcurrentHashMap<String, Int>()

    private var loadedPackPackage: String? = null
    private var packResources: Resources? = null
    private var componentMap: MutableMap<String, String> = HashMap()
    private var iconBacks: MutableList<String> = mutableListOf()
    private var iconMask: String? = null
    private var iconUpon: String? = null
    private var iconScale: Float = 1.0f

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

    @Synchronized
    fun ensurePackLoaded(packPackage: String?) {
        if (packPackage == loadedPackPackage) return
        loadedPackPackage = packPackage
        componentMap.clear()
        iconBacks.clear()
        iconMask = null
        iconUpon = null
        iconScale = 1.0f
        packResources = null
        clearCache()

        if (packPackage.isNullOrBlank()) return

        runCatching {
            val res = pm.getResourcesForApplication(packPackage)
            packResources = res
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
                    if (event == XmlPullParser.START_TAG) {
                        when (parser.name) {
                            "item" -> {
                                val comp = parser.getAttributeValue(null, "component")
                                val drawable = parser.getAttributeValue(null, "drawable")
                                if (!comp.isNullOrBlank() && !drawable.isNullOrBlank()) {
                                    componentMap[comp] = drawable
                                }
                            }
                            "iconback" -> {
                                for (i in 0 until parser.attributeCount) {
                                    val v = parser.getAttributeValue(i)
                                    if (!v.isNullOrBlank()) iconBacks.add(v)
                                }
                            }
                            "iconmask" -> {
                                iconMask = parser.getAttributeValue(null, "img1")
                            }
                            "iconupon" -> {
                                iconUpon = parser.getAttributeValue(null, "img1")
                            }
                            "scale" -> {
                                parser.getAttributeValue(null, "factor")?.toFloatOrNull()?.let {
                                    iconScale = it.coerceIn(0.5f, 1.3f)
                                }
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
    }

    fun getPackDrawableNames(): List<String> {
        return componentMap.values.distinct().sorted()
    }

    fun getIconBitmap(
        componentName: ComponentName,
        shape: IconShape,
        packPackage: String?,
        customDrawableName: String? = null,
        sizePx: Int = 192
    ): Bitmap {
        ensurePackLoaded(packPackage)
        val cacheKey = "${componentName.flattenToShortString()}|$shape|${packPackage.orEmpty()}|${customDrawableName.orEmpty()}|$sizePx"
        iconCache.get(cacheKey)?.let { return it }

        val packDrawable = loadFromPack(componentName, customDrawableName)
        val bitmap = if (packDrawable != null) {
            renderShapedBitmap(packDrawable, shape, sizePx, applyMaskOnLegacy = false)
        } else {
            val sysDrawable = runCatching { pm.getActivityIcon(componentName) }
                .getOrElse { pm.defaultActivityIcon }
            renderShapedBitmap(sysDrawable, shape, sizePx, applyMaskOnLegacy = true)
        }

        iconCache.put(cacheKey, bitmap)
        return bitmap
    }

    fun getDominantBadgeColor(componentName: ComponentName, packPackage: String?): Int {
        val key = "${componentName.flattenToShortString()}|${packPackage.orEmpty()}"
        badgeColorCache[key]?.let { return it }
        val bmp = getIconBitmap(componentName, IconShape.SYSTEM, packPackage, null, 96)
        val palette = Palette.from(bmp).generate()
        val color = palette.getVibrantColor(
            palette.getDominantColor(Color.parseColor("#FF3B5C"))
        )
        badgeColorCache[key] = color
        return color
    }

    private fun loadFromPack(componentName: ComponentName, customDrawableName: String?): Drawable? {
        val pkg = loadedPackPackage ?: return null
        val res = packResources ?: return null
        val drawableName = customDrawableName?.takeIf { it.isNotBlank() }
            ?: componentMap["ComponentInfo{${componentName.packageName}/${componentName.className}}"]
            ?: componentMap["ComponentInfo{${componentName.packageName}/${componentName.shortClassName}}"]
            ?: return null

        val resId = res.getIdentifier(drawableName, "drawable", pkg)
        if (resId == 0) return null
        return runCatching { res.getDrawable(resId, null) }.getOrNull()
    }

    private fun renderShapedBitmap(
        drawable: Drawable,
        shape: IconShape,
        sizePx: Int,
        applyMaskOnLegacy: Boolean
    ): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        if (shape == IconShape.SYSTEM) {
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            return out
        }

        val path = buildShapePath(shape, sizePx.toFloat())
        val save = canvas.save()
        canvas.clipPath(path)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            val inset = (sizePx * 0.22f).toInt()
            drawable.background?.let { bg ->
                bg.setBounds(-inset, -inset, sizePx + inset, sizePx + inset)
                bg.draw(canvas)
            }
            drawable.foreground?.let { fg ->
                fg.setBounds(-inset, -inset, sizePx + inset, sizePx + inset)
                fg.draw(canvas)
            }
        } else {
            if (applyMaskOnLegacy) {
                canvas.drawColor(Color.parseColor("#F5F7FB"))
                val pad = (sizePx * 0.14f).toInt()
                drawable.setBounds(pad, pad, sizePx - pad, sizePx - pad)
            } else {
                drawable.setBounds(0, 0, sizePx, sizePx)
            }
            drawable.draw(canvas)
        }
        canvas.restoreToCount(save)

        // Subtle ColorOS Luminous top highlight rim
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.5f, sizePx * 0.012f)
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
                IconShape.CIRCLE -> {
                    path.addCircle(size / 2f, size / 2f, r, Path.Direction.CW)
                }
                IconShape.ROUNDED_SQUARE -> {
                    path.addRoundRect(RectF(left, top, right, bottom), w * 0.24f, w * 0.24f, Path.Direction.CW)
                }
                IconShape.COLOROS_PEBBLE -> {
                    // Superellipse (n=3.4) characteristic ColorOS pebble contour
                    buildSuperellipse(path, size / 2f, size / 2f, r, 3.4f)
                }
                IconShape.SQUIRCLE -> {
                    buildSuperellipse(path, size / 2f, size / 2f, r, 4.2f)
                }
                IconShape.TEARDROP -> {
                    val radii = floatArrayOf(
                        r, r,
                        r, r,
                        w * 0.14f, w * 0.14f,
                        r, r
                    )
                    path.addRoundRect(RectF(left, top, right, bottom), radii, Path.Direction.CW)
                }
                IconShape.SYSTEM -> {
                    path.addRect(RectF(0f, 0f, size, size), Path.Direction.CW)
                }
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
