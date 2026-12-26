package com.pratik.mitra;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONObject;

/** Shows a reminder when its time comes, and sets reminders again after a restart. */
public class ReminderReceiver extends BroadcastReceiver {
    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent intent) {
        if (!"remind".equals(intent.getAction())) {
            Reminders.scheduleAll(c);
            return;
        }
        int id = intent.getIntExtra("id", 0);
        JSONObject r = Reminders.cancel(c, id);
        if (r == null) return;
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            m.createNotificationChannel(new NotificationChannel(
                    "reminders", "Reminders", NotificationManager.IMPORTANCE_HIGH));
            b = new Notification.Builder(c, "reminders");
        } else {
            b = new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH)
                    .setDefaults(Notification.DEFAULT_ALL);
        }
        String text = r.optString("text");
        int flags = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        m.notify(id, b.setSmallIcon(R.drawable.ic_stat)
                .setColor(0xFF0B6E5F)
                .setContentTitle("Reminder")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), flags))
                .build());
    }
}
