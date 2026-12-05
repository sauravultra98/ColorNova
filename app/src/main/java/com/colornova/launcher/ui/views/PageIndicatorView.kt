package com.colornova.launcher.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.colornova.launcher.model.PageIndicatorStyle

class PageIndicatorView(context: Context) : View(context) {

    private var pageCount = 1
    private var currentPage = 0
    private var pageOffset = 0f
    private var style = PageIndicatorStyle.COLOROS_PILL
    private var accentColor = Color.parseColor("#0091FF")

    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val inactivePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun configure(count: Int, style: PageIndicatorStyle, accent: Int) {
        this.pageCount = count.coerceAtLeast(1)
        this.style = style
        this.accentColor = accent
        visibility = if (style == PageIndicatorStyle.NONE || count <= 1) GONE else VISIBLE
        invalidate()
    }

    fun setPosition(position: Int, offset: Float) {
        this.currentPage = position
        this.pageOffset = offset
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (style == PageIndicatorStyle.NONE || pageCount <= 1) return

        val dp = resources.displayMetrics.density
        val cy = height / 2f

        when (style) {
            PageIndicatorStyle.NOVA_LINE -> {
                val totalW = width * 0.72f
                val startX = (width - totalW) / 2f
                val segW = totalW / pageCount
                val h = 3f * dp
                inactivePaint.color = Color.argb(70, 255, 255, 255)
                rect.set(startX, cy - h / 2f, startX + totalW, cy + h / 2f)
                canvas.drawRoundRect(rect, h / 2f, h / 2f, inactivePaint)

                activePaint.color = accentColor
                val curX = startX + (currentPage + pageOffset) * segW
                rect.set(curX, cy - h / 2f, curX + segW, cy + h / 2f)
                canvas.drawRoundRect(rect, h / 2f, h / 2f, activePaint)
            }
            PageIndicatorStyle.DOTS -> {
                val r = 3.5f * dp
                val gap = 12f * dp
                val totalW = (pageCount - 1) * gap
                val startX = width / 2f - totalW / 2f
                for (i in 0 until pageCount) {
                    val x = startX + i * gap
                    val active = i == currentPage
                    activePaint.color = if (active) Color.WHITE else Color.argb(95, 255, 255, 255)
                    canvas.drawCircle(x, cy, if (active) r * 1.25f else r, activePaint)
                }
            }
            PageIndicatorStyle.COLOROS_PILL -> {
                val dotR = 3.2f * dp
                val pillW = 16f * dp
                val gap = 10f * dp
                val totalW = (pageCount - 1) * (dotR * 2 + gap) + pillW
                var x = width / 2f - totalW / 2f
                for (i in 0 until pageCount) {
                    val isSelected = i == currentPage
                    if (isSelected) {
                        activePaint.color = Color.WHITE
                        rect.set(x, cy - dotR, x + pillW, cy + dotR)
                        canvas.drawRoundRect(rect, dotR, dotR, activePaint)
                        x += pillW + gap
                    } else {
                        inactivePaint.color = Color.argb(110, 255, 255, 255)
                        canvas.drawCircle(x + dotR, cy, dotR, inactivePaint)
                        x += dotR * 2 + gap
                    }
                }
            }
            PageIndicatorStyle.NONE -> Unit
        }
    }
}
