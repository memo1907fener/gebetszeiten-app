package de.gebetszeiten.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Die mitgelieferten Toene und Rufe (res/raw/snd_*), beschrieben in assets/www/data/sounds.json. */
final class Sounds {

    private static JSONArray items;

    private Sounds() {
    }

    private static synchronized JSONArray items(Context ctx) {
        if (items == null) {
            try (InputStream in = ctx.getAssets().open("www/data/sounds.json")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                items = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("items");
            } catch (Exception e) {
                items = new JSONArray();
            }
        }
        return items;
    }

    private static JSONObject find(Context ctx, String id) {
        JSONArray a = items(ctx);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) {
                return o;
            }
        }
        return null;
    }

    /** Ressourcen-Nummer des Tons oder 0, wenn es ihn nicht gibt. */
    static int res(Context ctx, String id) {
        if (id == null || !id.matches("[a-z0-9_]{1,24}")) {
            return 0;
        }
        return ctx.getResources().getIdentifier("snd_" + id, "raw", ctx.getPackageName());
    }

    static String name(Context ctx, String id) {
        JSONObject o = find(ctx, id);
        return o == null ? id : o.optString("name", id);
    }

    /** Laenge in Sekunden (unbekannt = 0). */
    static double seconds(Context ctx, String id) {
        JSONObject o = find(ctx, id);
        return o == null ? 0 : o.optDouble("sec", 0);
    }
}
