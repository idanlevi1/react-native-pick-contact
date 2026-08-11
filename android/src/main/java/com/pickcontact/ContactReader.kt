package com.pickcontact

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract

/** Plain result of reading a picked contact. Framework types only — no React types. */
data class PickedContact(
  val name: String,
  val phone: String,
  val givenName: String? = null,
  val familyName: String? = null,
  val email: String? = null,
  val thumbnailUri: String? = null,
)

/**
 * Reads a contact out of the URI returned by [PickPhoneContact].
 *
 * Rules that keep this zero-permission, and that the unit tests pin:
 * - Query the returned data-row URI **directly**. Never append
 *   `Contacts.Data.CONTENT_DIRECTORY` or any other sub-path — the picker's
 *   temporary grant does not cover sub-paths (issue #2).
 * - Pass `selection` and `selectionArgs` as `null` on that URI. Picker-session
 *   URIs reject them, and a single data row needs no filtering anyway.
 */
object ContactReader {

  private val STRUCTURED_NAME_MIME =
    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
  private val EMAIL_MIME = ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE

  private val DISPLAY_NAME = ContactsContract.Contacts.DISPLAY_NAME
  private val PHOTO_THUMBNAIL_URI = ContactsContract.Contacts.PHOTO_THUMBNAIL_URI
  private val NUMBER = ContactsContract.CommonDataKinds.Phone.NUMBER
  private val CONTACT_ID = ContactsContract.CommonDataKinds.Phone.CONTACT_ID
  private val GIVEN_NAME = ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME
  private val FAMILY_NAME = ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME
  private val EMAIL_ADDRESS = ContactsContract.CommonDataKinds.Email.ADDRESS

  /**
   * Column names come from `Contacts` where the same string is also valid on the
   * Data join (`display_name`, `photo_thumbnail_uri`), so the projection reads
   * unambiguously against either table.
   */
  private val PHONE_ROW_PROJECTION =
    arrayOf(DISPLAY_NAME, NUMBER, PHOTO_THUMBNAIL_URI, CONTACT_ID)

  private val NAME_PROJECTION = arrayOf(GIVEN_NAME, FAMILY_NAME)
  private val EMAIL_PROJECTION = arrayOf(EMAIL_ADDRESS)

  /**
   * @param phoneRowUri the URI handed back by the picker.
   * @param canReadAllContacts `true` only when the host app **already** holds
   *   `READ_CONTACTS`. The library never requests it; without it the Android
   *   extras ([PickedContact.givenName], [PickedContact.familyName],
   *   [PickedContact.email]) stay `null`.
   * @return the contact, or `null` when the row cannot be read.
   */
  fun read(
    resolver: ContentResolver,
    phoneRowUri: Uri,
    canReadAllContacts: Boolean = false,
  ): PickedContact? {
    val contact = resolver
      .query(phoneRowUri, PHONE_ROW_PROJECTION, null, null, null)
      ?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        PickedContact(
          name = cursor.stringOf(DISPLAY_NAME).orEmpty(),
          phone = cursor.stringOf(NUMBER).orEmpty(),
          thumbnailUri = cursor.stringOf(PHOTO_THUMBNAIL_URI),
        ) to cursor.stringOf(CONTACT_ID)
      }
      ?: return null

    val (base, contactId) = contact
    if (!canReadAllContacts || contactId == null) return base

    val (givenName, familyName) = readStructuredName(resolver, contactId)
    return base.copy(
      givenName = givenName,
      familyName = familyName,
      email = readEmail(resolver, contactId),
    )
  }

  /**
   * Structured name lives on a different data row than the phone number, so it is
   * only reachable with `READ_CONTACTS`. Returns `null`s when unavailable.
   */
  private fun readStructuredName(
    resolver: ContentResolver,
    contactId: String,
  ): Pair<String?, String?> = queryData(resolver, contactId, NAME_PROJECTION, STRUCTURED_NAME_MIME) {
    it.stringOf(GIVEN_NAME) to it.stringOf(FAMILY_NAME)
  } ?: (null to null)

  private fun readEmail(resolver: ContentResolver, contactId: String): String? =
    queryData(resolver, contactId, EMAIL_PROJECTION, EMAIL_MIME) { it.stringOf(EMAIL_ADDRESS) }

  private fun <T> queryData(
    resolver: ContentResolver,
    contactId: String,
    projection: Array<String>,
    mimeType: String,
    read: (Cursor) -> T,
  ): T? = try {
    resolver.query(
      ContactsContract.Data.CONTENT_URI,
      projection,
      "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
      arrayOf(contactId, mimeType),
      null,
    )?.use { cursor -> if (cursor.moveToFirst()) read(cursor) else null }
  } catch (_: SecurityException) {
    null
  }

  private fun Cursor.stringOf(column: String): String? {
    val index = getColumnIndex(column)
    if (index < 0) return null
    return getString(index)?.takeIf { it.isNotEmpty() }
  }
}
