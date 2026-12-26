package com.pratik.mitra;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Reminders kept on the phone. Each one is {id, at (milliseconds), text}. */
class Reminders {
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("reminders", Context.MODE_PRIVATE);
    }

    static synchronized JSONArray all(Context c) {
        try {
            return new JSONArray(prefs(c).getString("list", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static synchronized int add(Context c, long at, String text) throws JSONException {
        int id = prefs(c).getInt("next", 1);
        JSONObject r = new JSONObject().put("id", id).put("at", at).put("text", text);
        prefs(c).edit().putInt("next", id + 1).putString("list", all(c).put(r).toString()).commit();
        schedule(c, r);
        return id;
    }

    /** Removes a reminder and returns it, or null if it is already gone. */
    static synchronized JSONObject cancel(Context c, int id) {
        JSONArray left = new JSONArray();
        JSONArray list = all(c);
        JSONObject found = null;
        for (int i = 0; i < list.length(); i++) {
            JSONObject r = list.optJSONObject(i);
            if (r.optInt("id") == id) found = r;
            else left.put(r);
        }
        if (found != null) {
            prefs(c).edit().putString("list", left.toString()).commit();
            manager(c).cancel(pending(c, id));
        }
        return found;
    }

    /** Android forgets alarms when the phone restarts, so set them all again. */
    static void scheduleAll(Context c) {
        JSONArray list = all(c);
        for (int i = 0; i < list.length(); i++) schedule(c, list.optJSONObject(i));
    }

    private static AlarmManager manager(Context c) {
        return (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
    }

    private static PendingIntent pending(Context c, int id) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction("remind").putExtra("id", id);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, id, i, flags);
    }

    private static void schedule(Context c, JSONObject r) {
        AlarmManager m = manager(c);
        PendingIntent p = pending(c, r.optInt("id"));
        long at = r.optLong("at");
        if (Build.VERSION.SDK_INT < 23) m.setExact(AlarmManager.RTC_WAKEUP, at, p);
        else if (Build.VERSION.SDK_INT < 31 || m.canScheduleExactAlarms()) {
            m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        } else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
    }
}
