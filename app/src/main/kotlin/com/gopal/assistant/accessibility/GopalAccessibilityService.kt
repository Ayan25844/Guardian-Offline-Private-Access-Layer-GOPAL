package com.gopal.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User-authorized AccessibilityService supporting:
 * - Reading visible non-password screen text aloud
 * - Safe Back and Home global navigation
 * - Basic hands-free scrolling on the active external screen
 */
class GopalAccessibilityService : AccessibilityService() {

  override fun onServiceConnected() {
    super.onServiceConnected()
    instance = this
    _isConnected.value = true
    Log.i(TAG, "GopalAccessibilityService connected")
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    val root = rootInActiveWindow ?: return
    val pkg = root.packageName?.toString().orEmpty()
    if (pkg.isBlank() || pkg == packageName || pkg == "com.android.systemui") return

    val summary = extractSummary(root)
    if (summary.isNotBlank()) {
      lastExternalPackage = pkg
      lastExternalSummary = summary
    }
  }

  override fun onInterrupt() {
    Log.w(TAG, "GopalAccessibilityService interrupted")
  }

  override fun onDestroy() {
    if (instance === this) {
      instance = null
    }
    _isConnected.value = false
    super.onDestroy()
  }

  private fun extractSummary(root: AccessibilityNodeInfo): String {
    val collected = mutableListOf<ScreenTextExtractor.NodeSnapshot>()
    collectNodes(root, depth = 0, out = collected)
    return ScreenTextExtractor.summarize(collected)
  }

  private fun collectNodes(
    node: AccessibilityNodeInfo?,
    depth: Int,
    out: MutableList<ScreenTextExtractor.NodeSnapshot>,
  ) {
    if (node == null || depth > MAX_DEPTH || out.size >= MAX_NODES) return

    val text =
      node.text?.toString()?.takeIf { it.isNotBlank() }
        ?: node.contentDescription?.toString()?.takeIf { it.isNotBlank() }

    if (text != null) {
      out.add(
        ScreenTextExtractor.NodeSnapshot(
          text = text,
          isPassword = node.isPassword,
          isVisible = node.isVisibleToUser,
        )
      )
    }

    for (i in 0 until node.childCount) {
      if (out.size >= MAX_NODES) break
      collectNodes(node.getChild(i), depth + 1, out)
    }
  }

  private fun findFirstScrollable(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
    if (node == null || depth > MAX_DEPTH) return null
    if (node.isScrollable && node.isVisibleToUser) return node
    for (i in 0 until node.childCount) {
      val found = findFirstScrollable(node.getChild(i), depth + 1)
      if (found != null) return found
    }
    return null
  }

  companion object {
    private const val TAG = "GopalAccessibility"
    private const val MAX_DEPTH = 18
    private const val MAX_NODES = 220

    @Volatile
    private var instance: GopalAccessibilityService? = null

    @Volatile
    private var lastExternalSummary: String = ""

    @Volatile
    private var lastExternalPackage: String = ""

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    fun isEnabled(context: Context): Boolean {
      if (instance != null) return true
      val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        ?: return false
      val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
      return enabled.any { it.resolveInfo?.serviceInfo?.packageName == context.packageName }
    }

    fun readScreenText(context: Context): String? {
      val service = instance ?: return null
      val liveRoot = service.rootInActiveWindow
      val livePkg = liveRoot?.packageName?.toString().orEmpty()
      if (liveRoot != null && livePkg.isNotBlank() && livePkg != context.packageName) {
        val summary = service.extractSummary(liveRoot)
        if (summary.isNotBlank()) {
          lastExternalPackage = livePkg
          lastExternalSummary = summary
          return summary
        }
      }
      return lastExternalSummary.takeIf { it.isNotBlank() }
    }

    fun performBack(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_BACK) ?: false

    fun performHome(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_HOME) ?: false

    fun scroll(forward: Boolean): Boolean {
      val service = instance ?: return false
      val root = service.rootInActiveWindow ?: return false
      val scrollable = service.findFirstScrollable(root, 0) ?: return false
      val action =
        if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
      return scrollable.performAction(action)
    }
  }
}
