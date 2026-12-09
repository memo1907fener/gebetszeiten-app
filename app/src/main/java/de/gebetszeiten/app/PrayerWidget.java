package de.gebetszeiten.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Homescreen-Widget: naechstes Gebet und die fuenf Zeiten des Tages. */
public class PrayerWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        updateAll(context);
    }

    @Override
    public void onEnabled(Context context) {
        AlarmScheduler.rescheduleAll(context);
    }

    static boolean hasWidgets(Context ctx) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(ctx);
            return m != null && m.getAppWidgetIds(new ComponentName(ctx, PrayerWidget.class)).length > 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void updateAll(Context ctx) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(ctx);
            if (m == null) {
                return;
            }
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, PrayerWidget.class));
            if (ids.length == 0) {
                return;
            }
            Prefs p = new Prefs(ctx);
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget);
            if (!p.hasCity()) {
                v.setTextViewText(R.id.w_city, ctx.getString(R.string.app_name));
                v.setTextViewText(R.id.w_name, "–");
                v.setTextViewText(R.id.w_time, "");
                v.setTextViewText(R.id.w_all, "");
            } else {
                String lang = p.lang();
                String tz = p.tz();
                long[] next = Engine.next(p, System.currentTimeMillis());
                long[] t = Engine.times(p, 0);
                StringBuilder all = new StringBuilder();
                for (int i : Engine.PRAYERS) {
                    if (all.length() > 0) {
                        all.append("  ·  ");
                    }
                    all.append(Engine.hm(t[i], tz));
                }
                v.setTextViewText(R.id.w_city, p.cityName() + " · " + Texts.widgetNext(lang));
                v.setTextViewText(R.id.w_name, Texts.name(lang, (int) next[0]));
                v.setTextViewText(R.id.w_time, Engine.hm(next[1], tz));
                v.setTextViewText(R.id.w_all, all.toString());
            }
            Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            v.setOnClickPendingIntent(R.id.w_root,
                    PendingIntent.getActivity(ctx, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            m.updateAppWidget(ids, v);
        } catch (RuntimeException ignored) {
            // das Widget ist nur eine Zugabe und darf nichts anderes stoeren
        }
    }
}
