package com.wirdi.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONObject;

/** إشعار وقت الإقامة: منبّه دقيق للإقامة القادمة، يُعاد ضبطه بعد كل إشعار وبعد إعادة تشغيل الهاتف. */
public class PrayerAlarms extends BroadcastReceiver {
    static final String ACTION_IQAMA = "com.wirdi.app.IQAMA";
    private static final String CHANNEL = "iqama";
    private static final String EXTRA_NAME = "name";
    private static final String EXTRA_AT = "at";

    private static final String EXTRA_TYPE = "type";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (ACTION_IQAMA.equals(intent.getAction())) {
            long at = intent.getLongExtra(EXTRA_AT, 0);
            // لا نُشعر بتنبيه قديم (مثلًا إن كان الهاتف مطفأً)
            if (Math.abs(System.currentTimeMillis() - at) < 10 * 60000L) {
                notify(ctx, intent.getStringExtra(EXTRA_TYPE), intent.getStringExtra(EXTRA_NAME), intent.getLongExtra("ref", 0));
            }
        }
        // التنبيه / BOOT_COMPLETED / MY_PACKAGE_REPLACED: جدولة التنبيه التالي وتحديث الويدجت
        schedule(ctx);
        WirdiWidget.updateAll(ctx);
    }

    /** يضبط منبّهًا واحدًا لأقرب تنبيه قادم: الإقامة، أو السحور، أو الثلث الأخير في العشر الأواخر. */
    static void schedule(Context ctx) {
        PendingIntent cancel = PendingIntent.getBroadcast(ctx, 20, new Intent(ctx, PrayerAlarms.class).setAction(ACTION_IQAMA),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        WirdiStore st = new WirdiStore(ctx);
        JSONObject p = st.prayerSettings();
        long now = System.currentTimeMillis();
        long best = Long.MAX_VALUE, ref = 0;
        String type = null, name = null;

        // ١) الإقامة
        if (p != null && p.has("lat") && p.optBoolean("notify", true)) {
            PrayerTimes.Status s = PrayerTimes.status(p, now);
            // إن كنا قبل الأذان فالإقامة القادمة هي إقامة هذه الصلاة نفسها
            if (s != null && !s.iqama) s = PrayerTimes.status(p, s.at + 1000);
            if (s != null) { best = s.at; type = "iqama"; name = s.name; }
        }
        JSONObject rc = st.ramadanCfg();
        // ٢) السحور: قبل الإمساك بالدقائق المختارة، في أيام رمضان
        int suhoorMin = rc.optInt("suhoorMin", 30);
        if (suhoorMin > 0) {
            for (int add = 0; add < 3; add++) {
                java.util.Calendar d = WirdiStore.startOfDay(now, add);
                if (st.ramadanDay(d) == 0) continue;
                long imsak = st.dayTimes(d)[0] - WirdiWidget.IMSAK_MS;
                long t = imsak - suhoorMin * 60000L;
                if (t > now) {
                    if (t < best) { best = t; type = "suhoor"; name = null; ref = imsak; }
                    break;
                }
            }
        }
        // ٣) التهجّد: الثلث الأخير من ليالي رمضان (كلها أو العشر الأواخر فقط)
        //    ٤) الليالي الوترية من العشر الأواخر: تنبيه عند المغرب، أول الليلة
        String mode = rc.optString("tahajjudMode", rc.optBoolean("tahajjudAlert", true) ? "all" : "off");
        boolean oddAlert = rc.optBoolean("oddAlert", true);
        for (int add = -1; add < 2; add++) {
            java.util.Calendar d = WirdiStore.startOfDay(now, add), next = WirdiStore.startOfDay(now, add + 1);
            int night = st.ramadanDay(next);   // ليلة 22 تسبق يوم 22
            if (night <= 0) continue;
            long maghrib = st.dayTimes(d)[2], fajr = st.dayTimes(next)[0];
            if (oddAlert && night >= 21 && night % 2 == 1 && maghrib > now && maghrib < best) {
                best = maghrib; type = "odd"; name = String.valueOf(night);
            }
            boolean want = mode.equals("all") || (mode.equals("ten") && night >= 21);
            long t = fajr - (fajr - maghrib) / 3;
            if (want && t > now && t < best) { best = t; type = "tahajjud"; name = String.valueOf(night); }
        }

        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (type == null) {
            if (am != null) am.cancel(cancel);
            return;
        }
        Intent i = new Intent(ctx, PrayerAlarms.class).setAction(ACTION_IQAMA)
                .putExtra(EXTRA_TYPE, type).putExtra(EXTRA_NAME, name).putExtra(EXTRA_AT, best).putExtra("ref", ref);
        setExact(ctx, best, PendingIntent.getBroadcast(ctx, 20, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }

    /** منبّه دقيق حتى في وضع توفير الطاقة، مع بديل غير دقيق إن لم يُسمح بالمنبّهات الدقيقة. */
    static void setExact(Context ctx, long at, PendingIntent pi) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static void notify(Context ctx, String type, String name, long ref) {
        if (Build.VERSION.SDK_INT >= 33
                && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "وقت الإقامة", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("تنبيه عند حلول وقت إقامة الصلاة");
            nm.createNotificationChannel(ch);
            NotificationChannel rc = new NotificationChannel("ramadan", "تنبيهات رمضان", NotificationManager.IMPORTANCE_HIGH);
            rc.setDescription("السحور، والتهجّد في الثلث الأخير، والليالي الوترية");
            nm.createNotificationChannel(rc);
            b = new Notification.Builder(ctx, "iqama".equals(type) || type == null ? CHANNEL : "ramadan");
        } else {
            b = new Notification.Builder(ctx).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        }
        PendingIntent open = PendingIntent.getActivity(ctx, 21, new Intent(ctx, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        b.setSmallIcon(R.drawable.ic_notify)
                .setColor(0xFFD4A94F)
                .setContentTitle(title(type, name, ref))
                .setContentText(text(type))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(open);
        nm.notify("iqama".equals(type) || type == null ? 30 : 31, b.build());
    }

    private static String title(String type, String name, long ref) {
        if ("suhoor".equals(type)) return "حان وقت السحور · الإمساك " + WirdiWidget.hhmm(ref);
        if ("tahajjud".equals(type)) return "الثلث الأخير من ليلة " + name + " — قم ولو بركعتين";
        if ("odd".equals(type)) return "الليلة " + name + " من الليالي الوترية ✨";
        return "حان وقت إقامة صلاة " + (name == null ? "" : name);
    }

    private static String text(String type) {
        if ("suhoor".equals(type)) return "«تسحّروا فإن في السحور بركة»";
        if ("tahajjud".equals(type)) return "«ينزل ربنا كل ليلة إلى السماء الدنيا… من يدعوني فأستجيب له»";
        if ("odd".equals(type)) return "«تحرّوا ليلة القدر في الوتر من العشر الأواخر» — اللهم إنك عفو تحب العفو فاعفُ عني";
        return "﴿إِنَّ الصَّلَاةَ كَانَتْ عَلَى الْمُؤْمِنِينَ كِتَابًا مَّوْقُوتًا﴾";
    }
}
