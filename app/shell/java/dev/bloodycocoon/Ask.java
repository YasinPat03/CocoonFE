package dev.bloodycocoon;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Asks the places that know about games. It keeps to each one's pace, sends a key only to the place it is for, and never puts an
 * address into what it says went wrong, since that may hold a key.
 */
final class Ask {
    static final String CHEEVOS = "https://retroachievements.org/API/", CHEEVOS_PICTURES = "https://media.retroachievements.org";
    static final String STEAM = "https://api.steampowered.com/";
    static final String GRID = "https://www.steamgriddb.com/api/v2";
    static final String TWITCH = "https://id.twitch.tv/oauth2/token", IGDB = "https://api.igdb.com/v4/", IGDB_PICTURES = "https://images.igdb.com/igdb/image/upload/";
    static final String WIKIPEDIA = "https://en.wikipedia.org/w/api.php", WIKIDATA = "https://www.wikidata.org/w/api.php";
    static final String LIBRETRO = "https://thumbnails.libretro.com/";
    /** Where pictures may come from. */
    private static final String[] PICTURES = { "retroachievements.org", "steamstatic.com", "steamcdn-a.akamaihd.net", "steamgriddb.com", "images.igdb.com", "thumbnails.libretro.com" };

    /** The place turned the key away. */
    static final class Refused extends IOException { Refused(String why) { super(why); } }
    /** The place is there but has no time, or something broke on its side. */
    static final class Busy extends IOException { Busy(String why) { super(why); } }
    /** The internet isn't there. */
    static final class Offline extends IOException { Offline() { super("offline"); } }

    /** When each place may be asked again, in milliseconds. */
    private static final Map<String, Long> next = new HashMap<>();

    private static void pace(String host) throws IOException {
        long gap = host.endsWith("igdb.com") ? 260 : host.endsWith("retroachievements.org") ? 240 : host.endsWith("wikipedia.org") || host.endsWith("wikidata.org") ? 120 : host.endsWith("steamgriddb.com") ? 100 : 0;
        if (gap == 0) return;
        long wait;
        synchronized (next) {
            long now = System.currentTimeMillis(), at = Math.max(now, next.getOrDefault(host, 0L));
            next.put(host, at + gap);
            wait = at - now;
        }
        rest(wait);
    }

    static void rest(long ms) throws IOException {
        if (ms <= 0) return;
        try { Thread.sleep(ms); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new java.io.InterruptedIOException(); }
    }

    static String esc(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    /** What a place answers, or null when it doesn't have that. `headers` alternates names and values. With a `body` it posts that. */
    static byte[] get(String url, String body, int most, String... headers) throws IOException {
        for (int go = 0; ; go++) {
            URL u = new URL(url);
            pace(u.getHost());
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", "retro-frontend");
            for (int i = 0; i + 1 < headers.length; i += 2) c.setRequestProperty(headers[i], headers[i + 1]);
            // A key mustn't follow to wherever a place may point.
            c.setInstanceFollowRedirects(headers.length == 0 && body == null && !url.contains("key=") && !url.contains("y="));
            try {
                if (body != null) {
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    try (OutputStream out = c.getOutputStream()) { out.write(body.getBytes(StandardCharsets.UTF_8)); }
                }
                int code = c.getResponseCode();
                if (code == 404) return null;
                if (code == 401 || code == 403) throw new Refused("They didn't accept the key");
                if (code == 429 || code >= 500) {
                    if (go >= 2) throw new Busy("It is busy right now");
                    int wait = c.getHeaderFieldInt("Retry-After", 2 << go);
                    if (wait > 20) throw new Busy("It is busy right now");
                    rest(wait * 1000L);
                    continue;
                }
                if (code != 200) throw new Busy("It gave an odd answer");
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = c.getInputStream()) {
                    byte[] buffer = new byte[65536];
                    for (int n; (n = in.read(buffer)) > 0;) {
                        out.write(buffer, 0, n);
                        if (out.size() > most) throw new Busy("It sent far too much");
                    }
                }
                return out.toByteArray();
            } catch (java.net.UnknownHostException | java.net.NoRouteToHostException e) { throw new Offline(); }
            catch (java.net.SocketTimeoutException e) { throw new Busy("It took too long to answer"); }
            catch (Refused | Busy | java.io.InterruptedIOException e) { throw e; }
            catch (IOException e) { throw new Busy("The line went dead"); }
            finally { c.disconnect(); }
        }
    }

