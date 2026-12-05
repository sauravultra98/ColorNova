package com.colornova.launcher.ui.views

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SpringPhysicsEngine

data class PopupMenuItem(
    val label: String,
    val iconGlyph: String = "•",
    val iconDrawable: Drawable? = null,
    val isDestructive: Boolean = false,
    val isAccent: Boolean = false,
    val hasChevron: Boolean = false,
    val isDividerBefore: Boolean = false,
    val onClick: () -> Unit
)

/**
 * ColorOS 17-style floating rounded frosted context menu popup
 * styled dynamically from the active launcher theme and palette.
 */
class ContextPopupOverlay(context: Context) : FrameLayout(context) {

    private val contentWrapper = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private val popupCard = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val scrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
    }

    private val itemsColumn = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val highlightedIconView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    private val titleBadge = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
    }

    var onDismissed: (() -> Unit)? = null

    init {
        visibility = GONE
        setBackgroundColor(Color.argb(95, 0, 0, 0))
        setOnClickListener { hide() }

        val dp = resources.displayMetrics.density
        popupCard.setOnClickListener { /* absorb */ }
        scrollView.addView(itemsColumn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        popupCard.addView(scrollView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        contentWrapper.addView(popupCard, LinearLayout.LayoutParams(
            (256 * dp).toInt(),
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = (14 * dp).toInt()
        })

        val iconSz = (60 * dp).toInt()
        contentWrapper.addView(highlightedIconView, LinearLayout.LayoutParams(iconSz, iconSz).apply {
            bottomMargin = (6 * dp).toInt()
        })
        contentWrapper.addView(titleBadge, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        addView(contentWrapper, LayoutParams(
            LayoutParams.WRAP_CONTENT,
            LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
    }

    fun show(
        title: String,
        iconBitmap: Bitmap?,
        items: List<PopupMenuItem>,
        palette: PaletteColors
    ) {
        val dp = resources.displayMetrics.density
        val settings = ColorNovaApp.instance.prefsStore.settings

        popupCard.background = BlurHelper.createLiquidGlassCard(
            palette.glassFill,
            palette.glassFillBottom,
            palette.glassStroke,
            26f * dp
        )
        val padV = (8 * dp).toInt()
        popupCard.setPadding(0, padV, 0, padV)

        val maxH = (resources.displayMetrics.heightPixels * 0.50f).toInt()
        scrollView.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        itemsColumn.removeAllViews()

        for (item in items) {
            if (item.isDividerBefore && itemsColumn.childCount > 0) {
                itemsColumn.addView(View(context).apply {
                    setBackgroundColor(palette.dividerColor)
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1
                ).apply {
                    val m = (16 * dp).toInt()
                    setMargins(m, (4 * dp).toInt(), m, (4 * dp).toInt())
                })
            }

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((18 * dp).toInt(), (12 * dp).toInt(), (18 * dp).toInt(), (12 * dp).toInt())
                setOnClickListener {
                    hide()
                    item.onClick()
                }
            }

            val color = when {
                item.isDestructive -> Color.parseColor("#FF5A5F")
                item.isAccent -> palette.accent
                else -> palette.textPrimary
            }

            val iconBoxSz = (24 * dp).toInt()
            if (item.iconDrawable != null) {
                val iv = ImageView(context).apply {
                    setImageDrawable(item.iconDrawable)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                row.addView(iv, LinearLayout.LayoutParams(iconBoxSz, iconBoxSz).apply {
                    marginEnd = (14 * dp).toInt()
                })
            } else {
                val glyph = TextView(context).apply {
                    text = item.iconGlyph
                    setTextColor(color)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    gravity = Gravity.CENTER
                }
                row.addView(glyph, LinearLayout.LayoutParams(iconBoxSz, iconBoxSz).apply {
                    marginEnd = (14 * dp).toInt()
                })
            }

            val labelTv = TextView(context).apply {
                text = item.label
                setTextColor(color)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                maxLines = 1
            }
            row.addView(labelTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            if (item.hasChevron) {
                row.addView(TextView(context).apply {
                    text = "⌄"
                    setTextColor(palette.textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                })
            }

            itemsColumn.addView(row)
        }

        // Constrain height if many shortcuts
        itemsColumn.measure(
            MeasureSpec.makeMeasureSpec((256 * dp).toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        if (itemsColumn.measuredHeight > maxH) {
            scrollView.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                maxH
            )
        }

        if (iconBitmap != null) {
            highlightedIconView.visibility = VISIBLE
            highlightedIconView.setImageBitmap(iconBitmap)
        } else {
            highlightedIconView.visibility = GONE
        }

        titleBadge.text = title
        titleBadge.setTextColor(Color.WHITE)
        titleBadge.setShadowLayer(6f, 0f, 2f, Color.argb(180, 0, 0, 0))

        visibility = VISIBLE
        alpha = 0f
        popupCard.scaleX = 0.86f
        popupCard.scaleY = 0.86f
        if (settings.enableParallelSpringAnimations) {
            SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 1f, 520f, 0.95f)
            SpringPhysicsEngine.springTo(popupCard, DynamicAnimation.SCALE_X, 1f, settings.springStiffness, 0.84f)
            SpringPhysicsEngine.springTo(popupCard, DynamicAnimation.SCALE_Y, 1f, settings.springStiffness, 0.84f)
        } else {
            alpha = 1f
            popupCard.scaleX = 1f
            popupCard.scaleY = 1f
        }
    }

    fun hide() {
        if (visibility != VISIBLE) return
        val settings = ColorNovaApp.instance.prefsStore.settings
        if (settings.enableParallelSpringAnimations) {
            SpringPhysicsEngine.springTo(popupCard, DynamicAnimation.SCALE_X, 0.88f, 560f, 0.95f)
            SpringPhysicsEngine.springTo(popupCard, DynamicAnimation.SCALE_Y, 0.88f, 560f, 0.95f)
            SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 0f, 560f, 0.95f) {
                visibility = GONE
                onDismissed?.invoke()
            }
        } else {
            visibility = GONE
            onDismissed?.invoke()
        }
    }

    companion object {
        fun loadShortcutIcon(context: Context, shortcut: ShortcutInfo): Drawable? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return null
            return runCatching {
                val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
                la.getShortcutIconDrawable(shortcut, context.resources.displayMetrics.densityDpi)
            }.getOrNull()
        }
    }
}
