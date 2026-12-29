package dev.bloodycocoon;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The themes people share for Cocoon: their list, previews and downloads. It only ever reads from the server. */
final class Shop {
    private static final String FROM = "https://silk-pod-api.smokingteargas.workers.dev";
    /** This app's own folder. Cocoon's isn't touched. The same as SILK in theme.blood. */
    private static final File HOME = new File("/storage/emulated/0/BloodyCocoon/silk");
    /** The parts of a theme this app has a use for. */
    private static final List<String> KINDS = Arrays.asList("icon_overlays", "smart_folders", "sounds", "music");
    private static final String[] KIND_NAMES = { "Frames", "Icons", "Sounds", "Music" };
    private static final long ASK = 40L << 20, MOST = 800L << 20;

    private static volatile File cache;
    private static volatile boolean stop;

    static final class Stopped extends IOException { }

    static void open(File dir) { cache = new File(dir, "shop"); }

    private static boolean safe(String id) { return id.matches("[a-z0-9_-]{1,100}"); }

    // The shelves

    /** Sends the list that was kept from last time right away, and then the newest. */
    static void shelves(MainActivity a) {
        File kept = new File(cache, "themes.json");
        boolean any = false;
        if (kept.exists()) {
            try (InputStream in = new java.io.FileInputStream(kept)) {
                a.shelves(new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
                any = true;
                if (System.currentTimeMillis() - kept.lastModified() < 3600000) return;
            } catch (IOException | JSONException e) { kept.delete(); }
        }
        try {
            byte[] all = Net.get(FROM + "/themes");
            if (all == null) throw new IOException("no list");
            JSONArray from = new JSONObject(new String(all, StandardCharsets.UTF_8)).getJSONArray("themes"), to = new JSONArray();
            for (int i = 0; i < from.length(); i++) {
                JSONObject t = from.getJSONObject(i);
                String status = t.optString("status", "approved");
                if (!safe(t.optString("id")) || !status.equals("approved")) continue;
                String about = t.optString("description");
                to.put(new JSONObject().put("id", t.getString("id")).put("name", t.optString("name")).put("author", t.optString("author"))
                        .put("about", about.length() > 400 ? about.substring(0, 400) : about).put("downloads", t.optInt("downloads")).put("likes", t.optInt("likes"))
                        .put("added", t.optString("dateAdded")).put("mode", t.optString("themeMode")).put("parts", t.optJSONArray("features") == null ? new JSONArray() : t.optJSONArray("features"))
                        .put("colours", t.optJSONObject("colorScheme") == null ? new JSONObject() : t.optJSONObject("colorScheme")));
            }
            JSONObject out = new JSONObject().put("themes", to);
            if (cache.isDirectory() || cache.mkdirs()) MainActivity.save(new ByteArrayInputStream(out.toString().getBytes(StandardCharsets.UTF_8)), kept);
            a.shelves(out);
        } catch (IOException | JSONException e) {
            if (!any) try { a.shelves(new JSONObject().put("failed", true)); } catch (JSONException never) { throw new IllegalStateException(never); }
        }
    }

    /** A file with a theme's preview, no larger than the large screen needs. Null when it can't be had. */
    static String preview(String id) {
        if (!safe(id)) return null;
        File kept = new File(cache, id + ".webp");
        if (kept.exists()) return kept.getPath();
        try {
            byte[] data = Net.get(FROM + "/themes/" + id + "/preview");
            if (data == null || !cache.isDirectory() && !cache.mkdirs()) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= 960) o.inSampleSize *= 2;
            Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (b == null) return null;
            if (b.getWidth() > 1120) b = Bitmap.createScaledBitmap(b, 1120, Math.max(1, b.getHeight() * 1120 / b.getWidth()), true);
            File part = new File(cache, id + "." + Thread.currentThread().getId() + ".part");
            try (OutputStream out = new FileOutputStream(part)) { b.compress(Bitmap.CompressFormat.WEBP, 82, out); }
            b.recycle();
            return part.renameTo(kept) ? kept.getPath() : null;
        } catch (IOException e) { return null; }
    }

    // Getting one

    static void stop() { stop = true; }

