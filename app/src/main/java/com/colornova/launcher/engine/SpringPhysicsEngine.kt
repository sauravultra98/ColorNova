package com.colornova.launcher.engine

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Build
import android.os.Looper
import android.os.UserHandle
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.colornova.launcher.model.LauncherSettings

object SpringPhysicsEngine {

    private val ACTIVE_SPRINGS = HashMap<Int, SpringAnimation>()

    fun springTo(
        view: View,
        property: DynamicAnimation.ViewProperty,
        targetValue: Float,
        stiffness: Float = 420f,
        dampingRatio: Float = 0.86f,
        startVelocity: Float = 0f,
        useHardwareLayer: Boolean = true,
        onEnd: (() -> Unit)? = null
    ): SpringAnimation? {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            view.post { springTo(view, property, targetValue, stiffness, dampingRatio, startVelocity, useHardwareLayer, onEnd) }
            return null
        }
        val key = view.hashCode() * 31 + property.hashCode()
        ACTIVE_SPRINGS[key]?.cancel()

        val prevLayer = view.layerType
        if (useHardwareLayer && prevLayer == View.LAYER_TYPE_NONE) {
            view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        }

        val anim = SpringAnimation(view, property, targetValue).apply {
            spring = SpringForce(targetValue).apply {
                this.stiffness = stiffness.coerceIn(80f, 1500f)
                this.dampingRatio = dampingRatio.coerceIn(0.45f, 1.0f)
            }
            if (startVelocity != 0f) {
                setStartVelocity(startVelocity)
            }
            addEndListener { _, canceled, _, _ ->
                ACTIVE_SPRINGS.remove(key)
                if (useHardwareLayer && !canceled && view.layerType == View.LAYER_TYPE_HARDWARE) {
                    view.setLayerType(View.LAYER_TYPE_NONE, null)
                }
                if (!canceled) onEnd?.invoke()
            }
        }
        ACTIVE_SPRINGS[key] = anim
        anim.start()
        return anim
    }

    fun pressDownFeedback(view: View, pressed: Boolean, settings: LauncherSettings) {
        val target = if (pressed) 0.91f else 1.0f
        if (!settings.enableParallelSpringAnimations) {
            view.scaleX = target
            view.scaleY = target
            return
        }
        springTo(view, DynamicAnimation.SCALE_X, target, stiffness = 820f, dampingRatio = 0.78f, useHardwareLayer = false)
        springTo(view, DynamicAnimation.SCALE_Y, target, stiffness = 820f, dampingRatio = 0.78f, useHardwareLayer = false)
    }

    fun launchWithColorOSAnimation(
        context: Context,
        sourceView: View?,
        componentName: android.content.ComponentName?,
        userHandle: UserHandle?,
        fallbackIntent: Intent?,
        desktopRoot: View?,
        settings: LauncherSettings
    ): Boolean {
        // Compute system reveal/scale-up bundle directly from tapped icon bounds
        val options = if (sourceView != null && sourceView.width > 0 && sourceView.height > 0) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                ActivityOptions.makeClipRevealAnimation(
                    sourceView,
                    0,
                    0,
                    sourceView.width,
                    sourceView.height
                )
            } else {
                ActivityOptions.makeScaleUpAnimation(
                    sourceView,
                    0,
                    0,
                    sourceView.width,
                    sourceView.height
                )
            }
        } else {
            ActivityOptions.makeBasic()
        }

        // Smooth hardware-layered desktop depth-recede (no alpha fighting with system window transition)
        if (desktopRoot != null && settings.enableParallelSpringAnimations) {
            desktopRoot.animate().cancel()
            desktopRoot.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            springTo(
                desktopRoot,
                DynamicAnimation.SCALE_X,
                0.95f,
                stiffness = 340f,
                dampingRatio = 0.90f,
                useHardwareLayer = false
            )
            springTo(
                desktopRoot,
                DynamicAnimation.SCALE_Y,
                0.95f,
                stiffness = 340f,
                dampingRatio = 0.90f,
                useHardwareLayer = false
            )
        }

        return runCatching {
            if (componentName != null && userHandle != null) {
                val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
                val bounds = if (sourceView != null) {
                    val loc = IntArray(2)
                    sourceView.getLocationOnScreen(loc)
                    Rect(loc[0], loc[1], loc[0] + sourceView.width, loc[1] + sourceView.height)
                } else null
                launcherApps.startMainActivity(componentName, userHandle, bounds, options.toBundle())
                true
            } else if (fallbackIntent != null) {
                fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(fallbackIntent, options.toBundle())
                true
            } else {
                false
            }
        }.getOrElse { err ->
            CrashLogManager.logError("Launch", "ClipReveal launch failed, using fallback", err)
            runCatching {
                if (componentName != null) {
                    val intent = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_LAUNCHER)
                        component = componentName
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    }
                    context.startActivity(intent)
                    true
                } else if (fallbackIntent != null) {
                    fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(fallbackIntent)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }
    }

    fun restoreDesktopFromAppReturn(desktopRoot: View, settings: LauncherSettings) {
        desktopRoot.alpha = 1f
        if (!settings.enableParallelSpringAnimations) {
            desktopRoot.scaleX = 1f
            desktopRoot.scaleY = 1f
            desktopRoot.setLayerType(View.LAYER_TYPE_NONE, null)
            return
        }
        if (desktopRoot.scaleX < 0.995f) {
            desktopRoot.postOnAnimation {
                springTo(
                    desktopRoot,
                    DynamicAnimation.SCALE_X,
                    1.0f,
                    stiffness = 360f,
                    dampingRatio = 0.88f,
                    useHardwareLayer = true
                )
                springTo(
                    desktopRoot,
                    DynamicAnimation.SCALE_Y,
                    1.0f,
                    stiffness = 360f,
                    dampingRatio = 0.88f,
                    useHardwareLayer = true
                )
            }
        } else if (desktopRoot.layerType != View.LAYER_TYPE_NONE) {
            desktopRoot.setLayerType(View.LAYER_TYPE_NONE, null)
        }
    }
}
