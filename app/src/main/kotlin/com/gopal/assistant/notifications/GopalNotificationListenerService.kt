package com.gopal.assistant.notifications

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Listens for user notifications once Notification Access is explicitly granted in Android Settings.
 */
class GopalNotificationListenerService : NotificationListenerService() {

  override fun onListenerConnected() {
    super.onListenerConnected()
    _isConnected.value = true
    runCatching {
      val existing = activeNotifications?.mapNotNull { toItem(it) }.orEmpty()
      NotificationStore.replaceAll(existing)
    }
  }

  override fun onListenerDisconnected() {
    _isConnected.value = false
    super.onListenerDisconnected()
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (sbn == null) return
    val item = toItem(sbn) ?: return
    NotificationStore.upsert(item)
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    if (sbn == null) return
    NotificationStore.remove(sbn.key)
  }

  private fun toItem(sbn: StatusBarNotification): NotificationItem? {
    if (sbn.packageName == packageName) return null
    if (sbn.isOngoing) return null
    val extras = sbn.notification?.extras ?: return null
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
    val text =
      (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
        ?: extras.getCharSequence(Notification.EXTRA_TEXT))
        ?.toString()
        ?.trim()
        .orEmpty()
    if (title.isBlank() && text.isBlank()) return null

    val appLabel =
      runCatching {
        val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
        packageManager.getApplicationLabel(ai).toString().trim()
      }.getOrDefault(sbn.packageName.substringAfterLast('.'))

    return NotificationItem(
      key = sbn.key,
      packageName = sbn.packageName,
      appLabel = appLabel,
      title = title,
      text = text,
      postTimeMs = sbn.postTime,
    )
  }

  companion object {
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    fun isNotificationAccessEnabled(context: Context): Boolean =
      NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
  }
}
