package com.gopal.assistant.voice

enum class WakeModeStatus {
  OFF,
  INITIALIZING,
  LISTENING_WAKE_WORD,
  LISTENING_COMMAND,
  PROCESSING,
  AWAITING_CONFIRMATION,
  SPEAKING,
  ERROR,
}

sealed interface PendingAction {
  data class OpenDialer(
    val displayName: String,
    val phoneNumber: String,
  ) : PendingAction

  data class PrepareSmsDraft(
    val displayName: String,
    val phoneNumber: String,
    val messageBody: String,
  ) : PendingAction
}

data class PendingConfirmation(
  val summary: String,
  val action: PendingAction,
  val createdAtMs: Long,
)

data class AssistantUiState(
  val status: WakeModeStatus = WakeModeStatus.OFF,
  val isWakeModeActive: Boolean = false,
  val isModelsReady: Boolean = false,
  val partialTranscript: String = "",
  val lastHeardCommand: String = "",
  val lastSpokenResponse: String = "",
  val micLevel: Float = 0f,
  val wakeHitsCount: Int = 0,
  val ttsEngineInfo: String = "",
  val pendingConfirmation: PendingConfirmation? = null,
  val errorMessage: String? = null,
)
