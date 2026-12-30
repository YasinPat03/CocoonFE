package dev.bloodycocoon;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

final class Pictures {
    /**
     * u16 key length, key, u16 width, u16 height, RGBA. Null when there is no such picture.
     *
     * The key is a path, "blur:" and a path, "f:", how round, whether dark, a theme's frame folder, "|" and a path,
     * "i:" and a path without its ending, "shop:" and a theme, "u:" and the address of a picture elsewhere, "h:" and
     * a theme for its preview on white card, "a:" and an app for {@link Apps#icon}, "p:" and what to make of a photo, "v:" and a cover for a record, or something for {@link Press}.
     */
    static byte[] load(String key, int size) {
        if (key.startsWith("f:")) {
            int cut = key.indexOf('|');
            Bitmap cover = decode(key.substring(cut + 1), size);
            return cover == null ? null : pack(key, Press.framed(cover, key.substring(2, cut), size), size);
        }
        if (key.startsWith("i:")) {
            for (String kind : new String[] { ".png", ".webp", ".jpg" }) {
                Bitmap found = decode(key.substring(2) + kind, size);
                if (found != null) return pack(key, found, size);
            }
            return null;
        }
        if (key.startsWith("shop:")) {
            String at = Shop.preview(key.substring(5));
            return at == null ? null : pack(key, decode(at, size), size);
        }
        if (key.startsWith("u:")) {
            String at = Ask.picture(key.substring(2));
            return at == null ? null : pack(key, decode(at, size), size);
        }
        if (key.startsWith("a:")) return pack(key, Apps.icon(key.substring(2), size), size);
        if (key.startsWith("p:")) {
            String[] p = key.substring(2).split("\n", 6);
            Bitmap photo = decode(p[5], size);
            return photo == null ? null : pack(key, Press.polaroid(photo, p[0].equals("whole"), p[1], p[2].equals("1"), p[3], p[4], size), size);
        }
        if (key.startsWith("h:")) {
            String at = Shop.preview(key.substring(2));
            Bitmap shot = at == null ? null : decode(at, size);
            return shot == null ? null : pack(key, Press.hung(shot, size), size);
        }
        if (key.startsWith("v:")) return pack(key, Press.record(key.length() > 2 ? decode(key.substring(2), size / 2) : null, size), size);
        Bitmap made = key.startsWith("/") ? null : Press.print(key, size);
        return pack(key, made != null ? made : decode(key.startsWith("blur:") ? key.substring(5) : key, size), size);
    }

    /** A picture file, or the first frame of a video, no more than twice as big as needed. */
    private static Bitmap decode(String path, int size) {
        if (path.matches("(?i).*\\.(mp4|webm|mkv|m4v|3gp)")) {
            MediaMetadataRetriever film = new MediaMetadataRetriever();
            try {
                film.setDataSource(path);
                // Many begin in the dark.
                Bitmap later = film.getFrameAtTime(1500000);
                return later != null ? later : film.getFrameAtTime(0);
            } catch (RuntimeException e) { return null; }
            finally { try { film.release(); } catch (Exception e) { /* It has nothing left to let go of. */ } }
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        int most = Math.max(o.outWidth, o.outHeight);
        // Themes use an empty picture of one point for "none".
        if (most <= 1) return null;
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (most / (o.inSampleSize * 2) >= size) o.inSampleSize *= 2;
        return BitmapFactory.decodeFile(path, o);
    }

    private static byte[] pack(String key, Bitmap raw, int size) {
        if (raw == null) return null;
        int w = raw.getWidth(), h = raw.getHeight(), most = Math.max(w, h);
        int tw = most <= size ? w : Math.max(1, w * size / most), th = most <= size ? h : Math.max(1, h * size / most);
        int[] from = new int[w * h];
        raw.getPixels(from, 0, w, 0, 0, w, h);
        raw.recycle();
        byte[] name = key.getBytes(StandardCharsets.UTF_8);
        ByteBuffer out = ByteBuffer.allocate(6 + name.length + tw * th * 4);
        out.putShort((short) name.length).put(name).putShort((short) tw).putShort((short) th);
        // Averages every source pixel under a target pixel, so small covers stay clean.
        for (int y = 0; y < th; y++) {
            int y0 = y * h / th, y1 = Math.max(y0 + 1, (y + 1) * h / th);
            for (int x = 0; x < tw; x++) {
                int x0 = x * w / tw, x1 = Math.max(x0 + 1, (x + 1) * w / tw), a = 0, r = 0, g = 0, b = 0;
                for (int j = y0; j < y1; j++) for (int i = x0; i < x1; i++) {
                    int p = from[j * w + i], pa = p >>> 24;
                    a += pa; r += (p >> 16 & 255) * pa; g += (p >> 8 & 255) * pa; b += (p & 255) * pa;
                }
                int n = (y1 - y0) * (x1 - x0), d = Math.max(a, 1);
                out.put((byte) (r / d)).put((byte) (g / d)).put((byte) (b / d)).put((byte) (a / n));
            }
        }
        return out.array();
    }

    private Pictures() {}
}
