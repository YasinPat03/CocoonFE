package dev.bloodycocoon;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import org.json.JSONArray;
import org.json.JSONObject;

/** Downloads a person can ask for: covers, and newer platforms. {@link Shop} has the themes. */
final class Net {
    private static final String CATALOGUE = "https://raw.githubusercontent.com/KansoMirai/CocoonFE/catalogue/";

    static byte[] get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "retro-frontend");
        try {
            if (c.getResponseCode() == 404) return null;
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) > 0;) {
                    out.write(buffer, 0, n);
                    if (out.size() > 32 << 20) throw new IOException("too large");
                }
            }
            return out.toByteArray();
        } finally { c.disconnect(); }
    }

    /** Uri.encode leaves parentheses alone, and the cover server answers 404 to those. */
    private static String escape(String s) throws IOException { return java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20"); }

    /** Each entry is a game's key, its system, its name there and where the cover goes. */
    static void covers(MainActivity a, JSONArray list) {
        int found = 0;
        for (int i = 0; i < list.length(); i++) {
            if (Thread.interrupted()) return;
            JSONArray x = list.optJSONArray(i);
            File to = new File(x.optString(3));
            try {
                byte[] data = get("https://thumbnails.libretro.com/" + escape(x.optString(1)) + "/Named_Boxarts/" + escape(x.optString(2)) + ".png");
                if (data == null) continue;
                File dir = to.getParentFile();
                if (dir == null || !dir.isDirectory() && !dir.mkdirs()) throw new IOException("can't make " + dir);
                MainActivity.save(new java.io.ByteArrayInputStream(data), to);
                found++;
                a.cover(x.optString(0), to.getPath());
            } catch (IOException e) {
                a.told("Stopped after " + found + " covers: " + e.getMessage());
                return;
            }
        }
        a.told("Found " + found + " of " + list.length() + " covers");
    }

    static void update(MainActivity a) {
        try {
            byte[] about = get(CATALOGUE + "manifest.json");
            if (about == null) throw new IOException("nothing published");
            JSONObject m = new JSONObject(new String(about, "UTF-8"));
            if (m.getInt("format") != 1) throw new IOException("a newer app is needed");
            File to = new File(a.getFilesDir(), "catalogue.json");
            byte[] data = get(CATALOGUE + "android.json");
            if (data == null) throw new IOException("nothing published");
            StringBuilder sum = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) sum.append(String.format("%02x", b));
            if (!sum.toString().equals(m.getString("sha256"))) throw new IOException("the download was damaged");
            MainActivity.save(new java.io.ByteArrayInputStream(data), to);
            a.newPlatforms();
        } catch (IOException | org.json.JSONException | java.security.NoSuchAlgorithmException e) {
            a.told("Couldn't update: " + e.getMessage());
        }
    }

    private Net() {}
}
