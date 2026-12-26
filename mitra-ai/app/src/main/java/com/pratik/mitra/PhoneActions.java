package com.pratik.mitra;

import android.Manifest;
import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.MediaStore;
import android.provider.Settings;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Things Mitra AI can do on the phone. The page asks the person first; see NEEDS_YES in app.js.
 * Calls and messages are only prepared here. The person presses the final Call or Send button.
 */
class PhoneActions {
    interface Result {
        void send(JSONObject o);
    }

    /** A problem to explain to the person. */
    private static class Problem extends Exception {
        Problem(String m) {
            super(m);
        }
    }

    private final MainActivity host;

    PhoneActions(MainActivity host) {
        this.host = host;
    }

    void run(String name, String json, Result result) {
        try {
            JSONObject a = new JSONObject(json);
            boolean person = name.equals("send_message") || name.equals("call");
            if (person && !isNumber(a.optString("to"))) {
                host.withPermission(Manifest.permission.READ_CONTACTS, ok -> {
                    if (ok) finish(name, a, result);
                    else fail(result, "Contacts permission was not given. Ask for the phone number instead.");
                });
            } else if (name.equals("create_reminder") && Build.VERSION.SDK_INT >= 33) {
                host.withPermission(Manifest.permission.POST_NOTIFICATIONS, ok -> {
                    if (ok) finish(name, a, result);
                    else fail(result, "Notifications are off for Mitra AI, so a reminder could not be shown.");
                });
            } else {
                finish(name, a, result);
            }
        } catch (JSONException e) {
            fail(result, "The request was not understood.");
        }
    }

    private void finish(String name, JSONObject a, Result result) {
        try {
            JSONObject o = perform(name, a);
            result.send(o.put("ok", true));
        } catch (Problem e) {
            fail(result, e.getMessage());
        } catch (ActivityNotFoundException e) {
            fail(result, "No app on this phone can do that.");
        } catch (Exception e) {
            fail(result, "The phone refused this action.");
        }
    }

    private static void fail(Result result, String why) {
        try {
            result.send(new JSONObject().put("ok", false).put("error", why));
        } catch (JSONException ignored) {
            // cannot happen with plain strings
        }
    }

