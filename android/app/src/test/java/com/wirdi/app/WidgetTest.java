package com.wirdi.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.TimeZone;

/** يرسم الويدجت في حالات مختلفة إلى build/widget/*.png ويتحقق مما يعرضه. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WidgetTest {
    private static final String BASE = w("morning", "الصباح", "morning") + "," + w("salawat_am", "ﷺ صباحًا", "morning") + ","
            + w("evening", "المساء", "evening") + "," + w("salawat_pm", "ﷺ مساءً", "evening") + ","
            + w("tahlil", "تهليل", "day") + "," + w("tasbih", "تسبيح", "day") + "," + w("istighfar", "استغفار", "day");
    private static final String DONE5 = "'morning':D,'salawat_am':D,'tahlil':D,'tasbih':D,'istighfar':{'s':0,'c':4,'done':false}";
    private Context ctx;

    private static String w(String id, String name, String period) {
        return "{'id':'" + id + "','short':'" + name + "','period':'" + period + "','type':'dhikr','steps':[{'title':'x','count':10}]}";
    }

    @Before
    public void setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Qatar"));
        ctx = RuntimeEnvironment.getApplication();
    }

    private WidgetArt.Model shot(String file, String when, String prog, String extra, String ramadan, float w, float h) throws Exception {
        WirdiStore.saveMeta(ctx, "[" + BASE + extra + "]");
        WirdiStore.saveRawState(ctx, "{'day':'2026-12-22','prog':{" + prog.replace("D", "{'s':0,'c':10,'done':true}")
                + "},'settings':{'prayer':{'method':'qatar','lat':25.2285,'lng':51.531}" + ramadan + "}}");
        long now = new SimpleDateFormat("yyyy-MM-dd HH:mm").parse(when).getTime();
        WidgetArt.Model m = WirdiWidget.model(new WirdiStore(ctx), now);
        png(file, WidgetArt.draw(ctx, m, "cream", "none", w, h, 2.5f));
        return m;
    }

    private static void png(String file, Bitmap b) throws Exception {
        File f = new File("build/widget", file + ".png");
        f.getParentFile().mkdirs();
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test
    public void looks() throws Exception {
        WidgetArt.Model m = shot("afternoon", "2026-12-22 15:40", "'salawat_am':D,'tahlil':D,'tasbih':D,'istighfar':{'s':0,'c':4,'done':false}",
                "," + w("quran", "القرآن", "day"), "", 370, 200);
        for (String t : new String[]{"cream", "night", "black", "emerald", "wine", "iznik"})
            for (String o : new String[]{"none", "girih", "hex", "floral", "mosque", "arches", "sky"})
                png("looks/" + t + "-" + o, WidgetArt.draw(ctx, m, t, o, 370, 200, 2.5f));
        // التلقائي: كريمي نهارًا، ليلي بعد المغرب
        WirdiStore st = new WirdiStore(ctx);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        assertEquals("cream", WirdiWidget.look(st, f.parse("2026-12-22 12:00").getTime(), "auto")[0]);
        assertEquals("night", WirdiWidget.look(st, f.parse("2026-12-22 17:00").getTime(), "auto")[0]);
        assertEquals("night", WirdiWidget.look(st, f.parse("2026-12-22 03:00").getTime(), "auto")[0]);
    }

    @Test
    public void draws() throws Exception {
        String quran = "," + w("quran", "القرآن", "day");
        String ram = "," + w("khatma", "الختمة", "day") + "," + w("iftar", "الإفطار", "evening") + "," + w("qadr", "ليلة القدر", "day");

        WidgetArt.Model m = shot("afternoon", "2026-12-22 15:40", DONE5, quran, "", 370, 200);
        assertEquals("صلاة المغرب", m.title);
        assertEquals("16:49", m.time);
        assertEquals("بعد ساعة و9 دقائق", m.left);
        assertEquals(4, m.done());
        assertEquals(WidgetArt.State.PARTIAL, m.items.get(6).state);
        assertEquals(WidgetArt.State.TODO, m.items.get(2).state);

        assertEquals(WidgetArt.State.LATER, shot("morning", "2026-12-22 08:00", "", quran, "", 370, 200).items.get(2).state);

        // لحظة الأذان: لا عدّ سالب، بل الإقامة مباشرة
        m = shot("iqama", "2026-12-22 18:19", DONE5 + ",'evening':D,'salawat_pm':D,'quran':D", quran, "", 370, 200);
        assertEquals("إقامة العشاء", m.title);
        assertEquals("بعد 20 دقيقة", m.left);

        m = shot("night", "2026-12-22 22:00", "'tahlil':D", quran, "", 370, 200);
        assertEquals(WidgetArt.State.MISSED, m.items.get(0).state);
        assertTrue(m.note.startsWith("الثلث الأخير"));

        m = shot("ramadan-day", "2026-12-22 15:40", DONE5, ram, ",'ramadan':{'preview':true,'previewDay':12}", 370, 200);
        assertEquals("الإفطار", m.title);
        assertEquals("رمضان، اليوم 12 من 30", m.note);

        m = shot("ramadan-night", "2026-12-22 22:00", DONE5, ram, ",'ramadan':{'preview':true,'previewDay':22}", 370, 200);
        assertEquals("الإمساك", m.title);
        assertTrue(m.note.startsWith("ليلة 23 الوترية"));

        shot("narrow", "2026-12-22 15:40", DONE5, quran, "", 260, 190);
        shot("tall", "2026-12-22 15:40", DONE5, quran, "", 360, 290);
    }

    @Test
    public void spans() {
        assertEquals("دقيقتين", WirdiWidget.span(2));
        assertEquals("ساعتين", WirdiWidget.span(120));
        assertEquals("10 ساعات و45 دقيقة", WirdiWidget.span(645));
    }
}
