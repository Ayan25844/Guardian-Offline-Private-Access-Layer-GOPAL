package com.gopal.assistant.intent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentParserTest {

  @Test
  fun parse_timeQueries_returnsReadTime() {
    assertEquals(AssistantIntent.ReadTime, IntentParser.parse("what time is it"))
    assertEquals(AssistantIntent.ReadTime, IntentParser.parse("Gopal please tell me the time"))
    assertEquals(AssistantIntent.ReadTime, IntentParser.parse("Go Paul what time is it"))
    assertEquals(AssistantIntent.ReadTime, IntentParser.parse("Hey Gopal please tell me the time"))
    assertEquals(AssistantIntent.ReadTime, IntentParser.parse("time"))
  }

  @Test
  fun parse_timeAsrCorrectionsWithPhraseContext_returnsReadTime() {
    assertEquals(AssistantIntent.ReadTime, IntentParser.parse("T TIME IS IT"))
    assertEquals(AssistantIntent.ReadTime, IntentParser.parse("WHAT DIME IS IT"))
    assertEquals(AssistantIntent.ReadTime, IntentParser.parse("T DIME IS IT"))
    assertEquals(AssistantIntent.ReadTime, IntentParser.parse("tell me the dime"))
  }

  @Test
  fun parse_dateBatteryHelpAndCorrections_returnExpectedIntents() {
    assertEquals(AssistantIntent.ReadDate, IntentParser.parse("what is today's date"))
    assertEquals(AssistantIntent.ReadDate, IntentParser.parse("what's today's date"))
    assertEquals(AssistantIntent.ReadDate, IntentParser.parse("t date is it"))
    assertEquals(AssistantIntent.ReadDate, IntentParser.parse("what's today's debt"))

    assertEquals(AssistantIntent.ReadBattery, IntentParser.parse("check my battery level"))
    assertEquals(AssistantIntent.ReadBattery, IntentParser.parse("what's my battery level"))
    assertEquals(AssistantIntent.ReadBattery, IntentParser.parse("what is my buttery level"))

    assertEquals(AssistantIntent.Help, IntentParser.parse("how can you help"))
    assertEquals(AssistantIntent.StopWakeMode, IntentParser.parse("gopal stop listening"))
    assertEquals(AssistantIntent.StopWakeMode, IntentParser.parse("hey gopal stop listening"))
  }

  @Test
  fun parse_notificationsAccessibilityAndEmergency_returnExpectedIntents() {
    assertEquals(AssistantIntent.ReadNotifications, IntentParser.parse("read my notifications"))
    assertEquals(AssistantIntent.ReadNotifications, IntentParser.parse("any notifications"))
    assertEquals(AssistantIntent.ReadScreen, IntentParser.parse("read my screen"))
    assertEquals(AssistantIntent.GoBack, IntentParser.parse("go back"))
    assertEquals(AssistantIntent.GoHome, IntentParser.parse("go home"))
    assertEquals(AssistantIntent.ScrollDown, IntentParser.parse("scroll down"))
    assertEquals(AssistantIntent.ScrollUp, IntentParser.parse("scroll up"))
    assertEquals(AssistantIntent.EmergencyHelp, IntentParser.parse("emergency"))
  }

  @Test
  fun parse_confirmationHandling_onlyActivatesWhenAwaitingConfirmation() {
    assertEquals(
      AssistantIntent.ConfirmPending,
      IntentParser.parse("yes", awaitingConfirmation = true),
    )
    assertEquals(
      AssistantIntent.ConfirmPending,
      IntentParser.parse("please confirm", awaitingConfirmation = true),
    )
    assertEquals(
      AssistantIntent.CancelPending,
      IntentParser.parse("no", awaitingConfirmation = true),
    )
    assertEquals(
      AssistantIntent.CancelPending,
      IntentParser.parse("cancel", awaitingConfirmation = true),
    )

    // When NOT awaiting confirmation, "yes" must never trigger a confirmation action.
    assertTrue(IntentParser.parse("yes", awaitingConfirmation = false) is AssistantIntent.Unknown)
  }

  @Test
  fun parse_ambiguousFragments_remainUnknown() {
    assertTrue(IntentParser.parse("T") is AssistantIntent.Unknown)
    assertTrue(IntentParser.parse("DIME") is AssistantIntent.Unknown)
    assertTrue(IntentParser.parse("IS IT") is AssistantIntent.Unknown)
    assertTrue(IntentParser.parse("WHAT") is AssistantIntent.Unknown)
    assertTrue(IntentParser.parse("buttery") is AssistantIntent.Unknown)
    assertTrue(IntentParser.parse("what is the debt") is AssistantIntent.Unknown)
  }

  @Test
  fun parse_parameterizedQueries_extractTargetsAndAreNotFuzzyAltered() {
    assertEquals(AssistantIntent.OpenApp("whatsapp"), IntentParser.parse("open what's up"))
    assertEquals(AssistantIntent.CallContact("ramesh"), IntentParser.parse("please call ramesh"))
    assertEquals(AssistantIntent.DialNumber("9876543210"), IntentParser.parse("dial 98765 43210"))
    assertEquals(
      AssistantIntent.PrepareSms("mom", "i reached safely"),
      IntentParser.parse("send a message to mom saying i reached safely"),
    )
    assertTrue(IntentParser.parse("scall mom") is AssistantIntent.Unknown)
    assertTrue(IntentParser.parse("stope listening") is AssistantIntent.Unknown)
  }

  @Test
  fun parse_unknownText_returnsUnknown() {
    val result = IntentParser.parse("play classical flute music")
    assertTrue(result is AssistantIntent.Unknown)
  }
}
