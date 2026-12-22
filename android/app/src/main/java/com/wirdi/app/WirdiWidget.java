package com.wirdi.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

/** ويدجت للعرض فقط: إحصائيات أوراد اليوم (ما اكتمل وما ينقص) مع الصلاة القادمة. العدّ داخل التطبيق. */
public class WirdiWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.wirdi.app.REFRESH";
    static final String EXTRA_WIRD = "wird";
    static final long IMSAK_MS = 10 * 60000L; // الإمساك قبل الفجر بعشر دقائق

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

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager mgr, int id, Bundle opts) {
        render(ctx, mgr, new int[]{id});
    }

    private static void render(Context ctx, AppWidgetManager mgr, int[] ids) {
        WirdiStore st = new WirdiStore(ctx);
        st.rollover();
        long now = System.currentTimeMillis();
        WidgetArt.Model m = model(st, now);
        float density = ctx.getResources().getDisplayMetrics().density;
        String[] look = look(st, now, st.widgetLook("theme", "cream"));
        for (int id : ids) {
            Bundle o = mgr.getAppWidgetOptions(id);
            // في الوضع الطولي: أقل عرض مع أكبر ارتفاع
            int w = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
            int h = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
            if (w <= 0 || h <= 0) { w = 370; h = 200; }
            RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget);
            v.setImageViewBitmap(R.id.w_img, WidgetArt.draw(ctx, m, look[0], look[1], w, h, density));
            v.setContentDescription(R.id.w_img, m.describe());
            v.setOnClickPendingIntent(R.id.w_root, openApp(ctx));
            mgr.updateAppWidget(id, v);
        }
        scheduleTick(ctx, now);
    }

    /** {الألوان، الزخرفة}؛ «auto»: كريمي من الفجر إلى المغرب، وليلي بعده */
    static String[] look(WirdiStore st, long now, String theme) {
        if (theme.equals("auto")) {
            long[] t = st.dayTimes(WirdiStore.startOfDay(now, 0));
            theme = now >= t[0] && now < t[2] ? "cream" : "night";
        }
        return new String[]{theme, st.widgetLook("ornament", "none")};
    }

    /** معاينة داخل التطبيق بأوراد المستخدم وصلاته الحالية */
    static Bitmap preview(Context ctx, String theme, String ornament, float density) {
        WirdiStore st = new WirdiStore(ctx);
        long now = System.currentTimeMillis();
        return WidgetArt.draw(ctx, model(st, now), look(st, now, theme)[0], ornament, 370, 200, density);
    }

    /** ما يعرضه الويدجت في لحظة معيّنة */
    static WidgetArt.Model model(WirdiStore st, long now) {
        WidgetArt.Model m = new WidgetArt.Model();
        WirdiStore.TimeInfo ti = st.timeInfo(now);
        prayer(m, st, ti, now);
        wirds(m, st, ti);
        return m;
    }

    // ———— الصلاة القادمة ————
    private static void prayer(WidgetArt.Model m, WirdiStore st, WirdiStore.TimeInfo ti, long now) {
        JSONObject p = st.prayerSettings();
        PrayerTimes.Status nx = p == null || !p.has("lat") ? null : PrayerTimes.status(p, now);
        if (nx == null) {
            m.title = "وِردي";
            m.left = "حدّد موقعك لأوقات الصلاة";
            return;
        }
        // رمضان: المغرب = الإفطار، وقبل الفجر نعدّ إلى الإمساك
        int rday = st.ramadanDay(ti.wirdDay), len = rday > 0 ? st.ramadanLength(ti.wirdDay) : 0;
        long at = nx.at;
        m.title = (nx.iqama ? "إقامة " : "صلاة ") + nx.name;
        if (rday > 0 && !nx.iqama) {
            if (nx.index == 3) m.title = "الإفطار";
            else if (nx.index == 0 && rday < len && now < nx.adhan - IMSAK_MS) { m.title = "الإمساك"; at = nx.adhan - IMSAK_MS; }
        }
        m.time = hhmm(at);
        m.left = "بعد " + span((at - now + 59999) / 60000);

        if (nx.iqama) {
            m.note = "أُذّن " + hhmm(nx.adhan);
        } else if (ti.period.equals("night")) {
            // الفراغ بين العشاء والفجر: ترغيب في قيام الليل
            int night = rday + 1;
            String pre = rday <= 0 ? "" : night > len ? "ليلة العيد، "
                    : "ليلة " + night + (night >= 21 && night % 2 == 1 ? " الوترية، " : "، ");
            m.note = pre + (now >= ti.lastThird ? "أنت في الثلث الأخير" : "الثلث الأخير " + hhmm(ti.lastThird));
        } else if (rday > 0) {
            m.note = "رمضان، اليوم " + rday + " من " + len;
        }
    }

    /** مدة بالعربية: «ساعة و9 دقائق» */
    static String span(long mins) {
        long h = mins / 60, x = mins % 60;
        String a = h == 0 ? "" : h == 1 ? "ساعة" : h == 2 ? "ساعتين" : h + (h <= 10 ? " ساعات" : " ساعة");
        String b = x == 0 ? "" : x == 1 ? "دقيقة" : x == 2 ? "دقيقتين" : x + (x <= 10 ? " دقائق" : " دقيقة");
        return a.isEmpty() ? b : b.isEmpty() ? a : a + " و" + b;
    }

    static String hhmm(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    // ———— الأوراد: ما ذُكر وما بقي ————
    private static void wirds(WidgetArt.Model m, WirdiStore st, WirdiStore.TimeInfo ti) {
        String per = ti.period;
        for (JSONObject w : st.wirds) {
            String wp = w.optString("period");
            // فات وقته: الصباح بعد العصر، والمساء بعد العشاء
            boolean missed = (wp.equals("morning") && !per.equals("morning")) || (wp.equals("evening") && per.equals("night"));
            WidgetArt.State s = st.isDone(w) ? WidgetArt.State.DONE
                    : missed ? WidgetArt.State.MISSED
                    : st.fraction(w) > 0 ? WidgetArt.State.PARTIAL
                    : wp.equals("day") || wp.equals(per) ? WidgetArt.State.TODO : WidgetArt.State.LATER;
            m.items.add(new WidgetArt.Item(w.optString("short", w.optString("title")), s));
        }
    }

    /** العدّ بالدقائق: تحديث عند كل دقيقة، دون إيقاظ الهاتف (RTC لا RTC_WAKEUP) فلا يستهلك البطارية والشاشة مطفأة */
    private static void scheduleTick(Context ctx, long now) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long t = (now / 60000 + 1) * 60000;
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.set(AlarmManager.RTC, t, refreshIntent(ctx));
        else am.setExact(AlarmManager.RTC, t, refreshIntent(ctx));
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
