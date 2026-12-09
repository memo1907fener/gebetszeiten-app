package de.gebetszeiten.app;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Address;
import android.location.Geocoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.gebetszeiten.app.core.CityDb;

/**
 * Einziger Bildschirm der App: Die Oberflaeche liegt als HTML in assets/www und laeuft in
 * einer WebView. Diese Klasse stellt ihr die Android-Funktionen bereit (Speichern,
 * Berechnung, Staedtesuche, Erinnerungen, Kompass).
 */
public class MainActivity extends Activity implements SensorEventListener {

    private static final String BASE_URL = "https://app.local/";

    private WebView web;
    private Prefs prefs;
    private final CityDb cityDb = new CityDb();
    private volatile boolean cityDbLoaded;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService net = Executors.newSingleThreadExecutor();

    private SensorManager sensors;
    private Sensor rotationSensor;
    private boolean compassWanted;
    private boolean compassActive;
    private float smoothHeading = Float.NaN;
    private long lastHeadingSent;
    private float declination;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        sensors = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensors != null && sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null) {
            rotationSensor = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }

        web = new WebView(this);
        web.setBackgroundColor(0xFF0E1630);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setTextZoom(100);
        ws.setSupportZoom(false);
        web.setWebViewClient(new AssetClient());
        web.addJavascriptInterface(new Bridge(), "Native");
        setContentView(web);

        io.execute(new Runnable() {
            @Override
            public void run() {
                loadCityDb();
            }
        });
        Notifier.ensureChannels(this);
        AlarmScheduler.rescheduleAll(this);
        InstallReceiver.listener = new InstallReceiver.Listener() {
            @Override
            public void onInstallFailed(String message) {
                updateState("failed", message, 0);
            }
        };

        String html;
        try {
            html = new String(readAll(getAssets().open("www/index.html")), StandardCharsets.UTF_8);
        } catch (IOException e) {
            html = "<html><body style='background:#0E1630;color:#fff'>index.html fehlt</body></html>";
        }
        web.loadDataWithBaseURL(BASE_URL, html, "text/html", "utf-8", null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        AlarmScheduler.rescheduleAll(this);
        if (compassWanted) {
            startCompass();
        }
        js("window.onNativeChange && window.onNativeChange()");
    }

    @Override
    protected void onPause() {
        stopCompass();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        io.shutdown();
        net.shutdown();
        InstallReceiver.listener = null;
        if (web != null) {
            web.destroy();
        }
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("(window.onBack && window.onBack()) ? 'yes' : 'no'", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (value == null || !value.contains("yes")) {
                    finish();
                }
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        AlarmScheduler.rescheduleAll(this);
        js("window.onNativeChange && window.onNativeChange()");
    }

    // ------------------------------------------------------------------ Hilfen

    private void js(final String script) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (web != null) {
                    web.evaluateJavascript(script, null);
                }
            }
        });
    }

    /** Meldet den Stand der Aktualisierung an die Oberflaeche. */
    private void updateState(String state, String message, int percent) {
        JSONObject o = new JSONObject();
        try {
            o.put("state", state);
            o.put("msg", message == null ? "" : message);
            o.put("pct", percent);
            o.put("current", BuildConfig.VERSION_CODE);
        } catch (JSONException ignored) {
            // feste Schluessel
        }
        js("window.onUpdate && window.onUpdate(" + o + ")");
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private synchronized void loadCityDb() {
        if (cityDbLoaded) {
            return;
        }
        try {
            InputStream in = getAssets().open("cities.tsv");
            try {
                cityDb.load(in);
            } finally {
                in.close();
            }
        } catch (IOException ignored) {
            // ohne Datenbank bleibt nur die Online-Suche des Geraets
        }
        cityDbLoaded = true;
    }

    private boolean notificationsAllowed() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        return nm != null && nm.areNotificationsEnabled();
    }

    private static String countryName(String code, String lang) {
        if (code == null || code.isEmpty()) {
            return "";
        }
        return new Locale("", code).getDisplayCountry(new Locale(lang));
    }

    private void openSetting(String which) {
        Intent in;
        Uri pkg = Uri.parse("package:" + getPackageName());
        if ("alarms".equals(which) && Build.VERSION.SDK_INT >= 31) {
            in = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg);
        } else if ("battery".equals(which)) {
            in = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
        } else if ("install".equals(which)) {
            in = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg);
        } else {
            in = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        }
        try {
            startActivity(in);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg));
            } catch (Exception ignored) {
                // keine passende Einstellungsseite vorhanden
            }
        }
    }

    // ------------------------------------------------------------------ Kompass

    private void startCompass() {
        if (rotationSensor == null || compassActive) {
            return;
        }
        declination = 0f;
        if (prefs.hasCity()) {
            declination = new GeomagneticField((float) prefs.lat(), (float) prefs.lon(), 0f, System.currentTimeMillis()).getDeclination();
        }
        smoothHeading = Float.NaN;
        compassActive = sensors.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
    }

    private void stopCompass() {
        if (compassActive) {
            sensors.unregisterListener(this);
            compassActive = false;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        float[] v = event.values;
        if (v.length > 4) {
            float[] four = new float[4];
            System.arraycopy(v, 0, four, 0, 4);
            v = four;
        }
        float[] rot = new float[9];
        float[] orient = new float[3];
        SensorManager.getRotationMatrixFromVector(rot, v);
        SensorManager.getOrientation(rot, orient);
        float raw = (float) Math.toDegrees(orient[0]) + declination;
        raw = ((raw % 360f) + 360f) % 360f;
        if (Float.isNaN(smoothHeading)) {
            smoothHeading = raw;
        } else {
            float diff = ((raw - smoothHeading + 540f) % 360f) - 180f;
            smoothHeading = ((smoothHeading + 0.25f * diff) % 360f + 360f) % 360f;
        }
        long now = System.currentTimeMillis();
        if (now - lastHeadingSent >= 60 && web != null) {
            lastHeadingSent = now;
            web.evaluateJavascript("window.onHeading && window.onHeading(" + String.format(Locale.ROOT, "%.1f", smoothHeading) + ")", null);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // nicht benoetigt
    }

    // ------------------------------------------------------- Dateien fuer WebView

    private final class AssetClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri u = request.getUrl();
            String scheme = u == null ? null : u.getScheme();
            // Die Startseite selbst kommt als data:-Adresse; sie darf nicht abgefangen werden.
            if (!"https".equals(scheme) && !"http".equals(scheme)) {
                return null;
            }
            if ("app.local".equals(u.getHost())) {
                String path = u.getPath();
                if (path == null || path.equals("/")) {
                    path = "/index.html";
                }
                if (!path.contains("..")) {
                    try {
                        InputStream in = getAssets().open("www" + path);
                        return new WebResourceResponse(mime(path), isText(path) ? "utf-8" : null, in);
                    } catch (IOException ignored) {
                        // faellt unten auf "nicht gefunden"
                    }
                }
            }
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                    new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return true;
        }

        private boolean isText(String path) {
            return path.endsWith(".html") || path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".svg") || path.endsWith(".json");
        }

        private String mime(String path) {
            if (path.endsWith(".html")) {
                return "text/html";
            }
            if (path.endsWith(".js")) {
                return "application/javascript";
            }
            if (path.endsWith(".css")) {
                return "text/css";
            }
            if (path.endsWith(".svg")) {
                return "image/svg+xml";
            }
            if (path.endsWith(".json")) {
                return "application/json";
            }
            if (path.endsWith(".woff2")) {
                return "font/woff2";
            }
            if (path.endsWith(".png")) {
                return "image/png";
            }
            return "application/octet-stream";
        }
    }

    // ------------------------------------------------ Schnittstelle zur Oberflaeche

    public final class Bridge {

        @JavascriptInterface
        public String getState() {
            JSONObject o = new JSONObject();
            try {
                String lang = prefs.lang();
                o.put("lang", lang);
                o.put("hasCity", prefs.hasCity());
                JSONObject c = new JSONObject();
                c.put("name", prefs.cityName());
                c.put("country", prefs.cityCountry());
                c.put("countryName", countryName(prefs.cityCountry(), lang));
                c.put("region", prefs.cityRegion());
                c.put("lat", prefs.lat());
                c.put("lon", prefs.lon());
                c.put("tz", prefs.tz());
                o.put("city", c);
                o.put("method", prefs.method());
                o.put("asr", prefs.asr());
                JSONArray bells = new JSONArray();
                for (int i = 0; i < 6; i++) {
                    bells.put(prefs.bell(i));
                }
                o.put("bells", bells);
                o.put("before", prefs.before());
                o.put("sound", prefs.sound());
                o.put("friday", prefs.friday());
                o.put("notifAllowed", notificationsAllowed());
                o.put("exactAllowed", AlarmScheduler.exactAllowed(MainActivity.this));
                o.put("hasCompass", rotationSensor != null);
                o.put("version", BuildConfig.VERSION_NAME);
                o.put("versionCode", BuildConfig.VERSION_CODE);
                o.put("hasEzan", Notifier.ezanResource(MainActivity.this) != 0);
                JSONArray adj = new JSONArray();
                for (int i = 0; i < 6; i++) {
                    adj.put(prefs.adjust(i));
                }
                o.put("adj", adj);
                o.put("mute", prefs.mute());
                o.put("dayRemind", prefs.dayRemind());
                o.put("hadithRemind", prefs.hadithRemind());
                o.put("days", Days.json(lang));
            } catch (JSONException ignored) {
                // kann bei festen Schluesseln nicht auftreten
            }
            return o.toString();
        }

        @JavascriptInterface
        public String getTimes() {
            JSONObject o = new JSONObject();
            try {
                o.put("today", timesJson(0));
                o.put("tomorrow", timesJson(1));
            } catch (JSONException ignored) {
                // kann bei festen Schluesseln nicht auftreten
            }
            return o.toString();
        }

        private JSONArray timesJson(int dayOffset) throws JSONException {
            long[] t = Engine.times(prefs, dayOffset);
            String tz = prefs.tz();
            JSONArray a = new JSONArray();
            for (long ms : t) {
                JSONObject e = new JSONObject();
                e.put("ms", ms == Long.MIN_VALUE ? -1 : ms);
                e.put("hm", Engine.hm(ms, tz));
                a.put(e);
            }
            return a;
        }

        @JavascriptInterface
        public void set(String key, String value) {
            if (key == null || value == null) {
                return;
            }
            SharedPreferences.Editor ed = prefs.sp.edit();
            try {
                if ("lang".equals(key)) {
                    if ("tr".equals(value) || "de".equals(value) || "en".equals(value)) {
                        ed.putString("lang", value);
                    }
                } else if ("method".equals(key)) {
                    ed.putInt("method", clamp(Integer.parseInt(value), 0, 4));
                } else if ("asr".equals(key)) {
                    ed.putInt("asr", clamp(Integer.parseInt(value), 0, 1));
                } else if ("before".equals(key)) {
                    ed.putInt("before", clamp(Integer.parseInt(value), 0, 60));
                } else if ("sound".equals(key)) {
                    ed.putInt("sound", clamp(Integer.parseInt(value), 0, 3));
                } else if ("mute".equals(key)) {
                    ed.putInt("mute", clamp(Integer.parseInt(value), 0, 90));
                } else if ("dayRemind".equals(key)) {
                    ed.putBoolean("dayRemind", "1".equals(value));
                } else if ("hadithRemind".equals(key)) {
                    ed.putBoolean("hadithRemind", "1".equals(value));
                } else if (key.startsWith("adj") && key.length() == 4) {
                    int i = key.charAt(3) - '0';
                    if (i >= 0 && i <= 5) {
                        ed.putInt("adj" + i, clamp(Integer.parseInt(value), -30, 30));
                    }
                } else if ("friday".equals(key)) {
                    ed.putBoolean("friday", "1".equals(value));
                } else if (key.startsWith("bell") && key.length() == 5) {
                    int i = key.charAt(4) - '0';
                    if (i >= 0 && i <= 5) {
                        ed.putBoolean("bell" + i, "1".equals(value));
                    }
                }
            } catch (NumberFormatException ignored) {
                // ungueltiger Wert wird nicht gespeichert
            }
            ed.commit();
            if ("mute".equals(key) && prefs.mute() == 0) {
                Muter.off(MainActivity.this, prefs);
            }
            AlarmScheduler.rescheduleAll(MainActivity.this);
        }

        /** Kleiner Speicher fuer die Oberflaeche (Zikir-Zaehler, Gebets-Tracker). */
        @JavascriptInterface
        public String kvGet(String key) {
            return key == null ? "" : prefs.sp.getString("kv_" + key, "");
        }

        @JavascriptInterface
        public void kvSet(String key, String value) {
            if (key != null && key.length() <= 40 && value != null && value.length() <= 200000) {
                prefs.sp.edit().putString("kv_" + key, value).apply();
            }
        }

        /** Alle Zeiten eines Monats: {"y":2026,"m":12,"days":[{"d":1,"wd":3,"t":["05:58",...]}]}. */
        @JavascriptInterface
        public String getMonth(int year, int month) {
            JSONObject o = new JSONObject();
            try {
                Calendar c = Calendar.getInstance(java.util.TimeZone.getTimeZone(prefs.tz()));
                c.clear();
                c.set(year, month - 1, 1, 12, 0, 0);
                int n = c.getActualMaximum(Calendar.DAY_OF_MONTH);
                String tz = prefs.tz();
                JSONArray days = new JSONArray();
                for (int d = 1; d <= n; d++) {
                    c.set(Calendar.DAY_OF_MONTH, d);
                    long[] t = Engine.timesFor(prefs, year, month, d);
                    JSONArray hm = new JSONArray();
                    for (long ms : t) {
                        hm.put(Engine.hm(ms, tz));
                    }
                    JSONObject day = new JSONObject();
                    day.put("d", d);
                    day.put("wd", c.get(Calendar.DAY_OF_WEEK));
                    day.put("t", hm);
                    days.put(day);
                }
                o.put("y", year);
                o.put("m", month);
                o.put("days", days);
            } catch (JSONException ignored) {
                // feste Schluessel
            }
            return o.toString();
        }

        @JavascriptInterface
        public void share(final String text) {
            if (text == null) {
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
                        startActivity(Intent.createChooser(send, null));
                    } catch (Exception ignored) {
                        // keine App zum Teilen vorhanden
                    }
                }
            });
        }

        @JavascriptInterface
        public void checkUpdate() {
            net.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        JSONObject v = Updater.check();
                        int latest = v.optInt("build", 0);
                        JSONObject o = new JSONObject();
                        o.put("state", "checked");
                        o.put("latest", latest);
                        o.put("latestName", v.optString("name", ""));
                        o.put("current", BuildConfig.VERSION_CODE);
                        o.put("available", latest > BuildConfig.VERSION_CODE);
                        js("window.onUpdate && window.onUpdate(" + o + ")");
                    } catch (Exception e) {
                        updateState("error", String.valueOf(e.getMessage()), 0);
                    }
                }
            });
        }

        @JavascriptInterface
        public void installUpdate() {
            net.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        updateState("downloading", "", 0);
                        Updater.install(MainActivity.this, new Updater.Progress() {
                            @Override
                            public void onProgress(int percent) {
                                updateState("downloading", "", percent);
                            }
                        });
                        updateState("installing", "", 100);
                    } catch (Exception e) {
                        updateState("failed", String.valueOf(e.getMessage()), 0);
                    }
                }
            });
        }

        private int clamp(int v, int lo, int hi) {
            return Math.max(lo, Math.min(hi, v));
        }

        @JavascriptInterface
        public void setCity(String json) {
            try {
                JSONObject c = new JSONObject(json);
                double lat = c.getDouble("lat");
                double lon = c.getDouble("lon");
                if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
                    return;
                }
                prefs.sp.edit()
                        .putString("cityName", c.optString("label", c.optString("name", "")))
                        .putString("cityCountry", c.optString("country", ""))
                        .putString("cityRegion", c.optString("region", ""))
                        .putLong("lat", Double.doubleToRawLongBits(lat))
                        .putLong("lon", Double.doubleToRawLongBits(lon))
                        .putString("tz", c.optString("tz", "UTC"))
                        .putBoolean("hasCity", true)
                        .commit();
                AlarmScheduler.rescheduleAll(MainActivity.this);
            } catch (JSONException ignored) {
                // ungueltige Eingabe wird ignoriert
            }
        }

        @JavascriptInterface
        public void searchCity(final String query, final int reqId) {
            io.execute(new Runnable() {
                @Override
                public void run() {
                    JSONArray out = new JSONArray();
                    try {
                        loadCityDb();
                        String lang = prefs.lang();
                        List<CityDb.Hit> hits = cityDb.search(query, 25);
                        for (CityDb.Hit h : hits) {
                            out.put(cityJson(h.label, h.city.name, h.city.country, h.city.region, h.city.lat, h.city.lon, h.city.tz, lang));
                        }
                        if (hits.isEmpty() && query != null && query.trim().length() >= 3) {
                            geocode(query.trim(), lang, out);
                        }
                    } catch (Exception ignored) {
                        // bei Fehlern wird eine leere Liste gemeldet
                    }
                    String data = out.toString().replace(" ", " ").replace(" ", " ");
                    js("window.onCities && window.onCities(" + reqId + "," + data + ")");
                }
            });
        }

        /** Orte, die nicht in der Datenbank stehen: Suche ueber den Ortsdienst des Geraets. */
        @SuppressWarnings("deprecation")
        private void geocode(String query, String lang, JSONArray out) throws JSONException {
            if (!Geocoder.isPresent()) {
                return;
            }
            List<Address> list;
            try {
                list = new Geocoder(MainActivity.this, new Locale(lang)).getFromLocationName(query, 5);
            } catch (IOException e) {
                return;
            } catch (IllegalArgumentException e) {
                return;
            }
            if (list == null) {
                return;
            }
            for (Address a : list) {
                if (!a.hasLatitude() || !a.hasLongitude()) {
                    continue;
                }
                String name = a.getLocality();
                if (name == null) {
                    name = a.getSubAdminArea();
                }
                if (name == null) {
                    name = a.getFeatureName();
                }
                if (name == null) {
                    continue;
                }
                CityDb.City near = cityDb.nearest(a.getLatitude(), a.getLongitude());
                String tz = near != null ? near.tz : java.util.TimeZone.getDefault().getID();
                String cc = a.getCountryCode() == null ? "" : a.getCountryCode();
                String region = a.getAdminArea() == null ? "" : a.getAdminArea();
                out.put(cityJson(name, name, cc, region, a.getLatitude(), a.getLongitude(), tz, lang));
            }
        }

        private JSONObject cityJson(String label, String name, String cc, String region, double lat, double lon, String tz, String lang) throws JSONException {
            JSONObject o = new JSONObject();
            o.put("label", label);
            o.put("name", name);
            o.put("country", cc);
            o.put("countryName", countryName(cc, lang));
            o.put("region", region);
            o.put("lat", lat);
            o.put("lon", lon);
            o.put("tz", tz);
            return o;
        }

        @JavascriptInterface
        public void requestNotifications() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (Build.VERSION.SDK_INT >= 33
                            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        int asked = prefs.sp.getInt("notifAsked", 0);
                        if (asked < 2) {
                            prefs.sp.edit().putInt("notifAsked", asked + 1).apply();
                            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                            return;
                        }
                    }
                    if (!notificationsAllowed()) {
                        openSetting("notifications");
                    }
                }
            });
        }

        @JavascriptInterface
        public void testNotification() {
            if (!prefs.hasCity()) {
                return;
            }
            long[] next = Engine.next(prefs, System.currentTimeMillis());
            Notifier.showTest(MainActivity.this, prefs, (int) next[0], next[1]);
        }

        @JavascriptInterface
        public void openSetting(final String which) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    MainActivity.this.openSetting(which);
                }
            });
        }

        @JavascriptInterface
        public void compass(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    compassWanted = on;
                    if (on) {
                        startCompass();
                    } else {
                        stopCompass();
                    }
                }
            });
        }

        @JavascriptInterface
        public void vibrate(int ms) {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                try {
                    v.vibrate(VibrationEffect.createOneShot(Math.max(1, Math.min(500, ms)), VibrationEffect.DEFAULT_AMPLITUDE));
                } catch (Exception ignored) {
                    // Vibration ist nur eine Zugabe
                }
            }
        }
    }
}
