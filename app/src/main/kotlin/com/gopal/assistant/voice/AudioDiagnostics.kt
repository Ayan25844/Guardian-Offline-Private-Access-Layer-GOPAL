package com.gopal.assistant.voice

import java.util.Locale

/** Metadata describing the currently open microphone capture stream. */
data class AudioCaptureConfigSnapshot(
  val audioSource: Int,
  val audioSourceName: String,
  val sampleRateHz: Int,
  val channelCount: Int,
  val encodingName: String,
  val bufferSizeBytes: Int,
  val requestedChunkSamples: Int,
  val agcRequested: Boolean,
  val agcActive: Boolean,
)

/** Summary metrics emitted on each throttled diagnostic heartbeat interval. */
data class AudioDiagnosticSnapshot(
  val chunks: Int,
  val samplesCaptured: Long,
  val decodeSteps: Int,
  val standbyAsrChunks: Int,
  val silenceChunks: Int,
  val weakSpeechChunks: Int,
  val goodSpeechChunks: Int,
  val clippedChunks: Int,
  val readErrors: Int,
  val recoveries: Int,
  val wakeDetections: Int,
  val suppressedRefractoryHits: Int,
  val minPcm: Short,
  val maxPcm: Short,
  val avgRawRms: Float,
  val peakRawRms: Float,
  val avgProcessedRms: Float,
  val peakProcessedRms: Float,
  val maxGainApplied: Float,
  val lastRecordingState: String,
)

/**
 * Throttled diagnostic accumulator for standby wake-word and active command audio capture.
 * Designed for pure-Kotlin unit testing without Android framework dependencies.
 */
class AudioDiagnostics {
  private var chunks = 0
  private var samplesCaptured = 0L
  private var decodeSteps = 0
  private var standbyAsrChunks = 0
  private var silenceChunks = 0
  private var weakSpeechChunks = 0
  private var goodSpeechChunks = 0
  private var clippedChunks = 0
  private var readErrors = 0
  private var recoveries = 0
  private var wakeDetections = 0
  private var suppressedRefractoryHits = 0
  private var minPcm: Short = 0
  private var maxPcm: Short = 0
  private var hasPcmRange = false
  private var sumRawRms = 0f
  private var peakRawRms = 0f
  private var sumProcessedRms = 0f
  private var peakProcessedRms = 0f
  private var maxGainApplied = 1.0f
  private var lastRecordingState = "UNKNOWN"

  fun recordFrame(
    frame: ProcessedAudioFrame,
    decodeSteps: Int,
    recordingState: String,
    standbyAsrChunksDecoded: Int = 0,
  ) {
    lastRecordingState = recordingState
    if (frame.sampleCount <= 0) return

    chunks++
    samplesCaptured += frame.sampleCount
    this.decodeSteps += decodeSteps
    this.standbyAsrChunks += standbyAsrChunksDecoded

    when (frame.energyState) {
      AudioEnergyState.SILENCE -> silenceChunks++
      AudioEnergyState.WEAK_SPEECH -> weakSpeechChunks++
      AudioEnergyState.GOOD_SPEECH -> goodSpeechChunks++
      AudioEnergyState.CLIPPED -> clippedChunks++
    }

    if (!hasPcmRange) {
      minPcm = frame.minPcm
      maxPcm = frame.maxPcm
      hasPcmRange = true
    } else {
      if (frame.minPcm < minPcm) minPcm = frame.minPcm
      if (frame.maxPcm > maxPcm) maxPcm = frame.maxPcm
    }

    sumRawRms += frame.rawRms
    if (frame.rawRms > peakRawRms) peakRawRms = frame.rawRms
    sumProcessedRms += frame.processedRms
    if (frame.processedRms > peakProcessedRms) peakProcessedRms = frame.processedRms
    if (frame.gainApplied > maxGainApplied) maxGainApplied = frame.gainApplied
  }

  fun recordReadError(recordingState: String) {
    readErrors++
    lastRecordingState = recordingState
  }

  fun recordRecovery(recordingState: String) {
    recoveries++
    lastRecordingState = recordingState
  }

  fun recordWakeDetection(accepted: Boolean) {
    if (accepted) {
      wakeDetections++
    } else {
      suppressedRefractoryHits++
    }
  }

