package com.gopal.assistant.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.gopal.assistant.voice.AssistantUiState
import com.gopal.assistant.voice.WakeModeStatus
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.gopal.assistant.ui.main.MainScreenContent]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    composeTestRule.setContent {
      MainScreenContent(
        state = AssistantUiState(status = WakeModeStatus.OFF),
        micPermissionDenied = false,
        onStartWakeMode = {},
        onStopWakeMode = {},
        onAskNow = {},
        onStopSpeaking = {},
        onConfirmPending = {},
        onCancelPending = {},
        onQuickQuery = {},
        onOpenSetup = {},
        onOpenAppSettings = {},
      )
    }
  }

  @Test
  fun startWakeModeButton_isDisplayed() {
    composeTestRule.onNodeWithText("Start Wake Mode").assertExists()
  }
}
