package com.wirdi.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.List;

/**
 * يرسم الويدجت بهيئة صفحة مصحف (نفس نمط القارئ): ورق كريمي، إطار مزدوج، ترويسة مذهّبة، ونجمة لكل ورد.
 * نرسمه صورةً لأن الويدجت العادي لا يقبل خطوط التطبيق ويستعمل خط الهاتف.
 */
final class WidgetArt {
    enum State { DONE, PARTIAL, TODO, LATER, MISSED }

    static final class Item {
        final String name;
        final State state;
        Item(String name, State state) { this.name = name; this.state = state; }
    }

    static final class Model {
        String title = "", time = "", left = "", note = "";
        final List<Item> items = new ArrayList<>();

        int done() {
            int n = 0;
            for (Item i : items) if (i.state == State.DONE) n++;
            return n;
        }

        /** وصف منطوق لقارئ الشاشة */
        String describe() {
            StringBuilder did = new StringBuilder(), rest = new StringBuilder();
            for (Item i : items) {
                StringBuilder b = i.state == State.DONE ? did : rest;
                b.append(b.length() > 0 ? "، " : "").append(i.name);
            }
            return title + " " + time + " " + left + ". " + note
                    + (did.length() > 0 ? ". تم: " + did : "") + (rest.length() > 0 ? ". بقي: " + rest : "");
        }
    }

    private static final int PAPER = 0xFFFBF6E8, GOLD = 0xFFB8913A, GOLD_DARK = 0xFF7A5A12, STAR = 0xFFDDB757,
            GREEN = 0xFF1B4D3A, INK = 0xFF1B1B1B, FADED = 0xFF75694F, RED = 0xFFA8382A;
    private static final float BASE_W = 370, BASE_H = 200, SIDE = 24;

    private static Typeface amiri, medium, semi, bold;

    private static void fonts(Context c) {
        if (bold != null) return;
        amiri = Typeface.createFromAsset(c.getAssets(), "www/fonts/Amiri-Bold.ttf");
        medium = Typeface.createFromAsset(c.getAssets(), "www/fonts/IBMPlexSansArabic-Medium.ttf");
        semi = Typeface.createFromAsset(c.getAssets(), "www/fonts/IBMPlexSansArabic-SemiBold.ttf");
        bold = Typeface.createFromAsset(c.getAssets(), "www/fonts/IBMPlexSansArabic-Bold.ttf");
    }

    /** wDp/hDp: حجم الويدجت على الشاشة؛ density: كثافة الهاتف */
    static Bitmap draw(Context ctx, Model m, float wDp, float hDp, float density) {
        fonts(ctx);
        float px = Math.min(density, 1400f / Math.max(wDp, hDp)); // حد لحجم الصورة المرسلة للشاشة الرئيسية
        Bitmap bmp = Bitmap.createBitmap(Math.round(wDp * px), Math.round(hDp * px), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        // وحدات التصميم: نكبّر أو نصغّر كل شيء معًا، والمساحة الزائدة تذهب لصفوف الأوراد
        float u = Math.min(wDp / BASE_W, hDp / BASE_H);
        c.scale(u * px, u * px);
        new WidgetArt(c, wDp / u, hDp / u).page(m);
        return bmp;
    }

    private final Canvas c;
    private final float w, h;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG),
            text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

