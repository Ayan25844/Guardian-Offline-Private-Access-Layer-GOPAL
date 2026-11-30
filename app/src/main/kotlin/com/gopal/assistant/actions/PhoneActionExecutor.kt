package com.gopal.assistant.actions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/**
 * Safe Android intent launcher for confirmed user actions:
 * - Dialer pre-fill via ACTION_DIAL (never places blind background calls).
 * - SMS draft pre-fill via ACTION_SENDTO smsto: (never silently sends SMS).
 */
class PhoneActionExecutor(private val context: Context) {

  fun openDialer(phoneNumber: String): Boolean {
    val sanitized = ContactsResolver.normalizePhone(phoneNumber)
    if (sanitized.isEmpty()) return false
    val intent =
      Intent(Intent.ACTION_DIAL).apply {
        data = Uri.parse("tel:$sanitized")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return startSafe(intent, "openDialer")
  }

  fun prepareSmsDraft(phoneNumber: String, messageBody: String): Boolean {
    val sanitized = ContactsResolver.normalizePhone(phoneNumber)
    if (sanitized.isEmpty()) return false
    val intent =
      Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("smsto:${Uri.encode(sanitized)}")
        if (messageBody.isNotBlank()) {
          putExtra("sms_body", messageBody.trim())
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return startSafe(intent, "prepareSmsDraft")
  }

  private fun startSafe(intent: Intent, label: String): Boolean =
    runCatching {
      context.startActivity(intent)
      true
    }.onFailure { t -> Log.e(TAG, "Failed executing $label", t) }.getOrDefault(false)

  companion object {
    private const val TAG = "PhoneActionExecutor"
  }
}
