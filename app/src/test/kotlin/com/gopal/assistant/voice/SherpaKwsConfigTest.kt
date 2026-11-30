package com.gopal.assistant.voice

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SherpaKwsConfigTest {

  private fun resolveKwsAssetsDir(): File =
    listOf(
      File("app/src/main/assets/sherpa-onnx-kws"),
      File("src/main/assets/sherpa-onnx-kws"),
    ).first { it.isDirectory }

  @Test
  fun kwsAssets_allKeywordsUseValidSingleWordGopalTokensFromModelVocabulary() {
    val assetsDir = resolveKwsAssetsDir()
    val tokensFile = File(assetsDir, "tokens.txt")
    val keywordsFile = File(assetsDir, "keywords.txt")
    assertTrue("tokens.txt must exist", tokensFile.isFile)
    assertTrue("keywords.txt must exist", keywordsFile.isFile)

    val tokenIds =
      tokensFile.readLines(Charsets.UTF_8).mapNotNull { line ->
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size >= 2) parts[0] to parts[1].toIntOrNull() else null
      }.toMap()

    val validTokens = tokenIds.keys
    val keywordLines = keywordsFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
    assertTrue("keywords.txt must contain at least one Gopal phrase", keywordLines.isNotEmpty())
    assertTrue(
      "Legacy Hey Gopal tokens must be removed",
      keywordLines.none { it.contains("▁HE") },
    )
    assertTrue(
      "All keyword entries must map to @Gopal display label",
      keywordLines.all { it.trim().endsWith("@Gopal") },
    )

    val invalid = KwsConfigSpec.validateKeywordLines(keywordLines, validTokens)
    assertTrue("All keyword tokens must exist in tokens.txt, invalid=$invalid", invalid.isEmpty())

    // Verify exact GigaSpeech BPE token IDs for single-word "Gopal" variants.
    assertEquals(144, tokenIds["▁GO"])
    assertEquals(26, tokenIds["P"])
    assertEquals(37, tokenIds["AL"])
    assertEquals(134, tokenIds["▁PA"])
    assertEquals(33, tokenIds["L"])
    assertEquals(210, tokenIds["OL"])
    assertEquals(150, tokenIds["▁PO"])
    assertEquals(25, tokenIds["A"])
    assertEquals(34, tokenIds["B"])
    assertEquals(131, tokenIds["EL"])
  }

  @Test
  fun kwsConfigSpec_usesSingleWordBalancedScoreThresholdAnd16kHzAudio() {
    assertEquals(16_000, KwsConfigSpec.SAMPLE_RATE)
    assertEquals(80, KwsConfigSpec.FEATURE_DIM)
    assertEquals(1.0f, KwsConfigSpec.KEYWORDS_SCORE, 0.0001f)
    assertTrue(KwsConfigSpec.KEYWORDS_THRESHOLD in 0.12f..0.25f)
    assertTrue(KwsConfigSpec.MAX_ACTIVE_PATHS >= 8)
    assertFalse("Threshold must not collapse to zero", KwsConfigSpec.KEYWORDS_THRESHOLD <= 0.05f)
  }

  @Test
  fun kwsHeartbeatStats_tracksPeakAvgRmsAndResetsWindow() {
    val stats = KwsHeartbeatStats()
    stats.record(rms = 0.01f, decodeSteps = 1)
    stats.record(rms = 0.05f, decodeSteps = 2)

    val snap = stats.snapshotAndReset()
    assertEquals(2, snap.chunks)
    assertEquals(3, snap.decodeSteps)
    assertEquals(0.03f, snap.avgRms, 0.0001f)
    assertEquals(0.05f, snap.peakRms, 0.0001f)

    val emptyAfterReset = stats.snapshotAndReset()
    assertEquals(0, emptyAfterReset.chunks)
    assertEquals(0, emptyAfterReset.decodeSteps)
  }
}
