package org.stypox.dicio.skills.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.AlarmManagerCompat
import androidx.core.content.edit
import androidx.core.content.getSystemService
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Stores reminders on disk, since [AlarmManager] forgets all alarms when the device restarts.
 */
object ReminderManager {
    data class StoredReminder(val id: Int, val what: String, val epochMillis: Long) {
        val dateTime: LocalDateTime
            get() = LocalDateTime.ofInstant(
                Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault()
            )
    }

    @Synchronized
    fun getAll(context: Context): List<StoredReminder> {
        val json = JSONArray(prefs(context).getString(KEY_REMINDERS, null) ?: "[]")
        return (0 until json.length())
            .map { json.getJSONObject(it) }
            .map { StoredReminder(it.getInt("id"), it.getString("what"), it.getLong("time")) }
            .sortedBy { it.epochMillis }
    }

    @Synchronized
    fun add(context: Context, what: String, epochMillis: Long) {
        val reminders = getAll(context)
        val reminder = StoredReminder((reminders.maxOfOrNull { it.id } ?: 0) + 1, what, epochMillis)
        save(context, reminders + reminder)
        schedule(context, reminder)
    }

    /**
     * Removes the reminder and returns it, or returns `null` if there is no such reminder.
     */
    @Synchronized
    fun remove(context: Context, id: Int): StoredReminder? {
        val (removed, remaining) = getAll(context).partition { it.id == id }
        save(context, remaining)
        return removed.firstOrNull()
    }

    /**
     * To be called after boot. Reminders that expired while the device was off trigger right away.
     */
    fun rescheduleAll(context: Context) {
        getAll(context).forEach { schedule(context, it) }
    }

    private fun save(context: Context, reminders: List<StoredReminder>) {
        val json = JSONArray()
        for (reminder in reminders) {
            json.put(
                JSONObject()
                    .put("id", reminder.id)
                    .put("what", reminder.what)
                    .put("time", reminder.epochMillis)
            )
        }
        // commit right away, since the process may be killed after the receiver finishes
        prefs(context).edit(commit = true) { putString(KEY_REMINDERS, json.toString()) }
    }

    private fun schedule(context: Context, reminder: StoredReminder) {
        val alarmManager = context.getSystemService<AlarmManager>() ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminder.id,
            Intent(context, ReminderReceiver::class.java)
                .putExtra(ReminderReceiver.EXTRA_ID, reminder.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val canBeExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()
        if (canBeExact) {
            AlarmManagerCompat.setExactAndAllowWhileIdle(
                alarmManager, AlarmManager.RTC_WAKEUP, reminder.epochMillis, pendingIntent
            )
        } else {
            // may trigger some minutes late
            AlarmManagerCompat.setAndAllowWhileIdle(
                alarmManager, AlarmManager.RTC_WAKEUP, reminder.epochMillis, pendingIntent
            )
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    private const val KEY_REMINDERS = "reminders"
}
