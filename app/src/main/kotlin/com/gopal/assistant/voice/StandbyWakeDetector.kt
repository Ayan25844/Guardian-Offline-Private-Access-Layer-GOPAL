package com.gopal.assistant.voice

/**
 * Pure-Kotlin word-boundary matcher for standby single-word "Gopal" detection.
 *
 * Designed for Indian English, US, and UK conversational accents while rejecting
 * common false positives such as "go home", "google", "football goal", "good pal",
 * "opal", "go back", "go ball", "global", and "couple".
 */
object WakePhraseMatcher {

  data class MatchResult(
    val matched: Boolean,
    val canonicalPhrase: String,
    val hasTrailingSpeech: Boolean,
    val trailingCommand: String,
  ) {
    companion object {
      val NONE =
        MatchResult(
          matched = false,
          canonicalPhrase = "",
          hasTrailingSpeech = false,
          trailingCommand = "",
        )
    }
  }

  private val exactWakeTokens = setOf("gopal", "gopall", "gopaul", "gopoll", "gopul")
  private val firstSplitTokens = setOf("go", "goal")
  private val secondSplitTokens = setOf("pal", "paul", "poll")
  private val nonAlphaRegex = Regex("[^a-z0-9\\s']")
  private val whitespaceRegex = Regex("\\s+")

  /**
   * Checks whether [transcript] contains a standalone "Gopal" wake-word occurrence.
   *
   * @param silenceElapsedMs Consecutive silence duration after last speech energy; used to avoid
   * prematurely splitting longer names (e.g. "Gopalan") when a partial has no trailing space/word.
   */
  fun match(
    transcript: String,
    silenceElapsedMs: Long,
    isEndpoint: Boolean,
    boundaryConfirmSilenceMs: Long = DEFAULT_BOUNDARY_SILENCE_MS,
  ): MatchResult {
    if (transcript.isBlank()) return MatchResult.NONE

    val rawTrimmedEnd = transcript.trimEnd()
    val hasTrailingSeparator =
      transcript.length > rawTrimmedEnd.length ||
        rawTrimmedEnd.lastOrNull()?.let { !it.isLetterOrDigit() } == true

    val normalized =
      nonAlphaRegex
        .replace(transcript.lowercase(), " ")
        .let { whitespaceRegex.replace(it, " ").trim() }
    if (normalized.isEmpty()) return MatchResult.NONE

    val words = normalized.split(' ')
    var matchEndIdx = -1

    for (i in words.indices) {
      val word = words[i]
      if (word in exactWakeTokens) {
        matchEndIdx = i + 1
        break
      }
      if (i + 1 < words.size && word in firstSplitTokens && words[i + 1] in secondSplitTokens) {
        matchEndIdx = i + 2
        break
      }
    }

    if (matchEndIdx < 0) return MatchResult.NONE

    val trailingWords = words.subList(matchEndIdx, words.size)
    val hasMoreWords = trailingWords.isNotEmpty()
    val boundaryConfirmed =
      hasMoreWords || hasTrailingSeparator || isEndpoint || silenceElapsedMs >= boundaryConfirmSilenceMs
    if (!boundaryConfirmed) {
      return MatchResult.NONE
    }

    return MatchResult(
      matched = true,
      canonicalPhrase = "Gopal",
      hasTrailingSpeech = hasMoreWords,
      trailingCommand = trailingWords.joinToString(" "),
    )
  }

  fun stripWakePrefix(transcript: String): String {
    val result = match(transcript, silenceElapsedMs = Long.MAX_VALUE, isEndpoint = true)
    return if (result.matched) result.trailingCommand else transcript.trim()
  }

  const val DEFAULT_BOUNDARY_SILENCE_MS = 180L
}

/**
 * Energy-driven speech gate with circular pre-roll buffer for ultra-low-CPU standby listening.
 *
 * While the environment is silent and hangover has expired, the standby ASR decoder remains idle
 * (0% neural-network CPU). As soon as speech energy crosses the gate, the buffered leading onset
 * chunks are emitted in chronological order so the opening "/g/" of "Gopal" is never clipped.
 */
class SpeechStandbyGate(
  private val preRollCapacityChunks: Int = DEFAULT_PREROLL_CHUNKS,
  private val speechGateRms: Float = AudioFrameProcessor.NOISE_GATE_RMS,
  private val hangoverMs: Long = DEFAULT_HANGOVER_MS,
  private val maxUtteranceWindowMs: Long = DEFAULT_MAX_WINDOW_MS,
) {

  data class GateDecision(
    val chunksToDecode: List<FloatArray>,
    val isSpeechActive: Boolean,
    val shouldResetStandbyStream: Boolean,
    val consecutiveSilenceMs: Long,
  )

  private val preRollQueue = ArrayDeque<FloatArray>(preRollCapacityChunks + 1)
  private var active = false
  private var windowStartMs = 0L
  private var lastSpeechMs = 0L

  val isActive: Boolean
    get() = active

  fun processChunk(samples: FloatArray, rawRms: Float, nowMs: Long): GateDecision {
    val isSpeechChunk = rawRms >= speechGateRms

    if (!active) {
      if (!isSpeechChunk) {
        enqueuePreRoll(samples.copyOf())
        return GateDecision(
          chunksToDecode = emptyList(),
          isSpeechActive = false,
          shouldResetStandbyStream = false,
          consecutiveSilenceMs = hangoverMs,
        )
      }

      // Speech onset detected: emit buffered pre-roll + current chunk chronologically.
      active = true
      windowStartMs = nowMs
      lastSpeechMs = nowMs
      val burst = ArrayList<FloatArray>(preRollQueue.size + 1)
      burst.addAll(preRollQueue)
      preRollQueue.clear()
      burst.add(samples)
      return GateDecision(
        chunksToDecode = burst,
        isSpeechActive = true,
        shouldResetStandbyStream = false,
        consecutiveSilenceMs = 0L,
      )
    }

    if (isSpeechChunk) {
      lastSpeechMs = nowMs
    }
    val silenceElapsed = (nowMs - lastSpeechMs).coerceAtLeast(0L)
    val utteranceElapsed = (nowMs - windowStartMs).coerceAtLeast(0L)

    if (silenceElapsed >= hangoverMs || utteranceElapsed >= maxUtteranceWindowMs) {
      active = false
      preRollQueue.clear()
      enqueuePreRoll(samples.copyOf())
      return GateDecision(
        chunksToDecode = listOf(samples),
        isSpeechActive = false,
        shouldResetStandbyStream = true,
        consecutiveSilenceMs = silenceElapsed,
      )
    }

    return GateDecision(
      chunksToDecode = listOf(samples),
      isSpeechActive = true,
      shouldResetStandbyStream = false,
      consecutiveSilenceMs = silenceElapsed,
    )
  }

  fun reset() {
    active = false
    windowStartMs = 0L
    lastSpeechMs = 0L
    preRollQueue.clear()
  }

  private fun enqueuePreRoll(copy: FloatArray) {
    if (preRollCapacityChunks <= 0) return
    while (preRollQueue.size >= preRollCapacityChunks) {
      preRollQueue.removeFirst()
    }
    preRollQueue.addLast(copy)
  }

  companion object {
    const val DEFAULT_PREROLL_CHUNKS = 4 // 400 ms @ 100 ms per chunk
    const val DEFAULT_HANGOVER_MS = 1_100L
    const val DEFAULT_MAX_WINDOW_MS = 4_500L
  }
}
