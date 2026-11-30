package com.gopal.assistant.accessibility

/**
 * Pure Kotlin helper that converts accessibility node snapshots into a concise,
 * privacy-safe spoken summary (redacting password nodes and deduplicating boilerplate).
 */
object ScreenTextExtractor {

  data class NodeSnapshot(
    val text: String,
    val isPassword: Boolean,
    val isVisible: Boolean,
  )

  fun summarize(
    nodes: List<NodeSnapshot>,
    maxSegments: Int = 12,
    maxChars: Int = 340,
  ): String {
    val seen = LinkedHashSet<String>()
    val selected = mutableListOf<String>()
    var totalChars = 0

    for (node in nodes) {
      if (node.isPassword || !node.isVisible) continue
      val cleaned = node.text.replace(Regex("\\s+"), " ").trim()
      if (cleaned.length < 2) continue
      val key = cleaned.lowercase()
      if (!seen.add(key)) continue
      if (totalChars + cleaned.length > maxChars && selected.isNotEmpty()) break
      selected.add(cleaned)
      totalChars += cleaned.length + 2
      if (selected.size >= maxSegments) break
    }

    return selected.joinToString(". ")
  }
}
