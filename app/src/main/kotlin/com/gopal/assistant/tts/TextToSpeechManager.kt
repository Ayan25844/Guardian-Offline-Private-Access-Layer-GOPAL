package com.gopal.assistant.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Offline-first Android TextToSpeech manager with suspendable utterance completion
 * so the voice pipeline can reliably mute ASR/KWS while GOPAL is speaking.
 */
class TextToSpeechManager(context: Context) {

  private val appContext = context.applicationContext
  private val _isReady = MutableStateFlow(false)
  val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

  private val _isSpeaking = MutableStateFlow(false)
  val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

  private val _engineLabel = MutableStateFlow("Initializing TTS…")
  val engineLabel: StateFlow<String> = _engineLabel.asStateFlow()

  private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
  private val initLatch = CompletableDeferred<Boolean>()

  @Volatile
  private var tts: TextToSpeech? = null

  @Volatile
  private var speechRate: Float = 0.92f

  init {
    tts =
      TextToSpeech(appContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
          val engine = tts
          if (engine != null) {
            configureLocale(engine)
            engine.setSpeechRate(speechRate)
            engine.setOnUtteranceProgressListener(
              object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                  _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                  _isSpeaking.value = false
                  if (utteranceId != null) {
                    pendingUtterances.remove(utteranceId)?.complete(Unit)
                  }
                }

                @Deprecated("Deprecated in API 21")
                override fun onError(utteranceId: String?) {
                  _isSpeaking.value = false
                  if (utteranceId != null) {
                    pendingUtterances.remove(utteranceId)?.complete(Unit)
                  }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                  Log.w(TAG, "TTS utterance error code=$errorCode id=$utteranceId")
                  _isSpeaking.value = false
                  if (utteranceId != null) {
                    pendingUtterances.remove(utteranceId)?.complete(Unit)
                  }
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                  _isSpeaking.value = false
                  if (utteranceId != null) {
                    pendingUtterances.remove(utteranceId)?.complete(Unit)
                  }
                }
              }
            )
            _isReady.value = true
            initLatch.complete(true)
          } else {
            _engineLabel.value = "TTS unavailable"
            initLatch.complete(false)
          }
        } else {
          Log.e(TAG, "TextToSpeech init failed with status=$status")
          _engineLabel.value = "TTS unavailable ($status)"
          _isReady.value = false
          initLatch.complete(false)
        }
      }
  }

  private fun configureLocale(engine: TextToSpeech) {
    val candidates = listOf(Locale.Builder().setLanguage("en").setRegion("IN").build(), Locale.US, Locale.ENGLISH)
    var chosen: Locale? = null
    for (locale in candidates) {
      val result = engine.isLanguageAvailable(locale)
      if (result >= TextToSpeech.LANG_AVAILABLE) {
        engine.language = locale
        chosen = locale
        break
      }
    }
    val offlineNotice =
      chosen?.let { loc ->
        val features = runCatching { engine.voice?.features }.getOrNull().orEmpty()
        val offline = !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        "${engine.defaultEngine.substringAfterLast('.')} (${loc.toLanguageTag()}, offline=$offline)"
      } ?: "Default voice"
    _engineLabel.value = offlineNotice
    Log.i(TAG, "Configured TTS: $offlineNotice")
  }

  suspend fun awaitReady(timeoutMs: Long = 4_000L): Boolean {
    if (_isReady.value) return true
    return withTimeoutOrNull(timeoutMs) { initLatch.await() } ?: false
  }

  /**
   * Speaks [text] using offline-preferred network-free TTS params when supported,
   * and suspends until playback finishes (bounded by a safe timeout).
   */
  suspend fun speakAndAwait(text: String, timeoutMs: Long = 15_000L) {
    if (text.isBlank()) return
    val ready = awaitReady()
    val engine = tts
    if (!ready || engine == null) {
      Log.w(TAG, "Skipping TTS speak because engine is not ready")
      return
    }

    val utteranceId = UUID.randomUUID().toString()
    val deferred = CompletableDeferred<Unit>()
    pendingUtterances[utteranceId] = deferred

    val params =
      Bundle().apply {
        putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_MUSIC)
        // Prefer offline synthesis; if the voice lacks offline data, Android falls back cleanly.
        putString(TextToSpeech.Engine.KEY_FEATURE_NETWORK_TIMEOUT_MS, "0")
      }

    _isSpeaking.value = true
    val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    if (result != TextToSpeech.SUCCESS) {
      _isSpeaking.value = false
      pendingUtterances.remove(utteranceId)?.complete(Unit)
      return
    }

    withTimeoutOrNull(timeoutMs) { deferred.await() }
    pendingUtterances.remove(utteranceId)
    _isSpeaking.value = false
  }

  fun stop() {
    _isSpeaking.value = false
    runCatching { tts?.stop() }
    pendingUtterances.values.forEach { it.complete(Unit) }
    pendingUtterances.clear()
  }

  fun release() {
    stop()
    runCatching { tts?.shutdown() }
    tts = null
    _isReady.value = false
  }

  companion object {
    private const val TAG = "GopalTTS"
  }
}
