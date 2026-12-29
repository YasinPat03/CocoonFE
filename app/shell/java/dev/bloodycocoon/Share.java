package dev.bloodycocoon;

import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/** Hands a picture of the scrapbook to another app: with its stickers and words on a white frame, or as it is when it has none. */
final class Share {
    static Intent of(MainActivity a, JSONObject c) throws IOException {
        File from = new File(c.optString("path"));
        JSONArray stuck = c.optJSONArray("stuck");
        String note = c.optString("note");
        boolean film = c.optBoolean("film");
        File what = film || (stuck == null || stuck.length() == 0) && note.isEmpty() ? from : made(a, from, stuck, note.isEmpty() ? c.optString("title") : note);
        Uri uri = Files.uri(what);
        Intent send = new Intent(Intent.ACTION_SEND).setType(Files.type(what.getName())).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(null, uri));
        return Intent.createChooser(send, "Share");
    }

    private static File made(MainActivity a, File from, JSONArray stuck, String words) throws IOException {
        Bitmap photo = BitmapFactory.decodeFile(from.getPath());
        File dir = a.getExternalCacheDir() == null ? null : new File(a.getExternalCacheDir(), "shared");
        if (photo == null || dir == null || !dir.isDirectory() && !dir.mkdirs()) throw new IOException("read");
        int w = photo.getWidth(), h = photo.getHeight(), rim = Math.round(w * 0.035f), foot = words.isEmpty() ? rim : Math.round(w * 0.11f);
        Bitmap out = Bitmap.createBitmap(w + rim * 2, h + rim + foot, Bitmap.Config.ARGB_8888);
        Canvas on = new Canvas(out);
        on.drawColor(0xFFFFFDF8);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        on.drawBitmap(photo, rim, rim, p);
        photo.recycle();
        for (int i = 0; stuck != null && i < stuck.length(); i++) {
            JSONArray s = stuck.optJSONArray(i);
            int size = Math.max(8, w * s.optInt(3) / 1000);
            Bitmap b = Press.print("s:" + s.optString(0) + ":" + s.optInt(4), size);
            if (b != null) on.drawBitmap(b, rim + w * s.optInt(1) / 1000f - size / 2f, rim + h * s.optInt(2) / 1000f - size / 2f, p);
        }
        if (!words.isEmpty()) {
            p.setTypeface(Press.bold());
            p.setColor(0xFF3A3440);
            p.setTextAlign(Paint.Align.CENTER);
            float size = foot * 0.46f;
            p.setTextSize(size);
            if (p.measureText(words) > w) p.setTextSize(size * w / p.measureText(words));
            on.drawText(words, out.getWidth() / 2f, h + rim + foot * 0.64f, p);
        }
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 86400000) f.delete();
        String name = from.getName();
        File to = new File(dir, (name.lastIndexOf('.') > 0 ? name.substring(0, name.lastIndexOf('.')) : name) + ".png");
        try (OutputStream file = new FileOutputStream(to)) { out.compress(Bitmap.CompressFormat.PNG, 100, file); }
        out.recycle();
        return to;
    }

    private Share() { }
}
