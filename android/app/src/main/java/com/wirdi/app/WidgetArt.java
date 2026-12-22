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
 * يرسم الويدجت بهيئة صفحة مصحف: إطار مزدوج، ترويسة مذهّبة، ونجمة لكل ورد. الألوان والزخرفة يختارهما المستخدم.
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

    /** ألوان الويدجت */
    static final class Palette {
        int top, bottom;             // الورق (تدرّج من الأعلى إلى الأسفل)
        int gold, line2, star, check; // الإطار الخارجي والداخلي، والنجمة وعلامتها
        int ink, second, done, faded, red;
        int[] header;                // تدرّج الترويسة
        int oval, title, pattern;    // pattern بشفافيته

        static Palette of(String id) {
            Palette p = new Palette();
            // ذهبي على الورق الداكن: مشترك بين الثيمات الداكنة
            p.header = new int[]{0xFFC9A24C, 0xFFE9D39A};
            p.gold = 0xFFC9A24C; p.star = 0xFFDDB757; p.check = 0xFF1B2A22;
            p.ink = 0xFFFFFFFF; p.second = 0xFFECCB7E; p.done = 0xFFECCB7E; p.faded = 0xFFA9ACB4; p.red = 0xFFFF9C8F;
            switch (id) {
                case "night":
                    p.top = 0xFF1B2350; p.bottom = 0xFF10152F; p.line2 = 0x66ECCB7E;
                    p.oval = 0xFF161D42; p.title = 0xFFF4DDA2; p.pattern = 0x2EC3CBFF;
                    break;
                case "black":
                    p.top = p.bottom = 0xFF000000; p.line2 = 0x59C9A24C;
                    p.oval = 0xFF000000; p.title = 0xFFECCB7E; p.pattern = 0x3BC9A24C;
                    break;
                case "emerald":
                    p.top = 0xFF12543F; p.bottom = 0xFF0A3529; p.line2 = 0x66ECCB7E;
                    p.oval = 0xFF0C3F30; p.title = 0xFFF4DDA2; p.pattern = 0x30E9D39A; p.faded = 0xFFA5BDB2;
                    break;
                case "wine":
                    p.top = 0xFF5C1B2C; p.bottom = 0xFF3A0F1B; p.line2 = 0x66ECCB7E;
                    p.oval = 0xFF47131F; p.title = 0xFFF4DDA2; p.pattern = 0x30F0C9A0; p.faded = 0xFFC7A8AC; p.red = 0xFFFFB3A3;
                    break;
                case "iznik": // خزف إزنيق: أبيض وأزرق
                    p.top = 0xFFFAFCFD; p.bottom = 0xFFEAF2F7; p.gold = 0xFF2B6CA3; p.line2 = 0x802A9D9A;
                    p.header = new int[]{0xFF1F5C94, 0xFF3F8CC4}; p.oval = 0xFFFAFCFD; p.title = 0xFF174A78;
                    p.star = 0xFF3F8CC4; p.check = 0xFFFFFFFF; p.ink = 0xFF14212B; p.second = 0xFF1F5C94;
                    p.done = 0xFF1F5C94; p.faded = 0xFF61717D; p.red = 0xFFB23A2C; p.pattern = 0x2E2B6CA3;
                    break;
                default: // cream
                    p.top = p.bottom = 0xFFFBF6E8; p.gold = 0xFFB8913A; p.line2 = 0x662F7A5A;
                    p.oval = 0xFFFFF8E6; p.title = 0xFF1B4D3A; p.check = 0xFF1B4D3A; p.ink = 0xFF1B1B1B;
                    p.second = 0xFF7A5A12; p.done = 0xFF1B4D3A; p.faded = 0xFF75694F; p.red = 0xFFA8382A; p.pattern = 0x3DB8913A;
            }
            return p;
        }
    }

    private static final float BASE_W = 370, BASE_H = 200, SIDE = 24;

    private static Typeface amiri, medium, semi, bold;

    private static synchronized void fonts(Context c) {
        if (bold != null) return;
        amiri = Typeface.createFromAsset(c.getAssets(), "www/fonts/Amiri-Bold.ttf");
        medium = Typeface.createFromAsset(c.getAssets(), "www/fonts/IBMPlexSansArabic-Medium.ttf");
        semi = Typeface.createFromAsset(c.getAssets(), "www/fonts/IBMPlexSansArabic-SemiBold.ttf");
        bold = Typeface.createFromAsset(c.getAssets(), "www/fonts/IBMPlexSansArabic-Bold.ttf");
    }

    /** wDp/hDp: حجم الويدجت على الشاشة؛ density: كثافة الهاتف */
    static Bitmap draw(Context ctx, Model m, String theme, String ornament, float wDp, float hDp, float density) {
        fonts(ctx);
        float px = Math.min(density, 1400f / Math.max(wDp, hDp)); // حد لحجم الصورة المرسلة للشاشة الرئيسية
        Bitmap bmp = Bitmap.createBitmap(Math.round(wDp * px), Math.round(hDp * px), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        // وحدات التصميم: نكبّر أو نصغّر كل شيء معًا، والمساحة الزائدة تذهب لصفوف الأوراد
        float u = Math.min(wDp / BASE_W, hDp / BASE_H);
        c.scale(u * px, u * px);
        new WidgetArt(c, wDp / u, hDp / u, Palette.of(theme)).page(m, ornament);
        return bmp;
    }

    private final Canvas c;
    private final float w, h;
    private final Palette pal;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG),
            text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

    private WidgetArt(Canvas c, float w, float h, Palette pal) {
        this.pal = pal;
        this.c = c;
        this.w = w;
        this.h = h;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    private void page(Model m, String ornament) {
        fill.setShader(new LinearGradient(0, 0, 0, h, pal.top, pal.bottom, Shader.TileMode.CLAMP));
        c.drawRoundRect(1, 1, w - 1, h - 1, 27, 27, fill);
        fill.setShader(null);
        ornament(ornament);
        frame(1.5f, 26.5f, pal.gold, 1.4f);
        frame(4.5f, 23.5f, pal.gold, 1.1f);
        frame(8.5f, 19.5f, pal.line2, 1f);

        header(m.title);

        // الوقت يمينًا، والباقي يسارًا
        put(m.time, w - SIDE, 82, Paint.Align.RIGHT, bold, 34, pal.ink, w * .42f);
        float room = w - 2 * SIDE - width(m.time, bold, 34) - 14;
        if (m.note.isEmpty()) {
            put(m.left, SIDE, 83, Paint.Align.LEFT, semi, 18, pal.second, room);
        } else {
            put(m.left, SIDE, 74, Paint.Align.LEFT, semi, 17, pal.second, room);
            put(m.note, SIDE, 94, Paint.Align.LEFT, medium, 13, pal.done, room);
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
                new int[]{pal.header[0], pal.header[1], pal.header[0], pal.header[1], pal.header[0]},
                new float[]{0, .2f, .5f, .8f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(box, 12, 12, fill);
        fill.setShader(null);
        line.setColor(pal.gold);
        line.setStrokeWidth(1);
        c.drawRoundRect(box, 12, 12, line);
        fill.setColor(pal.oval);
        float half = box.width() * .36f;
        c.drawOval(w / 2 - half, box.top + 3, w / 2 + half, box.bottom - 3, fill);
        put(title, w / 2, box.centerY(), Paint.Align.CENTER, amiri, 27, pal.title, half * 1.55f);
    }

    private void divider(Model m) {
        if (m.items.isEmpty()) return;
        String s = m.done() == m.items.size() ? "أتممت أورادك" : "تم " + m.done() + " من " + m.items.size();
        float half = width(s, semi, 12.5f) / 2 + 9;
        line.setColor((pal.gold & 0xFFFFFF) | 0x80000000);
        line.setStrokeWidth(1);
        c.drawLine(SIDE, 110, w / 2 - half, 110, line);
        c.drawLine(w / 2 + half, 110, w - SIDE, 110, line);
        put(s, w / 2, 110, Paint.Align.CENTER, semi, 12.5f, pal.second, w);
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
            int color = it.state == State.DONE ? pal.done : it.state == State.MISSED ? pal.red
                    : it.state == State.LATER ? pal.faded : it.state == State.PARTIAL ? pal.second : pal.ink;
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
        fill.setColor(pal.star);
        if (st == State.DONE) c.drawPath(p, fill);
        if (st == State.PARTIAL) {
            c.save();
            c.clipRect(20, 0, 40, 40);
            c.drawPath(p, fill);
            c.restore();
        }
        line.setColor(st == State.MISSED ? pal.red : st == State.LATER ? (pal.faded & 0xFFFFFF) | 0x99000000 : pal.gold);
        line.setStrokeWidth(2.4f);
        c.drawPath(p, line);
        if (st == State.DONE) {
            line.setColor(pal.check);
            line.setStrokeWidth(4);
            Path k = new Path();
            k.moveTo(12.5f, 20.5f);
            k.lineTo(18, 26);
            k.lineTo(27.5f, 15);
            c.drawPath(k, line);
        }
        c.restore();
    }

    // ———— الزخارف: خلف الكتابة وبلون خافت حتى لا تزاحمها ————
    private void ornament(String id) {
        Path clip = new Path();
        clip.addRoundRect(new RectF(9, 9, w - 9, h - 9), 19, 19, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        line.setColor(pal.pattern);
        line.setStrokeWidth(1.2f);
        fill.setColor(pal.pattern);
        switch (id) {
            case "girih": lattice(8, 19); break;
            case "hex": lattice(6, 15); break;
            case "floral": floral(); break;
            case "mosque": mosque(); break;
            case "arches": arches(); break;
            case "sky": sky(); break;
            default:
        }
        fill.setColor(0xFF000000); // وإلا ورثت الترويسة شفافية الزخرفة
        c.restore();
    }

    private static Path starPath(float x, float y, int n, float outer, float inner, double turn) {
        Path p = new Path();
        for (int k = 0; k < 2 * n; k++) {
            double a = turn + Math.PI * k / n;
            float q = k % 2 == 0 ? outer : inner;
            float px = x + (float) Math.cos(a) * q, py = y + (float) Math.sin(a) * q;
            if (k == 0) p.moveTo(px, py); else p.lineTo(px, py);
        }
        p.close();
        return p;
    }

    /** نجوم متلامسة الرؤوس: الثمانية على شبكة مربعة (النجمة والصليب)، والسداسية على شبكة مثلثة */
    private void lattice(int n, float q) {
        boolean oct = n == 8;
        float inner = oct ? q * .7654f : q * .5774f, dy = oct ? 2 * q : q * 1.7321f;
        int row = 0;
        // من المنتصف إلى الطرفين، فتبقى الحواف متناظرة
        float x0 = w / 2 - 2 * q * (float) Math.ceil(w / 4 / q), y0 = h - 9 - q - dy * (float) Math.ceil(h / dy);
        for (float y = y0; y < h + q; y += dy, row++)
            for (float x = x0 - (!oct && row % 2 == 1 ? q : 0); x < w + 2 * q; x += 2 * q) {
                c.drawPath(starPath(x, y, n, q, inner, 0), line);
                c.drawPath(starPath(x, y, n, q * .5f, q * .5f * inner / q, 0), line);
            }
    }

    /** توريق: غصن متموّج يحمل أوراقًا، وزهرة في كل انحناءة */
    private void floral() {
        float len = 92, amp = 13, gap = 46;
        int row = 0;
        for (float y = h - 32; y > -gap; y -= gap, row++) {
            float ph = row % 2 == 0 ? 0 : (float) Math.PI;
            Path v = new Path();
            for (float x = -4; x <= w + 4; x += 3) {
                float yy = y + amp * (float) Math.sin(2 * Math.PI * (x - w / 2) / len + ph);
                if (x == -4) v.moveTo(x, yy); else v.lineTo(x, yy);
            }
            c.drawPath(v, line);
            int k = 0;
            for (float x = w / 2 - len * 4; x < w + len; x += len / 8, k++) {
                double t = 2 * Math.PI * (x - w / 2) / len + ph;
                float yy = y + amp * (float) Math.sin(t);
                double slope = Math.atan(amp * 2 * Math.PI / len * Math.cos(t));
                leaf(x, yy, slope + (k % 2 == 0 ? .85 : -.85), 12);
                if (Math.abs(Math.sin(t)) > .99) {
                    float fy = y - Math.signum((float) Math.sin(t)) * 6;
                    for (int j = 0; j < 6; j++) leaf(x, fy, j * Math.PI / 3 + .52, 8);
                }
            }
        }
    }

    private void leaf(float x, float y, double a, float len) {
        c.save();
        c.translate(x, y);
        c.rotate((float) Math.toDegrees(a));
        Path p = new Path();
        p.quadTo(len * .45f, -len * .42f, len, 0);
        p.quadTo(len * .45f, len * .42f, 0, 0);
        c.drawPath(p, fill);
        c.restore();
    }

    /** أفق مسجد: قبة كبيرة وقباب ومآذن */
    private void mosque() {
        Path p = new Path();
        float g = h, m = w / 2;
        box(p, 0, g - 30, w, g);
        dome(p, m, g - 44, 40);
        box(p, m - 50, g - 46, m + 50, g - 28);
        for (int s = -1; s <= 1; s += 2) {
            dome(p, m + s * 78, g - 30, 21);
            dome(p, m + s * 142, g - 30, 15);
            minaret(p, m + s * 110, g, 108);
            minaret(p, m + s * 168, g, 78);
        }
        c.drawPath(p, fill); // قطعة واحدة: لا يغمق اللون عند التداخل
    }

    private static void box(Path out, float l, float t, float r, float b) {
        Path p = new Path();
        p.addRect(l, t, r, b, Path.Direction.CW);
        out.op(p, Path.Op.UNION);
    }

    private static void dome(Path out, float x, float base, float q) {
        Path p = new Path();
        p.moveTo(x - q, base);
        p.cubicTo(x - q * 1.25f, base - q * .8f, x - q * .35f, base - q * 1.05f, x, base - q * 1.5f);
        p.cubicTo(x + q * .35f, base - q * 1.05f, x + q * 1.25f, base - q * .8f, x + q, base);
        p.close();
        out.op(p, Path.Op.UNION);
        box(out, x - .8f, base - q * 1.5f - 8, x + .8f, base - q * 1.4f);
        Path f = new Path();
        f.addCircle(x, base - q * 1.5f - 9, 2.2f, Path.Direction.CW);
        out.op(f, Path.Op.UNION);
    }

    private static void minaret(Path out, float x, float g, float t) {
        box(out, x - 4, g - t - .5f, x + 4, g);
        box(out, x - 7, g - t * .72f, x + 7, g - t * .72f + 4);
        box(out, x - 6.5f, g - t, x + 6.5f, g - t + 3.5f);
        Path p = new Path();
        p.moveTo(x - 4, g - t);
        p.lineTo(x, g - t - 17);
        p.lineTo(x + 4, g - t);
        p.close();
        out.op(p, Path.Op.UNION);
    }

    /** رواق من أقواس مدبّبة متتابعة */
    private void arches() {
        int n = Math.max(3, Math.round((w - 18) / 70));
        float a = (w - 18) / n, base = h, spring = h - 52, top = h - 104;
        for (int i = 0; i < n; i++) {
            float x = 9 + a * i;
            for (int k = 0; k < 3; k++) {
                float in = 4 + k * 5, l = x + in, rr = x + a - in, mid = x + a / 2, t = top + in * 1.3f;
                Path p = new Path();
                p.moveTo(l, base);
                p.lineTo(l, spring);
                p.cubicTo(l, spring - 26, mid - 10, t + 16, mid, t);
                p.cubicTo(mid + 10, t + 16, rr, spring - 26, rr, spring);
                p.lineTo(rr, base);
                c.drawPath(p, line);
            }
            c.drawPath(starPath(x, top + 14, 8, 8, 6.1f, 0), line);
        }
        c.drawPath(starPath(w - 9, top + 14, 8, 8, 6.1f, 0), line);
    }

    /** هلال ونجوم */
    private void sky() {
        Path moon = new Path(), cut = new Path();
        float x = w * .5f, y = h - 46, q = 34;
        moon.addCircle(x, y, q, Path.Direction.CW);
        cut.addCircle(x + 14, y - 9, q * .83f, Path.Direction.CW);
        moon.op(cut, Path.Op.DIFFERENCE);
        c.drawPath(moon, fill);
        c.drawPath(starPath(x + 17, y - 8, 5, 9, 3.8f, -Math.PI / 2), fill);
        java.util.Random rnd = new java.util.Random(7); // ثابت: لا تتحرك النجوم مع كل تحديث
        for (int i = 0; i < 46; i++) {
            float sx = 14 + rnd.nextFloat() * (w - 28), sy = 62 + rnd.nextFloat() * (h - 74), sq = 1.5f + rnd.nextFloat() * 4;
            if (Math.hypot(sx - x, sy - y) > q + 8) c.drawPath(starPath(sx, sy, 4, sq, sq * .3f, 0), fill);
        }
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
