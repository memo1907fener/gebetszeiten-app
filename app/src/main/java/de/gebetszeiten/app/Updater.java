package de.gebetszeiten.app;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Prueft auf GitHub, ob es eine neuere Version gibt, und installiert sie ueber den System-Installer. */
final class Updater {

    private static final String BASE = "https://github.com/memo1907fener/gebetszeiten-app/releases/download/latest/";

    interface Progress {
        void onProgress(int percent);
    }

    private Updater() {
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setUseCaches(false);
        c.setRequestProperty("User-Agent", "Gebetszeiten-App");
        return c;
    }

    /** Liest version.json der neuesten Veroeffentlichung: {"build": 5, "name": "1.0.5"}. */
    static JSONObject check() throws Exception {
        HttpURLConnection c = open(BASE + "version.json");
        try {
            int code = c.getResponseCode();
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            in.close();
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            c.disconnect();
        }
    }

    /** Laedt die APK und uebergibt sie dem System-Installer; der Nutzer bestaetigt dort die Installation. */
    static void install(Context context, Progress progress) throws Exception {
        Context ctx = context.getApplicationContext();
        PackageInstaller installer = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ctx.getPackageName());
        int sessionId = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(sessionId);
        HttpURLConnection c = open(BASE + "Gebetszeiten.apk");
        try {
            int code = c.getResponseCode();
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            long total = c.getContentLengthLong();
            InputStream in = c.getInputStream();
            OutputStream out = session.openWrite("base.apk", 0, total > 0 ? total : -1);
            byte[] buf = new byte[65536];
            long done = 0;
            int last = -1;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                if (total > 0) {
                    int pct = (int) (done * 100 / total);
                    if (pct != last && pct % 5 == 0) {
                        last = pct;
                        progress.onProgress(pct);
                    }
                }
            }
            session.fsync(out);
            out.close();
            in.close();
            Intent callback = new Intent(ctx, InstallReceiver.class).setAction(InstallReceiver.ACTION);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pi = PendingIntent.getBroadcast(ctx, sessionId, callback, flags);
            session.commit(pi.getIntentSender());
        } catch (Exception e) {
            session.abandon();
            throw e;
        } finally {
            c.disconnect();
            session.close();
        }
    }
}
