package dev.bloodycocoon;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Prints the app's own artwork: stickers cut out of white paper, console tiles, lettering for games without a logo, and the
 * buddy. Blood names what it wants, as in "g:X:7cdb8a:08cfb6". Everything is drawn from the icon font, the app's font or a
 * sticker file, so a new accent colour needs no new files.
 */
final class Press {
    private static AssetManager assets;
    private static Typeface icons, bold;

    static synchronized void open(AssetManager from) {
        if (assets != null) return;
        icons = Typeface.createFromAsset(from, "icons.ttf");
        bold = Typeface.createFromAsset(from, "Nunito-Bold.ttf");
        assets = from;
    }

    static Typeface bold() { return bold; }

    /** Null when `key` doesn't name a print. */
    static Bitmap print(String key, int size) {
        if (key.length() < 3 || key.charAt(1) != ':') return null;
        String[] p = key.substring(2).split(":", 3);
        switch (key.charAt(0)) {
            case 's': return sticker(p[0], p.length > 1 ? Integer.parseInt(p[1]) : 0, size);
            case 'g': return glyph(p[0], color(p[1]), color(p[2]), size);
            case 't': return tile(p[0], color(p[1]), p.length < 3, size);
            case 'k': return mark(p[0], color(p[1]), size);
            case 'l': return pool(p[0], color(p[1]), p[2].equals("1"), size);
            case 'w': return ripples(size);
            case 'o': return drop(color(p[0]), p[1].equals("1"), size);
            case 'n': return lettering(p[2], color(p[0]), color(p[1]), size);
            case 'd': return doodles(p[0].equals("1"), size);
            case 'b': return buddy(color(p[0]), color(p[1]), size);
            default: return null;
        }
    }

    private static int color(String hex) { return 0xFF000000 | Integer.parseInt(hex, 16); }

    static int mix(int a, int b, float part) {
        int out = 0xFF;
        for (int s = 16; s >= 0; s -= 8) out = out << 8 | Math.round((a >> s & 255) * (1 - part) + (b >> s & 255) * part);
        return out;
    }

