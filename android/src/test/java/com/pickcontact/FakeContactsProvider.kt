package com.pickcontact

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract

/**
 * Stands in for `com.android.contacts` in unit tests.
 *
 * Records every query so a test can assert **which** URI was read — the whole
 * point of the issue #2 fix is that the picked data-row URI is queried directly
 * and no `/data` sub-path is ever appended.
 */
class FakeContactsProvider : ContentProvider() {

  data class Query(
    val uri: Uri,
    val projection: Array<out String>?,
    val selection: String?,
    val selectionArgs: Array<out String>?,
  )

  override fun onCreate(): Boolean {
    queries.clear()
    return true
  }

  override fun query(
    uri: Uri,
    projection: Array<out String>?,
    selection: String?,
    selectionArgs: Array<out String>?,
    sortOrder: String?,
  ): Cursor? {
    queries += Query(uri, projection, selection, selectionArgs)

    if (uri == ContactsContract.Data.CONTENT_URI) {
      return dataTableCursor(projection, selectionArgs)
    }
    return phoneRowCursor(uri, projection)
  }

  private fun phoneRowCursor(uri: Uri, projection: Array<out String>?): Cursor? {
    val row = phoneRows[uri.toString()] ?: return null
    val columns = projection ?: row.keys.toTypedArray()
    val cursor = MatrixCursor(columns)
    if (row.isNotEmpty()) {
      cursor.addRow(columns.map { row[it] })
    }
    return cursor
  }

  private fun dataTableCursor(
    projection: Array<out String>?,
    selectionArgs: Array<out String>?,
  ): Cursor? {
    val mimeType = selectionArgs?.getOrNull(1) ?: return null
    val row = dataRows[mimeType] ?: return MatrixCursor(projection ?: emptyArray())
    val columns = projection ?: row.keys.toTypedArray()
    val cursor = MatrixCursor(columns)
    cursor.addRow(columns.map { row[it] })
    return cursor
  }

  override fun getType(uri: Uri): String? = null

  override fun insert(uri: Uri, values: ContentValues?): Uri? = null

  override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

  override fun update(
    uri: Uri,
    values: ContentValues?,
    selection: String?,
    selectionArgs: Array<out String>?,
  ): Int = 0

  companion object {
    val queries = mutableListOf<Query>()

    /** Rows served for a picked phone data-row URI, keyed by the URI string. */
    val phoneRows = mutableMapOf<String, Map<String, String?>>()

    /** Rows served from `Data.CONTENT_URI`, keyed by MIME type. */
    val dataRows = mutableMapOf<String, Map<String, String?>>()

    fun reset() {
      queries.clear()
      phoneRows.clear()
      dataRows.clear()
    }
  }
}
