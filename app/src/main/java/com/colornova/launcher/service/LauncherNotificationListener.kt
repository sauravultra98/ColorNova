package com.colornova.launcher.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArraySet

data class LiveCloudAlert(
    val packageName: String,
    val title: String,
    val subtitle: String,
    val isMedia: Boolean,
    val timestamp: Long
)

class LauncherNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        recomputeAll()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        recomputeAll()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        recomputeAll()
    }

    private fun recomputeAll() {
        val list = runCatching { activeNotifications }.getOrNull() ?: return
        val counts = HashMap<String, Int>()
        var bestCloud: LiveCloudAlert? = null

        for (sbn in list) {
            if (sbn.packageName == packageName) continue
            val extras = sbn.notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            val isMedia = sbn.notification.category == Notification.CATEGORY_TRANSPORT ||
                extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true

            if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 && !sbn.isOngoing) {
                val inc = maxOf(1, sbn.notification.number)
                counts[sbn.packageName] = (counts[sbn.packageName] ?: 0) + inc
            }

            if (title.isNotEmpty()) {
                val candidate = LiveCloudAlert(
                    packageName = sbn.packageName,
                    title = title,
                    subtitle = text,
                    isMedia = isMedia,
                    timestamp = sbn.postTime
                )
                if (bestCloud == null ||
                    (candidate.isMedia && !bestCloud.isMedia) ||
                    (candidate.isMedia == bestCloud.isMedia && candidate.timestamp > bestCloud.timestamp)
                ) {
                    bestCloud = candidate
                }
            }
        }

        badgeCounts = counts
        latestAlert = bestCloud
        listeners.forEach { it() }
    }

    companion object {
        @Volatile
        var instance: LauncherNotificationListener? = null
            private set

        @Volatile
        var badgeCounts: Map<String, Int> = emptyMap()
            private set

        @Volatile
        var latestAlert: LiveCloudAlert? = null
            private set

        private val listeners = CopyOnWriteArraySet<() -> Unit>()

        fun addListener(listener: () -> Unit) {
            listeners.add(listener)
        }

        fun removeListener(listener: () -> Unit) {
            listeners.remove(listener)
        }

        fun getCount(packageName: String): Int = badgeCounts[packageName] ?: 0

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, LauncherNotificationListener::class.java).flattenToString()
            return enabled.split(':').any { it.equals(target, ignoreCase = true) }
        }
    }
}
