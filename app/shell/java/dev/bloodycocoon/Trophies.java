package dev.bloodycocoon;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The trophies of a game: from RetroAchievements for old consoles, and from Steam for its own games. */
final class Trophies {
    /** A game at RetroAchievements. */
    static final class Found {
        final int id, count;
        final String title;
        Found(int id, String title, int count) { this.id = id; this.title = title; this.count = count; }
    }

    private final MainActivity a;
    private final ExecutorService hands = Executors.newSingleThreadExecutor();
    /** The game somebody is looking at now. Whoever scrolls past a hundred of them only wants the last. */
    private final AtomicReference<JSONObject> latest = new AtomicReference<>();
    private final Map<String, Object[]> kept = new HashMap<>();
    private final Map<String, Found> known = new HashMap<>();

    Trophies(MainActivity a) { this.a = a; }

    void close() { hands.shutdownNow(); }

    void want(JSONObject job) {
        latest.set(job);
        hands.execute(() -> {
            try {
                // A moment to see whether they stay.
                for (int i = 0; i < 7 && latest.get() == job; i++) Ask.rest(50);
                if (latest.get() != job) { tell(job, "skipped", new JSONObject()); return; }
                boolean steam = job.optString("path").matches("(?i).*\\.steam(appid)?");
                try { tell(job, null, steam ? steam(job) : cheevos(job)); }
                catch (Ask.Refused e) { a.clubs.turnedAway(steam ? "steam" : "cheevos"); tell(job, "failed", why(e.getMessage())); }
                catch (Ask.Offline e) { tell(job, "failed", why("This device is offline")); }
                catch (java.io.InterruptedIOException e) { /* The app is closing. */ }
                catch (IOException e) { tell(job, "failed", why(e instanceof Ask.Busy ? e.getMessage() : "")); }
            } catch (JSONException e) { throw new IllegalStateException(e); }
            catch (IOException e) { /* The app is closing. */ }
        });
    }

    private static JSONObject why(String s) throws JSONException { return new JSONObject().put("why", s); }

    private void tell(JSONObject job, String state, JSONObject more) throws JSONException {
        a.trophies(more.put("key", job.optString("key")).put("state", state == null ? more.optString("state") : state));
    }

    void forget(String key) { synchronized (kept) { kept.remove(key); } }
    void forgetAll() { synchronized (kept) { kept.clear(); known.clear(); } }

    // RetroAchievements

    private JSONObject cheevos(JSONObject job) throws IOException, JSONException {
        String key = job.optString("key"), set = job.optString("set");
        synchronized (kept) {
            Object[] x = kept.get(key);
            if (x != null && x[0].equals(set) && System.currentTimeMillis() - (Long) x[1] < 600000) return new JSONObject((String) x[2]);
        }
        Found f = find(job);
        if (f == null) return new JSONObject().put("state", "none");
        JSONObject got = Ask.object(Ask.cheevos("GetGameInfoAndUserProgress", "g=" + f.id + "&u=" + Ask.esc(Keys.get("cheevos", 0)))), all = got.optJSONObject("Achievements");
        List<JSONObject> order = new ArrayList<>();
        if (all != null) for (java.util.Iterator<String> i = all.keys(); i.hasNext();) order.add(all.getJSONObject(i.next()));
        order.sort((x, y) -> x.optInt("DisplayOrder") != y.optInt("DisplayOrder") ? Integer.compare(x.optInt("DisplayOrder"), y.optInt("DisplayOrder")) : Integer.compare(x.optInt("ID"), y.optInt("ID")));
        JSONArray list = new JSONArray();
        for (JSONObject x : order) {
            long hard = when(x.optString("DateEarnedHardcore")), at = Math.max(when(x.optString("DateEarned")), hard);
            String part = x.optString("type");
            list.put(new JSONObject().put("name", x.optString("Title")).put("about", x.optString("Description")).put("points", x.optInt("Points")).put("at", at).put("hard", hard > 0)
                    .put("part", part.equals("progression") ? "progress" : part.equals("win_condition") ? "win" : "").put("badge", Ask.CHEEVOS_PICTURES + "/Badge/" + x.optString("BadgeName") + (at > 0 ? "" : "_lock") + ".png"));
        }
        JSONObject out = new JSONObject().put("state", list.length() == 0 ? "none" : "open").put("title", got.optString("Title", f.title)).put("list", list);
        synchronized (kept) {
            if (kept.size() > 60) kept.clear();
            kept.put(key, new Object[] { set, System.currentTimeMillis(), out.toString() });
        }
        return out;
    }

