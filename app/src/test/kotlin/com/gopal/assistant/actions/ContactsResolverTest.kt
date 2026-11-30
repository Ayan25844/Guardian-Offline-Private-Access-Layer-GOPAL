package com.gopal.assistant.actions

import com.gopal.assistant.actions.ContactsResolver.ContactEntry
import com.gopal.assistant.actions.ContactsResolver.LookupResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactsResolverTest {

  private val contacts =
    listOf(
      ContactEntry("Mom", "+91 98765 43210"),
      ContactEntry("Rahul Sharma", "9811122233"),
      ContactEntry("Rahul Verma", "9822233344"),
      ContactEntry("Doctor Gupta", "9900011122"),
    )

  @Test
  fun matchContacts_exactMatch_resolvesCleanly() {
    val result = ContactsResolver.matchContacts("mom", contacts)
    assertTrue(result is LookupResult.Resolved)
    assertEquals("+91 98765 43210", (result as LookupResult.Resolved).contact.phoneNumber)
  }

  @Test
  fun matchContacts_multipleMatchingFirstName_returnsAmbiguous() {
    val result = ContactsResolver.matchContacts("rahul", contacts)
    assertTrue(result is LookupResult.Ambiguous)
    assertEquals(2, (result as LookupResult.Ambiguous).candidates.size)
  }

  @Test
  fun matchContacts_unknownContact_returnsNotFound() {
    assertEquals(LookupResult.NotFound, ContactsResolver.matchContacts("zanzibar", contacts))
  }
}
