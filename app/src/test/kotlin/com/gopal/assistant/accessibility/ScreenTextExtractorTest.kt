package com.gopal.assistant.accessibility

import com.gopal.assistant.accessibility.ScreenTextExtractor.NodeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ScreenTextExtractorTest {

  @Test
  fun summarize_skipsPasswordInvisibleAndDuplicateNodes() {
    val nodes =
      listOf(
        NodeSnapshot("Settings", isPassword = false, isVisible = true),
        NodeSnapshot("secret1234", isPassword = true, isVisible = true),
        NodeSnapshot("Hidden banner", isPassword = false, isVisible = false),
        NodeSnapshot("Settings", isPassword = false, isVisible = true),
        NodeSnapshot("Wi-Fi Connected", isPassword = false, isVisible = true),
      )

    val summary = ScreenTextExtractor.summarize(nodes)
    assertEquals("Settings. Wi-Fi Connected", summary)
    assertFalse(summary.contains("secret1234"))
    assertFalse(summary.contains("Hidden"))
  }
}
