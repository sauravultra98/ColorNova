package com.colornova.launcher.engine

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Build
import android.os.UserHandle
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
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
        dampingRatio: Float = 0.82f,
        startVelocity: Float = 0f,
        onEnd: (() -> Unit)? = null
    ): SpringAnimation {
        val key = view.hashCode() * 31 + property.hashCode()
        ACTIVE_SPRINGS[key]?.cancel()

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
                if (!canceled) onEnd?.invoke()
            }
        }
        ACTIVE_SPRINGS[key] = anim
        anim.start()
        return anim
    }

    fun springFloat(
        keyId: Int,
        startValue: Float,
        targetValue: Float,
        stiffness: Float = 380f,
        dampingRatio: Float = 0.85f,
        onUpdate: (Float) -> Unit,
        onEnd: (() -> Unit)? = null
    ): SpringAnimation {
        ACTIVE_SPRINGS[keyId]?.cancel()
        var current = startValue
        val prop = object : FloatPropertyCompat<Any>("float_prop_$keyId") {
            override fun getValue(obj: Any?): Float = current
            override fun setValue(obj: Any?, value: Float) {
                current = value
                onUpdate(value)
            }
        }
        val anim = SpringAnimation(Any(), prop, targetValue).apply {
            spring = SpringForce(targetValue).apply {
                this.stiffness = stiffness.coerceIn(80f, 1500f)
                this.dampingRatio = dampingRatio.coerceIn(0.45f, 1.0f)
            }
            addEndListener { _, canceled, _, _ ->
                ACTIVE_SPRINGS.remove(keyId)
                if (!canceled) onEnd?.invoke()
            }
        }
        ACTIVE_SPRINGS[keyId] = anim
        anim.start()
        return anim
    }

    fun pressDownFeedback(view: View, pressed: Boolean, settings: LauncherSettings) {
        val target = if (pressed) 0.90f else 1.0f
        if (!settings.enableParallelSpringAnimations) {
            view.scaleX = target
            view.scaleY = target
            return
        }
        springTo(view, DynamicAnimation.SCALE_X, target, stiffness = 750f, dampingRatio = 0.72f)
        springTo(view, DynamicAnimation.SCALE_Y, target, stiffness = 750f, dampingRatio = 0.72f)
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
        val options = if (sourceView != null && sourceView.width > 0 && sourceView.height > 0) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                ActivityOptions.makeClipRevealAnimation(
                    sourceView,
                    sourceView.width / 4,
                    sourceView.height / 4,
                    sourceView.width / 2,
                    sourceView.height / 2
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

        // Parallel ColorOS desktop depth-recede animation
        if (desktopRoot != null && settings.enableParallelSpringAnimations) {
            springTo(
                desktopRoot,
                DynamicAnimation.SCALE_X,
                0.93f,
                stiffness = settings.springStiffness,
                dampingRatio = 0.9f
            )
            springTo(
                desktopRoot,
                DynamicAnimation.SCALE_Y,
                0.93f,
                stiffness = settings.springStiffness,
                dampingRatio = 0.9f
            )
            springTo(
                desktopRoot,
                DynamicAnimation.ALPHA,
                0.65f,
                stiffness = settings.springStiffness,
                dampingRatio = 0.95f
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
        }.getOrElse {
            // Fallback without options if OEM blocks bundle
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
        if (!settings.enableParallelSpringAnimations) {
            desktopRoot.scaleX = 1f
            desktopRoot.scaleY = 1f
            desktopRoot.alpha = 1f
            return
        }
        if (desktopRoot.scaleX < 0.99f || desktopRoot.alpha < 0.99f) {
            springTo(
                desktopRoot,
                DynamicAnimation.SCALE_X,
                1.0f,
                stiffness = settings.springStiffness,
                dampingRatio = settings.springDamping
            )
            springTo(
                desktopRoot,
                DynamicAnimation.SCALE_Y,
                1.0f,
                stiffness = settings.springStiffness,
                dampingRatio = settings.springDamping
            )
            springTo(
                desktopRoot,
                DynamicAnimation.ALPHA,
                1.0f,
                stiffness = settings.springStiffness,
                dampingRatio = 0.95f
            )
        }
    }
}
