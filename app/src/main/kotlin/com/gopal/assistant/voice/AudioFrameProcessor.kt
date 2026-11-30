package com.gopal.assistant.voice

import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sqrt

/** Coarse energy classification of a captured PCM chunk prior to speech gain. */
enum class AudioEnergyState {
  SILENCE,
  WEAK_SPEECH,
  GOOD_SPEECH,
  CLIPPED,
}

/**
 * Result of converting and analyzing a single PCM16 mono audio chunk.
 *
 * @property sampleCount Valid samples written into the destination float buffer.
 * @property minPcm Minimum signed 16-bit PCM sample observed in the raw chunk.
 * @property maxPcm Maximum signed 16-bit PCM sample observed in the raw chunk.
 * @property rawRms Normalized root-mean-square amplitude in [0, 1] before speech gain.
 * @property rawPeak Peak normalized absolute amplitude in [0, 1] before speech gain.
 * @property processedRms Normalized RMS amplitude in [0, 1] after speech gain & soft limiting.
 * @property processedPeak Peak normalized amplitude in [0, 1] after speech gain & soft limiting.
 * @property gainApplied Linear multiplier applied to speech-range chunks (1.0 when unmodified).
 * @property energyState Coarse signal-health classification derived from the raw capture chunk.
 */
data class ProcessedAudioFrame(
  val sampleCount: Int,
  val minPcm: Short,
  val maxPcm: Short,
  val rawRms: Float,
  val rawPeak: Float,
  val processedRms: Float,
  val processedPeak: Float,
  val gainApplied: Float,
  val energyState: AudioEnergyState,
) {
  companion object {
    val EMPTY =
      ProcessedAudioFrame(
        sampleCount = 0,
        minPcm = 0,
        maxPcm = 0,
        rawRms = 0f,
        rawPeak = 0f,
        processedRms = 0f,
        processedPeak = 0f,
        gainApplied = 1.0f,
        energyState = AudioEnergyState.SILENCE,
      )
  }
}

/**
 * Pure-Kotlin PCM16 -> [-1, 1] float converter, energy analyzer, and bounded speech-gated pre-gain.
 *
 * When hardware sources (such as unboosted Android VOICE_RECOGNITION HAL paths) deliver valid
 * speech around -35 to -25 dBFS, small wake-word transducers lose log-mel energy on soft onsets.
 * This processor boosts only chunks exceeding both the RMS and peak noise gates, leaving silence
 * floors untouched at 1.0x gain and applying soft saturation above 0.85 to avoid harmonic clipping.
 */
object AudioFrameProcessor {

  const val PCM_SCALE = 32768.0f
  const val SILENCE_RMS_THRESHOLD = 0.005f
  const val GOOD_SPEECH_RMS_THRESHOLD = 0.025f
  const val CLIP_PEAK_THRESHOLD = 0.98f

  const val NOISE_GATE_RMS = 0.005f
  const val NOISE_GATE_PEAK = 0.012f
  const val TARGET_SPEECH_PEAK = 0.25f
  const val MAX_SPEECH_GAIN = 8.0f

  private const val SOFT_LIMIT_KNEE = 0.85f
  private const val SOFT_LIMIT_HEADROOM = 0.14f

  fun processPcm16(
    pcm: ShortArray,
    count: Int,
    outFloat: FloatArray,
    applySpeechGain: Boolean = true,
  ): ProcessedAudioFrame {
    val validCount = minOf(count, pcm.size, outFloat.size)
    if (validCount <= 0) {
      return ProcessedAudioFrame.EMPTY
    }

    var minSample = Short.MAX_VALUE
    var maxSample = Short.MIN_VALUE
    var rawSumSq = 0.0
    var rawPeak = 0f

    for (i in 0 until validCount) {
      val s = pcm[i]
      if (s < minSample) minSample = s
      if (s > maxSample) maxSample = s
      val normalized = s / PCM_SCALE
      outFloat[i] = normalized
      val absVal = abs(normalized)
      if (absVal > rawPeak) rawPeak = absVal
      rawSumSq += normalized * normalized
    }

    val rawRms = sqrt(rawSumSq / validCount).toFloat()
    val energyState = classifyRawEnergy(minSample, maxSample, rawRms, rawPeak)

    val gain =
      if (
        applySpeechGain &&
          rawRms >= NOISE_GATE_RMS &&
          rawPeak >= NOISE_GATE_PEAK &&
          rawPeak < TARGET_SPEECH_PEAK
      ) {
        (TARGET_SPEECH_PEAK / rawPeak).coerceIn(1.0f, MAX_SPEECH_GAIN)
      } else {
        1.0f
      }

    var processedRms = rawRms
    var processedPeak = rawPeak
    if (gain > 1.001f) {
      var procSumSq = 0.0
      var procPeak = 0f
      for (i in 0 until validCount) {
        val limited = softLimit(outFloat[i] * gain)
        outFloat[i] = limited
        val absVal = abs(limited)
        if (absVal > procPeak) procPeak = absVal
        procSumSq += limited * limited
      }
      processedRms = sqrt(procSumSq / validCount).toFloat()
      processedPeak = procPeak
    }

    return ProcessedAudioFrame(
      sampleCount = validCount,
      minPcm = minSample,
      maxPcm = maxSample,
      rawRms = rawRms,
      rawPeak = rawPeak,
      processedRms = processedRms,
      processedPeak = processedPeak,
      gainApplied = gain,
      energyState = energyState,
    )
  }

  internal fun classifyRawEnergy(
    minPcm: Short,
    maxPcm: Short,
    rawRms: Float,
    rawPeak: Float,
  ): AudioEnergyState =
    when {
      rawPeak >= CLIP_PEAK_THRESHOLD || minPcm <= (-32767).toShort() || maxPcm >= 32767.toShort() ->
        AudioEnergyState.CLIPPED
      rawRms >= GOOD_SPEECH_RMS_THRESHOLD -> AudioEnergyState.GOOD_SPEECH
      rawRms >= SILENCE_RMS_THRESHOLD -> AudioEnergyState.WEAK_SPEECH
      else -> AudioEnergyState.SILENCE
    }

  internal fun softLimit(sample: Float): Float {
    val mag = abs(sample)
    if (mag <= SOFT_LIMIT_KNEE) return sample
    val excess = mag - SOFT_LIMIT_KNEE
    val compressed = SOFT_LIMIT_KNEE + SOFT_LIMIT_HEADROOM * (excess / (1.0f + excess))
    return (sample.sign * compressed).coerceIn(-0.99f, 0.99f)
  }
}
