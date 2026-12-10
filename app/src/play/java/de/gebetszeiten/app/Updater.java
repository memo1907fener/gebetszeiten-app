package de.gebetszeiten.app;

import android.content.Context;

import org.json.JSONObject;

/** Store-Variante: Updates kommen ueber Google Play, deshalb gibt es hier keinen eigenen Updater. */
final class Updater {

    interface Progress {
        void onProgress(int percent);
    }

    private Updater() {
    }

    static JSONObject check() throws Exception {
        throw new UnsupportedOperationException("Updates kommen ueber Google Play");
    }

    static void install(Context context, Progress progress) throws Exception {
        throw new UnsupportedOperationException("Updates kommen ueber Google Play");
    }
}