    /** "2024-05-01 18:03:22", which is always UTC, in seconds. */
    static long when(String s) {
        if (s.length() < 19) return 0;
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        try { return f.parse(s.replace('T', ' ').substring(0, 19)).getTime() / 1000; } catch (java.text.ParseException e) { return 0; }
    }

    /** The game there that a file is, by its contents if they are easy to sum up and by its name if not. Null when there is none. */
    synchronized Found find(JSONObject job) throws IOException {
        String set = job.optString("set"), key = job.optString("key") + "\n" + set + "\n" + job.optString("title");
        synchronized (kept) { if (known.containsKey(key)) return known.get(key); }
        JSONArray consoles = job.optJSONArray("cheevos");
        Found f = null;
        for (int i = 0; f == null && consoles != null && i < consoles.length(); i++) {
            int console = consoles.optInt(i);
            JSONArray all = games(console);
            if (set.isEmpty()) {
                String sum = sum(new File(job.optString("path")), console);
                for (int k = 0; sum != null && f == null && k < all.length(); k++) {
                    JSONArray h = all.optJSONObject(k).optJSONArray("h");
                    for (int n = 0; h != null && n < h.length(); n++) if (h.optString(n).equalsIgnoreCase(sum)) f = found(all.optJSONObject(k));
                }
                if (f == null) f = named(all, job.optString("title"));
            } else for (int k = 0; f == null && k < all.length(); k++) if (all.optJSONObject(k).optString("i").equals(set)) f = found(all.optJSONObject(k));
        }
        if (f == null && !set.isEmpty()) f = new Found(Integer.parseInt(set), "", 0);
        synchronized (kept) { known.put(key, f); }
        return f;
    }

    private static Found found(JSONObject x) { return new Found(x.optInt("i"), x.optString("t"), x.optInt("n")); }

    private static Found named(JSONArray all, String title) {
        List<String> names = new ArrayList<>();
        List<JSONObject> whose = new ArrayList<>();
        for (int k = 0; k < all.length(); k++) {
            String t = all.optJSONObject(k).optString("t");
            // Hacks, prototypes and extra sets have games of their own there.
            if (t.startsWith("~") || t.contains("[Subset")) continue;
            for (String one : t.split("\\s\\|\\s")) { names.add(one); whose.add(all.optJSONObject(k)); }
        }
        int at = Names.best(title, names, Names.MORE);
        return at < 0 ? null : found(whose.get(at));
    }

    /** Every game of a console that has trophies: i its number, t its title, n how many, h the sums of its files. Kept for a week, as they ask. */
    private JSONArray games(int console) throws IOException {
        File f = new File(a.getCacheDir(), "cheevos/" + console + ".json");
        try {
            if (f.exists() && System.currentTimeMillis() - f.lastModified() < 7L * 86400000) return new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            JSONArray all = Ask.list(Ask.cheevos("GetGameList", "i=" + console + "&h=1&f=1")), out = new JSONArray();
            for (int k = 0; k < all.length(); k++) {
                JSONObject x = all.getJSONObject(k);
                out.put(new JSONObject().put("i", x.optInt("ID")).put("t", x.optString("Title")).put("n", x.optInt("NumAchievements")).put("h", x.optJSONArray("Hashes")));
            }
            File dir = f.getParentFile();
            if (out.length() > 0 && dir != null && (dir.isDirectory() || dir.mkdirs())) MainActivity.save(new ByteArrayInputStream(out.toString().getBytes(StandardCharsets.UTF_8)), f);
            return out;
        } catch (JSONException e) { f.delete(); throw new Ask.Busy("It gave an odd answer"); }
    }

