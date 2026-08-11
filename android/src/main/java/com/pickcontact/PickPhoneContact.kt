package com.pickcontact

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.result.contract.ActivityResultContract

/**
 * Opens the system contact picker scoped to a single **phone data row**.
 *
 * Deliberately not `ActivityResultContracts.PickContact()`. That contract picks
 * against `Contacts.CONTENT_URI` and hands back a contact-level URI. On API 36
 * and below the temporary read grant attached to such a URI does not extend to
 * its `/data` sub-path, so reading the phone number fails on most devices
 * (Pixel/AOSP, Samsung, OnePlus, Oppo) and the library was forced to fall back
 * to a `READ_CONTACTS` runtime request. See issue #2.
 *
 * `Phone.CONTENT_URI` returns a data-row URI (`content://com.android.contacts/data/<id>`)
 * whose single row already carries the number, the display name and the photo
 * URI. No sub-path traversal, so the temporary grant is enough and no permission
 * is ever requested.
 *
 * On API 37+ the platform transparently upgrades `ACTION_PICK` to the new
 * Contact Picker UI, so single-select needs no version branch.
 */
class PickPhoneContact : ActivityResultContract<Void?, Uri?>() {

  override fun createIntent(context: Context, input: Void?): Intent =
    Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

  override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
    if (resultCode == Activity.RESULT_OK) intent?.data else null
}
