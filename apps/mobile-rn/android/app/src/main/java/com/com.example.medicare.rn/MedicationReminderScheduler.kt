package com.example.medicare.rn

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local medication reminders. JavaScript computes the plan (the next few days of doses for the
 * profiles the user chose); this object stores it, sets one alarm per entry and shows the
 * notification when an alarm fires. Nothing here talks to the server.
 */
object MedicationReminderScheduler {
  const val CHANNEL_ID = "medication_reminders"
  const val EXTRA_PROFILE_ID = "medicareReminderProfileId"
  const val EXTRA_FAMILY_ID = "medicareReminderFamilyId"
  private const val EXTRA_REMINDER = "medicareReminder"
  private const val ACTION_REMIND = "com.example.medicare.rn.MEDICATION_REMINDER"
  private const val PREFS = "medicare_medication_reminders"
  private const val KEY_PLAN = "plan"
  private const val REQUEST_BASE = 41_000
  private const val INEXACT_WINDOW_MS = 10 * 60 * 1000L

  private fun prefs(context: Context) =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  /** Cancels the stored plan, then stores and schedules [planJson]. Returns how many were set. */
  fun replaceAll(context: Context, planJson: String): Int {
    cancelAll(context)
    val plan = JSONArray(planJson)
    prefs(context).edit().putString(KEY_PLAN, plan.toString()).apply()
    return scheduleAll(context, plan)
  }

  /** Re-arms the stored plan after a reboot or an app update. */
  fun restore(context: Context): Int {
    val stored = prefs(context).getString(KEY_PLAN, null) ?: return 0
    return scheduleAll(context, JSONArray(stored))
  }

  fun cancelAll(context: Context) {
    val stored = prefs(context).getString(KEY_PLAN, null)
    if (stored != null) {
      val alarms = context.getSystemService(AlarmManager::class.java)
      val plan = JSONArray(stored)
      for (index in 0 until plan.length()) {
        val id = plan.getJSONObject(index).getInt("id")
        alarmIntent(context, id, null, PendingIntent.FLAG_NO_CREATE)?.let {
          alarms.cancel(it)
          it.cancel()
        }
      }
    }
    prefs(context).edit().remove(KEY_PLAN).apply()
    NotificationManagerCompat.from(context).cancelAll()
  }

  fun canScheduleExact(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
      context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

  fun notificationsEnabled(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled()

  private fun scheduleAll(context: Context, plan: JSONArray): Int {
    ensureChannel(context)
    val alarms = context.getSystemService(AlarmManager::class.java)
    val exact = canScheduleExact(context)
    val now = System.currentTimeMillis()
    var count = 0
    for (index in 0 until plan.length()) {
      val item = plan.getJSONObject(index)
      val triggerAt = item.getLong("triggerAt")
      if (triggerAt <= now) continue
      val pending = alarmIntent(context, item.getInt("id"), item, PendingIntent.FLAG_UPDATE_CURRENT)
        ?: continue
      if (exact) {
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
      } else {
        // Without the exact-alarm grant, ask for the shortest window Android allows (10 min);
        // a plain inexact alarm may come up to an hour late.
        alarms.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, INEXACT_WINDOW_MS, pending)
      }
      count += 1
    }
    return count
  }

  private fun alarmIntent(context: Context, id: Int, item: JSONObject?, flags: Int): PendingIntent? {
    val intent = Intent(context, MedicationReminderReceiver::class.java).setAction(ACTION_REMIND)
    if (item != null) intent.putExtra(EXTRA_REMINDER, item.toString())
    return PendingIntent.getBroadcast(
      context,
      REQUEST_BASE + id,
      intent,
      flags or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java)
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    val channel = NotificationChannel(
      CHANNEL_ID,
      "Nhắc uống thuốc",
      NotificationManager.IMPORTANCE_HIGH,
    ).apply {
      description = "Thông báo khi đến giờ uống thuốc theo lịch đã lưu."
      lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
    }
    manager.createNotificationChannel(channel)
  }

  fun show(context: Context, raw: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    ensureChannel(context)
    val item = JSONObject(raw)
    val id = item.getInt("id")
    val open = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra(EXTRA_PROFILE_ID, item.getLong("profileId"))
      if (!item.isNull("familyId")) putExtra(EXTRA_FAMILY_ID, item.getLong("familyId"))
    }
    val content = PendingIntent.getActivity(
      context,
      REQUEST_BASE + id,
      open,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_medication)
      .setContentTitle("Đến giờ uống thuốc")
      .setContentText(item.getString("publicBody"))
      .build()
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_medication)
      .setColor(0xFF00629D.toInt())
      .setContentTitle(item.getString("title"))
      .setContentText(item.getString("body"))
      .setStyle(NotificationCompat.BigTextStyle().bigText(item.getString("body")))
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
      .setPublicVersion(publicVersion)
      .setContentIntent(content)
      .setAutoCancel(true)
      .build()
    NotificationManagerCompat.from(context).notify(REQUEST_BASE + id, notification)
  }
}

class MedicationReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val raw = intent.getStringExtra("medicareReminder") ?: return
    MedicationReminderScheduler.show(context, raw)
  }
}

/** Alarms do not survive a reboot or an app update; set them again from the stored plan. */
class MedicationReminderBootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_MY_PACKAGE_REPLACED,
      -> MedicationReminderScheduler.restore(context)
    }
  }
}
