package com.gopal.assistant.ui.main

import com.gopal.assistant.voice.AssistantUiState
import com.gopal.assistant.voice.WakeModeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MainScreenViewModelTest {
  @Test
  fun initialUiState_isWakeModeOff() {
    val initial = AssistantUiState()
    assertEquals(WakeModeStatus.OFF, initial.status)
    assertFalse(initial.isWakeModeActive)
    assertEquals(0, initial.wakeHitsCount)
  }
}
