package com.pickcontact

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.LifecycleEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.WritableMap
import com.facebook.react.module.annotations.ReactModule
import java.util.concurrent.atomic.AtomicBoolean

@ReactModule(name = PickContactModule.NAME)
class PickContactModule(reactContext: ReactApplicationContext) :
  NativePickContactSpec(reactContext), LifecycleEventListener {

  companion object {
    const val NAME = "PickContact"
  }

  private val isPickerActive = AtomicBoolean(false)
  @Volatile private var pendingPromise: Promise? = null
  @Volatile private var activeLauncher: ActivityResultLauncher<Void?>? = null

  init {
    reactContext.addLifecycleEventListener(this)
  }

  override fun getName(): String = NAME

  override fun invalidate() {
    reactApplicationContext.removeLifecycleEventListener(this)
    super.invalidate()
  }

  // Finding #3 fix: reject pending promise if host Activity is destroyed
  override fun onHostDestroy() {
    if (isPickerActive.compareAndSet(true, false)) {
      activeLauncher?.unregister()
      activeLauncher = null
      pendingPromise?.reject("E_ACTIVITY_DESTROYED", "Activity was destroyed while picker was open")
      pendingPromise = null
    }
  }

  override fun onHostResume() {}
  override fun onHostPause() {}

  override fun pickContact(promise: Promise) {
    // Finding #2 fix: prevent concurrent picker launches
    if (!isPickerActive.compareAndSet(false, true)) {
      promise.reject("E_PICKER_BUSY", "Contact picker is already open")
      return
    }

    val activity = reactApplicationContext.currentActivity as? ComponentActivity
    if (activity == null) {
      isPickerActive.set(false)
      promise.reject("E_NO_ACTIVITY", "Activity not available")
      return
    }

    pendingPromise = promise

    activity.runOnUiThread {
      try {
        val registry = activity.activityResultRegistry
        val key = "pick_contact_${System.nanoTime()}"

        var launcher: ActivityResultLauncher<Void?>? = null
        launcher = registry.register(key, PickPhoneContact()) { uri: Uri? ->
          launcher?.unregister()
          activeLauncher = null

          val currentPromise = pendingPromise
          pendingPromise = null
          isPickerActive.set(false)

          if (currentPromise == null) return@register

          if (uri == null) {
            currentPromise.resolve(null)
            return@register
          }

          try {
            val contact = ContactReader.read(
              reactApplicationContext.contentResolver,
              uri,
              canReadAllContacts = hasReadContactsPermission(),
            )
            if (contact == null) {
              currentPromise.reject("E_CONTACT_RESOLVE", "Failed to read contact data")
            } else {
              currentPromise.resolve(contact.toWritableMap())
            }
          } catch (e: Exception) {
            currentPromise.reject("E_CONTACT_RESOLVE", "Failed to read contact data", e)
          }
        }

        activeLauncher = launcher
        launcher.launch(null)
      } catch (e: Exception) {
        activeLauncher = null
        pendingPromise = null
        isPickerActive.set(false)
        promise.reject("E_LAUNCH_PICKER", "Failed to launch contact picker", e)
      }
    }
  }

  /**
   * The library never requests `READ_CONTACTS` and no longer declares it. This
   * only reports whether the **host app** already granted it, which unlocks the
   * optional structured-name and email fields.
   */
  private fun hasReadContactsPermission(): Boolean =
    ContextCompat.checkSelfPermission(
      reactApplicationContext,
      Manifest.permission.READ_CONTACTS,
    ) == PackageManager.PERMISSION_GRANTED

  private fun PickedContact.toWritableMap(): WritableMap {
    val map = Arguments.createMap()
    map.putString("name", name)
    map.putString("phone", phone)
    givenName?.let { map.putString("givenName", it) }
    familyName?.let { map.putString("familyName", it) }
    email?.let { map.putString("email", it) }
    thumbnailUri?.let { map.putString("thumbnailUri", it) }
    return map
  }
}
