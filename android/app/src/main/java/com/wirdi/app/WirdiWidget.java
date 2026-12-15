package com.wirdi.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

/** ويدجت للعرض فقط: إحصائيات أوراد اليوم (ما اكتمل وما ينقص) مع الصلاة القادمة. العدّ داخل التطبيق. */
public class WirdiWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.wirdi.app.REFRESH";
    static final String EXTRA_WIRD = "wird";
    private static final long LOOKAHEAD = 3000, REFRESH_EARLY = 2000;
    static final long IMSAK_MS = 10 * 60000L; // الإمساك قبل الفجر بعشر دقائق

    // التصميم 1: لكل ورد دائرة حالة + اسمه
    private static final int[] CHIPS = {R.id.c0, R.id.c1, R.id.c2, R.id.c3, R.id.c4, R.id.c5, R.id.c6, R.id.c7};
    private static final int[] DOTS = {R.id.d0, R.id.d1, R.id.d2, R.id.d3, R.id.d4, R.id.d5, R.id.d6, R.id.d7};
    private static final int[] ITEMS = {R.id.it0, R.id.it1, R.id.it2, R.id.it3, R.id.it4, R.id.it5, R.id.it6, R.id.it7};

    private static final int C_TEXT = 0xFFEEF0FF, C_MUTED = 0xFFA9B0D6, C_DONE = 0xFF6EE7B7,
            C_PARTIAL = 0xFFFFC46B, C_MISSED = 0xFFFF8A80;

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        render(ctx, mgr, ids);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        String a = intent.getAction();
        if (ACTION_REFRESH.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_DATE_CHANGED.equals(a)) {
            updateAll(ctx);
        }
    }

    @Override
    public void onDisabled(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(refreshIntent(ctx));
    }

    static void updateAll(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, WirdiWidget.class));
        if (ids.length > 0) render(ctx, mgr, ids);
    }

    private static void render(Context ctx, AppWidgetManager mgr, int[] ids) {
        WirdiStore st = new WirdiStore(ctx);
        st.rollover();
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget);
        v.setOnClickPendingIntent(R.id.w_root, openApp(ctx));

        // ننظر قليلًا إلى الأمام: التحديث يُجدول قبل الأذان بثانيتين، فيُعرض مباشرة العدّ للإقامة
        // بدل أن يتجاوز العدّاد الصفر ويصبح سالبًا
        long ahead = System.currentTimeMillis() + LOOKAHEAD;
        WirdiStore.TimeInfo ti = st.timeInfo(ahead);
        long nextRefresh = renderPrayer(v, st, ti, ahead);
        renderStats(v, st, ti);

        mgr.updateAppWidget(ids, v);
        scheduleRefresh(ctx, st, nextRefresh);
    }

    // ———— الصلاة القادمة ————
    private static long renderPrayer(RemoteViews v, WirdiStore st, WirdiStore.TimeInfo ti, long ahead) {
        JSONObject p = st.prayerSettings();
        long now = System.currentTimeMillis();
        if (p == null || !p.has("lat")) {
            v.setTextViewText(R.id.w_p_label, "أوقات الصلاة · من إعدادات التطبيق");
            v.setTextViewText(R.id.w_p_name, "حدّد موقعك");
            v.setTextViewText(R.id.w_p_time, "");
            v.setViewVisibility(R.id.w_p_box, View.GONE);
            return Long.MAX_VALUE;
        }
        PrayerTimes.Status nx = PrayerTimes.status(p, ahead);
        if (nx == null) {
            v.setViewVisibility(R.id.w_p_box, View.GONE);
            return Long.MAX_VALUE;
        }
        String city = p.optString("city", "");
        // رمضان: المغرب = الإفطار، وقبل الفجر نعدّ إلى الإمساك
        int rday = st.ramadanDay(ti.wirdDay);
        String name = nx.iqama ? "الإقامة" : nx.name, cap = nx.iqama ? "حتى الإقامة" : "حتى الأذان";
        long at = nx.at;
        if (rday > 0 && !nx.iqama) {
            if (nx.index == 3) { name = "الإفطار"; cap = "حتى الإفطار"; }
            else if (nx.index == 0 && ahead < nx.adhan - IMSAK_MS) { name = "الإمساك"; cap = "حتى الإمساك"; at = nx.adhan - IMSAK_MS; }
        }
        if (nx.iqama) {
            // بين الأذان والإقامة: عدّ تنازلي حتى الإقامة
            v.setTextViewText(R.id.w_p_label, "حان وقت " + nx.name + " · أُذّن " + hhmm(nx.adhan));
            v.setTextColor(R.id.w_p_label, C_PARTIAL);
        } else if (ti.period.equals("night")) {
            // الفراغ بين العشاء والفجر: ترغيب في قيام الليل
            int len = rday > 0 ? st.ramadanLength(ti.wirdDay) : 0;
            String night = rday <= 0 ? "☾ قيام الليل"
                    : rday + 1 > len ? "☾ ليلة العيد"
                    : "☾ ليلة " + (rday + 1) + ((rday + 1) >= 21 && (rday + 1) % 2 == 1 ? " وترية ✨" : "");
            v.setTextViewText(R.id.w_p_label, ahead >= ti.lastThird
                    ? night + " · أنت في الثلث الأخير — قم ولو بركعتين"
                    : night + " · الثلث الأخير " + hhmm(ti.lastThird));
            v.setTextColor(R.id.w_p_label, C_PARTIAL);
        } else if (rday > 0) {
            v.setTextViewText(R.id.w_p_label, "☾ رمضان · اليوم " + rday + " من " + st.ramadanLength(ti.wirdDay));
            v.setTextColor(R.id.w_p_label, C_PARTIAL);
        } else {
            v.setTextViewText(R.id.w_p_label, city.isEmpty() ? "الصلاة القادمة" : "الصلاة القادمة · " + city);
            v.setTextColor(R.id.w_p_label, C_MUTED);
        }
        v.setTextViewText(R.id.w_p_name, name);
        v.setTextViewText(R.id.w_p_time, hhmm(at));
        v.setViewVisibility(R.id.w_p_box, View.VISIBLE);
        v.setTextViewText(R.id.w_p_cap, cap);
        v.setChronometer(R.id.w_p_left, SystemClock.elapsedRealtime() + (at - now), "%s", true);
        v.setChronometerCountDown(R.id.w_p_left, true);
        long t = at - REFRESH_EARLY;
        if (ti.period.equals("night") && ti.lastThird > ahead) t = Math.min(t, ti.lastThird - REFRESH_EARLY);
        return t;
    }

    static String hhmm(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    // ———— إحصائيات الأوراد ————
    private static void renderStats(RemoteViews v, WirdiStore st, WirdiStore.TimeInfo ti) {
        if (!st.hasMeta()) {
            v.setProgressBar(R.id.w_ring, 100, 0, false);
            v.setTextViewText(R.id.w_pct, "");
            for (int id : ITEMS) v.setViewVisibility(id, View.INVISIBLE);
            return;
        }
        int pct = (int) Math.round(st.dayPercent() * 100);
        v.setProgressBar(R.id.w_ring, 100, pct, false);
        v.setTextViewText(R.id.w_pct, pct + "%");

        String per = ti.period;
        for (int i = 0; i < CHIPS.length; i++) {
            if (i >= st.wirds.size()) {
                v.setViewVisibility(ITEMS[i], View.INVISIBLE);
                continue;
            }
            JSONObject w = st.wirds.get(i);
            String name = w.optString("short", w.optString("title"));
            String wp = w.optString("period");
            boolean done = st.isDone(w);
            boolean started = st.fraction(w) > 0;
            // فات وقته: الصباح بعد العصر، والمساء بعد العشاء
            boolean missed = !done && ((wp.equals("morning") && !per.equals("morning"))
                    || (wp.equals("evening") && per.equals("night")));
            boolean due = wp.equals("day") || wp.equals(per) || missed;

            int dot, color;
            if (done) { dot = R.drawable.dot_done; color = C_DONE; }
            else if (missed) { dot = R.drawable.dot_missed; color = C_MISSED; }
            else if (started) { dot = R.drawable.dot_partial; color = C_PARTIAL; }
            else { dot = R.drawable.dot_todo; color = due ? C_TEXT : C_MUTED; }

            v.setViewVisibility(ITEMS[i], View.VISIBLE);
            v.setImageViewResource(DOTS[i], dot);
            v.setTextViewText(CHIPS[i], name);
            v.setTextColor(CHIPS[i], color);
        }
    }

    // ———— التحديث التلقائي: عند الصلاة القادمة، وبداية المساء (١٥:٠٠)، واليوم الجديد (٣:٠٠) ————
    // ———— التحديث التلقائي عند حدود الفترات (الفجر، العصر، العشاء) وعند كل صلاة ————
    private static void scheduleRefresh(Context ctx, WirdiStore st, long prayerAt) {
        long now = System.currentTimeMillis();
        long t = prayerAt;
        for (int add = 0; add < 2; add++) {
            for (long b : st.dayTimes(WirdiStore.startOfDay(now, add))) {
                if (b - REFRESH_EARLY > now) t = Math.min(t, b - REFRESH_EARLY);
            }
        }
        if (t != Long.MAX_VALUE) PrayerAlarms.setExact(ctx, t, refreshIntent(ctx));
    }

    private static PendingIntent refreshIntent(Context ctx) {
        Intent i = new Intent(ctx, WirdiWidget.class).setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(ctx, 10, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent openApp(Context ctx) {
        Intent i = new Intent(ctx, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
