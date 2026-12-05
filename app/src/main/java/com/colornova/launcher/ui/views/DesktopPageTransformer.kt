package com.colornova.launcher.ui.views

import android.view.View
import androidx.viewpager2.widget.ViewPager2
import com.colornova.launcher.model.PageTransition
import kotlin.math.abs

class DesktopPageTransformer(
    var transitionProvider: () -> PageTransition
) : ViewPager2.PageTransformer {

    override fun transformPage(page: View, position: Float) {
        page.cameraDistance = page.width * 18f
        page.translationX = 0f
        page.translationY = 0f
        page.rotationY = 0f
        page.rotation = 0f
        page.scaleX = 1f
        page.scaleY = 1f
        page.alpha = 1f
        page.pivotX = page.width * 0.5f
        page.pivotY = page.height * 0.5f

        val absPos = abs(position)
        when (transitionProvider()) {
            PageTransition.SIMPLE -> Unit
            PageTransition.COLOROS_SPRING -> {
                val scale = 1f - 0.06f * absPos.coerceIn(0f, 1f)
                page.scaleX = scale
                page.scaleY = scale
                page.alpha = 1f - 0.22f * absPos.coerceIn(0f, 1f)
            }
            PageTransition.CARD_STACK -> {
                if (position >= 0f) {
                    page.translationX = -position * page.width * 0.72f
                    val scale = 1f - 0.14f * position.coerceIn(0f, 1f)
                    page.scaleX = scale
                    page.scaleY = scale
                    page.alpha = 1f - 0.35f * position.coerceIn(0f, 1f)
                }
            }
            PageTransition.CUBE_OUT -> {
                page.pivotX = if (position < 0f) page.width.toFloat() else 0f
                page.rotationY = 45f * position
                page.alpha = 1f - 0.25f * absPos.coerceIn(0f, 1f)
            }
            PageTransition.CUBE_IN -> {
                page.pivotX = if (position < 0f) page.width.toFloat() else 0f
                page.rotationY = -45f * position
                page.alpha = 1f - 0.25f * absPos.coerceIn(0f, 1f)
            }
            PageTransition.ACCORDION -> {
                page.pivotX = if (position < 0f) page.width.toFloat() else 0f
                page.scaleX = (1f - absPos).coerceIn(0.05f, 1f)
            }
            PageTransition.WIPE -> {
                if (position > 0f) {
                    page.translationX = -position * page.width * 0.4f
                    page.alpha = (1f - position).coerceIn(0f, 1f)
                }
            }
            PageTransition.ZOOM_FADE -> {
                val scale = (1f - 0.18f * absPos).coerceIn(0.8f, 1f)
                page.scaleX = scale
                page.scaleY = scale
                page.alpha = (1f - absPos * 0.85f).coerceIn(0f, 1f)
            }
        }
    }
}
