package com.gopal.assistant.actions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Resolves spoken contact names to phone numbers when READ_CONTACTS is granted.
 */
class ContactsResolver(private val context: Context) {

  data class ContactEntry(
    val displayName: String,
    val phoneNumber: String,
  )

  sealed interface LookupResult {
    data class Resolved(val contact: ContactEntry) : LookupResult

    data class Ambiguous(val candidates: List<ContactEntry>) : LookupResult

    data object NotFound : LookupResult

    data object PermissionMissing : LookupResult
  }

  fun hasContactsPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
      PackageManager.PERMISSION_GRANTED

  fun resolve(query: String): LookupResult {
    if (!hasContactsPermission()) return LookupResult.PermissionMissing
    val contacts = queryContacts()
    return matchContacts(query, contacts)
  }

  private fun queryContacts(): List<ContactEntry> {
    val list = mutableListOf<ContactEntry>()
    val projection =
      arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
      )
    runCatching {
      context.contentResolver
        .query(
          ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
          projection,
          null,
          null,
          "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )
        ?.use { cursor ->
          val nameIdx =
            cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
          val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
          while (cursor.moveToNext()) {
            val name = cursor.getString(nameIdx)?.trim().orEmpty()
            val number = cursor.getString(numIdx)?.trim().orEmpty()
            if (name.isNotEmpty() && number.isNotEmpty()) {
              list.add(ContactEntry(displayName = name, phoneNumber = number))
            }
          }
        }
    }.onFailure { t -> Log.e(TAG, "Contacts query failed", t) }
    return list.distinctBy { "${it.displayName.lowercase()}|${normalizePhone(it.phoneNumber)}" }
  }

  companion object {
    private const val TAG = "ContactsResolver"

    internal fun normalizePhone(raw: String): String =
      raw.filter { it.isDigit() || it == '+' }

    internal fun matchContacts(rawQuery: String, contacts: List<ContactEntry>): LookupResult {
      val query = rawQuery.lowercase().trim()
      if (query.isBlank() || contacts.isEmpty()) return LookupResult.NotFound

      val distinctByName = contacts.distinctBy { it.displayName.lowercase() }

      // 1. Exact case-insensitive full-name match
      val exact = distinctByName.filter { it.displayName.lowercase() == query }
      if (exact.size == 1) return LookupResult.Resolved(exact.first())

      // 2. Prefix or whole-token match (e.g. "mom" -> "Mom", "rahul" -> "Rahul Sharma")
      val wordMatches =
        distinctByName.filter { entry ->
          val lower = entry.displayName.lowercase()
          lower.startsWith(query) || lower.split(" ").any { it == query || it.startsWith(query) }
        }
      if (wordMatches.size == 1) return LookupResult.Resolved(wordMatches.first())
      if (wordMatches.size > 1) return LookupResult.Ambiguous(wordMatches.take(3))

      // 3. Contains substring
      val contains = distinctByName.filter { it.displayName.lowercase().contains(query) }
      if (contains.size == 1) return LookupResult.Resolved(contains.first())
      if (contains.size > 1) return LookupResult.Ambiguous(contains.take(3))

      // 4. Conservative edit distance <= 2 against full name or individual name token (>= 4 chars)
      if (query.length >= 4) {
        val fuzzy =
          distinctByName
            .mapNotNull { entry ->
              val lower = entry.displayName.lowercase()
              val minDist =
                (listOf(lower) + lower.split(" "))
                  .minOfOrNull { token -> AppLauncher.levenshtein(query, token) } ?: Int.MAX_VALUE
              if (minDist <= 2) entry to minDist else null
            }
            .sortedBy { it.second }
        if (fuzzy.isNotEmpty()) {
          val bestDist = fuzzy.first().second
          val tied = fuzzy.filter { it.second == bestDist }.map { it.first }
          return if (tied.size == 1) LookupResult.Resolved(tied.first())
          else LookupResult.Ambiguous(tied.take(3))
        }
      }

      return LookupResult.NotFound
    }
  }
}
