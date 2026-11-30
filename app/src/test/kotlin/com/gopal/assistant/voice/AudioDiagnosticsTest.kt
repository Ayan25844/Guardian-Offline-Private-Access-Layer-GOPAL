package com.gopal.assistant.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioDiagnosticsTest {

  @Test
  fun diagnostics_accumulatesPartialReadsPcmMinMaxAndResetsCleanly() {
    val diag = AudioDiagnostics()
    val silenceFrame =
      ProcessedAudioFrame(
        sampleCount = 1600,
        minPcm = -40,
        maxPcm = 50,
        rawRms = 0.001f,
        rawPeak = 0.002f,
        processedRms = 0.001f,
        processedPeak = 0.002f,
        gainApplied = 1.0f,
        energyState = AudioEnergyState.SILENCE,
      )
    val weakFrame =
      ProcessedAudioFrame(
        sampleCount = 800,
        minPcm = -900,
        maxPcm = 850,
        rawRms = 0.015f,
        rawPeak = 0.028f,
        processedRms = 0.120f,
        processedPeak = 0.224f,
        gainApplied = 8.0f,
        energyState = AudioEnergyState.WEAK_SPEECH,
      )

    diag.recordFrame(silenceFrame, decodeSteps = 3, recordingState = "RECORDING", standbyAsrChunksDecoded = 0)
    diag.recordFrame(weakFrame, decodeSteps = 2, recordingState = "RECORDING", standbyAsrChunksDecoded = 2)
    diag.recordReadError("RECORDING")
    diag.recordRecovery("RECORDING")
    diag.recordWakeDetection(accepted = true)
    diag.recordWakeDetection(accepted = false)

    val snap = diag.snapshotAndReset()
    assertEquals(2, snap.chunks)
    assertEquals(2400L, snap.samplesCaptured)
    assertEquals(5, snap.decodeSteps)
    assertEquals(2, snap.standbyAsrChunks)
    assertEquals(1, snap.silenceChunks)
    assertEquals(1, snap.weakSpeechChunks)
    assertEquals(0, snap.goodSpeechChunks)
    assertEquals((-900).toShort(), snap.minPcm)
    assertEquals(850.toShort(), snap.maxPcm)
    assertEquals(0.008f, snap.avgRawRms, 0.0001f)
    assertEquals(0.015f, snap.peakRawRms, 0.0001f)
    assertEquals(0.120f, snap.peakProcessedRms, 0.0001f)
    assertEquals(8.0f, snap.maxGainApplied, 0.0001f)
    assertEquals(1, snap.readErrors)
    assertEquals(1, snap.recoveries)
    assertEquals(1, snap.wakeDetections)
    assertEquals(1, snap.suppressedRefractoryHits)
    assertEquals("RECORDING", snap.lastRecordingState)

    val config =
      AudioCaptureConfigSnapshot(
        audioSource = 1,
        audioSourceName = "MIC",
        sampleRateHz = 16_000,
        channelCount = 1,
        encodingName = "PCM16",
        bufferSizeBytes = 12_800,
        requestedChunkSamples = 1600,
        agcRequested = true,
        agcActive = true,
      )
    val logLine = AudioDiagnostics.formatHeartbeatLog("WAKE_WORD", "LISTENING_WAKE_WORD", config, snap)
    assertTrue(logLine.contains("src=MIC(1)"))
    assertTrue(logLine.contains("samples=2400"))
    assertTrue(logLine.contains("pcm=[-900..850]"))
    assertTrue(logLine.contains("wakeHits=1(suppr=1)"))
    assertTrue(logLine.contains("standbyAsr=2"))
    assertTrue(logLine.contains("readErr=1 recov=1"))

    val resetSnap = diag.snapshotAndReset()
    assertEquals(0, resetSnap.chunks)
    assertEquals(0L, resetSnap.samplesCaptured)
    assertEquals(0, resetSnap.readErrors)
  }

  @Test
  fun recoveryTracker_escalatesTransientErrorsReopensFatalErrorsAndResetsOnSuccess() {
    val tracker = AudioCaptureRecoveryTracker(maxConsecutiveErrorsBeforeReopen = 3, maxConsecutiveRecoveries = 2)

    assertEquals(
      AudioCaptureRecoveryTracker.RecoveryAction.RETRY_READ,
      tracker.onReadFailure(readCode = 0, isRecorderActive = true),
    )
    assertEquals(
      AudioCaptureRecoveryTracker.RecoveryAction.RETRY_READ,
      tracker.onReadFailure(readCode = 0, isRecorderActive = true),
    )
    assertEquals(
      AudioCaptureRecoveryTracker.RecoveryAction.REOPEN_RECORDER,
      tracker.onReadFailure(readCode = 0, isRecorderActive = true),
    )
    assertEquals(200L, tracker.nextBackoffMs())

    // Dead object triggers immediate reopen regardless of retry count.
    assertEquals(
      AudioCaptureRecoveryTracker.RecoveryAction.REOPEN_RECORDER,
      tracker.onReadFailure(
        readCode = AudioCaptureRecoveryTracker.ERROR_DEAD_OBJECT,
        isRecorderActive = true,
      ),
    )
    assertEquals(400L, tracker.nextBackoffMs())

    // Exceeding maxConsecutiveRecoveries aborts capture cleanly.
    assertEquals(
      AudioCaptureRecoveryTracker.RecoveryAction.ABORT_CAPTURE,
      tracker.onReadFailure(
        readCode = AudioCaptureRecoveryTracker.ERROR_DEAD_OBJECT,
        isRecorderActive = false,
      ),
    )

    tracker.onValidAudioRead()
    assertEquals(0, tracker.consecutiveReadErrors)
    assertEquals(0, tracker.consecutiveRecoveries)
  }
}
