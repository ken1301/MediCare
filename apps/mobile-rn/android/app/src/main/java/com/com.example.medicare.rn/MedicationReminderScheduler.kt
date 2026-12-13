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
  private const val MAX_SCHEDULED_REMINDERS = 120

  private fun prefs(context: Context) =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  /** Cancels the stored plan, then stores and schedules [planJson]. Returns how many were set. */
  @Synchronized
  fun replaceAll(context: Context, planJson: String): Int {
    val plan = JSONArray(planJson)
    val previous = prefs(context).getString(KEY_PLAN, null)
    try {
      cancelAll(context)
      prefs(context).edit().putString(KEY_PLAN, plan.toString()).apply()
      return scheduleAll(context, plan)
    } catch (error: Exception) {
      runCatching {
        cancelAll(context)
        if (previous != null) {
          val oldPlan = JSONArray(previous)
          prefs(context).edit().putString(KEY_PLAN, oldPlan.toString()).apply()
          scheduleAll(context, oldPlan)
        }
      }
      throw error
    }
  }

  /**
   * Replaces profiles fetched successfully while retaining alarms for unavailable profiles.
   * The owner and family scope prevent another account from inheriting stale local alarms.
   */
  @Synchronized
  fun replaceProfiles(context: Context, planJson: String, scopeJson: String): ReminderScheduleResult {
    val scope = JSONObject(scopeJson)
    val ownerUserId = scope.getLong("ownerUserId")
    val currentProfiles = jsonLongSet(scope.getJSONArray("currentProfileIds"))
    val reconciledProfiles = jsonLongSet(scope.getJSONArray("reconciledProfileIds"))
    val activeFamilies = jsonLongSet(scope.getJSONArray("activeFamilyIds"))
    val completeFamilies = jsonLongSet(scope.getJSONArray("completeFamilyIds"))
    val revokedFamilies = jsonLongSet(scope.getJSONArray("revokedFamilyIds"))

    val merged = mutableListOf<JSONObject>()
    val stored = prefs(context).getString(KEY_PLAN, null)
    if (stored != null) {
      val oldPlan = JSONArray(stored)
      for (index in 0 until oldPlan.length()) {
        val item = oldPlan.getJSONObject(index)
        if (item.optLong("ownerUserId", -1L) != ownerUserId) continue
        val profileId = item.optLong("profileId", -1L)
        val familyId = if (item.isNull("familyId")) null else item.optLong("familyId", -1L)
        val keep = if (familyId == null) {
          profileId in currentProfiles && profileId !in reconciledProfiles
        } else {
          familyId !in revokedFamilies &&
            familyId in activeFamilies &&
            !(familyId in completeFamilies && profileId !in currentProfiles) &&
            profileId !in reconciledProfiles
        }
        if (keep) merged.add(JSONObject(item.toString()))
      }
    }

    val freshPlan = JSONArray(planJson)
    for (index in 0 until freshPlan.length()) {
      val item = JSONObject(freshPlan.getJSONObject(index).toString())
      if (item.optLong("profileId", -1L) !in reconciledProfiles) continue
      item.put("ownerUserId", ownerUserId)
      merged.add(item)
    }

    val now = System.currentTimeMillis()
    val future = merged
      .filter { it.optLong("triggerAt", 0L) > now }
      .sortedBy { it.optLong("triggerAt", 0L) }
    val selected = future.take(MAX_SCHEDULED_REMINDERS)
    val finalPlan = JSONArray()
    selected.forEachIndexed { index, item ->
      item.put("id", index + 1)
      finalPlan.put(item)
    }
    val scheduled = replaceAll(context, finalPlan.toString())
    return ReminderScheduleResult(scheduled, (future.size - selected.size).coerceAtLeast(0))
  }

  private fun jsonLongSet(array: JSONArray): Set<Long> =
    (0 until array.length()).mapNotNull { index ->
      if (array.isNull(index)) null else array.optLong(index, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
    }.toSet()

  /** Re-arms the stored plan after a reboot or an app update. */
  @Synchronized
  fun restore(context: Context): Int {
    val stored = prefs(context).getString(KEY_PLAN, null) ?: return 0
    return scheduleAll(context, JSONArray(stored))
  }

  @Synchronized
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

data class ReminderScheduleResult(val scheduled: Int, val omitted: Int)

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
