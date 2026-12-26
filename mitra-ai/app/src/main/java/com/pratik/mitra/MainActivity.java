package com.pratik.mitra;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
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
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Hosts the chat screen (assets/index.html) and does its networking and storage. */
public class MainActivity extends Activity {
    private static final String API = "https://generativelanguage.googleapis.com/v1beta/";
    private static final int PICK_IMAGE = 1;
    private static final int SPEECH = 2;

    private static long lastPageCrash;

    private WebView web;
    private FrameLayout root;
    private SharedPreferences prefs;
    private ValueCallback<Uri[]> fileCallback;
    private final Map<Integer, HttpURLConnection> active = new ConcurrentHashMap<>();
    private final Object fileLock = new Object();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("mitra", MODE_PRIVATE);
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
        web.loadUrl("file:///android_asset/index.html");
    }

    private boolean isDark() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private void applyColors() {
        int bg = isDark() ? 0xFF121716 : 0xFFFFFFFF;
        root.setBackgroundColor(bg);
        web.setBackgroundColor(bg);
        if (Build.VERSION.SDK_INT >= 35) {
            WindowInsetsController c = root.getWindowInsetsController();
            if (c == null) c = getWindow().getInsetsController();
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (c != null) c.setSystemBarsAppearance(isDark() ? 0 : mask, mask);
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
            if (!"true".equals(r)) moveTaskToBack(true);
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
            if (said != null && !said.isEmpty()) js("onSpeech", quote(said.get(0)));
        }
    }

    @Override
    protected void onDestroy() {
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

    private void js(String fn, String args) {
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
            c = (HttpURLConnection) new URL(API + path).openConnection();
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
        public void listen() {
            runOnUiThread(() -> {
                try {
                    startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), SPEECH);
                } catch (ActivityNotFoundException e) {
                    toast("Voice typing isn't available on this phone");
                }
            });
        }
    }
}
