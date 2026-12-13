package de.gebetszeiten.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.TimeZone;

/**
 * Kurze Rufe aus Ezan und Kamet sowie Koranverse zum Gebet, die in Wecker und Benachrichtigung stehen.
 * Die Auswahl folgt derselben Regel wie in der Oberflaeche (index.html, mottoFor), damit beide dasselbe zeigen.
 */
final class Mottos {

    private static JSONObject data;

    private Mottos() {
    }

    private static synchronized JSONObject data(Context ctx) throws Exception {
        if (data == null) {
            try (InputStream in = ctx.getAssets().open("www/data/motto.json")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                data = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            }
        }
        return data;
    }

    /** Zeile fuer das Gebet {@code prayer} am heutigen Tag, oder null, wenn keine Daten vorhanden sind. */
    static String line(Context ctx, Prefs p, int prayer) {
        try {
            JSONObject d = data(ctx);
            JSONArray items = d.getJSONArray("items");
            long now = System.currentTimeMillis();
            boolean friday = Calendar.getInstance(TimeZone.getTimeZone(p.tz())).get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY;
            JSONObject pick = null;
            JSONArray general = new JSONArray();
            for (int i = 0; i < items.length(); i++) {
                JSONObject it = items.getJSONObject(i);
                if (it.has("p")) {
                    if (it.getInt("p") == prayer && pick == null) {
                        pick = it;
                    }
                } else if (it.optBoolean("fri")) {
                    if (friday && prayer == 2 && pick == null) {
                        pick = it;
                    }
                } else {
                    general.put(it);
                }
            }
            if (pick == null) {
                if (general.length() == 0) {
                    return null;
                }
                long day = Math.floorDiv(now + TimeZone.getDefault().getOffset(now), 86400000L);
                pick = general.getJSONObject((int) Math.floorMod(day + prayer, (long) general.length()));
            }
            return format(d, pick, p.lang());
        } catch (Exception e) {
            return null;
        }
    }

    private static String format(JSONObject d, JSONObject it, String lang) throws Exception {
        JSONObject t = it.getJSONObject("t");
        String text = t.has(lang) ? t.getString(lang) : t.getString("en");
        if ("call".equals(it.optString("k"))) {
            return it.getString("tl") + " – " + text;
        }
        JSONObject ref = d.getJSONObject("ref");
        String label = ref.has(lang) ? ref.getString(lang) : ref.getString("en");
        return text + " (" + label + " " + it.getInt("s") + ":" + it.getInt("a") + ")";
    }
}