    private WidgetArt(Canvas c, float w, float h) {
        this.c = c;
        this.w = w;
        this.h = h;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    private void page(Model m) {
        fill.setColor(PAPER);
        c.drawRoundRect(1, 1, w - 1, h - 1, 27, 27, fill);
        frame(1.5f, 26.5f, GOLD, 1.4f);
        frame(4.5f, 23.5f, GOLD, 1.1f);
        frame(8.5f, 19.5f, 0x662F7A5A, 1f);

        header(m.title);

        // الوقت يمينًا، والباقي يسارًا
        put(m.time, w - SIDE, 82, Paint.Align.RIGHT, bold, 34, INK, w * .42f);
        float room = w - 2 * SIDE - width(m.time, bold, 34) - 14;
        if (m.note.isEmpty()) {
            put(m.left, SIDE, 83, Paint.Align.LEFT, semi, 18, GOLD_DARK, room);
        } else {
            put(m.left, SIDE, 74, Paint.Align.LEFT, semi, 17, GOLD_DARK, room);
            put(m.note, SIDE, 94, Paint.Align.LEFT, medium, 13, GREEN, room);
        }

        divider(m);
        grid(m.items, 118, h - 15);
    }

    private void frame(float in, float r, int color, float stroke) {
        line.setColor(color);
        line.setStrokeWidth(stroke);
        c.drawRoundRect(in, in, w - in, h - in, r, r, line);
    }

    private void header(String title) {
        RectF box = new RectF(17, 15, w - 17, 58);
        fill.setShader(new LinearGradient(box.left, 0, box.right, 0,
                new int[]{0xFFC9A24C, 0xFFE9D39A, 0xFFC9A24C, 0xFFE9D39A, 0xFFC9A24C},
                new float[]{0, .2f, .5f, .8f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(box, 12, 12, fill);
        fill.setShader(null);
        line.setColor(0xFF9B7A2E);
        line.setStrokeWidth(1);
        c.drawRoundRect(box, 12, 12, line);
        fill.setColor(0xFFFFF8E6);
        float half = box.width() * .36f;
        c.drawOval(w / 2 - half, box.top + 3, w / 2 + half, box.bottom - 3, fill);
        put(title, w / 2, box.centerY(), Paint.Align.CENTER, amiri, 27, GREEN, half * 1.55f);
    }

    private void divider(Model m) {
        if (m.items.isEmpty()) return;
        String s = m.done() == m.items.size() ? "أتممت أورادك" : "تم " + m.done() + " من " + m.items.size();
        float half = width(s, semi, 12.5f) / 2 + 9;
        line.setColor(0x80B8913A);
        line.setStrokeWidth(1);
        c.drawLine(SIDE, 110, w / 2 - half, 110, line);
        c.drawLine(w / 2 + half, 110, w - SIDE, 110, line);
        put(s, w / 2, 110, Paint.Align.CENTER, semi, 12.5f, GOLD_DARK, w);
    }

    /** الأوراد: أربعة في كل صف (واثنان بخط أكبر إن كان الويدجت طويلًا)، وعرض كل عمود حسب أطول اسم فيه حتى لا يُقطع أي اسم */
    private void grid(List<Item> items, float top, float bottom) {
        if (items.isEmpty()) return;
        int cols = (bottom - top) / ((items.size() + 1) / 2) >= 27 ? 2 : 4, rows = (items.size() + cols - 1) / cols;
        float rowH = Math.min((bottom - top) / rows, 44);
        float y0 = top + ((bottom - top) - rowH * rows) / 2;
        float star = Math.min(cols == 2 ? 30 : 26, rowH - 3), gap = cols == 2 ? 8 : 5, size = Math.min(cols == 2 ? 20 : 15.5f, rowH * .56f);
        float[] col = new float[cols];
        float avail = w - 2 * SIDE + 8, sum;
        while (true) {
            sum = 0;
            for (int k = 0; k < cols; k++) {
                col[k] = 0;
                for (int i = k; i < items.size(); i += cols)
                    col[k] = Math.max(col[k], star + gap + width(items.get(i).name, semi, size));
                sum += col[k];
            }
            if (sum + 9 * (cols - 1) <= avail || size <= 9) break;
            size -= .5f;
        }
        float space = Math.max(4, (avail - sum) / (cols - 1));
        if (cols == 2) space = Math.max(4, avail / 2 - col[0]); // العمود الثاني يبدأ من المنتصف
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            float right = w - SIDE + 4;
            for (int k = 0; k < i % cols; k++) right -= col[k] + space;
            float y = y0 + rowH * (i / cols) + rowH / 2;
            star(right - star, y - star / 2, star, it.state);
            int color = it.state == State.DONE ? GREEN : it.state == State.MISSED ? RED
                    : it.state == State.LATER ? FADED : it.state == State.PARTIAL ? GOLD_DARK : INK;
            put(it.name, right - star - gap, y, Paint.Align.RIGHT, semi, size, color, col[i % cols]);
        }
    }

    private static final float[][] STAR_PTS = {{5, 7}, {8, -2}, {-2, 8}, {7, 5}, {-7, 5}, {2, 8}, {-8, -2}, {-5, 7},
            {-5, -7}, {-8, 2}, {2, -8}, {-7, -5}, {7, -5}, {-2, -8}, {8, 2}};

    /** نجمة علامة الآية: ممتلئة = تم، نصفها = بدأت، فارغة = بقي، حمراء = فات وقته */
    private void star(float x, float y, float s, State st) {
        c.save();
        c.translate(x, y);
        c.scale(s / 40, s / 40);
        Path p = new Path();
        p.moveTo(20, 2);
        for (float[] d : STAR_PTS) p.rLineTo(d[0], d[1]);
        p.close();
        fill.setColor(STAR);
        if (st == State.DONE) c.drawPath(p, fill);
        if (st == State.PARTIAL) {
            c.save();
            c.clipRect(20, 0, 40, 40);
            c.drawPath(p, fill);
            c.restore();
        }
        line.setColor(st == State.MISSED ? RED : st == State.LATER ? 0xFFB5A988 : 0xFF9B7A2E);
        line.setStrokeWidth(2.4f);
        c.drawPath(p, line);
        if (st == State.DONE) {
            line.setColor(GREEN);
            line.setStrokeWidth(4);
            Path k = new Path();
            k.moveTo(12.5f, 20.5f);
            k.lineTo(18, 26);
            k.lineTo(27.5f, 15);
            c.drawPath(k, line);
        }
        c.restore();
    }

    private float width(String s, Typeface f, float size) {
        text.setTypeface(f);
        text.setTextSize(size);
        return text.measureText(s);
    }

    /** نص موسّط عموديًا حول y، ويصغر إن زاد عن العرض المتاح */
    private void put(String s, float x, float y, Paint.Align align, Typeface f, float size, int color, float max) {
        if (s.isEmpty()) return;
        float tw = width(s, f, size);
        if (tw > max) text.setTextSize(size * max / tw);
        text.setColor(color);
        text.setTextAlign(align);
        // التوسيط على حروف ثابتة لا على كل كلمة، حتى تبقى الأسماء في الصف على سطر واحد
        Rect r = new Rect();
        String ref = f == bold ? "0" : f == amiri ? s : "سا";
        text.getTextBounds(ref, 0, ref.length(), r);
        c.drawText(s, x, y - r.exactCenterY(), text);
    }
}
