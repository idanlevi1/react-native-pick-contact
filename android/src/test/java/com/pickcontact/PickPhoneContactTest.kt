package com.pickcontact

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PickPhoneContactTest {

  private val contract = PickPhoneContact()
  private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

  @Test
  fun `picks against the phone data table, not the contact table`() {
    val intent = contract.createIntent(context, null)

    assertEquals(Intent.ACTION_PICK, intent.action)
    // Regression for issue #2: a Contacts.CONTENT_URI pick returns a contact-level
    // URI whose temporary grant does not cover the /data sub-path, which forced a
    // READ_CONTACTS request on every launch.
    assertEquals(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, intent.data)
  }

  @Test
  fun `parseResult returns the picked uri on RESULT_OK`() {
    val picked = Uri.parse("content://com.android.contacts/data/42")

    val result = contract.parseResult(Activity.RESULT_OK, Intent().setData(picked))

    assertEquals(picked, result)
  }

  @Test
  fun `parseResult returns null when the user cancels`() {
    assertNull(contract.parseResult(Activity.RESULT_CANCELED, Intent()))
  }

  @Test
  fun `parseResult returns null when the intent is missing`() {
    assertNull(contract.parseResult(Activity.RESULT_OK, null))
  }
}
