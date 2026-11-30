package com.gopal.assistant.voice

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

/**
 * Pure configuration and vocabulary validator for offline Sherpa-ONNX KWS.
 */
internal object KwsConfigSpec {
  const val SAMPLE_RATE = 16_000
  const val FEATURE_DIM = 80
  const val MAX_ACTIVE_PATHS = 12
  // Empirical sweep on GigaSpeech 3.3M + Indian English TTS showed score=1.0 outperforms 2.0.
  const val KEYWORDS_SCORE = 1.0f
  const val KEYWORDS_THRESHOLD = 0.18f
  const val NUM_TRAILING_BLANKS = 1

  fun validateKeywordLines(keywordLines: List<String>, validTokens: Set<String>): List<String> {
    val invalid = mutableListOf<String>()
    for (rawLine in keywordLines) {
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) continue
      val tokens =
        trimmed
          .split(Regex("\\s+"))
          .filter { !it.startsWith(":") && !it.startsWith("#") && !it.startsWith("@") }
      if (tokens.isEmpty()) {
        invalid.add("<empty:$trimmed>")
        continue
      }
      for (tok in tokens) {
        if (tok !in validTokens) {
          invalid.add("$tok in '$trimmed'")
        }
      }
    }
    return invalid
  }
}

/**
 * Thread-confined Sherpa-ONNX engine managing both:
 * 1) GigaSpeech 3.3M FP32 KeywordSpotter ("Gopal")
 * 2) Streaming English Zipformer2 Kroko OnlineRecognizer (speech-gated standby verifier & command ASR)
 *
 * All native calls must execute sequentially on the caller's single worker thread.
 */
class SherpaVoiceEngine(private val context: Context) {

  data class KwsStep(
    val detectedKeyword: String?,
    val decodeSteps: Int,
  )

  data class CommandStep(
    val partialText: String,
    val isEndpoint: Boolean,
  )

  private var keywordSpotter: KeywordSpotter? = null
  private var kwsStream: OnlineStream? = null

  private var recognizer: OnlineRecognizer? = null
  private var standbyStream: OnlineStream? = null
  private var asrStream: OnlineStream? = null

  val isInitialized: Boolean
    get() = keywordSpotter != null && recognizer != null

  fun initialize() {
    if (isInitialized) return
    val assets = context.assets
    validateKwsAssets(assets)

    Log.i(
      TAG,
      "Initializing Sherpa-ONNX KWS (GigaSpeech 3.3M FP32, score=${KwsConfigSpec.KEYWORDS_SCORE}, threshold=${KwsConfigSpec.KEYWORDS_THRESHOLD}, paths=${KwsConfigSpec.MAX_ACTIVE_PATHS})…",
    )
    val kwsConfig =
      KeywordSpotterConfig(
        featConfig =
          FeatureConfig(
            sampleRate = KwsConfigSpec.SAMPLE_RATE,
            featureDim = KwsConfigSpec.FEATURE_DIM,
          ),
        modelConfig =
          OnlineModelConfig(
            transducer =
              OnlineTransducerModelConfig(
                encoder = "$KWS_DIR/encoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                decoder = "$KWS_DIR/decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                joiner = "$KWS_DIR/joiner-epoch-12-avg-2-chunk-16-left-64.onnx",
              ),
            tokens = "$KWS_DIR/tokens.txt",
            numThreads = 2,
            debug = false,
            modelType = "zipformer2",
          ),
        maxActivePaths = KwsConfigSpec.MAX_ACTIVE_PATHS,
        keywordsFile = "$KWS_DIR/keywords.txt",
        keywordsScore = KwsConfigSpec.KEYWORDS_SCORE,
        keywordsThreshold = KwsConfigSpec.KEYWORDS_THRESHOLD,
        numTrailingBlanks = KwsConfigSpec.NUM_TRAILING_BLANKS,
      )
    val kws = KeywordSpotter(assetManager = assets, config = kwsConfig)
    keywordSpotter = kws
    kwsStream = kws.createStream("")

    Log.i(TAG, "Initializing Sherpa-ONNX Streaming ASR (Zipformer2 Kroko EN)…")
    val asrConfig =
      OnlineRecognizerConfig(
        featConfig =
          FeatureConfig(
            sampleRate = KwsConfigSpec.SAMPLE_RATE,
            featureDim = KwsConfigSpec.FEATURE_DIM,
          ),
        modelConfig =
          OnlineModelConfig(
            transducer =
              OnlineTransducerModelConfig(
                encoder = "$ASR_DIR/encoder.onnx",
                decoder = "$ASR_DIR/decoder.onnx",
                joiner = "$ASR_DIR/joiner.onnx",
              ),
            tokens = "$ASR_DIR/tokens.txt",
            numThreads = 2,
            debug = false,
            modelType = "zipformer2",
          ),
        enableEndpoint = true,
        endpointConfig =
          EndpointConfig(
            // Do not terminate while the user is still preparing to speak.
            rule1 =
              EndpointRule(
                mustContainNonSilence = false,
                minTrailingSilence = 5.0f,
                minUtteranceLength = 0.0f,
              ),
            // Allow natural pauses between words without clipping commands mid-utterance.
            rule2 =
              EndpointRule(
                mustContainNonSilence = true,
                minTrailingSilence = 1.8f,
                minUtteranceLength = 0.0f,
              ),
            // Hard cap for a single spoken command utterance.
            rule3 =
              EndpointRule(
                mustContainNonSilence = false,
                minTrailingSilence = 0.0f,
                minUtteranceLength = 12.0f,
              ),
          ),
        decodingMethod = "modified_beam_search",
        maxActivePaths = 4,
      )
    recognizer = OnlineRecognizer(assetManager = assets, config = asrConfig)
    standbyStream = recognizer?.createStream("")
    Log.i(TAG, "Sherpa-ONNX KWS and Streaming ASR ready (standby speech verifier armed).")
  }