    /**
     * The sum RetroAchievements knows a cartridge by: MD5 of the file without the headers that copiers added. Null for consoles
     * where that takes more than reading the file through, such as those with discs.
     */
    static String sum(File file, int console) {
        try {
            String name = file.getName().toLowerCase(Locale.ROOT);
            // Arcade games go by their file's name.
            if (console == 27) return hex(MessageDigest.getInstance("MD5").digest(name.replaceFirst("\\.[^.]*$", "").getBytes(StandardCharsets.UTF_8)));
            boolean easy = false;
            for (int c : new int[] { 1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 13, 14, 15, 17, 25, 28, 33, 44, 45, 46, 51, 53, 57, 63, 69 }) easy |= c == console;
            if (!easy || file.length() > 80L << 20) return null;
            byte[] all;
            if (name.endsWith(".zip")) {
                try (ZipFile zip = new ZipFile(file)) {
                    ZipEntry only = null;
                    for (java.util.Enumeration<? extends ZipEntry> i = zip.entries(); i.hasMoreElements();) {
                        ZipEntry e = i.nextElement();
                        if (e.isDirectory()) continue;
                        if (only != null) return null;
                        only = e;
                    }
                    if (only == null || only.getSize() > 80L << 20) return null;
                    try (InputStream in = zip.getInputStream(only)) { all = in.readNBytes(80 << 20); }
                }
            } else if (name.endsWith(".7z") || name.endsWith(".chd")) return null;
            else try (RandomAccessFile in = new RandomAccessFile(file, "r")) { all = new byte[(int) in.length()]; in.readFully(all); }
            int skip = 0;
            if (console == 7 && starts(all, 'N', 'E', 'S', 0x1A)) skip = 16;
            if (console == 3 && all.length % 8192 == 512 || console == 8 && all.length % 131072 == 512) skip = 512;
            if (console == 13 && starts(all, 'L', 'Y', 'N', 'X')) skip = 64;
            if (console == 51 && all.length > 128 && all[1] == 'A' && all[2] == 'T' && all[3] == 'A') skip = 128;
            if (console == 2 && all.length > 4) turn(all);
            MessageDigest d = MessageDigest.getInstance("MD5");
            d.update(all, skip, all.length - skip);
            return hex(d.digest());
        } catch (IOException | java.security.NoSuchAlgorithmException | OutOfMemoryError e) { return null; }
    }

    private static boolean starts(byte[] all, int... with) {
        if (all.length <= with.length) return false;
        for (int i = 0; i < with.length; i++) if (all[i] != (byte) with[i]) return false;
        return true;
    }

    /** Puts an N64 cartridge's bytes in the order the console has them. */
    private static void turn(byte[] b) {
        int first = b[0] & 255;
        if (first == 0x37) for (int i = 0; i + 1 < b.length; i += 2) { byte x = b[i]; b[i] = b[i + 1]; b[i + 1] = x; }
        if (first == 0x40) for (int i = 0; i + 3 < b.length; i += 4) { byte x = b[i], y = b[i + 1]; b[i] = b[i + 3]; b[i + 1] = b[i + 2]; b[i + 2] = y; b[i + 3] = x; }
    }

    private static String hex(byte[] d) {
        StringBuilder s = new StringBuilder();
        for (byte b : d) s.append(String.format("%02x", b));
        return s.toString();
    }

    // Choosing another game's trophies, and reading more

