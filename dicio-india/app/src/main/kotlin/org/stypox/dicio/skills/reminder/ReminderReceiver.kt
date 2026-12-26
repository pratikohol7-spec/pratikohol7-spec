package org.stypox.dicio.skills.reminder

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.stypox.dicio.MainActivity
import org.stypox.dicio.R

/**
 * Shows a notification when a reminder expires.
 */
class ReminderReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission") // areNotificationsEnabled() is checked
    override fun onReceive(context: Context, intent: Intent) {
        val reminder = ReminderManager.remove(context, intent.getIntExtra(EXTRA_ID, -1)) ?: return
        val notificationManager = NotificationManagerCompat.from(context)
        if (!notificationManager.areNotificationsEnabled()) return

        notificationManager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.skill_name_reminder))
                .build()
        )
        notificationManager.notify(
            CHANNEL,
            reminder.id,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_hearing_white)
                .setContentTitle(context.getString(R.string.skill_name_reminder))
                .setContentText(reminder.what)
                .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.what))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        context, 0, Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                .build()
        )
    }

    companion object {
        const val EXTRA_ID = "reminder_id"
        private const val CHANNEL = "org.stypox.dicio.skills.reminder"
    }
}
