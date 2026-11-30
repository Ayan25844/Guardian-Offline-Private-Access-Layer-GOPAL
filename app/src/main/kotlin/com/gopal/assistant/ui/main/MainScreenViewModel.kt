package com.gopal.assistant.ui.main

import androidx.lifecycle.ViewModel
import com.gopal.assistant.voice.AssistantRuntime
import com.gopal.assistant.voice.AssistantUiState
import kotlinx.coroutines.flow.StateFlow

class MainScreenViewModel(
  private val runtime: AssistantRuntime,
) : ViewModel() {

  val uiState: StateFlow<AssistantUiState> = runtime.uiState

  fun onStartWakeMode() {
    runtime.startWakeMode()
  }

  fun onStopWakeMode() {
    runtime.stopWakeMode()
  }

  fun onAskNow() {
    runtime.triggerManualCommand()
  }

  fun onStopSpeaking() {
    runtime.stopSpeaking()
  }

  fun onConfirmPending() {
    runtime.confirmPendingFromUi()
  }

  fun onCancelPending() {
    runtime.cancelPendingFromUi()
  }

  fun onQuickQuery(command: String) {
    runtime.runQuickQuery(command)
  }
}