    private static Object parse(byte[] data) throws IOException {
        if (data == null) return null;
        try { return new org.json.JSONTokener(new String(data, StandardCharsets.UTF_8)).nextValue(); }
        catch (JSONException e) { throw new Busy("It gave an odd answer"); }
    }

    /** An answer that is an object, or an empty one. */
    static JSONObject object(String url, String... headers) throws IOException { return parse(get(url, null, 24 << 20, headers)) instanceof JSONObject o ? o : new JSONObject(); }
    /** An answer that is a list, or an empty one. */
    static JSONArray list(String url, String... headers) throws IOException { return parse(get(url, null, 24 << 20, headers)) instanceof JSONArray a ? a : new JSONArray(); }

    // RetroAchievements

    static String cheevos(String what, String with) { return CHEEVOS + "API_" + what + ".php?" + with + "&y=" + esc(Keys.get("cheevos", 1)); }

    // Steam

    static String steam(String what, String with) { return STEAM + what + "/?key=" + esc(Keys.get("steam", 1)) + "&" + with; }

    // SteamGridDB

    static JSONArray grid(String path) throws IOException {
        JSONArray data = object(GRID + path, "Authorization", "Bearer " + Keys.get("grid", 0)).optJSONArray("data");
        return data == null ? new JSONArray() : data;
    }

    // IGDB

    private static String token;
    private static long until;

    /** A pass from Twitch, good for some weeks. */
    static synchronized String token(boolean anew) throws IOException {
        if (!anew && token != null && System.currentTimeMillis() < until) return token;
        token = null;
        Object got;
        try {
            got = parse(get(TWITCH, "client_id=" + esc(Keys.get("igdb", 0)) + "&client_secret=" + esc(Keys.get("igdb", 1)) + "&grant_type=client_credentials", 1 << 20, "Content-Type", "application/x-www-form-urlencoded"));
        } catch (Busy e) { throw e.getMessage().contains("odd") ? new Refused("Twitch didn't accept the ID or the secret") : e; }
        catch (Refused e) { throw new Refused("Twitch didn't accept the ID or the secret"); }
        if (!(got instanceof JSONObject o) || o.optString("access_token").isEmpty()) throw new Refused("Twitch didn't accept the ID or the secret");
        token = o.optString("access_token");
        until = System.currentTimeMillis() + Math.max(o.optLong("expires_in") - 3600, 60) * 1000;
        return token;
    }

    static synchronized void forgetToken() { token = null; }

    static JSONArray igdb(String what, String query) throws IOException {
        for (int go = 0; ; go++) {
            // When Twitch itself says no, asking again won't help. An old pass can be changed for a new one, though.
            String pass = token(go > 0);
            try {
                Object got = parse(get(IGDB + what, query, 24 << 20, "Client-ID", Keys.get("igdb", 0), "Authorization", "Bearer " + pass, "Accept", "application/json"));
                return got instanceof JSONArray a ? a : new JSONArray();
            } catch (Refused e) { if (go > 0) throw e; }
        }
    }

    // Pictures

    private static volatile File cache;

    static void open(File dir) {
        cache = new File(dir, "remote");
        // The oldest make room once there are too many.
        File[] all = cache.listFiles();
        if (all == null) return;
        java.util.Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        long size = 0;
        for (File f : all) if ((size += f.length()) > 60L << 20) f.delete();
    }

    static boolean mayFetch(String url) {
        if (!url.startsWith("https://")) return false;
        String host;
        try { host = new URL(url).getHost(); } catch (java.net.MalformedURLException e) { return false; }
        for (String p : PICTURES) if (host.equals(p) || host.endsWith("." + p)) return true;
        return false;
    }

    /** A file with a small picture from one of the places, kept for next time. Null when it can't be had. */
    static String picture(String url) {
        if (!mayFetch(url)) return null;
        try {
            StringBuilder name = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-1").digest(url.getBytes(StandardCharsets.UTF_8))) name.append(String.format("%02x", b));
            File kept = new File(cache, name.toString());
            if (kept.exists()) { kept.setLastModified(System.currentTimeMillis()); return kept.getPath(); }
            byte[] data = get(url, null, 12 << 20);
            if (data == null || !cache.isDirectory() && !cache.mkdirs()) return null;
            File part = new File(cache, name + "." + Thread.currentThread().getId());
            try (OutputStream out = new java.io.FileOutputStream(part)) { out.write(data); }
            return part.renameTo(kept) ? kept.getPath() : null;
        } catch (IOException e) { return null; }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private Ask() { }
}
