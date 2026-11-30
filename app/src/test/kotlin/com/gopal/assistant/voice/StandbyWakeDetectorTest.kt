package com.gopal.assistant.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StandbyWakeDetectorTest {

  @Test
  fun wakePhraseMatcher_matchesIndianUsAndUkGopalVariantsWithoutPrefix() {
    val direct = WakePhraseMatcher.match("GoPal", silenceElapsedMs = 200L, isEndpoint = false)
    assertTrue(direct.matched)
    assertEquals("Gopal", direct.canonicalPhrase)
    assertFalse(direct.hasTrailingSpeech)
    assertEquals("", direct.trailingCommand)

    val usSplit = WakePhraseMatcher.match("Go Paul.", silenceElapsedMs = 0L, isEndpoint = false)
    assertTrue(usSplit.matched)
    assertEquals("Gopal", usSplit.canonicalPhrase)

    val ukSplit = WakePhraseMatcher.match("GoPoll", silenceElapsedMs = 200L, isEndpoint = false)
    assertTrue(ukSplit.matched)

    val oneBreath =
      WakePhraseMatcher.match(
        "GoPal, what time is it",
        silenceElapsedMs = 0L,
        isEndpoint = false,
      )
    assertTrue(oneBreath.matched)
    assertTrue(oneBreath.hasTrailingSpeech)
    assertEquals("what time is it", oneBreath.trailingCommand)
  }

  @Test
  fun wakePhraseMatcher_waitsForBoundaryBeforeFiringAndRejectsFalsePositives() {
    // No trailing space/punctuation, not endpoint, and silence < 180ms -> wait cleanly
    val unstablePartial =
      WakePhraseMatcher.match("Gopal", silenceElapsedMs = 50L, isEndpoint = false)
    assertFalse(unstablePartial.matched)

    val falsePositives =
      listOf(
        "Go home now",
        "Open Google Maps",
        "The football goal was great",
        "Good morning people",
        "He is a good pal of mine",
        "Look at the opal ring",
        "Go back to previous page",
        "Throw the ball and go play",
        "Global news today",
        "A couple of apples",
        "He won the gold medal",
        "What time is it right now",
      )
    for (text in falsePositives) {
      val result = WakePhraseMatcher.match(text, silenceElapsedMs = 500L, isEndpoint = true)
      assertFalse("Unexpected false wake match on '$text'", result.matched)
    }
  }

  @Test
  fun speechStandbyGate_staysIdleDuringSilenceFlushesPreRollOnOnsetAndResetsAfterHangover() {
    val gate =
      SpeechStandbyGate(
        preRollCapacityChunks = 2,
        speechGateRms = 0.005f,
        hangoverMs = 500L,
        maxUtteranceWindowMs = 2_000L,
      )

    val s1 = FloatArray(10) { 0.001f }
    val s2 = FloatArray(10) { 0.002f }
    val s3 = FloatArray(10) { 0.003f }
    val speech = FloatArray(10) { 0.050f }
    val tail = FloatArray(10) { 0.001f }

    // Silent chunks: keep 0 NN chunks while filling circular pre-roll (capacity=2 -> s2, s3).
    assertTrue(gate.processChunk(s1, rawRms = 0.001f, nowMs = 100L).chunksToDecode.isEmpty())
    assertTrue(gate.processChunk(s2, rawRms = 0.002f, nowMs = 200L).chunksToDecode.isEmpty())
    assertTrue(gate.processChunk(s3, rawRms = 0.003f, nowMs = 300L).chunksToDecode.isEmpty())
    assertFalse(gate.isActive)

    // Onset emits pre-roll s2, s3 followed chronologically by speech.
    val onset = gate.processChunk(speech, rawRms = 0.050f, nowMs = 400L)
    assertTrue(onset.isSpeechActive)
    assertFalse(onset.shouldResetStandbyStream)
    assertEquals(3, onset.chunksToDecode.size)
    assertEquals(0.002f, onset.chunksToDecode[0][0], 0.0001f)
    assertEquals(0.003f, onset.chunksToDecode[1][0], 0.0001f)
    assertEquals(0.050f, onset.chunksToDecode[2][0], 0.0001f)

    // Within hangover (200ms < 500ms) keeps active without reset.
    val hang = gate.processChunk(tail, rawRms = 0.001f, nowMs = 600L)
    assertTrue(hang.isSpeechActive)
    assertFalse(hang.shouldResetStandbyStream)

    // Reaching hangover triggers standby reset.
    val end = gate.processChunk(tail, rawRms = 0.001f, nowMs = 950L)
    assertFalse(end.isSpeechActive)
    assertTrue(end.shouldResetStandbyStream)
    assertFalse(gate.isActive)
  }
}
