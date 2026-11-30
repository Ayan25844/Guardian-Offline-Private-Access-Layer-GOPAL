package com.gopal.assistant.notifications

import java.util.concurrent.CopyOnWriteArrayList

data class NotificationItem(
  val key: String,
  val packageName: String,
  val appLabel: String,
  val title: String,
  val text: String,
  val postTimeMs: Long,
)

/**
 * Bounded in-memory store holding recent non-ongoing notifications for spoken readout.
 */
object NotificationStore {

  private const val MAX_ITEMS = 10
  private val items = CopyOnWriteArrayList<NotificationItem>()

  fun upsert(item: NotificationItem) {
    if (item.title.isBlank() && item.text.isBlank()) return
    items.removeAll { it.key == item.key }
    items.add(0, item)
    while (items.size > MAX_ITEMS) {
      items.removeAt(items.lastIndex)
    }
  }

  fun remove(key: String) {
    items.removeAll { it.key == key }
  }

  fun replaceAll(newItems: List<NotificationItem>) {
    items.clear()
    newItems
      .filter { it.title.isNotBlank() || it.text.isNotBlank() }
      .sortedByDescending { it.postTimeMs }
      .take(MAX_ITEMS)
      .forEach { items.add(it) }
  }

  fun clear() {
    items.clear()
  }

  fun snapshot(): List<NotificationItem> = items.toList()

  fun formatSpokenSummary(maxToRead: Int = 3): String {
    val current = snapshot()
    if (current.isEmpty()) {
      return "You have no new notifications right now."
    }
    val selected = current.take(maxToRead)
    val countPhrase =
      if (current.size == 1) "You have 1 notification."
      else "You have ${current.size} notifications. Reading the latest ${selected.size}."

    val details =
      selected.joinToString(" ") { item ->
        val sender = item.appLabel.ifBlank { item.packageName.substringAfterLast('.') }
        val body =
          listOf(item.title.trim(), item.text.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(": ")
            .take(120)
        "From $sender: $body."
      }
    return "$countPhrase $details"
  }
}
