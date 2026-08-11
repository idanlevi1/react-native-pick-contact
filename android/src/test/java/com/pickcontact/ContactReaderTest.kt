package com.pickcontact

import android.content.ContentResolver
import android.net.Uri
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ContactReaderTest {

  private val pickedUri: Uri = Uri.parse("content://com.android.contacts/data/42")
  private lateinit var resolver: ContentResolver

  @Before
  fun setUp() {
    FakeContactsProvider.reset()
    Robolectric.buildContentProvider(FakeContactsProvider::class.java)
      .create(ContactsContract.AUTHORITY)
    resolver = ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver
  }

  @After
  fun tearDown() {
    FakeContactsProvider.reset()
  }

  private fun givenPhoneRow(
    name: String? = "John Appleseed",
    number: String? = "+1 (555) 012-3456",
    photo: String? = "content://com.android.contacts/contacts/7/photo",
    contactId: String? = "7",
  ) {
    FakeContactsProvider.phoneRows[pickedUri.toString()] = mapOf(
      ContactsContract.Contacts.DISPLAY_NAME to name,
      ContactsContract.CommonDataKinds.Phone.NUMBER to number,
      ContactsContract.Contacts.PHOTO_THUMBNAIL_URI to photo,
      ContactsContract.CommonDataKinds.Phone.CONTACT_ID to contactId,
    )
  }

  @Test
  fun `reads name, phone and thumbnail from the picked row`() {
    givenPhoneRow()

    val contact = ContactReader.read(resolver, pickedUri)

    assertEquals("John Appleseed", contact?.name)
    assertEquals("+1 (555) 012-3456", contact?.phone)
    assertEquals("content://com.android.contacts/contacts/7/photo", contact?.thumbnailUri)
  }

  @Test
  fun `queries the picked uri directly and never a data sub-path`() {
    givenPhoneRow()

    ContactReader.read(resolver, pickedUri)

    // Regression for issue #2. Appending Contacts.Data.CONTENT_DIRECTORY leaves the
    // picker's temporary grant behind, which is what made the phone number come back
    // empty and triggered the READ_CONTACTS request on every launch.
    val queried = FakeContactsProvider.queries.map { it.uri }
    assertEquals(listOf(pickedUri), queried)
    assertTrue(queried.none { it.toString().endsWith("/data") })
  }

  @Test
  fun `passes no selection on the picked uri`() {
    givenPhoneRow()

    ContactReader.read(resolver, pickedUri)

    // Picker-session URIs throw when handed a selection.
    val query = FakeContactsProvider.queries.single()
    assertNull(query.selection)
    assertNull(query.selectionArgs)
  }

  @Test
  fun `omits the extra fields when the host app has no contacts permission`() {
    givenPhoneRow()
    givenStructuredNameAndEmail()

    val contact = ContactReader.read(resolver, pickedUri, canReadAllContacts = false)

    assertNull(contact?.givenName)
    assertNull(contact?.familyName)
    assertNull(contact?.email)
    assertEquals(1, FakeContactsProvider.queries.size)
  }

  @Test
  fun `fills the extra fields when the host app already holds READ_CONTACTS`() {
    givenPhoneRow()
    givenStructuredNameAndEmail()

    val contact = ContactReader.read(resolver, pickedUri, canReadAllContacts = true)

    assertEquals("John", contact?.givenName)
    assertEquals("Appleseed", contact?.familyName)
    assertEquals("john@appleseed.com", contact?.email)
  }

  @Test
  fun `returns a contact with an empty thumbnail when the row has no photo`() {
    givenPhoneRow(photo = null)

    val contact = ContactReader.read(resolver, pickedUri)

    assertNull(contact?.thumbnailUri)
    assertEquals("John Appleseed", contact?.name)
  }

  @Test
  fun `falls back to empty strings when the row has no name or number`() {
    givenPhoneRow(name = null, number = null)

    val contact = ContactReader.read(resolver, pickedUri)

    assertEquals("", contact?.name)
    assertEquals("", contact?.phone)
  }

  @Test
  fun `returns null when the picked row cannot be read`() {
    // No row registered for the picked URI.
    assertNull(ContactReader.read(resolver, pickedUri))
  }

  private fun givenStructuredNameAndEmail() {
    FakeContactsProvider.dataRows[
      ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
    ] = mapOf(
      ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME to "John",
      ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME to "Appleseed",
    )
    FakeContactsProvider.dataRows[
      ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
    ] = mapOf(
      ContactsContract.CommonDataKinds.Email.ADDRESS to "john@appleseed.com",
    )
  }
}
