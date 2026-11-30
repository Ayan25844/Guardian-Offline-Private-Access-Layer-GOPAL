package com.gopal.assistant.voice

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFrameProcessorTest {

  @Test
  fun processPcm16_handlesEmptyOrNonPositiveCountSafely() {
    val pcm = ShortArray(16) { 1000 }
    val out = FloatArray(16)
    val frameZero = AudioFrameProcessor.processPcm16(pcm, 0, out)
    val frameNeg = AudioFrameProcessor.processPcm16(pcm, -3, out)

    assertEquals(ProcessedAudioFrame.EMPTY, frameZero)
    assertEquals(ProcessedAudioFrame.EMPTY, frameNeg)
  }

  @Test
  fun processPcm16_respectsPartialReadSampleCountAndPcmBounds() {
    val pcm = ShortArray(10) { 30000 }
    pcm[0] = (-16384).toShort() // -0.5
    pcm[1] = 16384.toShort() // +0.5
    pcm[2] = 0
    val out = FloatArray(10) { 99.0f }

    val frame = AudioFrameProcessor.processPcm16(pcm, count = 3, outFloat = out, applySpeechGain = false)

    assertEquals(3, frame.sampleCount)
    assertEquals((-16384).toShort(), frame.minPcm)
    assertEquals(16384.toShort(), frame.maxPcm)
    assertEquals(-0.5f, out[0], 0.0001f)
    assertEquals(0.5f, out[1], 0.0001f)
    assertEquals(0.0f, out[2], 0.0001f)
    // Unread tail slots must stay untouched.
    assertEquals(99.0f, out[3], 0.0001f)
  }

  @Test
  fun processPcm16_leavesSilenceFloorUnamplified() {
    // Typical Vivo T4 noise floor ~0.0015 RMS, peak ~0.003 (~100 raw PCM)
    val pcm = ShortArray(1600) { idx -> if (idx % 2 == 0) 60 else -60 }
    val out = FloatArray(1600)

    val frame = AudioFrameProcessor.processPcm16(pcm, pcm.size, out, applySpeechGain = true)

    assertEquals(AudioEnergyState.SILENCE, frame.energyState)
    assertEquals(1.0f, frame.gainApplied, 0.0001f)
    assertEquals(frame.rawRms, frame.processedRms, 0.0001f)
    assertTrue(frame.processedRms < AudioFrameProcessor.NOISE_GATE_RMS)
  }

  @Test
  fun processPcm16_boostsWeakSpeechWithoutClippingOrInflatingNoise() {
    // Simulate Vivo T4 VOICE_RECOGNITION speech: peak ~0.025 (819), RMS ~0.0177
    val pcm = ShortArray(1600) { idx -> if (idx % 4 < 2) 819 else -819 }
    val out = FloatArray(1600)

    val frame = AudioFrameProcessor.processPcm16(pcm, pcm.size, out, applySpeechGain = true)

    assertEquals(AudioEnergyState.WEAK_SPEECH, frame.energyState)
    assertTrue("Expected gain > 4x on weak speech, got ${frame.gainApplied}", frame.gainApplied >= 4.0f)
    assertTrue(frame.gainApplied <= AudioFrameProcessor.MAX_SPEECH_GAIN)
    assertTrue(frame.processedRms > 0.05f)
    assertTrue(frame.processedPeak <= 0.99f)
    for (sample in out) {
      assertTrue(abs(sample) <= 0.99f)
    }
  }

  @Test
  fun processPcm16_leavesGoodSpeechUnmodifiedAndDetectsClipping() {
    val goodPcm = ShortArray(1600) { idx -> if (idx % 2 == 0) 9000 else -9000 }
    val goodOut = FloatArray(1600)
    val goodFrame = AudioFrameProcessor.processPcm16(goodPcm, goodPcm.size, goodOut, applySpeechGain = true)

    assertEquals(AudioEnergyState.GOOD_SPEECH, goodFrame.energyState)
    assertEquals(1.0f, goodFrame.gainApplied, 0.0001f)

    val clipPcm = ShortArray(100) { idx -> if (idx % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
    val clipOut = FloatArray(100)
    val clipFrame = AudioFrameProcessor.processPcm16(clipPcm, clipPcm.size, clipOut, applySpeechGain = true)

    assertEquals(AudioEnergyState.CLIPPED, clipFrame.energyState)
    assertEquals(1.0f, clipFrame.gainApplied, 0.0001f)
  }

  @Test
  fun softLimit_keepsExtremeAmplitudesWithinSafeHeadroom() {
    assertEquals(0.5f, AudioFrameProcessor.softLimit(0.5f), 0.0001f)
    assertTrue(AudioFrameProcessor.softLimit(5.0f) in 0.85f..0.99f)
    assertTrue(AudioFrameProcessor.softLimit(-5.0f) in -0.99f..-0.85f)
  }
}
