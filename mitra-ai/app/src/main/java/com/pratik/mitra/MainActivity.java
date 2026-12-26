package com.pratik.mitra;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Hosts the chat screen (assets/index.html) and does its networking and storage. */
public class MainActivity extends Activity {
    private static final int PICK_IMAGE = 1;
    private static final int SPEECH = 2;
    private static final int BACKUP = 3;
    private static final int RESTORE = 4;

    interface Done {
        void run(boolean ok);
    }

    private static long lastPageCrash;

    private WebView web;
    private FrameLayout root;
    private SharedPreferences prefs;
    private ValueCallback<Uri[]> fileCallback;
    private final Map<Integer, HttpURLConnection> active = new ConcurrentHashMap<>();
    private final Map<Integer, Done> permissionWaiters = new HashMap<>();
    private int nextPermission = 100;
    private Voice voice;
    private PhoneActions actions;
    // Shared by the main screen and the pop-up, which use the same file.
    private static final Object fileLock = new Object();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mitra", MODE_PRIVATE);
        voice = new Voice(this);
        actions = new PhoneActions(this);
        root = new FrameLayout(this);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        // Android 15+ draws apps behind the system bars, so keep the page clear of them.
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        applyColors();

        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowContentAccess(true); // needed to read a photo the user picks
        s.setTextZoom(Math.round(100 * getResources().getConfiguration().fontScale));
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient() {
            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                openExternal(url); // the app page itself never navigates away
                return true;
            }

            // Android may kill the page's process when memory is low. Reopen the screen
            // instead of letting the whole app close; chats are already saved.
            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
                long now = SystemClock.elapsedRealtime();
                boolean repeated = lastPageCrash != 0 && now - lastPageCrash < 30000;
                lastPageCrash = now;
                if (repeated) finish(); // it keeps failing, so don't restart forever
                else recreate();
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            // Plain dialogs, without the web page address Android adds to them.
            @Override
            public boolean onJsAlert(WebView v, String url, String text, JsResult r) {
                return ask(text, r, false);
            }

            @Override
            public boolean onJsConfirm(WebView v, String url, String text, JsResult r) {
                return ask(text, r, true);
            }

