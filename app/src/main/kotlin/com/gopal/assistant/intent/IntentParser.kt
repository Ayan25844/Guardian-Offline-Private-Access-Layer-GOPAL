package com.gopal.assistant.intent

/**
 * Deterministic offline intent parser for GOPAL voice commands.
 * Normalizes polite filler phrases and tight, context-guarded ASR corrections
 * strictly for side-effect-free queries.
 */
object IntentParser {

  private val prefixPattern =
    Regex(
      "^(?:hey\\s+gopal|ok\\s+gopal|okay\\s+gopal|gopal|please|can\\s+you|could\\s+you|would\\s+you)\\s+"
    )

  private val punctuationPattern = Regex("[^a-z0-9\\s']")
  private val multiSpacePattern = Regex("\\s+")

  private val timePhraseCorrectionRegex =
    Regex(
      "^(?:(?:what|t)\\s+(?:time|dime)\\s+is\\s+it|" +
        "(?:tell\\s+me|what\\s+is|whats|what's)\\s+(?:the\\s+)?(?:time|dime))$"
    )

  private val datePhraseCorrectionRegex =
    Regex(
      "^(?:(?:what|t)\\s+(?:is\\s+)?(?:today'?s|todays|the)\\s+(?:date|day)|" +
        "(?:what|t)\\s+date\\s+is\\s+it|" +
        "tell\\s+me\\s+(?:today'?s|todays|the)\\s+date|" +
        "(?:what\\s+is|whats|what's)\\s+today'?s\\s+debt)$"
    )

  private val batteryPhraseCorrectionRegex =
    Regex(
      "^(?:(?:what\\s+is|whats|what's|check|tell\\s+me)\\s+(?:my\\s+)?)?" +
        "(?:battery|buttery|better)\\s+(?:level|percentage)$"
    )

  fun parse(rawTranscript: String, awaitingConfirmation: Boolean = false): AssistantIntent {
    val cleaned = normalize(rawTranscript)
    if (cleaned.isBlank()) {
      return AssistantIntent.Unknown(rawTranscript)
    }

    if (awaitingConfirmation) {
      if (isConfirmCommand(cleaned)) return AssistantIntent.ConfirmPending
      if (isCancelCommand(cleaned)) return AssistantIntent.CancelPending
    }

    return when {
      isStopWakeCommand(cleaned) -> AssistantIntent.StopWakeMode
      isEmergencyCommand(cleaned) -> AssistantIntent.EmergencyHelp
      isRepeatCommand(cleaned) -> AssistantIntent.RepeatLast
      isHelpCommand(cleaned) -> AssistantIntent.Help
      isTimeCommand(cleaned) -> AssistantIntent.ReadTime
      isDateCommand(cleaned) -> AssistantIntent.ReadDate
      isBatteryCommand(cleaned) -> AssistantIntent.ReadBattery
      isReadNotificationsCommand(cleaned) -> AssistantIntent.ReadNotifications
      isReadScreenCommand(cleaned) -> AssistantIntent.ReadScreen
      isGoBackCommand(cleaned) -> AssistantIntent.GoBack
      isGoHomeCommand(cleaned) -> AssistantIntent.GoHome
      isScrollDownCommand(cleaned) -> AssistantIntent.ScrollDown
      isScrollUpCommand(cleaned) -> AssistantIntent.ScrollUp
      isGreeting(cleaned) -> AssistantIntent.Greeting
      else -> parseParameterizedCommand(cleaned, rawTranscript)
    }
  }

  internal fun normalize(raw: String): String {
    var text = raw.lowercase().trim()
    text = text.replace("what's up", "whatsapp")
    text = text.replace("what app", "whatsapp")
    text = text.replace("you tube", "youtube")
    text = text.replace("go pal", "gopal")
    text = text.replace("goal pal", "gopal")
    text = text.replace("go paul", "gopal")
    text = text.replace("go poll", "gopal")
    text = text.replace("gopall", "gopal")
    text = punctuationPattern.replace(text, " ")
    text = multiSpacePattern.replace(text, " ").trim()

    // Strip repeated wake-word or polite prefixes if the user spoke in one breath.
    while (true) {
      val stripped = prefixPattern.replaceFirst(text, "").trim()
      if (stripped == text) break
      text = stripped
    }
    return text
  }

  private fun isConfirmCommand(text: String): Boolean =
    text in setOf("yes", "yeah", "yep", "confirm", "okay", "ok", "sure", "do it", "go ahead", "please confirm")

  private fun isCancelCommand(text: String): Boolean =
    text in setOf("no", "nope", "cancel", "never mind", "nevermind", "dont", "don't", "abort", "stop")

