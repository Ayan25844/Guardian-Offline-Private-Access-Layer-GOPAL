package com.gopal.assistant.actions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log

/**
 * Resolves spoken app names against installed launcher activities and opens them safely.
 */
class AppLauncher(private val context: Context) {

  data class AppCandidate(
    val label: String,
    val packageName: String,
  )

  fun findApp(query: String): AppCandidate? {
    val installed = queryInstalledApps()
    return matchBestApp(query, installed)
  }

  fun launchApp(candidate: AppCandidate): Boolean {
    val launchIntent =
      context.packageManager.getLaunchIntentForPackage(candidate.packageName)?.apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
      } ?: return false

    return runCatching {
      context.startActivity(launchIntent)
      true
    }.onFailure { t -> Log.e(TAG, "Failed to launch ${candidate.packageName}", t) }.getOrDefault(false)
  }

  private fun queryInstalledApps(): List<AppCandidate> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved =
      pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
    return resolved
      .mapNotNull { info ->
        val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
        if (pkg == context.packageName) return@mapNotNull null
        val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
        if (label.isEmpty()) return@mapNotNull null
        AppCandidate(label = label, packageName = pkg)
      }
      .distinctBy { it.packageName }
  }

  companion object {
    private const val TAG = "AppLauncher"

    private val aliasMap: Map<String, List<String>> =
      mapOf(
        "dialer" to listOf("phone", "dialer", "call"),
        "phone" to listOf("phone", "dialer", "contacts"),
        "sms" to listOf("messages", "messaging", "sms"),
        "messages" to listOf("messages", "messaging"),
        "message" to listOf("messages", "messaging"),
        "whatsapp" to listOf("whatsapp"),
        "youtube" to listOf("youtube"),
        "camera" to listOf("camera"),
        "settings" to listOf("settings"),
        "clock" to listOf("clock", "alarm"),
        "alarm" to listOf("clock", "alarm"),
        "browser" to listOf("chrome", "browser", "internet"),
        "chrome" to listOf("chrome"),
        "contacts" to listOf("contacts", "phone"),
        "gallery" to listOf("gallery", "photos", "albums"),
        "photos" to listOf("photos", "gallery", "albums"),
        "calculator" to listOf("calculator"),
        "calendar" to listOf("calendar"),
      )

    internal fun matchBestApp(rawQuery: String, candidates: List<AppCandidate>): AppCandidate? {
      val normalizedQuery = rawQuery.lowercase().trim()
      if (normalizedQuery.isBlank() || candidates.isEmpty()) return null

      val searchTerms = buildList {
        add(normalizedQuery)
        aliasMap[normalizedQuery]?.forEach { add(it) }
      }.distinct()

      // 1. Exact label match
      for (term in searchTerms) {
        candidates.firstOrNull { it.label.lowercase() == term }?.let { return it }
      }

      // 2. Prefix match
      for (term in searchTerms) {
        candidates.firstOrNull { it.label.lowercase().startsWith(term) }?.let { return it }
      }

      // 3. Word-contains match
      for (term in searchTerms) {
        candidates.firstOrNull { it.label.lowercase().contains(term) }?.let { return it }
      }

      // 4. Conservative edit distance <= 2 for queries >= 4 chars
      if (normalizedQuery.length >= 4) {
        val best =
          candidates
            .map { it to levenshtein(normalizedQuery, it.label.lowercase()) }
            .filter { (_, dist) -> dist <= 2 }
            .minByOrNull { (_, dist) -> dist }
        if (best != null) return best.first
      }

      return null
    }

    internal fun levenshtein(a: String, b: String): Int {
      if (a == b) return 0
      if (a.isEmpty()) return b.length
      if (b.isEmpty()) return a.length
      var prev = IntArray(b.length + 1) { it }
      var curr = IntArray(b.length + 1)
      for (i in a.indices) {
        curr[0] = i + 1
        for (j in b.indices) {
          val cost = if (a[i] == b[j]) 0 else 1
          curr[j + 1] = minOf(curr[j] + 1, prev[j + 1] + 1, prev[j] + cost)
        }
        val tmp = prev
        prev = curr
        curr = tmp
      }
      return prev[b.length]
    }
  }
}
