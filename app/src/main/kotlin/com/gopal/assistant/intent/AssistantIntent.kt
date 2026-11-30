package com.gopal.assistant.intent

sealed interface AssistantIntent {
  data object ReadTime : AssistantIntent

  data object ReadDate : AssistantIntent

  data object ReadBattery : AssistantIntent

  data object Help : AssistantIntent

  data object RepeatLast : AssistantIntent

  data object Greeting : AssistantIntent

  data object StopWakeMode : AssistantIntent

  data object ReadNotifications : AssistantIntent

  data object ReadScreen : AssistantIntent

  data object GoBack : AssistantIntent

  data object GoHome : AssistantIntent

  data object ScrollDown : AssistantIntent

  data object ScrollUp : AssistantIntent

  data object EmergencyHelp : AssistantIntent

  data object ConfirmPending : AssistantIntent

  data object CancelPending : AssistantIntent

  data class OpenApp(val appQuery: String) : AssistantIntent

  data class CallContact(val contactQuery: String) : AssistantIntent

  data class DialNumber(val digits: String) : AssistantIntent

  data class PrepareSms(val recipientQuery: String, val messageBody: String) : AssistantIntent

  data class Unknown(val rawText: String) : AssistantIntent
}
