package com.gopal.assistant.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandSessionTrackerTest {

  private fun newTracker() =
    CommandSessionTracker(
      speechRmsThreshold = 0.02f,
      noSpeechTimeoutMs = 5_000L,
      trailingSilenceMs = 2_000L,
      maxCommandWindowMs = 10_000L,
    )

  @Test
  fun evaluate_beforeNoSpeechTimeout_keepsListening() {
    val tracker = newTracker()
    tracker.start(nowMs = 1_000L)

    val eval = tracker.evaluate(nowMs = 3_750L, partialText = "", sherpaEndpoint = false, rms = 0.001f)
    assertNull(eval.reason)
    assertFalse(eval.heardSpeech)
    assertEquals(2_750L, eval.elapsedMs)
  }

  @Test
  fun evaluate_atNoSpeechTimeout_returnsNoSpeechTimeout() {
    val tracker = newTracker()
    tracker.start(nowMs = 1_000L)

    val eval = tracker.evaluate(nowMs = 6_000L, partialText = "", sherpaEndpoint = false, rms = 0.001f)
    assertEquals(CommandFinalizationReason.NO_SPEECH_TIMEOUT, eval.reason)
  }

  @Test
  fun evaluate_afterPartialSpeech_usesTrailingSilenceNotNoSpeechTimeout() {
    val tracker = newTracker()
    tracker.start(nowMs = 1_000L)

    val first = tracker.evaluate(nowMs = 3_000L, partialText = "WHAT", sherpaEndpoint = false, rms = 0.05f)
    assertNull(first.reason)
    assertTrue(first.partialChanged)
    assertTrue(first.heardSpeech)

    val quietShort =
      tracker.evaluate(nowMs = 4_500L, partialText = "WHAT", sherpaEndpoint = false, rms = 0.001f)
    assertNull(quietShort.reason)

    val quietLong =
      tracker.evaluate(nowMs = 5_000L, partialText = "WHAT", sherpaEndpoint = false, rms = 0.001f)
    assertEquals(CommandFinalizationReason.TRAILING_SILENCE_TIMEOUT, quietLong.reason)
  }

  @Test
  fun evaluate_sherpaEndpoint_triggersImmediateFinalizationWithReason() {
    val tracker = newTracker()
    tracker.start(nowMs = 1_000L)

    val eval =
      tracker.evaluate(
        nowMs = 2_800L,
        partialText = "WHAT TIME IS IT",
        sherpaEndpoint = true,
        rms = 0.001f,
      )
    assertEquals(CommandFinalizationReason.SHERPA_ENDPOINT, eval.reason)
    assertEquals("WHAT TIME IS IT", eval.latestPartial)
  }

  @Test
  fun evaluate_maxWindowTimeout_capsContinuousSpeech() {
    val tracker = newTracker()
    tracker.start(nowMs = 0L)

    tracker.evaluate(nowMs = 5_000L, partialText = "WHAT", sherpaEndpoint = false, rms = 0.05f)
    val eval =
      tracker.evaluate(nowMs = 10_000L, partialText = "WHAT TIME", sherpaEndpoint = false, rms = 0.05f)
    assertEquals(CommandFinalizationReason.MAX_WINDOW_TIMEOUT, eval.reason)
  }
}