            private boolean ask(String text, JsResult r, boolean choice) {
                if (isFinishing()) {
                    r.cancel();
                    return true;
                }
                AlertDialog.Builder b = new AlertDialog.Builder(MainActivity.this).setMessage(text)
                        .setPositiveButton(android.R.string.ok, (d, w) -> r.confirm())
                        .setOnCancelListener(d -> r.cancel());
                if (choice) b.setNegativeButton(android.R.string.cancel, (d, w) -> r.cancel());
                b.show();
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
                try {
                    startActivityForResult(pick, PICK_IMAGE);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    toast("No app found to pick a photo");
                    return false;
                }
                return true;
            }
        });
        web.loadUrl("file:///android_asset/index.html" + (isAssist() ? "#assist" : ""));
    }

    /** True for the small pop-up version of the screen. */
    protected boolean isAssist() {
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        js("window.onShow && onShow", "");
    }

    @Override
    protected void onStop() {
        super.onStop();
        voice.stop(); // never listen or talk once the app is off screen
        js("window.onHide && onHide", "");
    }

    /** Asks for a permission only at the moment it is needed. */
    void withPermission(String permission, Done done) {
        if (Build.VERSION.SDK_INT < 23
                || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            done.run(true);
            return;
        }
        int code = nextPermission++;
        permissionWaiters.put(code, done);
        requestPermissions(new String[]{permission}, code);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        Done done = permissionWaiters.remove(code);
        if (done != null) {
            done.run(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED);
        }
    }

    void voiceEvent(String type, String text) {
        js("onVoice", quote(type) + "," + quote(text));
    }

    private boolean isDark() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private void applyColors() {
        int bg = isAssist() ? 0 : isDark() ? 0xFF121716 : 0xFFFFFFFF;
        root.setBackgroundColor(bg);
        web.setBackgroundColor(bg);
        if (Build.VERSION.SDK_INT >= 35) {
            WindowInsetsController c = root.getWindowInsetsController();
            if (c == null) c = getWindow().getInsetsController();
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (c != null) c.setSystemBarsAppearance(isDark() || isAssist() ? 0 : mask, mask);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        applyColors();
        web.evaluateJavascript("window.setDark && setDark(" + isDark() + ")", null);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.onBack ? onBack() : false", r -> {
            if ("true".equals(r)) return;
            if (isAssist()) finish();
            else moveTaskToBack(true);
        });
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == PICK_IMAGE && fileCallback != null) {
            Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
            fileCallback.onReceiveValue(uri == null ? null : new Uri[]{uri});
            fileCallback = null;
        } else if (req == SPEECH && result == RESULT_OK && data != null) {
            ArrayList<String> said = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (said != null && !said.isEmpty()) voiceEvent("final", said.get(0));
            else voiceEvent("none", "");
        } else if (req == SPEECH) {
            voiceEvent("none", "");
        } else if (req == BACKUP && result == RESULT_OK && data != null) {
            new Thread(() -> writeBackup(data.getData())).start();
        } else if (req == RESTORE && result == RESULT_OK && data != null) {
            new Thread(() -> readBackup(data.getData())).start();
        }
    }

    private void writeBackup(Uri uri) {
        String json = loadData();
        try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
            out.write(json.getBytes(StandardCharsets.UTF_8));
            toast("Backup saved");
        } catch (Exception e) {
            toast("Could not save the backup");
        }
    }

    private void readBackup(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            js("onImport", quote(readAll(in)));
        } catch (Exception e) {
            toast("Could not open that file");
        }
    }

    /** Used when the phone has no built-in speech recognizer that apps can call directly. */
    void listenWithSystemScreen(String lang) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        if (!lang.isEmpty()) i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        try {
            startActivityForResult(i, SPEECH);
        } catch (ActivityNotFoundException e) {
            voiceEvent("error", "Voice typing isn't available on this phone. Install or update the Google app to use it.");
        }
    }

    private void pickFile(Intent i, int code) {
        try {
            startActivityForResult(i, code);
        } catch (ActivityNotFoundException e) {
            toast("This phone has no file picker");
        }
    }

    private String loadData() {
        synchronized (fileLock) {
            File f = new File(getFilesDir(), "data.json");
            if (!f.exists()) return "";
            try (InputStream in = new FileInputStream(f)) {
                return readAll(in);
            } catch (IOException e) {
                return "";
            }
        }
    }

    @Override
    protected void onDestroy() {
        voice.destroy();
        for (HttpURLConnection c : active.values()) new Thread(c::disconnect).start();
        active.clear();
        root.removeView(web);
        web.destroy();
        web = null;
        super.onDestroy();
    }

    private void toast(String text) {
        runOnUiThread(() -> Toast.makeText(this, text, Toast.LENGTH_SHORT).show());
    }

    private void openExternal(String url) {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast("No browser found");
        }
    }

    private static String quote(String s) {
        return JSONObject.quote(s).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
    }

    void js(String fn, String args) {
        runOnUiThread(() -> {
            if (web != null) web.evaluateJavascript(fn + "(" + args + ")", null);
        });
    }

    private void send(int id, String type, String data) {
        js("onNet", id + "," + quote(type) + "," + quote(data));
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private void runRequest(int id, String path, String body) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(BuildConfig.API_BASE + path).openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(90000);
            c.setRequestProperty("x-goog-api-key", prefs.getString("key", ""));
            active.put(id, c);
            if (!body.isEmpty()) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int status = c.getResponseCode();
            if (status != 200) {
                send(id, "error", new JSONObject().put("status", status)
                        .put("body", readAll(c.getErrorStream())).toString());
            } else if (body.isEmpty()) {
                send(id, "data", readAll(c.getInputStream()));
                send(id, "done", "");
            } else {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                    for (String line; (line = r.readLine()) != null; ) {
                        if (line.startsWith("data:")) send(id, "data", line.substring(5).trim());
                    }
                }
                send(id, "done", "");
            }
        } catch (Exception e) {
            // status 0 = could not reach the service. A cancelled request is ignored by the page.
            send(id, "error", "{\"status\":0,\"body\":\"\"}");
        } finally {
            active.remove(id);
            if (c != null) c.disconnect();
        }
    }

    /** Called from the page, on a background thread. */
    private class Bridge {
        @JavascriptInterface
        public boolean isDark() {
            return MainActivity.this.isDark();
        }

        @JavascriptInterface
        public boolean hasKey() {
            return !prefs.getString("key", "").isEmpty();
        }

        @JavascriptInterface
        public void setKey(String key) {
            // Header values must be plain ASCII without spaces or line breaks.
            prefs.edit().putString("key", key.replaceAll("[^\\x21-\\x7E]", "")).commit();
        }

        @JavascriptInterface
        public void request(int id, String path, String body) {
            new Thread(() -> runRequest(id, path, body)).start();
        }

        @JavascriptInterface
        public void cancel(int id) {
            HttpURLConnection c = active.remove(id);
            if (c != null) new Thread(c::disconnect).start();
        }

        @JavascriptInterface
        public String load() {
            return loadData();
        }

        @JavascriptInterface
        public boolean save(String json) {
            synchronized (fileLock) {
                // Write to a second file first so a crash can't destroy saved chats.
                File tmp = new File(getFilesDir(), "data.tmp");
                try (OutputStream out = new FileOutputStream(tmp)) {
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                } catch (IOException e) {
                    return false;
                }
                return tmp.renameTo(new File(getFilesDir(), "data.json"));
            }
        }

        @JavascriptInterface
        public void copy(String text) {
            runOnUiThread(() -> {
                ClipboardManager m = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                m.setPrimaryClip(ClipData.newPlainText("Mitra AI", text));
                if (Build.VERSION.SDK_INT < 33) toast("Copied");
            });
        }

        @JavascriptInterface
        public void share(String text) {
            runOnUiThread(() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)));
        }

        @JavascriptInterface
        public void open(String url) {
            runOnUiThread(() -> openExternal(url));
        }

        @JavascriptInterface
        public void listen(String lang) {
            runOnUiThread(() -> withPermission(Manifest.permission.RECORD_AUDIO, ok -> {
                if (ok) voice.listen(lang);
                else voiceEvent("error", "Allow the microphone to talk to Mitra AI. You can turn it on in your phone's app settings.");
            }));
        }

        @JavascriptInterface
        public void speak(String text, String lang) {
            runOnUiThread(() -> voice.speak(text, lang));
        }

        @JavascriptInterface
        public void stopVoice() {
            runOnUiThread(() -> voice.stop());
        }

        @JavascriptInterface
        public void action(int id, String name, String args) {
            runOnUiThread(() -> actions.run(name, args,
                    result -> js("onAction", id + "," + quote(result.toString()))));
        }

        @JavascriptInterface
        public String find(String kind, String name) {
            return actions.find(kind, name).toString();
        }

        @JavascriptInterface
        public String reminders() {
            return Reminders.all(MainActivity.this).toString();
        }

        @JavascriptInterface
        public void cancelReminder(int id) {
            Reminders.cancel(MainActivity.this, id);
        }

        @JavascriptInterface
        public void assistantSettings() {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS));
                } catch (ActivityNotFoundException e) {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                }
            });
        }

        @JavascriptInterface
        public void notificationSettings() {
            runOnUiThread(() -> actions.openNotificationAccess());
        }

        @JavascriptInterface
        public void backup() {
            String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            runOnUiThread(() -> pickFile(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "mitra-chats-" + day + ".json"), BACKUP));
        }

        @JavascriptInterface
        public void restore() {
            // Some phones don't label .json files correctly, so allow any file here.
            runOnUiThread(() -> pickFile(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), RESTORE));
        }

        @JavascriptInterface
        public void close() {
            runOnUiThread(() -> finish());
        }

        @JavascriptInterface
        public void openMain() {
            runOnUiThread(() -> {
                startActivity(new Intent(MainActivity.this, MainActivity.class));
                finish();
            });
        }
    }
}