    private JSONObject perform(String name, JSONObject a) throws Exception {
        JSONObject o = new JSONObject();
        switch (name) {
            case "set_alarm": {
                int hour = a.getInt("hour");
                int minute = a.optInt("minute", 0);
                if (hour < 0 || hour > 23 || minute < 0 || minute > 59) throw new Problem("That time is not valid.");
                Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, hour)
                        .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label"))
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
                ArrayList<Integer> days = new ArrayList<>();
                JSONArray d = a.optJSONArray("days"); // 1 = Sunday ... 7 = Saturday
                for (int n = 0; d != null && n < d.length(); n++) {
                    if (d.getInt(n) >= 1 && d.getInt(n) <= 7) days.add(d.getInt(n));
                }
                if (!days.isEmpty()) i.putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, days);
                host.startActivity(i);
                return o;
            }
            case "set_timer": {
                int seconds = a.getInt("seconds");
                if (seconds < 1 || seconds > 86400) throw new Problem("A timer can be up to 24 hours.");
                host.startActivity(new Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label"))
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, true));
                return o;
            }
            case "create_reminder": {
                long at = time(a.getString("time"));
                if (at <= System.currentTimeMillis()) throw new Problem("That time has already passed.");
                return o.put("id", Reminders.add(host, at, a.getString("text")));
            }
            case "list_reminders": {
                JSONArray list = Reminders.all(host);
                SimpleDateFormat f = format();
                for (int n = 0; n < list.length(); n++) {
                    JSONObject r = list.getJSONObject(n);
                    r.put("time", f.format(r.getLong("at"))).remove("at");
                }
                return o.put("reminders", list);
            }
            case "cancel_reminder":
                if (Reminders.cancel(host, a.getInt("id")) == null) throw new Problem("That reminder was not found.");
                return o;
            case "create_event": {
                long start = time(a.getString("start"));
                long end = a.optString("end").isEmpty() ? start + 3600000 : time(a.getString("end"));
                host.startActivity(new Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
                        .putExtra(CalendarContract.Events.TITLE, a.getString("title"))
                        .putExtra(CalendarContract.Events.EVENT_LOCATION, a.optString("location")));
                return o.put("note", "The event is filled in. The person must press Save.");
            }
            case "send_message": {
                String number = number(a.getString("to"));
                String text = a.getString("text");
                if (a.optString("app").equals("whatsapp")) {
                    host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/"
                            + international(number) + "?text=" + Uri.encode(text))));
                } else {
                    host.startActivity(new Intent(Intent.ACTION_SENDTO,
                            Uri.fromParts("smsto", number, null)).putExtra("sms_body", text));
                }
                return o.put("note", "The message is written but NOT sent. The person must press Send.");
            }
            case "call":
                host.startActivity(new Intent(Intent.ACTION_DIAL,
                        Uri.fromParts("tel", number(a.getString("to")), null)));
                return o.put("note", "The number is ready. The person must press Call.");
            case "open_app":
                return openApp(a.getString("name"), o);
            case "search_in": {
                String q = Uri.encode(a.getString("query"));
                String url;
                switch (a.optString("where")) {
                    case "youtube": url = "https://www.youtube.com/results?search_query=" + q; break;
                    case "maps": url = "geo:0,0?q=" + q; break;
                    case "play_store": url = "market://search?q=" + q; break;
                    default: url = "https://www.google.com/search?q=" + q;
                }
                host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                return o;
            }
            case "directions": {
                String mode = a.optString("mode");
                host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(a.getString("place"))
                                + (mode.isEmpty() ? "" : "&travelmode=" + Uri.encode(mode)))));
                return o;
            }
            case "play_music":
                host.startActivity(new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                        .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                        .putExtra(SearchManager.QUERY, a.getString("query")));
                return o;
            case "torch":
                torch(a.getBoolean("on"));
                return o;
            case "set_volume": {
                AudioManager m = (AudioManager) host.getSystemService(Context.AUDIO_SERVICE);
                int max = m.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int percent = a.has("step") ? m.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max + a.getInt("step")
                        : a.getInt("percent");
                percent = Math.max(0, Math.min(100, percent));
                m.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * percent / 100f), AudioManager.FLAG_SHOW_UI);
                return o;
            }
            case "media": {
                String k = a.getString("key");
                int code = k.equals("next") ? KeyEvent.KEYCODE_MEDIA_NEXT
                        : k.equals("pause") ? KeyEvent.KEYCODE_MEDIA_PAUSE : KeyEvent.KEYCODE_MEDIA_PLAY;
                AudioManager m = (AudioManager) host.getSystemService(Context.AUDIO_SERVICE);
                m.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
                m.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
                return o;
            }
            case "battery": {
                Intent b = host.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (b == null) throw new Problem("The battery level is not available.");
                int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
                return o.put("percent", level * 100 / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)))
                        .put("charging", b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0);
            }
            case "open_settings":
                host.startActivity(new Intent(settingsPage(a.optString("page"))));
                return o;
            case "read_notifications": {
                NotificationReader r = NotificationReader.connected;
                if (r == null) {
                    throw new Problem("Notification access is off. The person can turn it on in Mitra AI: Settings, Allow reading notifications.");
                }
                return o.put("notifications", r.read());
            }
            default:
                throw new Problem("Mitra AI can't do that yet.");
        }
    }

    void openNotificationAccess() {
        try {
            host.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        } catch (ActivityNotFoundException e) {
            host.startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private static SimpleDateFormat format() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US);
        f.setLenient(false);
        return f;
    }

    private static long time(String s) throws Problem {
        try {
            return format().parse(s).getTime();
        } catch (ParseException e) {
            throw new Problem("That date or time is not valid.");
        }
    }

    private static String settingsPage(String page) {
        switch (page) {
            case "wifi": return Settings.ACTION_WIFI_SETTINGS;
            case "bluetooth": return Settings.ACTION_BLUETOOTH_SETTINGS;
            case "mobile_data": return Settings.ACTION_WIRELESS_SETTINGS;
            case "display": return Settings.ACTION_DISPLAY_SETTINGS;
            case "sound": return Settings.ACTION_SOUND_SETTINGS;
            case "battery": return Intent.ACTION_POWER_USAGE_SUMMARY;
            case "location": return Settings.ACTION_LOCATION_SOURCE_SETTINGS;
            default: return Settings.ACTION_SETTINGS;
        }
    }

    private void torch(boolean on) throws Problem, CameraAccessException {
        if (Build.VERSION.SDK_INT < 23) throw new Problem("The torch needs Android 6 or newer.");
        CameraManager m = (CameraManager) host.getSystemService(Context.CAMERA_SERVICE);
        for (String id : m.getCameraIdList()) {
            Boolean flash = m.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
            if (Boolean.TRUE.equals(flash)) {
                m.setTorchMode(id, on);
                return;
            }
        }
        throw new Problem("This phone has no torch.");
    }

    private static String simple(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\s._-]+", " ").trim();
    }

    private JSONObject openApp(String wanted, JSONObject o) throws Exception {
        PackageManager pm = host.getPackageManager();
        String want = simple(wanted);
        ResolveInfo best = null;
        int bestScore = 0;
        for (ResolveInfo r : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String label = simple(r.loadLabel(pm).toString());
            int score = label.equals(want) ? 3 : label.startsWith(want) ? 2 : label.contains(want) ? 1 : 0;
            if (!want.isEmpty() && score > bestScore) {
                best = r;
                bestScore = score;
            }
        }
        if (best == null) {
            double top = 0; // the name may be in another script
            for (ResolveInfo r : pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                double alike = Names.score(wanted, r.loadLabel(pm).toString());
                if (alike > top) {
                    best = r;
                    top = alike;
                }
            }
        }
        if (best == null) throw new Problem("No app called \"" + wanted + "\" was found on this phone.");
        host.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(best.activityInfo.packageName, best.activityInfo.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return o.put("opened", best.loadLabel(pm).toString());
    }

    private static boolean isNumber(String s) {
        return s.matches("\\+?[0-9() -]{3,20}");
    }

    /** The real names of the contacts or the app the person may mean. Never asks for permission. */
    JSONArray find(String kind, String wanted) {
        JSONArray names = new JSONArray();
        if (simple(wanted).isEmpty()) return names;
        if (kind.equals("contact")) {
            if (Build.VERSION.SDK_INT >= 23 && host.checkSelfPermission(Manifest.permission.READ_CONTACTS)
                    != PackageManager.PERMISSION_GRANTED) return names;
            for (String name : contacts(wanted).keySet()) if (names.length() < 6) names.put(name);
            return names;
        }
        PackageManager pm = host.getPackageManager();
        String best = null;
        double top = 0;
        for (ResolveInfo r : pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String label = r.loadLabel(pm).toString();
            double alike = simple(label).equals(simple(wanted)) ? 2 : Names.score(wanted, label);
            if (alike > top) {
                best = label;
                top = alike;
            }
        }
        return best == null ? names : names.put(best);
    }

    /** Contacts with this name and their numbers: exact names first, then part of a name, then names that sound alike. */
    private Map<String, List<String>> contacts(String to) {
        String want = simple(to);
        Map<String, List<String>> exact = new LinkedHashMap<>();
        Map<String, List<String>> partial = new LinkedHashMap<>();
        Map<String, List<String>> alike = new LinkedHashMap<>();
        double top = 0;
        try (Cursor c = host.getContentResolver().query(Phone.CONTENT_URI,
                new String[]{Phone.DISPLAY_NAME, Phone.NUMBER}, null, null,
                Phone.IS_SUPER_PRIMARY + " DESC, " + Phone.IS_PRIMARY + " DESC")) {
            while (c != null && c.moveToNext()) {
                String name = c.getString(0);
                String number = c.getString(1);
                if (name == null || number == null) continue;
                String have = simple(name);
                Map<String, List<String>> into = have.equals(want) ? exact
                        : (" " + have + " ").contains(" " + want + " ") ? partial : null;
                if (into == null) {
                    double score = Names.score(to, name);
                    if (score == 0 || score < top - 0.05) continue;
                    if (score > top + 0.05) alike.clear();
                    top = Math.max(top, score);
                    into = alike;
                }
                List<String> numbers = into.get(name);
                if (numbers == null) into.put(name, numbers = new ArrayList<>());
                number = number.replaceAll("[^0-9+]", "");
                if (!numbers.contains(number)) numbers.add(number);
            }
        }
        return !exact.isEmpty() ? exact : !partial.isEmpty() ? partial : alike;
    }

    /** Turns a contact name into a phone number, or explains why it can't. */
    private String number(String to) throws Problem {
        if (isNumber(to)) return to.replaceAll("[^0-9+]", "");
        if (simple(to).isEmpty()) throw new Problem("Ask who to contact.");
        Map<String, List<String>> found = contacts(to);
        if (found.isEmpty()) throw new Problem("No contact called \"" + to + "\" was found.");
        if (found.size() > 1) {
            List<String> names = new ArrayList<>(found.keySet());
            throw new Problem("Several contacts match. Ask which one: "
                    + android.text.TextUtils.join(", ", names.subList(0, Math.min(6, names.size()))));
        }
        return found.values().iterator().next().get(0);
    }

    /** WhatsApp links need the country code. */
    private String international(String number) throws Problem {
        if (number.startsWith("+")) return number.substring(1);
        if (number.startsWith("00")) return number.substring(2);
        TelephonyManager t = (TelephonyManager) host.getSystemService(Context.TELEPHONY_SERVICE);
        String country = t == null ? "" : t.getSimCountryIso();
        if (country == null || country.isEmpty()) country = Locale.getDefault().getCountry();
        String e164 = PhoneNumberUtils.formatNumberToE164(number, country.toUpperCase(Locale.ROOT));
        if (e164 == null) throw new Problem("WhatsApp needs the number with its country code, like +91.");
        return e164.substring(1);
    }
}
