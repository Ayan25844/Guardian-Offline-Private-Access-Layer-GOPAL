package com.gopal.assistant.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationStoreTest {

  @Test
  fun formatSpokenSummary_emptyStore_returnsFriendlyMessage() {
    NotificationStore.clear()
    assertEquals("You have no new notifications right now.", NotificationStore.formatSpokenSummary())
  }

  @Test
  fun upsertAndFormat_ordersLatestFirstAndCapsCount() {
    NotificationStore.clear()
    NotificationStore.upsert(
      NotificationItem("1", "com.whatsapp", "WhatsApp", "Mom", "Call me when free", 100L)
    )
    NotificationStore.upsert(
      NotificationItem("2", "com.google.android.apps.messaging", "Messages", "Bank", "Statement ready", 200L)
    )
    val summary = NotificationStore.formatSpokenSummary()
    assertTrue(summary.contains("2 notifications"))
    assertTrue(summary.indexOf("Messages") < summary.indexOf("WhatsApp"))
    NotificationStore.clear()
  }
}
