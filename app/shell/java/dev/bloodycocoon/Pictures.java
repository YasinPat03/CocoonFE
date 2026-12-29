package dev.bloodycocoon;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

final class Pictures {
    /** u16 path length, path, u16 width, u16 height, RGBA. Null when the file isn't a picture. */
    static byte[] load(String key, int size) {
        String path = key.startsWith("blur:") ? key.substring(5) : key;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        int most = Math.max(o.outWidth, o.outHeight);
        if (most <= 0) return null;
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (most / (o.inSampleSize * 2) >= size) o.inSampleSize *= 2;
        o.inPremultiplied = false;
        Bitmap raw = BitmapFactory.decodeFile(path, o);
        if (raw == null) return null;
        most = Math.max(raw.getWidth(), raw.getHeight());
        int w = raw.getWidth(), h = raw.getHeight();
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
