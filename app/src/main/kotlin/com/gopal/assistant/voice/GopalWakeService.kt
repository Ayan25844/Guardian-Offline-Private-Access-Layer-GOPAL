package com.gopal.assistant.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gopal.assistant.GopalApplication
import com.gopal.assistant.MainActivity
import com.gopal.assistant.R
import com.gopal.assistant.intent.IntentParser
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground microphone service running continuous offline single-word "Gopal"
 * wake detection (GigaSpeech 3.3M KWS + speech-gated Kroko Zipformer2 standby verifier),
 * followed by streaming ASR command recognition and self-echo-gated TTS.
 */
class GopalWakeService : Service() {

  private val serviceJob = SupervisorJob()
  private val serviceScope = CoroutineScope(serviceJob + Dispatchers.Main.immediate)
  private val voiceExecutor = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "GopalVoiceThread").apply { priority = Thread.NORM_PRIORITY + 1 }
  }
  private val voiceDispatcher = voiceExecutor.asCoroutineDispatcher()

  private lateinit var runtime: AssistantRuntime
  private lateinit var engine: SherpaVoiceEngine
  private var audioLoopJob: Job? = null
  private var wakeLock: PowerManager.WakeLock? = null

  @Volatile
  private var isRunningLoop = false

  @Volatile
  private var manualCommandRequested = false

  @Volatile
  private var suppressAudioUntilMs = 0L

  @Volatile
  private var isCurrentlySpeaking = false

  override fun onCreate() {
    super.onCreate()
    runtime = (application as GopalApplication).runtime
    engine = SherpaVoiceEngine(applicationContext)
    createNotificationChannel()
    serviceScope.launch {
      runtime.ttsManager.engineLabel.collectLatest { label ->
        runtime.syncTtsLabel(label)
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP_WAKE_MODE -> {
        stopWakeLoopAndSelf()
        return START_NOT_STICKY
      }
      ACTION_TRIGGER_COMMAND -> {
        if (!hasRecordAudioPermission()) {
          reportMissingMicPermission()
          stopSelf()
          return START_NOT_STICKY
        }
        ensureForegroundStarted(getString(R.string.wake_notification_text_command))
        manualCommandRequested = true
        ensureWakeLoopRunning()
        return START_STICKY
      }
      ACTION_START_WAKE_MODE,
      null -> {
        if (!hasRecordAudioPermission()) {
          reportMissingMicPermission()
          stopSelf()
          return START_NOT_STICKY
        }
        ensureForegroundStarted(getString(R.string.wake_notification_text_idle))
        ensureWakeLoopRunning()
        return START_STICKY
      }
      else -> return START_NOT_STICKY
    }
  }

  private fun hasRecordAudioPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED

  private fun reportMissingMicPermission() {
    runtime.updateState {
      it.copy(
        status = WakeModeStatus.ERROR,
        isWakeModeActive = false,
        errorMessage = "Microphone permission is required to listen for Gopal.",
      )
    }
  }

  private fun ensureForegroundStarted(statusText: String) {
    val notification = buildNotification(statusText)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun updateNotification(statusText: String) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIFICATION_ID, buildNotification(statusText))
  }

  private fun buildNotification(statusText: String): Notification {
    val openAppIntent =
      PendingIntent.getActivity(
        this,
        1,
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopIntent =
      PendingIntent.getService(
        this,
        2,
        Intent(this, GopalWakeService::class.java).apply { action = ACTION_STOP_WAKE_MODE },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(getString(R.string.wake_notification_title))
      .setContentText(statusText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .setContentIntent(openAppIntent)
      .addAction(0, getString(R.string.action_stop_wake_mode), stopIntent)
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          getString(R.string.wake_notification_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = getString(R.string.wake_notification_channel_desc)
          setShowBadge(false)
        }
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.createNotificationChannel(channel)
    }
  }

  private fun acquireWakeLock() {
    if (wakeLock?.isHeld == true) return
    val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
    wakeLock =
      pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "com.gopal.assistant:WakeWordLock").apply {
        setReferenceCounted(false)
        acquire(60 * 60 * 1000L) // 1 hour safety ceiling for demo sessions
      }
  }

  private fun releaseWakeLock() {
    runCatching {
      if (wakeLock?.isHeld == true) {
        wakeLock?.release()
      }
    }.onFailure { t -> Log.w(TAG, "Failed to release WakeLock", t) }
    wakeLock = null
  }

  private fun ensureWakeLoopRunning() {
    if (audioLoopJob?.isActive == true) return
    acquireWakeLock()
    isRunningLoop = true
    runtime.updateState {
      it.copy(
        status = WakeModeStatus.INITIALIZING,
        isWakeModeActive = true,
        errorMessage = null,
      )
    }
    audioLoopJob = serviceScope.launch(voiceDispatcher) { runVoiceLoop() }
  }

  private suspend fun runVoiceLoop() {
    var captureSession: AudioCaptureSession? = null
    try {
      engine.initialize()
      runtime.ttsManager.awaitReady()

      val chunkSize = 1600 // 100 ms @ 16 kHz
      captureSession = openAudioCaptureSession(requestedChunkSamples = chunkSize)
      if (captureSession == null) {
        runtime.updateState {
          it.copy(
            status = WakeModeStatus.ERROR,
            isWakeModeActive = false,
            errorMessage = "Could not open the device microphone.",
          )
        }
        stopWakeLoopAndSelf()
        return
      }

      val shortBuffer = ShortArray(chunkSize)
      val floatBuffer = FloatArray(chunkSize)

      val commandTracker =
        CommandSessionTracker(
          speechRmsThreshold = SPEECH_RMS_THRESHOLD,
          noSpeechTimeoutMs = NO_SPEECH_TIMEOUT_MS,
          trailingSilenceMs = TRAILING_SILENCE_MS,
          maxCommandWindowMs = MAX_COMMAND_WINDOW_MS,
        )
      val diagnostics = AudioDiagnostics()
      val recoveryTracker = AudioCaptureRecoveryTracker()
      val speechStandbyGate = SpeechStandbyGate()
      var inCommandMode = false
      var lastHeartbeatMs = 0L
      var lastWakeTriggerMs = 0L
      var lastPartial = ""

      enterWakeListeningState()

      while (isRunningLoop) {
        val activeSession = captureSession ?: break
        val recorder = activeSession.recorder
        val readCount = recorder.read(shortBuffer, 0, chunkSize, AudioRecord.READ_BLOCKING)
        if (readCount <= 0) {
          val recState = recordingStateName(recorder)
          diagnostics.recordReadError(recState)
          val action =
            recoveryTracker.onReadFailure(
              readCode = readCount,
              isRecorderActive = recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING,
            )
          Log.w(
            TAG,
            "AudioRecord.read returned $readCount recState=$recState errCount=${recoveryTracker.consecutiveReadErrors} action=$action",
          )
          when (action) {
            AudioCaptureRecoveryTracker.RecoveryAction.RETRY_READ -> {
              delay(20)
            }
            AudioCaptureRecoveryTracker.RecoveryAction.REOPEN_RECORDER -> {
              if (!hasRecordAudioPermission()) {
                Log.e(TAG, "RECORD_AUDIO permission missing during capture recovery")
                reportMissingMicPermission()
                stopWakeLoopAndSelf()
                return
              }
              activeSession.release()
              captureSession = null
              val backoffMs = recoveryTracker.nextBackoffMs()
              Log.w(
                TAG,
                "Attempting AudioRecord recovery #${recoveryTracker.consecutiveRecoveries} after ${backoffMs}ms",
              )
              delay(backoffMs)
              val reopened = openAudioCaptureSession(requestedChunkSamples = chunkSize)
              if (reopened != null) {
                captureSession = reopened
                diagnostics.recordRecovery(recordingStateName(reopened.recorder))
                speechStandbyGate.reset()
                engine.resetKws()
                engine.resetStandbyAsr()
                Log.i(TAG, "AudioRecord recovery succeeded (${reopened.config.audioSourceName})")
              }
            }
            AudioCaptureRecoveryTracker.RecoveryAction.ABORT_CAPTURE -> {
              Log.e(TAG, "Aborting voice loop after repeated AudioRecord capture failures")
              runtime.updateState {
                it.copy(
                  status = WakeModeStatus.ERROR,
                  isWakeModeActive = false,
                  errorMessage = "Microphone capture was interrupted and could not recover.",
                )
              }
              stopWakeLoopAndSelf()
              return
            }
          }
          continue
        }

        recoveryTracker.onValidAudioRead()

        val now = SystemClock.elapsedRealtime()
        // Echo prevention: discard all audio while TTS speaks and during tail cooldown.
        if (isCurrentlySpeaking || now < suppressAudioUntilMs) {
          continue
        }

        val frame =
          AudioFrameProcessor.processPcm16(
            pcm = shortBuffer,
            count = readCount,
            outFloat = floatBuffer,
            applySpeechGain = true,
          )
        if (frame.sampleCount <= 0) {
          continue
        }

        val samples =
          if (frame.sampleCount == chunkSize) floatBuffer else floatBuffer.copyOf(frame.sampleCount)
        val processedRms = frame.processedRms
        val uiMicLevel = (processedRms * 8.0f).coerceIn(0f, 1f)

        if (manualCommandRequested && !inCommandMode) {
          manualCommandRequested = false
          inCommandMode = true
          lastPartial = ""
          commandTracker.start(now)
          Log.i(TAG, "Phase transition: WAKE_WORD -> COMMAND (manual Ask Command Now)")
          speechStandbyGate.reset()
          engine.resetKws()
          engine.resetStandbyAsr()
          engine.startCommandStream()
          enterCommandListeningState("")
          // Fall through without `continue` so the current `samples` buffer is fed immediately.
        }

        val recState = recordingStateName(recorder)
        if (!inCommandMode) {
          runtime.updateState { it.copy(micLevel = uiMicLevel) }
          val kwsStep = engine.feedKws(samples)
          val gateDecision = speechStandbyGate.processChunk(samples, frame.rawRms, now)

          var standbyPartial = ""
          var standbyMatch = WakePhraseMatcher.MatchResult.NONE
          var standbyChunksDecoded = 0
          for (chunk in gateDecision.chunksToDecode) {
            standbyChunksDecoded++
            val standbyStep = engine.feedStandbyAsr(chunk)
            standbyPartial = standbyStep.partialText
            standbyMatch =
              WakePhraseMatcher.match(
                transcript = standbyPartial,
                silenceElapsedMs = gateDecision.consecutiveSilenceMs,
                isEndpoint = standbyStep.isEndpoint,
              )
            if (standbyMatch.matched) break
          }

          diagnostics.recordFrame(
            frame = frame,
            decodeSteps = kwsStep.decodeSteps,
            recordingState = recState,
            standbyAsrChunksDecoded = standbyChunksDecoded,
          )

          val gigaKeyword = kwsStep.detectedKeyword
          val triggerSource =
            when {
              gigaKeyword != null -> "GIGA_KWS"
              standbyMatch.matched -> "KROKO_STANDBY"
              else -> null
            }

          if (triggerSource != null) {
            val triggerLabel = gigaKeyword ?: standbyMatch.canonicalPhrase
            if (now - lastWakeTriggerMs >= WAKE_REFRACTORY_MS) {
              lastWakeTriggerMs = now
              diagnostics.recordWakeDetection(accepted = true)
              inCommandMode = true
              commandTracker.start(now)
              speechStandbyGate.reset()
              engine.resetKws()

              val promoted =
                triggerSource == "KROKO_STANDBY" &&
                  standbyMatch.hasTrailingSpeech &&
                  engine.promoteStandbyToCommand()
              if (promoted) {
                lastPartial = WakePhraseMatcher.stripWakePrefix(standbyPartial)
              } else {
                engine.resetStandbyAsr()
                engine.startCommandStream()
                lastPartial = ""
              }

              Log.i(
                TAG,
                "Phase transition: WAKE_WORD -> COMMAND (source=$triggerSource wake='$triggerLabel' promoted=$promoted partial='$lastPartial')",
              )
              runtime.updateState {
                it.copy(
                  status = WakeModeStatus.LISTENING_COMMAND,
                  partialTranscript = lastPartial,
                  wakeHitsCount = it.wakeHitsCount + 1,
                  micLevel = uiMicLevel,
                )
              }
              updateNotification(getString(R.string.wake_notification_text_command))
            } else {
              diagnostics.recordWakeDetection(accepted = false)
              engine.resetStandbyAsr()
              Log.i(
                TAG,
                "Suppressed duplicate wake trigger within ${WAKE_REFRACTORY_MS}ms refractory window: source=$triggerSource label='$triggerLabel'",
              )
            }
          } else if (gateDecision.shouldResetStandbyStream) {
            engine.resetStandbyAsr()
          }

          if (now - lastHeartbeatMs >= HEARTBEAT_INTERVAL_MS) {
            lastHeartbeatMs = now
            val snapshot = diagnostics.snapshotAndReset()
            Log.i(
              TAG,
              AudioDiagnostics.formatHeartbeatLog(
                mode = "WAKE_WORD",
                phase = runtime.uiState.value.status.name,
                config = activeSession.config,
                snapshot = snapshot,
              ),
            )
          }
        } else {
          diagnostics.recordFrame(
            frame = frame,
            decodeSteps = 0,
            recordingState = recState,
          )
          if (now - lastHeartbeatMs >= HEARTBEAT_INTERVAL_MS) {
            lastHeartbeatMs = now
            val snapshot = diagnostics.snapshotAndReset()
            Log.i(
              TAG,
              AudioDiagnostics.formatHeartbeatLog(
                mode = "COMMAND",
                phase = runtime.uiState.value.status.name,
                config = activeSession.config,
                snapshot = snapshot,
              ),
            )
          }
          val step = engine.feedCommand(samples)
          val decision =
            commandTracker.evaluate(
              nowMs = now,
              partialText = step.partialText,
              sherpaEndpoint = step.isEndpoint,
              rms = processedRms,
            )
          if (decision.partialChanged) {
            lastPartial = decision.latestPartial
            Log.d(TAG, "ASR partial transcript: '$lastPartial' (sherpaEndpoint=${step.isEndpoint})")
          }

          runtime.updateState {
            it.copy(
              status = WakeModeStatus.LISTENING_COMMAND,
              partialTranscript = lastPartial,
              micLevel = uiMicLevel,
            )
          }

          if (decision.reason != null) {
            inCommandMode = false
            Log.i(
              TAG,
              "Finalizing ASR stream (reason=${decision.reason}, sherpaEndpoint=${step.isEndpoint}, heardSpeech=${decision.heardSpeech}, elapsedMs=${decision.elapsedMs}, silenceMs=${decision.silenceMs})",
            )
            val finalTranscript = engine.finishCommandStream().ifBlank { lastPartial }
            Log.i(TAG, "ASR final transcript: '$finalTranscript'")

            if (finalTranscript.isBlank()) {
              if (runtime.uiState.value.pendingConfirmation != null) {
                Log.i(TAG, "Phase transition: COMMAND -> AWAITING_CONFIRMATION (empty transcript)")
                enterAwaitingConfirmationState()
              } else {
                Log.i(TAG, "Phase transition: COMMAND -> WAKE_WORD (empty transcript)")
                speechStandbyGate.reset()
                engine.resetKws()
                engine.resetStandbyAsr()
                enterWakeListeningState()
              }
              continue
            }

            runtime.updateState {
              it.copy(
                status = WakeModeStatus.PROCESSING,
                lastHeardCommand = finalTranscript,
                partialTranscript = finalTranscript,
                micLevel = 0f,
              )
            }

            val isAwaiting = runtime.uiState.value.pendingConfirmation != null
            val parsedIntent = IntentParser.parse(finalTranscript, awaitingConfirmation = isAwaiting)
            val outcome = runtime.processTranscript(finalTranscript)
            if (outcome.ignoredAsDuplicate) {
              Log.d(TAG, "Ignored duplicate transcript: '$finalTranscript'")
              speechStandbyGate.reset()
              engine.resetKws()
              engine.resetStandbyAsr()
              enterWakeListeningState()
              continue
            }

            Log.i(
              TAG,
              "Intent parsed: $parsedIntent -> response='${outcome.spokenResponse}', stopWake=${outcome.shouldStopWakeMode}, awaitingConfirm=${outcome.awaitingConfirmation}",
            )
            speakWithEchoSuppression(outcome.spokenResponse)

            if (outcome.shouldStopWakeMode) {
              Log.i(TAG, "Phase transition: SPEAKING -> OFF (StopWakeMode)")
              stopWakeLoopAndSelf()
              return
            }

            if (outcome.awaitingConfirmation && runtime.uiState.value.pendingConfirmation != null) {
              inCommandMode = true
              lastPartial = ""
              commandTracker.start(SystemClock.elapsedRealtime() + POST_TTS_COOLDOWN_MS)
              engine.startCommandStream()
              Log.i(TAG, "Phase transition: SPEAKING -> COMMAND (awaiting Yes/No confirmation)")
              enterAwaitingConfirmationState()
            } else {
              Log.i(TAG, "Phase transition: SPEAKING -> WAKE_WORD")
              speechStandbyGate.reset()
              enterWakeListeningState()
            }
          }
        }
      }
    } catch (t: Throwable) {
      Log.e(TAG, "Error in GopalWakeService voice loop", t)
      runtime.updateState {
        it.copy(
          status = WakeModeStatus.ERROR,
          isWakeModeActive = false,
          errorMessage = t.message ?: "Voice engine error",
        )
      }
      stopWakeLoopAndSelf()
    } finally {
      captureSession?.release()
      releaseWakeLock()
    }
  }

  private fun enterWakeListeningState() {
    runtime.updateState {
      it.copy(
        status = WakeModeStatus.LISTENING_WAKE_WORD,
        isWakeModeActive = true,
        isModelsReady = true,
        partialTranscript = "",
        micLevel = 0f,
      )
    }
    updateNotification(getString(R.string.wake_notification_text_idle))
  }

  private fun enterCommandListeningState(partial: String) {
    runtime.updateState {
      it.copy(
        status = WakeModeStatus.LISTENING_COMMAND,
        isWakeModeActive = true,
        isModelsReady = true,
        partialTranscript = partial,
      )
    }
    updateNotification(getString(R.string.wake_notification_text_command))
  }

  private fun enterAwaitingConfirmationState() {
    runtime.updateState {
      it.copy(
        status = WakeModeStatus.AWAITING_CONFIRMATION,
        isWakeModeActive = true,
        isModelsReady = true,
        partialTranscript = "",
        micLevel = 0f,
      )
    }
    updateNotification(getString(R.string.wake_notification_text_confirm))
  }

  private suspend fun speakWithEchoSuppression(text: String) {
    isCurrentlySpeaking = true
    runtime.updateState {
      it.copy(
        status = WakeModeStatus.SPEAKING,
        lastSpokenResponse = text,
        micLevel = 0f,
      )
    }
    updateNotification(getString(R.string.wake_notification_text_speaking))
    Log.i(TAG, "TTS speak start: '$text'")
    try {
      runtime.ttsManager.speakAndAwait(text)
      Log.i(TAG, "TTS speak completed")
    } catch (t: Throwable) {
      Log.e(TAG, "TTS speak failed", t)
    } finally {
      isCurrentlySpeaking = false
      // Cooldown prevents speaker reverb/tail from re-triggering KWS or ASR.
      suppressAudioUntilMs = SystemClock.elapsedRealtime() + POST_TTS_COOLDOWN_MS
      engine.resetKws()
      engine.resetStandbyAsr()
    }
  }

  private fun openAudioCaptureSession(requestedChunkSamples: Int): AudioCaptureSession? {
    val sampleRate = SherpaVoiceEngine.SAMPLE_RATE
    val minBuf =
      AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    val safeMinBuf = if (minBuf > 0) minBuf else sampleRate * 2 / 5
    // >= 400 ms PCM16 mono ring buffer to prevent overruns during ASR/TTS transitions.
    val bufferSize = maxOf(safeMinBuf * 4, sampleRate * 2 * 2 / 5)
    // Prefer AudioSource.MIC so Vivo OriginOS hardware gain & AGC engage cleanly; fall back to VOICE_RECOGNITION.
    val sources =
      listOf(
        MediaRecorder.AudioSource.MIC to "MIC",
        MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
      )
    val agcAvailable = runCatching { AutomaticGainControl.isAvailable() }.getOrDefault(false)

    for ((source, sourceName) in sources) {
      val candidate =
        runCatching {
          AudioRecord(
            source,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
          )
        }.onFailure { t -> Log.w(TAG, "AudioRecord($sourceName/$source) ctor failed", t) }.getOrNull()

      if (candidate == null || candidate.state != AudioRecord.STATE_INITIALIZED) {
        Log.w(TAG, "AudioRecord($sourceName/$source) failed to initialize (state=${candidate?.state})")
        runCatching { candidate?.release() }
        continue
      }

      runCatching { candidate.startRecording() }
        .onFailure { t -> Log.w(TAG, "AudioRecord($sourceName/$source) startRecording failed", t) }

      if (candidate.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
        Log.w(
          TAG,
          "AudioRecord($sourceName/$source) did not enter RECORDSTATE_RECORDING (state=${candidate.recordingState})",
        )
        runCatching { candidate.release() }
        continue
      }

      val agc =
        if (agcAvailable) {
          runCatching {
            AutomaticGainControl.create(candidate.audioSessionId)?.apply { enabled = true }
          }.onFailure { t ->
            Log.w(TAG, "AutomaticGainControl setup failed for $sourceName", t)
          }.getOrNull()
        } else {
          null
        }

      val config =
        AudioCaptureConfigSnapshot(
          audioSource = source,
          audioSourceName = sourceName,
          sampleRateHz = candidate.sampleRate,
          channelCount = candidate.channelCount,
          encodingName =
            if (candidate.audioFormat == AudioFormat.ENCODING_PCM_16BIT) {
              "PCM16"
            } else {
              "FMT_${candidate.audioFormat}"
            },
          bufferSizeBytes = bufferSize,
          requestedChunkSamples = requestedChunkSamples,
          agcRequested = agcAvailable,
          agcActive = agc?.enabled == true,
        )
      Log.i(
        TAG,
        "Opened AudioRecord: src=${config.audioSourceName}(${config.audioSource}) " +
          "fmt=${config.sampleRateHz}Hz/${config.channelCount}ch/${config.encodingName} " +
          "buf=${config.bufferSizeBytes}B chunk=${config.requestedChunkSamples} " +
          "agc=${config.agcRequested}/${config.agcActive} recState=${recordingStateName(candidate)}",
      )
      return AudioCaptureSession(recorder = candidate, agc = agc, config = config)
    }
    return null
  }

  private fun recordingStateName(recorder: AudioRecord): String =
    when (recorder.recordingState) {
      AudioRecord.RECORDSTATE_RECORDING -> "RECORDING"
      AudioRecord.RECORDSTATE_STOPPED -> "STOPPED"
      else -> "STATE_${recorder.recordingState}"
    }

  private class AudioCaptureSession(
    val recorder: AudioRecord,
    private val agc: AutomaticGainControl?,
    val config: AudioCaptureConfigSnapshot,
  ) {
    fun release() {
      runCatching { agc?.release() }
        .onFailure { t -> Log.w(TAG, "Error releasing AutomaticGainControl", t) }
      runCatching {
        if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
          recorder.stop()
        }
        recorder.release()
      }.onFailure { t -> Log.w(TAG, "Error releasing AudioRecord", t) }
    }
  }

  private fun stopWakeLoopAndSelf() {
    isRunningLoop = false
    manualCommandRequested = false
    runtime.ttsManager.stop()
    audioLoopJob?.cancel()
    audioLoopJob = null
    releaseWakeLock()
    runtime.updateState {
      it.copy(
        status = WakeModeStatus.OFF,
        isWakeModeActive = false,
        partialTranscript = "",
        micLevel = 0f,
      )
    }
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    isRunningLoop = false
    audioLoopJob?.cancel()
    releaseWakeLock()
    serviceScope.cancel()
    voiceExecutor.execute {
      engine.release()
    }
    voiceExecutor.shutdown()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    const val ACTION_START_WAKE_MODE = "com.gopal.assistant.action.START_WAKE_MODE"
    const val ACTION_STOP_WAKE_MODE = "com.gopal.assistant.action.STOP_WAKE_MODE"
    const val ACTION_TRIGGER_COMMAND = "com.gopal.assistant.action.TRIGGER_COMMAND"

    private const val TAG = "GopalWakeService"
    private const val CHANNEL_ID = "gopal_wake_channel"
    private const val NOTIFICATION_ID = 1001

    private const val SPEECH_RMS_THRESHOLD = 0.02f
    private const val HEARTBEAT_INTERVAL_MS = 3_000L
    private const val WAKE_REFRACTORY_MS = 1_200L
    private const val NO_SPEECH_TIMEOUT_MS = 5_000L
    private const val TRAILING_SILENCE_MS = 2_000L
    private const val MAX_COMMAND_WINDOW_MS = 10_000L
    private const val POST_TTS_COOLDOWN_MS = 500L
  }
}

