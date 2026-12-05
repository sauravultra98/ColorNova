package com.colornova.launcher.ui.views

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import com.colornova.launcher.ColorNovaApp
import com.colornova.launcher.engine.BlurHelper
import com.colornova.launcher.engine.PaletteColors
import com.colornova.launcher.engine.SearchEngine
import com.colornova.launcher.engine.SearchResult
import com.colornova.launcher.engine.SpringPhysicsEngine
import com.colornova.launcher.model.AppInfo
import com.colornova.launcher.model.GestureAction

class UniversalSearchOverlay(context: Context) : FrameLayout(context) {

    private val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private val searchInput = EditText(context).apply {
        hint = "Search apps, shortcuts, 25*14, web…"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
        background = null
        isSingleLine = true
    }

    private val resultsScroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
    }

    private val resultsList = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    var onLaunchApp: ((AppInfo, View) -> Unit)? = null
    var onExecuteAction: ((GestureAction) -> Unit)? = null
    var onDismissed: (() -> Unit)? = null

    init {
        visibility = GONE
        setBackgroundColor(Color.argb(175, 8, 12, 18))
        setOnClickListener { hide() }

        val dp = resources.displayMetrics.density
        panel.setOnClickListener { /* absorb */ }
        val p = (18 * dp).toInt()
        panel.setPadding(p, (54 * dp).toInt(), p, (24 * dp).toInt())

        searchInput.setPadding((16 * dp).toInt(), (13 * dp).toInt(), (16 * dp).toInt(), (13 * dp).toInt())
        panel.addView(searchInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (14 * dp).toInt() })

        resultsScroll.addView(resultsList, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        panel.addView(resultsScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f
        ))

        addView(panel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                renderResults(s?.toString().orEmpty())
            }
        })
    }

    fun show() {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val palette = BlurHelper.resolvePalette(context, settings)
        val dp = resources.displayMetrics.density
        searchInput.background = BlurHelper.createGlassDrawable(palette.glassFill, palette.glassStroke, 20f * dp)
        searchInput.setTextColor(palette.textPrimary)
        searchInput.setHintTextColor(palette.textSecondary)
        searchInput.setText("")
        renderResults("")

        visibility = VISIBLE
        alpha = 0f
        if (settings.enableParallelSpringAnimations) {
            panel.translationY = -40f * dp
            SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 1f, 480f, 0.95f)
            SpringPhysicsEngine.springTo(panel, DynamicAnimation.TRANSLATION_Y, 0f, settings.springStiffness, settings.springDamping)
        } else {
            alpha = 1f
            panel.translationY = 0f
        }

        searchInput.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        searchInput.postDelayed({ imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT) }, 80)
    }

    fun hide() {
        if (visibility != VISIBLE) return
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
        SpringPhysicsEngine.springTo(this, DynamicAnimation.ALPHA, 0f, 520f, 0.95f) {
            visibility = GONE
            onDismissed?.invoke()
        }
    }

    private fun renderResults(query: String) {
        val settings = ColorNovaApp.instance.prefsStore.settings
        val palette = BlurHelper.resolvePalette(context, settings)
        val repo = ColorNovaApp.instance.appRepository
        val iconMgr = ColorNovaApp.instance.iconPackManager
        val dp = resources.displayMetrics.density

        resultsList.removeAllViews()
        val items = SearchEngine.search(query, repo)
        for (item in items) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = BlurHelper.createGlassDrawable(palette.glassCard, palette.glassStroke, 16f * dp)
                val pad = (12 * dp).toInt()
                setPadding(pad, pad, pad, pad)
            }
            val rowLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * dp).toInt() }

            when (item) {
                is SearchResult.MathResult -> {
                    val text = TextView(context).apply {
                        text = "= ${item.answer}   (${item.expression})"
                        setTextColor(palette.accent)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                        typeface = Typeface.DEFAULT_BOLD
                    }
                    row.addView(text)
                }
                is SearchResult.AppResult -> {
                    val iv = ImageView(context).apply {
                        setImageBitmap(
                            iconMgr.getIconBitmap(
                                item.app.componentName,
                                settings.iconShape,
                                settings.iconPackPackage,
                                settings.customIconDrawables[item.app.componentKey],
                                96
                            )
                        )
                    }
                    val sz = (36 * dp).toInt()
                    row.addView(iv, LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (12 * dp).toInt() })
                    val tv = TextView(context).apply {
                        text = item.displayLabel
                        setTextColor(palette.textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = Typeface.DEFAULT_BOLD
                    }
                    row.addView(tv)
                    row.setOnClickListener {
                        hide()
                        onLaunchApp?.invoke(item.app, iv)
                    }
                }
                is SearchResult.ShortcutResult -> {
                    val tv = TextView(context).apply {
                        text = "⚡ ${item.label}"
                        setTextColor(palette.textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    }
                    row.addView(tv)
                    row.setOnClickListener {
                        hide()
                        repo.startShortcut(item.shortcut)
                    }
                }
                is SearchResult.ActionResult -> {
                    val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                    col.addView(TextView(context).apply {
                        text = item.title
                        setTextColor(palette.accent)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    col.addView(TextView(context).apply {
                        text = item.subtitle
                        setTextColor(palette.textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    })
                    row.addView(col)
                    row.setOnClickListener {
                        hide()
                        onExecuteAction?.invoke(item.action)
                    }
                }
                is SearchResult.WebResult -> {
                    val tv = TextView(context).apply {
                        text = "Search web for \"${item.query}\""
                        setTextColor(palette.textSecondary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    }
                    row.addView(tv)
                    row.setOnClickListener {
                        hide()
                        runCatching {
                            val url = "https://www.google.com/search?q=${Uri.encode(item.query)}"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                        }
                    }
                }
            }
            resultsList.addView(row, rowLp)
        }
    }
}