  fun snapshotAndReset(): AudioDiagnosticSnapshot {
    val avgRaw = if (chunks > 0) sumRawRms / chunks else 0f
    val avgProc = if (chunks > 0) sumProcessedRms / chunks else 0f
    val snap =
      AudioDiagnosticSnapshot(
        chunks = chunks,
        samplesCaptured = samplesCaptured,
        decodeSteps = decodeSteps,
        standbyAsrChunks = standbyAsrChunks,
        silenceChunks = silenceChunks,
        weakSpeechChunks = weakSpeechChunks,
        goodSpeechChunks = goodSpeechChunks,
        clippedChunks = clippedChunks,
        readErrors = readErrors,
        recoveries = recoveries,
        wakeDetections = wakeDetections,
        suppressedRefractoryHits = suppressedRefractoryHits,
        minPcm = minPcm,
        maxPcm = maxPcm,
        avgRawRms = avgRaw,
        peakRawRms = peakRawRms,
        avgProcessedRms = avgProc,
        peakProcessedRms = peakProcessedRms,
        maxGainApplied = maxGainApplied,
        lastRecordingState = lastRecordingState,
      )
    chunks = 0
    samplesCaptured = 0L
    decodeSteps = 0
    standbyAsrChunks = 0
    silenceChunks = 0
    weakSpeechChunks = 0
    goodSpeechChunks = 0
    clippedChunks = 0
    readErrors = 0
    recoveries = 0
    wakeDetections = 0
    suppressedRefractoryHits = 0
    minPcm = 0
    maxPcm = 0
    hasPcmRange = false
    sumRawRms = 0f
    peakRawRms = 0f
    sumProcessedRms = 0f
    peakProcessedRms = 0f
    maxGainApplied = 1.0f
    return snap
  }

  companion object {
    fun formatHeartbeatLog(
      mode: String,
      phase: String,
      config: AudioCaptureConfigSnapshot,
      snapshot: AudioDiagnosticSnapshot,
    ): String =
      String.format(
        Locale.US,
        "Heartbeat mode=%s phase=%s recState=%s src=%s(%d) fmt=%dHz/%dch/%s agc=%s/%s " +
          "chunks=%d samples=%d pcm=[%d..%d] energy(sil=%d,weak=%d,good=%d,clip=%d) " +
          "rawRms(avg=%.4f,peak=%.4f) procRms(avg=%.4f,peak=%.4f) maxGain=%.2fx " +
          "kwsSteps=%d standbyAsr=%d wakeHits=%d(suppr=%d) readErr=%d recov=%d",
        mode,
        phase,
        snapshot.lastRecordingState,
        config.audioSourceName,
        config.audioSource,
        config.sampleRateHz,
        config.channelCount,
        config.encodingName,
        config.agcRequested,
        config.agcActive,
        snapshot.chunks,
        snapshot.samplesCaptured,
        snapshot.minPcm.toInt(),
        snapshot.maxPcm.toInt(),
        snapshot.silenceChunks,
        snapshot.weakSpeechChunks,
        snapshot.goodSpeechChunks,
        snapshot.clippedChunks,
        snapshot.avgRawRms,
        snapshot.peakRawRms,
        snapshot.avgProcessedRms,
        snapshot.peakProcessedRms,
        snapshot.maxGainApplied,
        snapshot.decodeSteps,
        snapshot.standbyAsrChunks,
        snapshot.wakeDetections,
        snapshot.suppressedRefractoryHits,
        snapshot.readErrors,
        snapshot.recoveries,
      )
  }
}

/** Deterministic policy governing AudioRecord error recovery and backoff. */
class AudioCaptureRecoveryTracker(
  private val maxConsecutiveErrorsBeforeReopen: Int = DEFAULT_ERRORS_BEFORE_REOPEN,
  private val maxConsecutiveRecoveries: Int = DEFAULT_MAX_RECOVERIES,
) {
  var consecutiveReadErrors: Int = 0
    private set

  var consecutiveRecoveries: Int = 0
    private set

  fun onValidAudioRead() {
    consecutiveReadErrors = 0
    consecutiveRecoveries = 0
  }

  fun onReadFailure(readCode: Int, isRecorderActive: Boolean): RecoveryAction {
    consecutiveReadErrors++
    val immediateFatalCode =
      readCode == ERROR_DEAD_OBJECT || readCode == ERROR_INVALID_OPERATION || !isRecorderActive
    if (!immediateFatalCode && consecutiveReadErrors < maxConsecutiveErrorsBeforeReopen) {
      return RecoveryAction.RETRY_READ
    }
    if (consecutiveRecoveries >= maxConsecutiveRecoveries) {
      return RecoveryAction.ABORT_CAPTURE
    }
    consecutiveReadErrors = 0
    consecutiveRecoveries++
    return RecoveryAction.REOPEN_RECORDER
  }

  fun nextBackoffMs(): Long = (200L shl (consecutiveRecoveries - 1).coerceIn(0, 4)).coerceAtMost(2_000L)

  enum class RecoveryAction {
    RETRY_READ,
    REOPEN_RECORDER,
    ABORT_CAPTURE,
  }

  companion object {
    const val ERROR_INVALID_OPERATION = -3
    const val ERROR_DEAD_OBJECT = -6
    const val DEFAULT_ERRORS_BEFORE_REOPEN = 10
    const val DEFAULT_MAX_RECOVERIES = 5
  }
}