    /** Brings a theme and what belongs to it. Everything lands in a folder of its own first, so a theme is there as a whole or not at all. */
    static void get(MainActivity a, String id, boolean sure) {
        stop = false;
        if (!safe(id)) return;
        File work = new File(HOME, ".coming");
        try {
            clear(work);
            JSONObject about = json("/themes/" + id);
            JSONArray refs = about.optJSONArray("assetRefs");
            List<JSONObject> parts = new ArrayList<>();
            long size = 0;
            for (int i = 0; refs != null && i < refs.length(); i++) {
                String part = refs.optString(i);
                if (!safe(part)) continue;
                JSONObject p;
                // One that was withdrawn is no reason to go without the rest.
                try { p = json("/assets/" + part); } catch (java.io.FileNotFoundException e) { continue; }
                String kind = p.optString("category");
                if (!KINDS.contains(kind) || new File(HOME, "assets/" + kind + "/" + part).isDirectory()) continue;
                p.put("id", part);
                parts.add(p);
                size += Math.max(p.optLong("totalSize"), 0);
                a.news(id, "part", 0, "Seeing what comes with it", 0);
            }
            if (!sure && size > ASK) { a.news(id, "ask", 0, "", size + (1 << 19) >> 20); return; }
            if (!HOME.isDirectory() && !HOME.mkdirs()) throw new IOException("no room for it");
            if (HOME.getUsableSpace() < size * 2 + (64L << 20)) throw new IOException("this device is full");
            int n = parts.size() + 1;
            fetch(a, id, "/themes/" + id + "/download", work, "themes/" + id + "/", 0, 100 / n, "The theme itself");
            for (int i = 0; i < parts.size(); i++) {
                JSONObject p = parts.get(i);
                String kind = p.getString("category");
                fetch(a, id, "/assets/" + p.getString("id") + "/download", work, "assets/" + kind + "/" + p.getString("id") + "/", (i + 1) * 100 / n, (i + 2) * 100 / n, KIND_NAMES[KINDS.indexOf(kind)]);
            }
            if (!new File(work, "themes/" + id + "/theme.json").isFile()) throw new IOException("it came without a theme");
            for (JSONObject p : parts) move(work, "assets/" + p.getString("category") + "/" + p.getString("id"));
            move(work, "themes/" + id);
            a.news(id, "done", 100, "", 0);
        } catch (Stopped e) { a.news(id, "stopped", 0, "", 0); }
        catch (java.net.UnknownHostException e) { a.news(id, "failed", 0, "no internet", 0); }
        catch (IOException | JSONException e) { a.news(id, "failed", 0, e.getMessage() == null ? "something went wrong" : e.getMessage(), 0); }
        finally { clear(work); }
    }

    private static JSONObject json(String path) throws IOException, JSONException {
        if (stop) throw new Stopped();
        byte[] data = Net.get(FROM + path);
        if (data == null) throw new java.io.FileNotFoundException("the shop doesn't have it any more");
        return new JSONObject(new String(data, StandardCharsets.UTF_8));
    }

    private static void move(File work, String what) throws IOException {
        File from = new File(work, what), to = new File(HOME, what);
        if (!from.exists()) return;
        clear(to);
        File over = to.getParentFile();
        if (over == null || !over.isDirectory() && !over.mkdirs() || !from.renameTo(to)) throw new IOException("couldn't put it away");
    }

    /** Unpacks a download as it comes in, and only what lies in `under`. */
    private static void fetch(MainActivity a, String id, String path, File work, String under, int from, int to, String what) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(FROM + path).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "retro-frontend");
        try {
            if (c.getResponseCode() != 200) throw new IOException("the shop said " + c.getResponseCode());
            long all = c.getContentLengthLong();
            long[] here = { 0 };
            InputStream counted = new java.io.FilterInputStream(c.getInputStream()) {
                @Override public int read() throws IOException { int b = super.read(); if (b >= 0) here[0]++; return b; }
                @Override public int read(byte[] b, int at, int n) throws IOException { int got = super.read(b, at, n); if (got > 0) here[0] += got; return got; }
            };
            String root = work.getCanonicalPath() + File.separator + under;
            long written = 0;
            int said = -1;
            byte[] buffer = new byte[65536];
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(counted, 65536))) {
                for (ZipEntry e; (e = zip.getNextEntry()) != null;) {
                    if (stop || Thread.currentThread().isInterrupted()) throw new Stopped();
                    File out = new File(work, e.getName());
                    if (e.isDirectory() || !e.getName().startsWith(under) || !out.getCanonicalPath().startsWith(root)) continue;
                    File dir = out.getParentFile();
                    if (dir == null || !dir.isDirectory() && !dir.mkdirs()) throw new IOException("no room for it");
                    try (OutputStream file = new FileOutputStream(out)) {
                        for (int n; (n = zip.read(buffer)) > 0;) {
                            if (stop) throw new Stopped();
                            if ((written += n) > MOST) throw new IOException("it is far too big");
                            file.write(buffer, 0, n);
                            int part = all > 0 ? (int) (from + (to - from) * Math.min(here[0], all) / all) : from;
                            if (part != said) { said = part; a.news(id, "part", part, what, 0); }
                        }
                    }
                }
            }
        } finally { c.disconnect(); }
    }

    // Tidying up

    private static void clear(File f) {
        File[] in = f.listFiles();
        if (in != null) for (File x : in) clear(x);
        f.delete();
    }

    /** Throws away icons, frames, sounds and music in this app's folder that none of its themes uses. */
    static void sweep() {
        Set<String> used = new HashSet<>();
        File[] themes = new File(HOME, "themes").listFiles();
        if (themes != null) for (File t : themes) {
            try (InputStream in = new java.io.FileInputStream(new File(t, "theme.json"))) {
                JSONArray refs = new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)).optJSONArray("asset_refs");
                for (int i = 0; refs != null && i < refs.length(); i++) used.add(refs.getJSONObject(i).optString("id"));
            } catch (IOException | JSONException e) { return; }
        }
        for (String kind : KINDS) {
            File[] all = new File(HOME, "assets/" + kind).listFiles();
            if (all != null) for (File x : all) if (!used.contains(x.getName())) clear(x);
        }
    }

    private Shop() { }
}
