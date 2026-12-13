package com.example.medicare.rn

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.facebook.react.ReactPackage
import com.facebook.react.bridge.ActivityEventListener
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.WritableMap
import com.facebook.react.modules.core.DeviceEventManagerModule
import com.facebook.react.uimanager.ViewManager

class MedicareReminderModule(
  private val context: ReactApplicationContext,
) : ReactContextBaseJavaModule(context), ActivityEventListener {

  init {
    context.addActivityEventListener(this)
  }

  override fun getName(): String = "MedicareReminders"

  @ReactMethod
  fun replaceReminders(planJson: String, promise: Promise) {
    try {
      promise.resolve(MedicationReminderScheduler.replaceAll(context, planJson))
    } catch (error: Exception) {
      promise.reject("REMINDER_SCHEDULE_FAILED", "Không thể đặt lịch nhắc uống thuốc.", error)
    }
  }

  @ReactMethod
  fun replaceReminderProfiles(planJson: String, scopeJson: String, promise: Promise) {
    try {
      val result = MedicationReminderScheduler.replaceProfiles(context, planJson, scopeJson)
      val payload = Arguments.createMap()
      payload.putInt("scheduled", result.scheduled)
      payload.putInt("omitted", result.omitted)
      promise.resolve(payload)
    } catch (error: Exception) {
      promise.reject("REMINDER_SCHEDULE_FAILED", "Không thể cập nhật lịch nhắc uống thuốc.", error)
    }
  }

  @ReactMethod
  fun cancelAll(promise: Promise) {
    try {
      MedicationReminderScheduler.cancelAll(context)
      promise.resolve(null)
    } catch (error: Exception) {
      promise.reject("REMINDER_CANCEL_FAILED", "Không thể xóa lịch nhắc uống thuốc.", error)
    }
  }

  @ReactMethod
  fun getStatus(promise: Promise) {
    val status = Arguments.createMap()
    status.putBoolean("notificationsEnabled", MedicationReminderScheduler.notificationsEnabled(context))
    status.putBoolean("exactAlarms", MedicationReminderScheduler.canScheduleExact(context))
    promise.resolve(status)
  }

  @ReactMethod
  fun getPreferences(userId: Double, promise: Promise) {
    promise.resolve(prefs().getString(prefKey(userId), null))
  }

  @ReactMethod
  fun setPreferences(userId: Double, json: String, promise: Promise) {
    prefs().edit().putString(prefKey(userId), json).apply()
    promise.resolve(null)
  }

  /** Android 12+: the system page where the user lets MediCare ring on the minute. */
  @ReactMethod
  fun openExactAlarmSettings(promise: Promise) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
      promise.resolve(false)
      return
    }
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
      .setData(Uri.parse("package:${context.packageName}"))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
      context.startActivity(intent)
      promise.resolve(true)
    } catch (error: Exception) {
      promise.resolve(false)
    }
  }

  /** The reminder the app was opened from, if any; read once. */
  @ReactMethod
  fun consumeLaunchReminder(promise: Promise) {
    val intent = context.currentActivity?.intent
    promise.resolve(intent?.let { takeReminder(it) })
  }

  @ReactMethod
  fun addListener(eventName: String) = Unit

  @ReactMethod
  fun removeListeners(count: Double) = Unit

  override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) = Unit

  override fun onNewIntent(intent: Intent) {
    // Not running yet: leave the extras for consumeLaunchReminder.
    if (!context.hasActiveReactInstance()) return
    val reminder = takeReminder(intent) ?: return
    context
      .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
      .emit(EVENT_OPENED, reminder)
  }

  private fun takeReminder(intent: Intent): WritableMap? {
    if (!intent.hasExtra(MedicationReminderScheduler.EXTRA_PROFILE_ID)) return null
    val result = Arguments.createMap()
    result.putDouble(
      "profileId",
      intent.getLongExtra(MedicationReminderScheduler.EXTRA_PROFILE_ID, 0).toDouble(),
    )
    if (intent.hasExtra(MedicationReminderScheduler.EXTRA_FAMILY_ID)) {
      result.putDouble(
        "familyId",
        intent.getLongExtra(MedicationReminderScheduler.EXTRA_FAMILY_ID, 0).toDouble(),
      )
    } else {
      result.putNull("familyId")
    }
    intent.removeExtra(MedicationReminderScheduler.EXTRA_PROFILE_ID)
    intent.removeExtra(MedicationReminderScheduler.EXTRA_FAMILY_ID)
    return result
  }

  private fun prefs() =
    context.getSharedPreferences("medicare_reminder_preferences", Context.MODE_PRIVATE)

  private fun prefKey(userId: Double) = "user:${userId.toLong()}"

  companion object {
    const val EVENT_OPENED = "MedicareReminderOpened"
  }
}

class MedicareReminderPackage : ReactPackage {
  override fun createNativeModules(reactContext: ReactApplicationContext): List<NativeModule> =
    listOf(MedicareReminderModule(reactContext))

  override fun createViewManagers(reactContext: ReactApplicationContext): List<ViewManager<*, *>> =
    emptyList()
}