  private fun validateKwsAssets(assets: android.content.res.AssetManager) {
    runCatching {
      val tokenSet =
        assets.open("$KWS_DIR/tokens.txt").bufferedReader().useLines { lines ->
          lines
            .mapNotNull { it.trim().split(Regex("\\s+")).firstOrNull()?.takeIf(String::isNotEmpty) }
            .toSet()
        }
      val keywordLines =
        assets.open("$KWS_DIR/keywords.txt").bufferedReader().use { it.readLines() }
      val invalid = KwsConfigSpec.validateKeywordLines(keywordLines, tokenSet)
      if (invalid.isNotEmpty()) {
        Log.e(TAG, "Invalid tokens in keywords.txt: $invalid")
      } else {
        Log.i(TAG, "Verified ${keywordLines.count { it.isNotBlank() }} KWS phrase entries against ${tokenSet.size} tokens.")
      }
    }.onFailure { t -> Log.w(TAG, "Could not pre-validate KWS assets", t) }
  }

  fun feedKws(samples: FloatArray): KwsStep {
    val kws = keywordSpotter ?: return KwsStep(detectedKeyword = null, decodeSteps = 0)
    val stream = kwsStream ?: return KwsStep(detectedKeyword = null, decodeSteps = 0)
    stream.acceptWaveform(samples, SAMPLE_RATE)

    var steps = 0
    while (kws.isReady(stream)) {
      kws.decode(stream)
      steps++
      val result = kws.getResult(stream)
      val keyword = result.keyword.trim()
      if (keyword.isNotEmpty()) {
        val ts = result.timestamps.joinToString(",") { "%.2f".format(it) }
        Log.i(
          TAG,
          "KWS MATCH keyword='$keyword' tokens=[${result.tokens.joinToString(" ")}] timestamps=[$ts] steps=$steps",
        )
        kws.reset(stream)
        return KwsStep(detectedKeyword = keyword, decodeSteps = steps)
      }
    }
    return KwsStep(detectedKeyword = null, decodeSteps = steps)
  }

  fun resetKws() {
    val kws = keywordSpotter ?: return
    val oldStream = kwsStream
    if (oldStream != null) {
      kws.reset(oldStream)
      oldStream.release()
    }
    kwsStream = kws.createStream("")
    Log.i(TAG, "Recreated clean KWS stream")
  }

  /**
   * Feeds a speech-gated standby chunk through the already-loaded Kroko recognizer.
   * Reuses the command model in RAM with zero extra model memory footprint.
   */
  fun feedStandbyAsr(samples: FloatArray): CommandStep {
    val rec = recognizer ?: return CommandStep("", isEndpoint = false)
    val stream =
      standbyStream
        ?: rec.createStream("").also {
          standbyStream = it
        }
    stream.acceptWaveform(samples, SAMPLE_RATE)
    while (rec.isReady(stream)) {
      rec.decode(stream)
    }
    val partial = rec.getResult(stream).text.trim()
    val endpoint = rec.isEndpoint(stream)
    return CommandStep(partialText = partial, isEndpoint = endpoint)
  }

  fun resetStandbyAsr() {
    val rec = recognizer ?: return
    runCatching { standbyStream?.release() }
    standbyStream = rec.createStream("")
  }

  /**
   * Promotes an active standby stream containing one-breath trailing speech
   * (e.g. "Gopal, what time is it") directly to the command ASR stream.
   */
  fun promoteStandbyToCommand(): Boolean {
    val activeStandby = standbyStream ?: return false
    val rec = recognizer ?: return false
    runCatching { asrStream?.release() }
    asrStream = activeStandby
    standbyStream = rec.createStream("")
    return true
  }

  fun startCommandStream() {
    val rec = recognizer ?: return
    asrStream?.release()
    asrStream = rec.createStream("")
  }

  fun feedCommand(samples: FloatArray): CommandStep {
    val rec = recognizer ?: return CommandStep("", isEndpoint = false)
    val stream = asrStream ?: return CommandStep("", isEndpoint = false)
    stream.acceptWaveform(samples, SAMPLE_RATE)
    while (rec.isReady(stream)) {
      rec.decode(stream)
    }
    val partial = rec.getResult(stream).text.trim()
    val endpoint = rec.isEndpoint(stream)
    return CommandStep(partialText = partial, isEndpoint = endpoint)
  }

  fun finishCommandStream(): String {
    val rec = recognizer ?: return ""
    val stream = asrStream ?: return ""
    val tail = FloatArray(SAMPLE_RATE / 4) // 250ms zero padding before inputFinished()
    stream.acceptWaveform(tail, SAMPLE_RATE)
    stream.inputFinished()
    while (rec.isReady(stream)) {
      rec.decode(stream)
    }
    val finalText = rec.getResult(stream).text.trim()
    stream.release()
    asrStream = null
    return finalText
  }

  fun release() {
    runCatching { asrStream?.release() }
    asrStream = null
    runCatching { standbyStream?.release() }
    standbyStream = null
    runCatching { kwsStream?.release() }
    kwsStream = null
    runCatching { recognizer?.release() }
    recognizer = null
    runCatching { keywordSpotter?.release() }
    keywordSpotter = null
  }

  companion object {
    const val SAMPLE_RATE = KwsConfigSpec.SAMPLE_RATE
    private const val TAG = "SherpaVoiceEngine"
    private const val KWS_DIR = "sherpa-onnx-kws"
    private const val ASR_DIR = "sherpa-onnx-asr"
  }
}