  private fun isStopWakeCommand(text: String): Boolean =
    text in setOf("stop", "stop listening", "stop wake mode", "sleep", "go to sleep", "turn off") ||
      text.contains("stop listening") ||
      text.contains("stop wake mode")

  private fun isEmergencyCommand(text: String): Boolean =
    text in setOf("emergency", "sos", "call emergency", "emergency help", "help emergency")

  private fun isRepeatCommand(text: String): Boolean =
    text in setOf("repeat", "repeat that", "say again", "say that again", "pardon")

  private fun isHelpCommand(text: String): Boolean =
    text == "help" ||
      text.contains("what can you do") ||
      text.contains("help me") ||
      text == "how can you help" ||
      text == "what can you help with"

  private fun isTimeCommand(text: String): Boolean =
    text == "time" ||
      text.contains("what time") ||
      text.contains("tell me the time") ||
      text.contains("current time") ||
      timePhraseCorrectionRegex.matches(text)

  private fun isDateCommand(text: String): Boolean =
    text == "date" ||
      text.contains("what date") ||
      text.contains("what is the date") ||
      text.contains("what's the date") ||
      text.contains("today's date") ||
      text.contains("todays date") ||
      text.contains("what day is it") ||
      text.contains("what day is today") ||
      datePhraseCorrectionRegex.matches(text)

  private fun isBatteryCommand(text: String): Boolean =
    text.contains("battery") ||
      text.contains("charge level") ||
      batteryPhraseCorrectionRegex.matches(text)

  private fun isReadNotificationsCommand(text: String): Boolean =
    text == "notifications" ||
      text.contains("read notifications") ||
      text.contains("read my notifications") ||
      text.contains("check notifications") ||
      text.contains("any notifications") ||
      text.contains("my notifications")

  private fun isReadScreenCommand(text: String): Boolean =
    text.contains("read screen") ||
      text.contains("read my screen") ||
      text.contains("read the screen") ||
      text.contains("what is on my screen") ||
      text.contains("what's on my screen") ||
      text.contains("whats on my screen")

  private fun isGoBackCommand(text: String): Boolean =
    text == "back" || text == "go back" || text == "navigate back"

  private fun isGoHomeCommand(text: String): Boolean =
    text == "home" || text == "go home" || text == "home screen" || text == "go to home"

  private fun isScrollDownCommand(text: String): Boolean =
    text == "scroll down" || text == "page down" || text == "move down"

  private fun isScrollUpCommand(text: String): Boolean =
    text == "scroll up" || text == "page up" || text == "move up"

  private fun isGreeting(text: String): Boolean =
    text in setOf("hello", "hi", "hey", "good morning", "good afternoon", "good evening", "namaste")

  private fun parseParameterizedCommand(cleaned: String, rawTranscript: String): AssistantIntent {
    // Open app: "open whatsapp", "launch camera", "start settings"
    val openMatch = Regex("^(?:open|launch|start)\\s+(.+)$").find(cleaned)
    if (openMatch != null) {
      val target = openMatch.groupValues[1].trim()
      if (target.isNotEmpty()) return AssistantIntent.OpenApp(target)
    }

    // Dial digits: "dial 9876543210" or "call 9876543210"
    val callOrDialMatch = Regex("^(?:call|dial|phone|ring)\\s+(.+)$").find(cleaned)
    if (callOrDialMatch != null) {
      val target = callOrDialMatch.groupValues[1].trim()
      val digitsOnly = target.replace(" ", "")
      if (digitsOnly.length >= 3 && digitsOnly.all { it.isDigit() }) {
        return AssistantIntent.DialNumber(digitsOnly)
      }
      if (target.isNotEmpty()) {
        return AssistantIntent.CallContact(target)
      }
    }

    // SMS: "send message to rahul saying i am home" / "message mom hello"
    val smsWithSaying =
      Regex("^(?:send\\s+(?:a\\s+)?(?:message|text|sms)\\s+to|message|text|sms)\\s+(.+?)\\s+(?:saying|that|message)\\s+(.+)$")
        .find(cleaned)
    if (smsWithSaying != null) {
      val recipient = smsWithSaying.groupValues[1].trim()
      val body = smsWithSaying.groupValues[2].trim()
      if (recipient.isNotEmpty()) return AssistantIntent.PrepareSms(recipient, body)
    }

    val smsRecipientOnly =
      Regex("^(?:send\\s+(?:a\\s+)?(?:message|text|sms)\\s+to|message|text|sms)\\s+(.+)$")
        .find(cleaned)
    if (smsRecipientOnly != null) {
      val recipient = smsRecipientOnly.groupValues[1].trim()
      if (recipient.isNotEmpty()) return AssistantIntent.PrepareSms(recipient, "")
    }

    return AssistantIntent.Unknown(rawTranscript)
  }
}