    void cousins(JSONObject job, String title) {
        hands.execute(() -> {
            try {
                JSONArray consoles = job.optJSONArray("cheevos"), out = new JSONArray();
                List<Object[]> all = new ArrayList<>();
                List<String> want = Names.words(title.isEmpty() ? job.optString("title") : title);
                for (int i = 0; consoles != null && i < consoles.length(); i++) {
                    JSONArray games = games(consoles.optInt(i));
                    for (int k = 0; k < games.length(); k++) {
                        List<String> there = Names.words(games.optJSONObject(k).optString("t"));
                        int same = 0;
                        for (String w : want) for (String t : there) if (t.equals(w)) { same += 4; break; } else if (w.length() > 2 && t.startsWith(w)) { same += 2; break; }
                        if (same > 0) all.add(new Object[] { same * 100 - Math.abs(there.size() - want.size()), games.optJSONObject(k) });
                    }
                }
                all.sort((x, y) -> Integer.compare((Integer) y[0], (Integer) x[0]));
                for (int i = 0; i < all.size() && i < 24; i++) { JSONObject x = (JSONObject) all.get(i)[1]; out.put(new JSONObject().put("title", x.optString("t").replace("~", "")).put("id", x.optInt("i")).put("count", x.optInt("n"))); }
                tell(job, "cousins", new JSONObject().put("list", out));
            } catch (Ask.Refused e) { a.clubs.turnedAway("cheevos"); }
            catch (IOException | JSONException e) { a.told("Couldn't ask just now"); }
        });
    }

    void page(JSONObject job) {
        hands.execute(() -> {
            try {
                if (job.optString("path").matches("(?i).*\\.steam(appid)?")) { String id = app(job); if (id != null) a.browse("https://steamcommunity.com/stats/" + id + "/achievements"); return; }
                Found f = find(job);
                if (f != null) a.browse("https://retroachievements.org/game/" + f.id);
            } catch (IOException e) { a.told("Couldn't ask just now"); }
        });
    }

    // Steam

    /** The number in a file that stands for a Steam game. */
    private static String app(JSONObject job) throws IOException {
        File f = new File(job.optString("path"));
        if (f.length() > 4096) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[0-9]{1,10}").matcher(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        return m.find() ? m.group() : null;
    }

    private JSONObject steam(JSONObject job) throws IOException, JSONException {
        String id = app(job);
        if (id == null) return new JSONObject().put("state", "none");
        JSONObject schema = Ask.object(Ask.steam("ISteamUserStats/GetSchemaForGame/v2", "l=english&appid=" + id)).optJSONObject("game");
        JSONObject stats = schema == null ? null : schema.optJSONObject("availableGameStats");
        JSONArray all = stats == null ? null : stats.optJSONArray("achievements");
        if (all == null || all.length() == 0) return new JSONObject().put("state", "none");
        JSONArray mine;
        try {
            JSONObject p = Ask.object(Ask.steam("ISteamUserStats/GetPlayerAchievements/v1", "appid=" + id + "&steamid=" + Keys.fact("steam", "id"))).optJSONObject("playerstats");
            mine = p == null ? null : p.optJSONArray("achievements");
        } catch (Ask.Refused e) {
            // The key was fine a moment ago, so it is the profile that is closed.
            return new JSONObject().put("state", "failed").put("why", "Your Steam profile keeps these private");
        }
        Map<String, Long> won = new HashMap<>();
        for (int i = 0; mine != null && i < mine.length(); i++) if (mine.optJSONObject(i).optInt("achieved") == 1) won.put(mine.optJSONObject(i).optString("apiname"), Math.max(mine.optJSONObject(i).optLong("unlocktime"), 1));
        JSONArray list = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject x = all.getJSONObject(i);
            Long at = won.get(x.optString("name"));
            list.put(new JSONObject().put("name", x.optString("displayName")).put("about", at == null && x.optInt("hidden") == 1 ? "A secret until you win it" : x.optString("description"))
                    .put("at", at == null ? 0 : at).put("badge", x.optString(at == null ? "icongray" : "icon")));
        }
        return new JSONObject().put("state", "open").put("title", schema.optString("gameName")).put("list", list);
    }
}