    private static Bitmap paper(int w, int h) { return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); }

    private static Paint ink(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setColor(color);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        return p;
    }

    /** One character of the icon font, `size` on each side with its middle at (cx, cy). */
    private static Path shape(String glyph, float cx, float cy, float size) {
        Paint p = ink(0);
        p.setTypeface(icons);
        p.setTextSize(size);
        Path out = new Path();
        // The font's square reaches from 22 parts of 24 above the line to 2 below it.
        p.getTextPath(glyph, 0, glyph.length(), cx - size / 2, cy + size * 10 / 24f, out);
        return out;
    }

    /** Fills a shape from `top` to `low` on white paper cut `edge` wide around it, with a shadow under the paper. */
    private static void cut(Canvas c, Path shape, float edge, int top, int low, RectF over, float drop) {
        Paint under = ink(0x59101020);
        under.setStyle(Paint.Style.FILL_AND_STROKE);
        under.setStrokeWidth(edge * 2);
        under.setMaskFilter(new BlurMaskFilter(drop * 1.6f, BlurMaskFilter.Blur.NORMAL));
        c.save();
        c.translate(0, drop);
        c.drawPath(shape, under);
        c.restore();
        Paint white = ink(0xFFFFFFFF);
        white.setStyle(Paint.Style.FILL_AND_STROKE);
        white.setStrokeWidth(edge * 2);
        c.drawPath(shape, white);
        // Nobody cuts holes into the paper inside a shape, so every line around it is filled too.
        PathMeasure line = new PathMeasure(shape, true);
        do {
            Path one = new Path();
            line.getSegment(0, line.getLength(), one, true);
            c.drawPath(one, white);
        } while (line.nextContour());
        Paint fill = ink(low);
        fill.setShader(new LinearGradient(0, over.top, 0, over.bottom, top, low, Shader.TileMode.CLAMP));
        c.drawPath(shape, fill);
    }

    private static Bitmap glyph(String glyph, int top, int low, int size) {
        Bitmap b = paper(size, size);
        float m = size * 0.17f;
        Path shape = shape(glyph, size / 2f, size * 0.485f, size * 0.7f);
        Canvas c = new Canvas(b);
        cut(c, shape, size * 0.075f, top, low, new RectF(m, m, size - m, size - m), size * 0.03f);
        return b;
    }

    private static Bitmap load(String file) {
        try (InputStream in = assets.open(file)) { return BitmapFactory.decodeStream(in); }
        catch (java.io.IOException e) { return null; }
    }

    /** A sticker file, turned by some degrees. */
    private static Bitmap sticker(String name, int turn, int size) {
        Bitmap from = load("st_" + name + ".webp");
        if (from == null) return null;
        Bitmap b = paper(size, size);
        Matrix m = new Matrix();
        float k = size / (float) from.getWidth();
        m.postScale(k, k);
        m.postRotate(turn, size / 2f, size / 2f);
        new Canvas(b).drawBitmap(from, m, ink(0xFFFFFFFF));
        return b;
    }

    /** Scatters a glyph over an area, faint, for texture. */
    private static void scatter(Canvas c, String glyph, float w, float h, float each, int color) {
        Paint p = ink(color);
        int row = 0;
        for (float y = each * 0.1f; y < h + each; y += each * 0.98f, row++) {
            int col = 0;
            for (float x = (row % 2) * each * 0.62f - each * 0.2f; x < w + each; x += each * 1.24f, col++) {
                c.save();
                c.rotate((row * 37 + col * 23) % 50 - 25, x, y);
                c.drawPath(shape(glyph, x, y, each * ((row + col) % 3 == 0 ? 0.72f : 0.5f)), p);
                c.restore();
            }
        }
    }

    /** A console's or folder's picture for the grid: its colour, its shape all over, and unless that moves by itself, once more big and white. */
    private static Bitmap tile(String glyph, int color, boolean marked, int size) {
        Bitmap b = paper(size, size);
        Canvas c = new Canvas(b);
        int high = mix(color, 0xFFFFFFFF, 0.42f), low = mix(color, 0xFFFFFFFF, 0.04f);
        Paint back = ink(low);
        back.setShader(new LinearGradient(0, 0, 0, size, high, low, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, size, size, back);
        scatter(c, glyph, size, size, size * 0.27f, 0x20FFFFFF);
        // Light from above, as on a glossy button.
        Paint shine = ink(0);
        shine.setShader(new LinearGradient(0, 0, 0, size * 0.55f, 0x4DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        Path top = new Path();
        top.moveTo(0, 0);
        top.lineTo(size, 0);
        top.lineTo(size, size * 0.36f);
        top.quadTo(size / 2f, size * 0.54f, 0, size * 0.36f);
        top.close();
        c.drawPath(top, shine);
        if (marked) c.drawBitmap(mark(glyph, color, size), 0, 0, null);
        return b;
    }

    /** The big white shape on a tile. */
    private static Bitmap mark(String glyph, int color, int size) {
        Bitmap b = paper(size, size);
        Canvas c = new Canvas(b);
        Path mark = shape(glyph, size / 2f, size * 0.5f, size * 0.6f);
        Paint under = ink(0x66000000 | mix(color, 0xFF000000, 0.6f) & 0xFFFFFF);
        under.setMaskFilter(new BlurMaskFilter(size * 0.03f, BlurMaskFilter.Blur.NORMAL));
        c.save();
        c.translate(0, size * 0.025f);
        c.drawPath(mark, under);
        c.restore();
        Paint white = ink(0xFFFFFFFF);
        white.setStyle(Paint.Style.FILL_AND_STROKE);
        white.setStrokeWidth(size * 0.012f);
        c.drawPath(mark, white);
        return b;
    }

    /** The colours of a puddle on the large screen, from above to below. */
    private static Shader wet(int color, boolean dark, float h) {
        return new LinearGradient(0, 0, 0, h, mix(color, 0xFFFFFFFF, dark ? 0.12f : 0.38f), mix(color, dark ? 0xFF000000 : 0xFFFFFFFF, dark ? 0.3f : 0.1f), Shader.TileMode.CLAMP);
    }

    /** Behind a console or folder on the large screen: a puddle of its colour with its shape all over. The ripples and drops move by themselves. */
    private static Bitmap pool(String glyph, int color, boolean dark, int w) {
        int h = w * 9 / 16;
        Bitmap b = paper(w, h);
        Canvas c = new Canvas(b);
        Path pool = puddle(w * 0.74f, h * 0.56f, w * 0.46f, 0);
        Paint fill = ink(color);
        fill.setShader(wet(color, dark, h));
        c.drawPath(pool, fill);
        c.clipPath(pool);
        scatter(c, glyph, w * 1.1f, h, w * 0.105f, 0x24FFFFFF);
        return b;
    }

    /** Three rings, one in the other, as wide as the puddle is. */
    private static Bitmap ripples(int size) {
        Bitmap b = paper(size, size);
        Canvas c = new Canvas(b);
        Paint line = ink(0x73FFFFFF);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(size * 0.0095f);
        c.drawPath(puddle(size / 2f, size / 2f, size * 0.43f, 0.5f), line);
        line.setAlpha(80);
        c.drawPath(puddle(size / 2f, size / 2f, size * 0.3f, 1.1f), line);
        line.setAlpha(50);
        c.drawPath(puddle(size / 2f, size / 2f, size * 0.17f, 1.7f), line);
        return b;
    }

    private static Bitmap drop(int color, boolean dark, int size) {
        Bitmap b = paper(size, size);
        Paint fill = ink(color);
        fill.setShader(wet(color, dark, size * 1.6f));
        new Canvas(b).drawPath(puddle(size / 2f, size / 2f, size * 0.42f, 2), fill);
        return b;
    }

    private static Path puddle(float cx, float cy, float r, float seed) {
        Path p = new Path();
        for (int i = 0; i <= 120; i++) {
            double a = Math.PI * 2 * i / 120;
            double far = r * (1 + 0.09 * Math.sin(a * 3 + seed) + 0.05 * Math.sin(a * 5 + 1.3 + seed * 2) + 0.025 * Math.sin(a * 9 + seed));
            float x = (float) (cx + far * Math.cos(a)), y = (float) (cy + far * Math.sin(a) * 0.86);
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    /** A repeating square of doodles for the background. */
    private static Bitmap doodles(boolean dark, int size) {
        Bitmap b = paper(size, size);
        Canvas c = new Canvas(b);
        // The font's heart, pad, star, handheld, die, spark and disc.
        String[] some = { "\uE002", "\uE009", "\uE01C", "\uE020", "\uE013", "\uE01B", "\uE023" };
        float[][] at = { { .14f, .16f, -18 }, { .47f, .09f, 12 }, { .8f, .2f, 20 }, { .29f, .47f, 16 }, { .64f, .5f, -14 }, { .12f, .79f, 10 }, { .48f, .83f, -8 }, { .85f, .8f, 14 } };
        for (int i = 0; i < at.length; i++) {
            Paint p = ink(dark ? 0x08FFFFFF : 0x8CFFFFFF);
            float x = at[i][0] * size, y = at[i][1] * size;
            c.save();
            c.rotate(at[i][2], x, y);
            c.drawPath(shape(some[i % some.length], x, y, size * (i % 2 == 0 ? 0.2f : 0.25f)), p);
            c.restore();
        }
        return b;
    }

    /** A game's name as a logo, for games nobody drew one for. */
    private static Bitmap lettering(String text, int top, int low, int w) {
        String small = "";
        for (String at : new String[] { " - ", ": " }) {
            int cut = text.indexOf(at);
            if (cut > 1 && small.isEmpty()) { small = text.substring(cut + at.length()); text = text.substring(0, cut); }
        }
        Paint p = ink(0);
        p.setTypeface(bold);
        float big = w * 0.2f;
        List<String> lines;
        // As large as fits on three lines.
        while (true) {
            p.setTextSize(big);
            lines = wrap(text, p, w * 0.84f);
            float widest = 0;
            for (String l : lines) widest = Math.max(widest, p.measureText(l));
            if (big < w * 0.05f || widest <= w * 0.84f && lines.size() <= (big > w * 0.14f ? 2 : 3)) break;
            big *= 0.93f;
        }
        float second = Math.min(big * 0.56f, w * 0.085f);
        List<String> under = new ArrayList<>();
        if (!small.isEmpty()) {
            p.setTextSize(second);
            under = wrap(small, p, w * 0.8f);
            while (under.size() > 2) under.remove(under.size() - 1);
        }
        int h = Math.round(big * 0.98f * lines.size() + second * 1.12f * under.size() + big * 0.75f + w * 0.05f);
        Bitmap b = paper(w, h);
        Canvas c = new Canvas(b);
        c.rotate(-2.5f, w / 2f, h / 2f);
        Path main = new Path(), more = new Path(), one = new Path();
        float y = big * 1.12f;
        float first = y;
        p.setTextSize(big);
        for (String l : lines) { p.getTextPath(l, 0, l.length(), (w - p.measureText(l)) / 2, y, one); main.addPath(one); y += big * 0.98f; }
        float last = y - big * 0.98f;
        y = last + second * 1.32f;
        p.setTextSize(second);
        for (String l : under) { p.getTextPath(l, 0, l.length(), (w - p.measureText(l)) / 2, y, one); more.addPath(one); y += second * 1.12f; }
        int deep = mix(low, 0xFF14101E, 0.72f);
        float edge = big * 0.075f;
        for (int pass = 0; pass < 3; pass++) {
            Paint line = ink(pass == 0 ? 0x66000010 : pass == 1 ? 0xFFFFFFFF : deep);
            line.setStyle(Paint.Style.FILL_AND_STROKE);
            if (pass == 0) line.setMaskFilter(new BlurMaskFilter(edge, BlurMaskFilter.Blur.NORMAL));
            c.save();
            if (pass == 0) c.translate(0, edge * 0.8f);
            line.setStrokeWidth(edge * (pass == 2 ? 2 : 3.7f));
            c.drawPath(main, line);
            line.setStrokeWidth(edge * (pass == 2 ? 1.5f : 3.1f));
            c.drawPath(more, line);
            c.restore();
        }
        Paint fill = ink(low);
        fill.setShader(new LinearGradient(0, first - big * 0.75f, 0, last, new int[] { mix(top, 0xFFFFFFFF, 0.75f), top, low }, new float[] { 0, 0.5f, 1 }, Shader.TileMode.CLAMP));
        c.drawPath(main, fill);
        c.drawPath(more, ink(0xFFFFFFFF));
        return b;
    }

    /** Lines of about the same length, none wider than `room` unless a word is. */
    private static List<String> wrap(String text, Paint p, float room) {
        String[] words = text.trim().split("\\s+");
        List<String> best = null;
        float worst = Float.MAX_VALUE;
        for (int part = 2; part <= 10; part++) {
            List<String> out = new ArrayList<>();
            String line = "";
            for (String word : words) {
                String longer = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && p.measureText(longer) > room * part / 10) { out.add(line); line = word; } else line = longer;
            }
            out.add(line);
            float wide = 0;
            for (String l : out) wide = Math.max(wide, p.measureText(l));
            // One line fewer is worth a wider block.
            float cost = wide > room ? wide * 9 : wide / room + out.size() * 0.8f;
            if (cost < worst) { worst = cost; best = out; }
        }
        return best;
    }

    /** The app's round little friend without its face, which Blood draws. */
    private static Bitmap buddy(int top, int low, int size) {
        Bitmap b = paper(size, size);
        Canvas c = new Canvas(b);
        float r = size * 0.335f, cx = size / 2f, cy = size * 0.54f;
        Path body = new Path();
        body.addOval(cx - r * 0.62f, cy + r * 0.72f, cx - r * 0.08f, cy + r * 1.16f, Path.Direction.CW);
        body.addOval(cx + r * 0.08f, cy + r * 0.72f, cx + r * 0.62f, cy + r * 1.16f, Path.Direction.CW);
        Path round = new Path();
        // Rounder at the bottom than at the top, with a curl.
        round.moveTo(cx - r * 1.04f, cy + r * 0.12f);
        round.cubicTo(cx - r * 1.04f, cy - r * 0.62f, cx - r * 0.6f, cy - r * 0.98f, cx, cy - r * 0.98f);
        round.cubicTo(cx + r * 0.6f, cy - r * 0.98f, cx + r * 1.04f, cy - r * 0.62f, cx + r * 1.04f, cy + r * 0.12f);
        round.cubicTo(cx + r * 1.04f, cy + r * 0.76f, cx + r * 0.62f, cy + r * 1.0f, cx, cy + r * 1.0f);
        round.cubicTo(cx - r * 0.62f, cy + r * 1.0f, cx - r * 1.04f, cy + r * 0.76f, cx - r * 1.04f, cy + r * 0.12f);
        round.close();
        Path curl = new Path();
        curl.moveTo(cx, cy - r * 0.9f);
        curl.cubicTo(cx - r * 0.05f, cy - r * 1.3f, cx + r * 0.4f, cy - r * 1.36f, cx + r * 0.36f, cy - r * 1.1f);
        Paint thread = ink(0);
        thread.setStyle(Paint.Style.STROKE);
        thread.setStrokeWidth(r * 0.13f);
        Path thick = new Path();
        thread.getFillPath(curl, thick);
        body.op(thick, Path.Op.UNION);
        Path all = new Path(body);
        all.op(round, Path.Op.UNION);
        cut(c, all, size * 0.035f, mix(top, 0xFF000000, 0.08f), mix(low, 0xFF000000, 0.14f), new RectF(0, cy - r, size, cy + r), size * 0.022f);
        Paint fill = ink(low);
        fill.setShader(new LinearGradient(0, cy - r, 0, cy + r, mix(top, 0xFFFFFFFF, 0.25f), low, Shader.TileMode.CLAMP));
        c.drawPath(round, fill);
        Paint light = ink(0);
        light.setShader(new RadialGradient(cx - r * 0.42f, cy - r * 0.6f, r * 0.7f, 0x99FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawPath(round, light);
        Paint cheek = ink(0x55FF5C8A);
        cheek.setMaskFilter(new BlurMaskFilter(r * 0.08f, BlurMaskFilter.Blur.NORMAL));
        c.drawOval(cx - r * 0.86f, cy + r * 0.18f, cx - r * 0.44f, cy + r * 0.44f, cheek);
        c.drawOval(cx + r * 0.44f, cy + r * 0.18f, cx + r * 0.86f, cy + r * 0.44f, cheek);
        return b;
    }

    /** A cover cut and framed the way a theme says. */
    static Bitmap framed(Bitmap cover, String how, int size) {
        String[] part = how.split(":", 3);
        float round = Integer.parseInt(part[0]) / 100f * size;
        String dir = part[2];
        Bitmap mask = BitmapFactory.decodeFile(dir + "/mask.png"), over = BitmapFactory.decodeFile(dir + "/overlay.png");
        Bitmap b = paper(size, size);
        Canvas c = new Canvas(b);
        RectF all = new RectF(0, 0, size, size);
        float k = Math.max(size / (float) cover.getWidth(), size / (float) cover.getHeight());
        float w = cover.getWidth() * k, h = cover.getHeight() * k;
        if (mask == null && over == null) {
            // The theme says nothing about this console, so the cover gets the plain rim.
            float edge = size * 0.035f;
            Path rim = new Path(), hole = new Path();
            rim.addRoundRect(all, round, round, Path.Direction.CW);
            hole.addRoundRect(edge, edge, size - edge, size - edge, Math.max(round - edge, 2), Math.max(round - edge, 2), Path.Direction.CW);
            c.drawPath(rim, ink(part[1].equals("1") ? 0xFF2B2B30 : 0xFFFFFFFF));
            android.graphics.BitmapShader paint = new android.graphics.BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            android.graphics.Matrix fit = new android.graphics.Matrix();
            fit.setScale(k, k);
            fit.postTranslate((size - w) / 2, (size - h) / 2);
            paint.setLocalMatrix(fit);
            Paint p = ink(0xFFFFFFFF);
            p.setFilterBitmap(true);
            p.setShader(paint);
            c.drawPath(hole, p);
            return b;
        }
        c.drawBitmap(cover, null, new RectF((size - w) / 2, (size - h) / 2, (size + w) / 2, (size + h) / 2), ink(0xFFFFFFFF));
        if (mask != null) {
            Paint keep = ink(0xFFFFFFFF);
            keep.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
            c.drawBitmap(mask, null, all, keep);
        }
        if (over != null) c.drawBitmap(over, null, all, ink(0xFFFFFFFF));
        return b;
    }

    /** Fills `to` with the middle of a picture. */
    private static void cover(Canvas c, Bitmap from, RectF to, Paint p) {
        float k = Math.max(to.width() / from.getWidth(), to.height() / from.getHeight()), w = from.getWidth() * k, h = from.getHeight() * k;
        c.save();
        c.clipRect(to);
        c.drawBitmap(from, null, new RectF(to.centerX() - w / 2, to.centerY() - h / 2, to.centerX() + w / 2, to.centerY() + h / 2), p);
        c.restore();
    }

    /**
     * A photo on white card with a strip of tape. `whole` shows all of it instead of a part that is 4 by 3. `stuck` lists
     * stickers as name, x, y, size and turn. Blood knows the margins too: see WINDOW in pods.blood.
     */
    static Bitmap polaroid(Bitmap photo, boolean whole, String tape, boolean film, String stuck, String words, int size) {
        float ratio = whole ? photo.getHeight() / (float) photo.getWidth() : 0.75f;
        float foot = whole ? 0.092f : 0.15f, more = 0.0906f + foot + 0.04f;
        float w = Math.min(size, size / (0.8188f * ratio + more));
        float ww = w * 0.8188f, wh = ww * ratio, x = w * 0.0906f;
        Bitmap b = paper(Math.round(w), Math.round(wh + w * more));
        Canvas c = new Canvas(b);
        RectF card = new RectF(w * 0.04f, w * 0.04f, w * 0.96f, b.getHeight() - w * 0.04f);
        Paint under = ink(0x55101020);
        under.setMaskFilter(new BlurMaskFilter(w * 0.018f, BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(card.left, card.top + w * 0.012f, card.right, card.bottom + w * 0.012f, w * 0.012f, w * 0.012f, under);
        c.drawRoundRect(card, w * 0.012f, w * 0.012f, ink(0xFFFFFDF8));
        RectF in = new RectF(x, x, x + ww, x + wh);
        Bitmap on = photo;
        if (!stuck.isEmpty()) {
            on = photo.copy(Bitmap.Config.ARGB_8888, true);
            Canvas d = new Canvas(on);
            for (String one : stuck.split(";")) {
                String[] s = one.split(",");
                int side = Math.max(4, on.getWidth() * Integer.parseInt(s[3]) / 1000);
                Bitmap st = sticker(s[0], Integer.parseInt(s[4]), side);
                if (st != null) d.drawBitmap(st, on.getWidth() * Integer.parseInt(s[1]) / 1000f - side / 2f, on.getHeight() * Integer.parseInt(s[2]) / 1000f - side / 2f, null);
            }
        }
        c.drawRect(in, ink(0xFF17151C));
        cover(c, on, in, ink(0xFFFFFFFF));
        // A little light falls across it.
        Paint shine = ink(0);
        shine.setShader(new LinearGradient(in.left, in.top, in.left + ww * 0.7f, in.bottom, new int[] { 0x24FFFFFF, 0x0AFFFFFF, 0 }, new float[] { 0, 0.42f, 0.44f }, Shader.TileMode.CLAMP));
        c.drawRect(in, shine);
        if (film) {
            float r = ww * (whole ? 0.075f : 0.13f);
            Paint soft = ink(0x66000000);
            soft.setMaskFilter(new BlurMaskFilter(r * 0.3f, BlurMaskFilter.Blur.NORMAL));
            c.drawCircle(in.centerX(), in.centerY() + r * 0.1f, r, soft);
            c.drawCircle(in.centerX(), in.centerY(), r, ink(0xF2FFFFFF));
            c.drawPath(shape("\uE007", in.centerX() + r * 0.05f, in.centerY(), r * 1.15f), ink(color(tape)));
        }
        if (!words.isEmpty()) {
            Paint p = ink(0xFF4A4452);
            p.setTypeface(bold);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(w * (whole ? 0.047f : 0.082f));
            String line = words;
            while (line.length() > 2 && p.measureText(line) > ww) line = line.substring(0, line.length() - 2).trim() + "\u2026";
            c.drawText(line, w / 2, in.bottom + (card.bottom - in.bottom) * (whole ? 0.66f : 0.64f), p);
        }
        // The tape, a little askew, with stripes one can look through.
        float tw = w * (whole ? 0.17f : 0.3f), th = w * (whole ? 0.042f : 0.075f);
        c.save();
        c.rotate(-3, w / 2, w * 0.045f);
        RectF strip = new RectF(w / 2 - tw / 2, w * 0.045f - th / 2, w / 2 + tw / 2, w * 0.045f + th / 2);
        c.drawRect(strip, ink(0xC8000000 | mix(color(tape), 0xFFFFFFFF, 0.45f) & 0xFFFFFF));
        c.clipRect(strip);
        Paint line = ink(0x59FFFFFF);
        line.setStrokeWidth(th * 0.22f);
        for (float i = strip.left - th; i < strip.right + th; i += th * 0.55f) c.drawLine(i, strip.bottom, i + th, strip.top, line);
        c.restore();
        return b;
    }

    /** A theme's preview on white card, ready to be pegged to a line. */
    static Bitmap hung(Bitmap shot, int size) {
        int h = Math.round(size * 0.61f);
        Bitmap b = paper(size, h);
        Canvas c = new Canvas(b);
        float m = size * 0.03f, edge = size * 0.026f, r = size * 0.055f;
        RectF card = new RectF(m, m * 0.6f, size - m, h - m * 1.4f);
        Paint under = ink(0x50101020);
        under.setMaskFilter(new BlurMaskFilter(m * 0.55f, BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(card.left, card.top + m * 0.4f, card.right, card.bottom + m * 0.4f, r, r, under);
        c.drawRoundRect(card, r, r, ink(0xFFFFFFFF));
        RectF in = new RectF(card.left + edge, card.top + edge, card.right - edge, card.bottom - edge);
        // Cut by painting, so that its corners are smooth.
        float k = Math.max(in.width() / shot.getWidth(), in.height() / shot.getHeight());
        android.graphics.BitmapShader paint = new android.graphics.BitmapShader(shot, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix fit = new Matrix();
        fit.setScale(k, k);
        fit.postTranslate(in.centerX() - shot.getWidth() * k / 2, in.centerY() - shot.getHeight() * k / 2);
        paint.setLocalMatrix(fit);
        Paint p = ink(0xFFFFFFFF);
        p.setShader(paint);
        c.drawRoundRect(in, r - edge * 0.6f, r - edge * 0.6f, p);
        return b;
    }

    /** A record with a cover, or a bright label, in its middle. */
    static Bitmap record(Bitmap art, int size) {
        Bitmap b = paper(size, size);
        Canvas c = new Canvas(b);
        float mid = size / 2f, r = size * 0.47f;
        Paint under = ink(0x66000010);
        under.setMaskFilter(new BlurMaskFilter(size * 0.018f, BlurMaskFilter.Blur.NORMAL));
        c.drawCircle(mid, mid + size * 0.012f, r, under);
        c.drawCircle(mid, mid, r, ink(0xFF17161B));
        Paint groove = ink(0x1FFFFFFF);
        groove.setStyle(Paint.Style.STROKE);
        groove.setStrokeWidth(size * 0.0035f);
        for (int i = 0; i < 9; i++) c.drawCircle(mid, mid, r * (0.5f + i * 0.055f), groove);
        // Two wedges of light turn with it, which is how one sees it turn.
        Paint shine = ink(0);
        shine.setShader(new android.graphics.SweepGradient(mid, mid, new int[] { 0, 0x38FFFFFF, 0, 0, 0x24FFFFFF, 0, 0 }, new float[] { 0, 0.07f, 0.15f, 0.5f, 0.57f, 0.65f, 1 }));
        c.drawCircle(mid, mid, r * 0.97f, shine);
        float label = r * 0.44f;
        Path round = new Path();
        round.addCircle(mid, mid, label, Path.Direction.CW);
        if (art != null) {
            float k = Math.max(label * 2 / art.getWidth(), label * 2 / art.getHeight());
            android.graphics.BitmapShader paint = new android.graphics.BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix fit = new Matrix();
            fit.setScale(k, k);
            fit.postTranslate(mid - art.getWidth() * k / 2, mid - art.getHeight() * k / 2);
            paint.setLocalMatrix(fit);
            Paint p = ink(0xFFFFFFFF);
            p.setShader(paint);
            c.drawPath(round, p);
        } else {
            Paint p = ink(0);
            p.setShader(new LinearGradient(0, mid - label, 0, mid + label, 0xFFFFB3C4, 0xFFF0506E, Shader.TileMode.CLAMP));
            c.drawPath(round, p);
            c.drawPath(shape("\uE02B", mid, mid - label * 0.42f, label * 0.62f), ink(0xF2FFFFFF));
        }
        c.drawCircle(mid, mid, r * 0.05f, ink(0xFFF4F2EE));
        return b;
    }

    private Press() {}
}
