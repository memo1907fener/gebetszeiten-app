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
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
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
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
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

    private static final int REQ_NOTIFY = 1, REQ_LOCATION = 2, REQ_EZAN_MAIN = 10, REQ_EZAN_FAJR = 11, REQ_LOGO = 12;

    private WebView web;
    /** Spielt in der App einen Ton zur Probe ab. */
    private android.media.MediaPlayer preview;
    /** Haelt die unsichtbare Druckseite fest, solange der Druckauftrag laeuft. */
    private WebView printView;
    private FrameLayout root;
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
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0E1630);
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        // Ab Android 15 zeichnet eine App mit neuem Ziel-API hinter die Systemleisten; dann Abstand halten.
        if (Build.VERSION.SDK_INT >= 35 && getApplicationInfo().targetSdkVersion >= 35) {
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                    v.setPadding(i.left, i.top, i.right, i.bottom);
                    return insets;
                }
            });
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    new android.window.OnBackInvokedCallback() {
                        @Override
                        public void onBackInvoked() {
                            handleBack();
                        }
                    });
        }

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
        stopPreviewPlayer();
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
        handleBack();
    }

    private void handleBack() {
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
        if (requestCode == REQ_LOCATION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                doLocate();
            } else {
                js("window.onLocated && window.onLocated(null)");
            }
            return;
        }
        AlarmScheduler.rescheduleAll(this);
        js("window.onNativeChange && window.onNativeChange()");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_LOGO && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            io.execute(new Runnable() {
                @Override
                public void run() {
                    saveLogo(uri);
                    js("window.onLogo && window.onLogo()");
                }
            });
            return;
        }
        if ((requestCode == REQ_EZAN_MAIN || requestCode == REQ_EZAN_FAJR) && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            final File target = EzanService.file(this, requestCode == REQ_EZAN_FAJR ? "fajr" : "main");
            io.execute(new Runnable() {
                @Override
                public void run() {
                    File tmp = new File(target.getPath() + ".tmp");
                    try {
                        InputStream in = getContentResolver().openInputStream(uri);
                        if (in == null) {
                            return;
                        }
                        OutputStream out = new FileOutputStream(tmp);
                        byte[] buf = new byte[65536];
                        long total = 0;
                        int n;
                        while ((n = in.read(buf)) > 0 && total < 40L * 1024 * 1024) {
                            out.write(buf, 0, n);
                            total += n;
                        }
                        out.close();
                        in.close();
                        if (total > 0 && tmp.renameTo(target)) {
                            js("window.onNativeChange && window.onNativeChange()");
                        }
                    } catch (Exception ignored) {
                        tmp.delete();
                    }
                }
            });
        }
    }

    private void stopPreviewPlayer() {
        if (preview != null) {
            try {
                preview.stop();
            } catch (Exception ignored) {
                // spielte nicht mehr
            }
            preview.release();
            preview = null;
        }
    }

    /** Spielt den gewaehlten Ton ("ezan", "sys" oder "s:id") einmal ab und meldet das Ende an die Oberflaeche. */
    private void startPreview(String choice) {
        stopPreviewPlayer();
        final String end = "window.onPreviewEnd && window.onPreviewEnd()";
        try {
            Uri uri = null;
            if ("ezan".equals(choice)) {
                File own = EzanService.file(this, "main");
                int res = Notifier.ezanResource(this);
                if (own.exists()) {
                    uri = Uri.fromFile(own);
                } else if (res != 0) {
                    uri = Uri.parse("android.resource://" + getPackageName() + "/" + res);
                }
            } else if (choice != null && choice.startsWith("s:")) {
                int res = Sounds.res(this, choice.substring(2));
                if (res != 0) {
                    uri = Uri.parse("android.resource://" + getPackageName() + "/" + res);
                }
            }
            if (uri == null) {
                uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION);
            }
            if (uri == null) {
                js(end);
                return;
            }
            final android.media.MediaPlayer mp = new android.media.MediaPlayer();
            mp.setAudioAttributes(new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            mp.setDataSource(this, uri);
            mp.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(android.media.MediaPlayer player) {
                    if (preview == player) {
                        stopPreviewPlayer();
                    }
                    js(end);
                }
            });
            mp.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(android.media.MediaPlayer player, int what, int extra) {
                    if (preview == player) {
                        stopPreviewPlayer();
                    }
                    js(end);
                    return true;
                }
            });
            preview = mp;
            mp.prepare();
            mp.start();
        } catch (Exception e) {
            stopPreviewPlayer();
            js(end);
        }
    }

    private File logoFile() {
        return new File(getFilesDir(), "imsak_logo");
    }

    /** Verkleinert das gewaehlte Bild (laengste Seite hoechstens 600 px) und legt es im App-Speicher ab. */
    private void saveLogo(Uri uri) {
        File tmp = new File(logoFile().getPath() + ".tmp");
        try {
            android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                android.graphics.BitmapFactory.decodeStream(in, null, bounds);
            }
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            if (longest <= 0) {
                return;
            }
            android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
            opts.inSampleSize = 1;
            while (longest / opts.inSampleSize > 1200) {
                opts.inSampleSize *= 2;
            }
            android.graphics.Bitmap bmp;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                bmp = android.graphics.BitmapFactory.decodeStream(in, null, opts);
            }
            if (bmp == null) {
                return;
            }
            float scale = 600f / Math.max(bmp.getWidth(), bmp.getHeight());
            if (scale < 1f) {
                bmp = android.graphics.Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(bmp.getWidth() * scale)), Math.max(1, Math.round(bmp.getHeight() * scale)), true);
            }
            try (OutputStream out = new FileOutputStream(tmp)) {
                if (bmp.hasAlpha()) {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
                } else {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, out);
                }
            }
            if (!tmp.renameTo(logoFile())) {
                tmp.delete();
            }
        } catch (Exception | OutOfMemoryError e) {
            tmp.delete();
        }
    }

    /** Standort einmalig bestimmen und die naechstgelegene Stadt der Datenbank melden. */
    private void doLocate() {
        try {
            final LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) {
                js("window.onLocated && window.onLocated(null)");
                return;
            }
            Location best = null;
            String provider = null;
            for (String p : lm.getProviders(true)) {
                if (LocationManager.NETWORK_PROVIDER.equals(p) || provider == null) {
                    provider = p;
                }
                try {
                    Location l = lm.getLastKnownLocation(p);
                    if (l != null && (best == null || l.getTime() > best.getTime())) {
                        best = l;
                    }
                } catch (SecurityException ignored) {
                    // dieser Anbieter ist mit ungefaehrem Standort nicht erlaubt
                }
            }
            final Location last = best;
            if (Build.VERSION.SDK_INT >= 30 && provider != null) {
                lm.getCurrentLocation(provider, null, getMainExecutor(), new java.util.function.Consumer<Location>() {
                    @Override
                    public void accept(Location loc) {
                        deliverLocation(loc != null ? loc : last);
                    }
                });
            } else {
                deliverLocation(last);
            }
        } catch (RuntimeException e) {
            js("window.onLocated && window.onLocated(null)");
        }
    }

    private void deliverLocation(final Location loc) {
        if (loc == null) {
            js("window.onLocated && window.onLocated(null)");
            return;
        }
        io.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    loadCityDb();
                    CityDb.City near = cityDb.nearest(loc.getLatitude(), loc.getLongitude());
                    if (near == null) {
                        js("window.onLocated && window.onLocated(null)");
                        return;
                    }
                    String lang = prefs.lang();
                    JSONObject o = new JSONObject();
                    o.put("label", near.name);
                    o.put("name", near.name);
                    o.put("country", near.country);
                    o.put("countryName", countryName(near.country, lang));
                    o.put("region", near.region);
                    o.put("lat", loc.getLatitude());
                    o.put("lon", loc.getLongitude());
                    o.put("tz", near.tz);
                    js("window.onLocated && window.onLocated(" + o + ")");
                } catch (Exception e) {
                    js("window.onLocated && window.onLocated(null)");
                }
            }
        });
    }

    /** Farben der Systemleisten passend zum hellen oder dunklen Design. */
    @SuppressWarnings("deprecation")
    private void applyBars(boolean light) {
        int bg = light ? 0xFFF6F2E8 : 0xFF0E1630;
        int nav = light ? 0xFFEFE9DB : 0xFF111A3A;
        root.setBackgroundColor(bg);
        web.setBackgroundColor(bg);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(nav);
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c = decor.getWindowInsetsController();
            if (c != null) {
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(light ? mask : 0, mask);
            }
        } else {
            int flags = decor.getSystemUiVisibility();
            int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility(light ? (flags | lightFlags) : (flags & ~lightFlags));
        }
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
                o.put("fajrEnd", prefs.fajrEnd());
                o.put("sound", prefs.sound());
                o.put("snd", prefs.snd());
                JSONArray sndP = new JSONArray();
                for (int i = 0; i < 6; i++) {
                    sndP.put(prefs.sndRaw(i));
                }
                o.put("sndP", sndP);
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
                o.put("ongoing", prefs.ongoing());
                o.put("ezanCustom", EzanService.file(MainActivity.this, "main").exists());
                o.put("ezanFajr", EzanService.file(MainActivity.this, "fajr").exists());
                o.put("canUpdate", BuildConfig.SELF_UPDATE);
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
                    if ("tr".equals(value) || "de".equals(value) || "en".equals(value) || "fr".equals(value) || "bs".equals(value) || "ru".equals(value)) {
                        ed.putString("lang", value);
                    }
                } else if ("method".equals(key)) {
                    ed.putInt("method", clamp(Integer.parseInt(value), 0, 4));
                } else if ("asr".equals(key)) {
                    ed.putInt("asr", clamp(Integer.parseInt(value), 0, 1));
                } else if ("before".equals(key)) {
                    ed.putInt("before", clamp(Integer.parseInt(value), 0, 60));
                } else if ("snd".equals(key)) {
                    if (value != null && value.matches("ezan|vib|silent|sys|s:[a-z0-9_]{1,24}")) {
                        ed.putString("snd", value);
                        ed.putInt("sound", "ezan".equals(value) ? 3 : "vib".equals(value) ? 1 : "silent".equals(value) ? 2 : 0);
                    }
                } else if (key != null && key.matches("snd[0-5]")) {
                    if (value != null && value.matches("|ezan|vib|silent|sys|s:[a-z0-9_]{1,24}")) {
                        ed.putString(key, value);
                    }
                } else if ("fajrEnd".equals(key)) {
                    ed.putInt("fajrEnd", clamp(Integer.parseInt(value), 0, 60));
                } else if ("sound".equals(key)) {
                    ed.putInt("sound", clamp(Integer.parseInt(value), 0, 3));
                } else if ("mute".equals(key)) {
                    ed.putInt("mute", clamp(Integer.parseInt(value), 0, 90));
                } else if ("ongoing".equals(key)) {
                    ed.putBoolean("ongoing", "1".equals(value));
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
        public void pickEzan(final String which) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent in = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*");
                        startActivityForResult(in, "fajr".equals(which) ? REQ_EZAN_FAJR : REQ_EZAN_MAIN);
                    } catch (Exception ignored) {
                        // keine Dateiauswahl vorhanden
                    }
                }
            });
        }

        @JavascriptInterface
        public void clearEzan(String which) {
            EzanService.file(MainActivity.this, "fajr".equals(which) ? "fajr" : "main").delete();
        }

        @JavascriptInterface
        public void stopEzan() {
            EzanService.stop(MainActivity.this);
        }

        @JavascriptInterface
        public void locate() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
                    } else {
                        doLocate();
                    }
                }
            });
        }

        /** Ton zur Probe abspielen; window.onPreviewEnd() meldet das Ende. */
        @JavascriptInterface
        public void previewSound(final String choice) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    startPreview(choice);
                }
            });
        }

        @JavascriptInterface
        public void stopPreview() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    stopPreviewPlayer();
                }
            });
        }

        /** Bild oder Logo fuer die Ramadan-Imsakiye auswaehlen; das Ergebnis meldet window.onLogo(). */
        @JavascriptInterface
        public void pickLogo() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent in = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
                        startActivityForResult(in, REQ_LOGO);
                    } catch (Exception ignored) {
                        // keine Dateiauswahl vorhanden
                    }
                }
            });
        }

        /** Das gespeicherte Logo als data:-Adresse, oder leer. */
        @JavascriptInterface
        public String getLogo() {
            File f = logoFile();
            if (!f.exists() || f.length() == 0 || f.length() > 4L * 1024 * 1024) {
                return "";
            }
            try (InputStream in = new java.io.FileInputStream(f)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                byte[] all = out.toByteArray();
                String mime = all.length > 3 && (all[0] & 0xFF) == 0x89 && all[1] == 'P' ? "image/png" : "image/jpeg";
                return "data:" + mime + ";base64," + android.util.Base64.encodeToString(all, android.util.Base64.NO_WRAP);
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public void clearLogo() {
            logoFile().delete();
        }

        /** Druckt ein fertiges HTML-Blatt (z. B. die Ramadan-Imsakiye) ueber den Android-Druckdialog. */
        @JavascriptInterface
        public void printHtml(final String html, final String jobName) {
            if (html == null) {
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        final String name = jobName == null || jobName.trim().isEmpty() ? "Imsakiye" : jobName.trim();
                        final AssetClient assets = new AssetClient();
                        final WebView pw = new WebView(MainActivity.this);
                        printView = pw;
                        pw.getSettings().setJavaScriptEnabled(false);
                        pw.getSettings().setAllowFileAccess(false);
                        pw.getSettings().setAllowContentAccess(false);
                        pw.setWebViewClient(new WebViewClient() {
                            private boolean started;

                            @Override
                            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                                return assets.shouldInterceptRequest(view, request);
                            }

                            @Override
                            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                                return true;
                            }

                            @Override
                            public void onPageFinished(final WebView view, String url) {
                                if (started) {
                                    return;
                                }
                                started = true;
                                // kurz warten, bis die Schriften geladen sind
                                view.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        try {
                                            PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                                            if (pm != null) {
                                                PrintAttributes attrs = new PrintAttributes.Builder()
                                                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                                                        .build();
                                                pm.print(name, view.createPrintDocumentAdapter(name), attrs);
                                            }
                                        } catch (Exception ignored) {
                                            // kein Druckdienst vorhanden
                                        }
                                    }
                                }, 600);
                            }
                        });
                        pw.loadDataWithBaseURL("https://app.local/", html, "text/html", "utf-8", null);
                    } catch (Exception ignored) {
                        // Druckseite konnte nicht aufgebaut werden
                    }
                }
            });
        }

        @JavascriptInterface
        public void openMap(final String query) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        String geo = String.format(Locale.ROOT, "geo:%.5f,%.5f?q=%s", prefs.lat(), prefs.lon(), Uri.encode(String.valueOf(query)));
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(geo)));
                    } catch (Exception ignored) {
                        // keine Karten-App vorhanden
                    }
                }
            });
        }

        @JavascriptInterface
        public void setLook(final boolean light, final int textZoom) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    applyBars(light);
                    web.getSettings().setTextZoom(Math.max(85, Math.min(130, textZoom)));
                }
            });
        }

        /** Alle Einstellungen und gespeicherten Zaehler als Text (fuer die Sicherung). */
        @JavascriptInterface
        public String exportData() {
            JSONObject o = new JSONObject();
            try {
                for (java.util.Map.Entry<String, ?> e : prefs.sp.getAll().entrySet()) {
                    String k = e.getKey();
                    Object v = e.getValue();
                    if ("notifAsked".equals(k) || "mutedByApp".equals(k)) {
                        continue;
                    }
                    JSONArray pair = new JSONArray();
                    if (v instanceof Boolean) {
                        pair.put("b").put(((Boolean) v).booleanValue());
                    } else if (v instanceof Integer) {
                        pair.put("i").put(((Integer) v).intValue());
                    } else if (v instanceof Long) {
                        pair.put("l").put(String.valueOf(v));
                    } else if (v instanceof String) {
                        pair.put("s").put((String) v);
                    } else {
                        continue;
                    }
                    o.put(k, pair);
                }
            } catch (JSONException ignored) {
                // feste Struktur
            }
            JSONObject wrap = new JSONObject();
            try {
                wrap.put("app", "gebetszeiten");
                wrap.put("v", 1);
                wrap.put("data", o);
            } catch (JSONException ignored) {
                // feste Struktur
            }
            return wrap.toString();
        }

        /** Liest eine Sicherung ein; true bei Erfolg. */
        @JavascriptInterface
        public boolean importData(String json) {
            try {
                JSONObject wrap = new JSONObject(json);
                if (!"gebetszeiten".equals(wrap.optString("app"))) {
                    return false;
                }
                JSONObject o = wrap.getJSONObject("data");
                SharedPreferences.Editor ed = prefs.sp.edit();
                java.util.Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    if (!k.matches("[A-Za-z0-9_]{1,48}")) {
                        continue;
                    }
                    JSONArray pair = o.getJSONArray(k);
                    String type = pair.getString(0);
                    if ("b".equals(type)) {
                        ed.putBoolean(k, pair.getBoolean(1));
                    } else if ("i".equals(type)) {
                        ed.putInt(k, pair.getInt(1));
                    } else if ("l".equals(type)) {
                        ed.putLong(k, Long.parseLong(pair.getString(1)));
                    } else if ("s".equals(type)) {
                        ed.putString(k, pair.getString(1));
                    }
                }
                ed.commit();
                AlarmScheduler.rescheduleAll(MainActivity.this);
                return true;
            } catch (Exception e) {
                return false;
            }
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
            if (!BuildConfig.SELF_UPDATE) {
                return;
            }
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
            if (!BuildConfig.SELF_UPDATE) {
                return;
            }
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
                            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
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
