package com.pratik.mitra;

import android.app.Notification;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Reads the notifications on screen, only when asked. Nothing is watched or stored. */
public class NotificationReader extends NotificationListenerService {
    private static final int MAX = 30;
    static volatile NotificationReader connected;

    @Override
    public void onListenerConnected() {
        connected = this;
    }

    @Override
    public void onListenerDisconnected() {
        connected = null;
    }

    @Override
    public void onDestroy() {
        connected = null;
        super.onDestroy();
    }

    JSONArray read() throws JSONException {
        JSONArray out = new JSONArray();
        StatusBarNotification[] all = getActiveNotifications();
        if (all == null) return out;
        for (StatusBarNotification n : all) {
            int flags = n.getNotification().flags;
            if (n.isOngoing() || (flags & Notification.FLAG_GROUP_SUMMARY) != 0
                    || n.getPackageName().equals(getPackageName())) continue;
            Bundle e = n.getNotification().extras;
            CharSequence text = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (text == null) text = e.getCharSequence(Notification.EXTRA_TEXT);
            CharSequence title = e.getCharSequence(Notification.EXTRA_TITLE);
            if (text == null && title == null) continue;
            out.put(new JSONObject().put("app", appName(n.getPackageName()))
                    .put("title", hideCodes(String.valueOf(title == null ? "" : title)))
                    .put("text", hideCodes(String.valueOf(text == null ? "" : text)))
                    .put("minutesAgo", (System.currentTimeMillis() - n.getPostTime()) / 60000));
            if (out.length() == MAX) break;
        }
        return out;
    }

    private String appName(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    /** Login codes should never leave the phone, so blank out short numbers that could be one. */
    static String hideCodes(String s) {
        if (s.length() > 500) s = s.substring(0, 500);
        return s.replaceAll("(?<![\\p{Nd}.,:/])\\p{Nd}(?:[ -]?\\p{Nd}){3,7}(?![\\p{Nd}])", "[number hidden]");
    }
}