internal enum class CommandFinalizationReason {
  SHERPA_ENDPOINT,
  NO_SPEECH_TIMEOUT,
  TRAILING_SILENCE_TIMEOUT,
  MAX_WINDOW_TIMEOUT,
}

internal data class CommandEvaluation(
  val reason: CommandFinalizationReason?,
  val latestPartial: String,
  val partialChanged: Boolean,
  val heardSpeech: Boolean,
  val elapsedMs: Long,
  val silenceMs: Long,
)

/**
 * Pure state tracker separating command-window no-speech timeout, post-speech trailing silence,
 * Sherpa endpointing, and hard max-window ceiling so transitions can be unit-tested cleanly.
 */
internal class CommandSessionTracker(
  private val speechRmsThreshold: Float,
  private val noSpeechTimeoutMs: Long,
  private val trailingSilenceMs: Long,
  private val maxCommandWindowMs: Long,
) {
  private var commandStartMs = 0L
  private var lastActivityMs = 0L
  private var heardAnySpeech = false
  private var lastPartial = ""

  fun start(nowMs: Long) {
    commandStartMs = nowMs
    lastActivityMs = nowMs
    heardAnySpeech = false
    lastPartial = ""
  }

  fun evaluate(
    nowMs: Long,
    partialText: String,
    sherpaEndpoint: Boolean,
    rms: Float,
  ): CommandEvaluation {
    val trimmed = partialText.trim()
    val partialChanged = trimmed.isNotEmpty() && trimmed != lastPartial
    if (partialChanged) {
      lastPartial = trimmed
      lastActivityMs = nowMs
      heardAnySpeech = true
    } else if (rms > speechRmsThreshold) {
      lastActivityMs = nowMs
    }

    val elapsedMs = (nowMs - commandStartMs).coerceAtLeast(0L)
    val silenceMs = (nowMs - lastActivityMs).coerceAtLeast(0L)

    val reason =
      when {
        sherpaEndpoint -> CommandFinalizationReason.SHERPA_ENDPOINT
        !heardAnySpeech && elapsedMs >= noSpeechTimeoutMs ->
          CommandFinalizationReason.NO_SPEECH_TIMEOUT
        heardAnySpeech && silenceMs >= trailingSilenceMs ->
          CommandFinalizationReason.TRAILING_SILENCE_TIMEOUT
        elapsedMs >= maxCommandWindowMs -> CommandFinalizationReason.MAX_WINDOW_TIMEOUT
        else -> null
      }

    return CommandEvaluation(
      reason = reason,
      latestPartial = lastPartial,
      partialChanged = partialChanged,
      heardSpeech = heardAnySpeech,
      elapsedMs = elapsedMs,
      silenceMs = silenceMs,
    )
  }
}

internal data class KwsHeartbeatSnapshot(
  val chunks: Int,
  val decodeSteps: Int,
  val avgRms: Float,
  val peakRms: Float,
)

internal class KwsHeartbeatStats {
  private var chunks = 0
  private var decodeSteps = 0
  private var sumRms = 0f
  private var peakRms = 0f

  fun record(rms: Float, decodeSteps: Int) {
    chunks++
    this.decodeSteps += decodeSteps
    sumRms += rms
    if (rms > peakRms) peakRms = rms
  }

  fun snapshotAndReset(): KwsHeartbeatSnapshot {
    val avg = if (chunks > 0) sumRms / chunks else 0f
    val snap =
      KwsHeartbeatSnapshot(
        chunks = chunks,
        decodeSteps = decodeSteps,
        avgRms = avg,
        peakRms = peakRms,
      )
    chunks = 0
    decodeSteps = 0
    sumRms = 0f
    peakRms = 0f
    return snap
  }
}
