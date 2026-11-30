package com.gopal.assistant.actions

import com.gopal.assistant.actions.AppLauncher.AppCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLauncherTest {

  private val sampleApps =
    listOf(
      AppCandidate("WhatsApp", "com.whatsapp"),
      AppCandidate("Phone", "com.android.dialer"),
      AppCandidate("Messages", "com.google.android.apps.messaging"),
      AppCandidate("Camera", "com.android.camera"),
      AppCandidate("Settings", "com.android.settings"),
    )

  @Test
  fun matchBestApp_exactAndAliasMatches_returnExpectedApp() {
    assertEquals("com.whatsapp", AppLauncher.matchBestApp("whatsapp", sampleApps)?.packageName)
    assertEquals("com.android.dialer", AppLauncher.matchBestApp("dialer", sampleApps)?.packageName)
    assertEquals(
      "com.google.android.apps.messaging",
      AppLauncher.matchBestApp("sms", sampleApps)?.packageName,
    )
  }

  @Test
  fun matchBestApp_minorAsrTypo_matchesWithinThreshold() {
    assertEquals("com.android.camera", AppLauncher.matchBestApp("camra", sampleApps)?.packageName)
    assertNull(AppLauncher.matchBestApp("completelyunknownapp", sampleApps))
  }
}
