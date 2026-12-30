package dev.bloodycocoon;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Looks games up, one after another, and for each all that is missing at once. What it finds goes into this app's own folder and
 * never in place of a file that isn't from here. Blood says which places to ask, a letter for each: s SteamGridDB, i IGDB,
 * l libretro's thumbnails, w Wikipedia, r RetroAchievements.
 */
final class Lookup {
    /** The same as MEDIA in lookup.blood. */
    private static final File MEDIA = new File("/storage/emulated/0/BloodyCocoon/media");
    private static final int LARGEST = 1920;
    private static final String[] ENDINGS = { ".png", ".jpg", ".webp", ".jpeg" };

    private final MainActivity a;
    private final ExecutorService turn = Executors.newSingleThreadExecutor(), hands = Executors.newFixedThreadPool(6);
    private final Deque<JSONObject> line = new ArrayDeque<>();
    private boolean going;
    private volatile boolean stop;
    private volatile Thread at;

    Lookup(MainActivity a) { this.a = a; }

    void close() { stop = true; turn.shutdownNow(); hands.shutdownNow(); }

    // The queue

    /** Adds games to the line. `first` puts them at its head. */
    void add(JSONArray jobs, boolean first) {
        synchronized (line) {
            for (int i = 0; i < jobs.length(); i++) if (first) line.addFirst(jobs.optJSONObject(i)); else line.addLast(jobs.optJSONObject(i));
            stop = false;
            if (going) return;
            going = true;
        }
        turn.execute(this::work);
    }

    void stop() {
        stop = true;
        synchronized (line) { line.clear(); }
        Thread t = at;
        if (t != null) t.interrupt();
    }

    private void work() {
        at = Thread.currentThread();
        String why = "";
        while (true) {
            JSONObject job;
            synchronized (line) {
                job = line.poll();
                if (job == null || stop) { line.clear(); going = false; if (stop) why = "stopped"; break; }
            }
            Thread.interrupted();
            try { new Game(job).look(); }
            catch (Ask.Offline e) { synchronized (line) { line.clear(); going = false; } why = "offline"; break; }
            catch (IOException e) { if (!stop) tell("done", job, new JSONObject()); }
        }
        at = null;
        Thread.interrupted();
        tell("end", new JSONObject(), put(new JSONObject(), "why", why));
    }

    private void tell(String state, JSONObject job, JSONObject more) { a.looked(put(put(more, "state", state), "key", job.optString("key"))); }

    private static JSONObject put(JSONObject o, String key, Object value) {
        try { return o.put(key, value); } catch (JSONException e) { throw new IllegalArgumentException(e); }
    }

    // One game

    /** Something several hands may want, fetched once. */
    private static final class Once<T> {
        private final Callable<T> how;
        private boolean done;
        private T got;
        private IOException wrong;
        Once(Callable<T> how) { this.how = how; }
        synchronized T get() throws IOException {
            if (!done) {
                done = true;
                try { got = how.call(); } catch (IOException e) { wrong = e; } catch (Exception e) { wrong = new IOException(e); }
            }
            if (wrong != null) throw wrong;
            return got;
        }
    }

    private final class Game {
        final JSONObject job;
        final String title, name, console;
        final File dir;
        final Once<JSONObject> igdb = new Once<>(this::askIgdb);
        final Once<Integer> grid = new Once<>(this::askGrid);
        final Once<JSONObject> wiki = new Once<>(this::askWiki);
        /** What goes on its card. */
        final JSONObject card;

        Game(JSONObject job) throws IOException {
            this.job = job;
            title = Names.tidy(job.optString("title"));
            name = job.optString("name");
            console = job.optString("console");
            dir = new File(MEDIA, console);
            if (name.isEmpty() || name.contains("/") || name.startsWith(".") || !console.matches("[a-zA-Z0-9_-]+")) throw new IOException("name");
            card = job.optBoolean("again") ? new JSONObject() : read(cardFile());
        }

        File cardFile() { return new File(dir, "cards/" + name + ".json"); }

        void look() throws IOException {
            tell("now", job, new JSONObject());
            JSONArray kinds = job.optJSONArray("kinds");
            Map<String, Future<String>> all = new java.util.LinkedHashMap<>();
            for (int i = 0; i < kinds.length(); i++) {
                String kind = kinds.optJSONObject(i).optString("kind"), at = kinds.optJSONObject(i).optString("at");
                all.put(kind, hands.submit(() -> find(kind, at)));
            }
            Map<String, String> tried = new HashMap<>();
            JSONArray before = card.optJSONArray("tried");
            for (int i = 0; before != null && i < before.length(); i++) tried.put(before.optJSONObject(i).optString("kind"), before.optJSONObject(i).optString("at"));
            Ask.Offline gone = null;
            try {
                for (Map.Entry<String, Future<String>> x : all.entrySet()) {
                    try {
                        String asked = x.getValue().get();
                        if (asked == null) tried.remove(x.getKey()); else if (!asked.isEmpty()) tried.merge(x.getKey(), asked, (p, q) -> p + q);
                    } catch (ExecutionException e) { if (e.getCause() instanceof Ask.Offline o) gone = o; }
                }
            } catch (InterruptedException e) { for (Future<String> f : all.values()) f.cancel(true); throw new java.io.InterruptedIOException(); }
            JSONArray list = new JSONArray();
            for (Map.Entry<String, String> x : tried.entrySet()) list.put(put(put(new JSONObject(), "kind", x.getKey()), "at", x.getValue()));
            synchronized (card) { put(card, "tried", list); write(cardFile(), card.toString().getBytes(StandardCharsets.UTF_8)); }
            if (gone != null) throw gone;
            JSONObject news = put(new JSONObject(), "tried", list);
            for (String k : new String[] { "called", "link", "hltb" }) put(news, k, card.optString(k));
            tell("done", job, news);
        }

        /** Asks one place after another. Null when it was found, and otherwise the places that had time to say no. */
        String find(String kind, String places) throws IOException {
            StringBuilder said = new StringBuilder();
            for (char c : places.toCharArray()) {
                if (stop) throw new java.io.InterruptedIOException();
                try {
                    if (ask(kind, c)) return null;
                    said.append(c);
                } catch (Ask.Refused e) { a.clubs.turnedAway(c == 's' ? "grid" : c == 'i' ? "igdb" : c == 'r' ? "cheevos" : ""); }
                catch (Ask.Offline | java.io.InterruptedIOException e) { throw e; }
                catch (IOException e) { /* It may know next time. */ }
            }
            return said.toString();
        }

        boolean ask(String kind, char place) throws IOException {
            switch (kind) {
                case "words": return place == 'i' ? igdbWords() : wikiWords();
                case "time": return place == 'i' ? igdbTime() : cheevosTime();
                case "shots": return shots(place);
                default: {
                    for (String[] x : pictures(kind, place, 3)) if (picture(x[0], folder(kind), kind)) return true;
                    return false;
                }
            }
        }

        // Pictures

        /** Up to `most` pictures of a kind from one place: where each is, a small one, and whose it is. */
        List<String[]> pictures(String kind, char place, int most) throws IOException {
            List<String[]> out = new ArrayList<>();
            if (place == 'l') {
                for (String at : libretro(kind.equals("cover") ? "Named_Boxarts" : "Named_Logos", most)) out.add(new String[] { at, at, "libretro" });
            } else if (place == 's' && grid.get() != null) {
                String what = kind.equals("cover") ? "grids" : kind.equals("hero") ? "heroes" : "logos";
                // Square covers first, since the library's tiles are.
                for (String size : kind.equals("cover") ? new String[] { "&dimensions=512x512,1024x1024", "&dimensions=600x900" } : new String[] { "" }) {
                    JSONArray all = Ask.grid("/" + what + "/game/" + grid.get() + "?types=static&nsfw=false&humor=false" + size);
                    for (int i = 0; i < all.length() && out.size() < most; i++) {
                        JSONObject x = all.optJSONObject(i);
                        // Icons for Windows, which Android can't read.
                        if (!x.optString("url").endsWith(".ico")) out.add(new String[] { x.optString("url"), x.optString("thumb", x.optString("url")), whose(x) });
                    }
                    if (out.size() >= most) break;
                }
            } else if (place == 'i' && igdb.get() != null) {
                JSONObject g = igdb.get();
                if (kind.equals("cover") && g.optJSONObject("cover") != null) out.add(igdbPicture(g.optJSONObject("cover").optString("image_id"), "t_1080p", "t_cover_big"));
                if (kind.equals("hero")) for (String k : new String[] { "artworks", "screenshots" }) {
                    JSONArray all = g.optJSONArray(k);
                    for (int i = 0; all != null && i < all.length() && out.size() < most; i++) out.add(igdbPicture(all.optJSONObject(i).optString("image_id"), "t_1080p", "t_screenshot_med"));
                }
            }
            return out;
        }

        private String whose(JSONObject x) {
            JSONObject by = x.optJSONObject("author");
            return by == null || by.optString("name").isEmpty() ? "SteamGridDB" : by.optString("name") + " on SteamGridDB";
        }

        private String[] igdbPicture(String id, String large, String small) { return new String[] { Ask.IGDB_PICTURES + large + "/" + id + ".jpg", Ask.IGDB_PICTURES + small + "/" + id + ".jpg", "IGDB" }; }

        /** A screenshot, and a second one or the title screen. */
        private boolean shots(char place) throws IOException {
            boolean any = false;
            if (place == 'l') {
                for (String at : libretro("Named_Snaps", 1)) any |= picture(at, "screenshots", "shots");
                for (String at : libretro("Named_Titles", 1)) any |= picture(at, "titlescreens", "shots");
            } else if (igdb.get() != null) {
                JSONArray all = igdb.get().optJSONArray("screenshots");
                for (int i = 0; all != null && i < 2 && i < all.length(); i++) any |= picture(Ask.IGDB_PICTURES + "t_1080p/" + all.optJSONObject(i).optString("image_id") + ".jpg", i == 0 ? "screenshots" : "titlescreens", "shots");
            }
            return any;
        }

        private List<String> libretro(String what, int most) throws IOException {
            JSONArray systems = job.optJSONArray("libretro");
            for (int s = 0; systems != null && s < systems.length(); s++) {
                String system = systems.optString(s);
                List<String> all = shelf(system, what);
                int best = Names.best(title, all, Names.MORE);
                if (best < 0) continue;
                List<String> words = Names.words(all.get(best)), same = new ArrayList<>();
                for (String x : all) if (Names.words(x).equals(words)) same.add(x);
                List<String> out = new ArrayList<>();
                while (!same.isEmpty() && out.size() < most) out.add(Ask.LIBRETRO + Ask.esc(system) + "/" + what + "/" + Ask.esc(same.remove(Names.closest(name, same))) + ".png");
                return out;
            }
            return new ArrayList<>();
        }

        /** Brings a picture. False when it isn't there or isn't one. */
        private boolean picture(String url, String folder, String kind) throws IOException {
            String to = bring(url, new File(dir, folder), name);
            if (to == null) return false;
            tell("got", job, put(put(put(new JSONObject(), "kind", kind), "path", to), "again", job.optBoolean("again")));
            return true;
        }

        // IGDB

        private JSONObject askIgdb() throws IOException {
            String fields = "fields name,alternative_names.name,summary,first_release_date,genres.name,game_modes.name,involved_companies.developer,involved_companies.publisher,involved_companies.company.name,"
                    + "cover.image_id,artworks.image_id,screenshots.image_id,url; where platforms = (" + job.optInt("igdb") + "); limit 12;";
            JSONArray all = Ask.igdb("games", "search \"" + title.replace("\\", "").replace("\"", "") + "\"; " + fields);
            List<String> names = new ArrayList<>();
            List<JSONObject> whose = new ArrayList<>();
            for (int i = 0; i < all.length(); i++) {
                JSONObject g = all.optJSONObject(i);
                names.add(g.optString("name"));
                whose.add(g);
            }
            int at = pick(names);
            if (at < 0) {
                // It may be better known by another name, in full.
                for (JSONObject g : new ArrayList<>(whose)) {
                    JSONArray other = g.optJSONArray("alternative_names");
                    for (int k = 0; other != null && k < other.length(); k++) if (Names.match(title, other.optJSONObject(k).optString("name")) >= Names.SAME) { at = whose.indexOf(g); break; }
                    if (at >= 0) break;
                }
            }
            if (at < 0) return null;
            JSONObject g = whose.get(at);
            called(g.optString("name"), g.optString("url"), true);
            return g;
        }

        /** Whoever told the name knows what they want, so then the first answer will do. */
        private int pick(List<String> names) {
            int at = Names.best(title, names, Names.MORE);
            return at < 0 && job.optBoolean("told") && !names.isEmpty() ? 0 : at;
        }

        private boolean igdbWords() throws IOException {
            JSONObject g = igdb.get();
            if (g == null || g.optString("summary").isEmpty()) return false;
            JSONArray made = g.optJSONArray("involved_companies");
            List<String> makers = new ArrayList<>();
            for (String role : new String[] { "developer", "publisher" }) for (int i = 0; made != null && i < made.length(); i++) {
                JSONObject c = made.optJSONObject(i);
                if (makers.isEmpty() && c.optBoolean(role) && c.optJSONObject("company") != null) makers.add(c.optJSONObject("company").optString("name"));
            }
            long out = g.optLong("first_release_date");
            story(trim(g.optString("summary")), "IGDB", String.join(", ", makers), names(g.optJSONArray("genres"), 2), out == 0 ? "" : "" + java.time.Instant.ofEpochSecond(out).atZone(java.time.ZoneOffset.UTC).getYear(), names(g.optJSONArray("game_modes"), 3));
            return true;
        }

        private boolean igdbTime() throws IOException {
            JSONObject g = igdb.get();
            if (g == null) return false;
            JSONObject t = Ask.igdb("game_time_to_beats", "fields hastily,normally,completely; where game_id = " + g.optLong("id") + ";").optJSONObject(0);
            if (t == null) return false;
            long beat = t.optLong("normally") > 0 ? t.optLong("normally") : t.optLong("hastily");
            return time(beat, t.optLong("completely"), "IGDB");
        }

        // RetroAchievements

        private boolean cheevosTime() throws IOException {
            Trophies.Found f = a.trophies.find(job);
            if (f == null) return false;
            JSONObject t = Ask.object(Ask.cheevos("GetGameProgression", "i=" + f.id));
            return time(t.optLong("MedianTimeToBeat"), t.optLong("MedianTimeToComplete"), "RetroAchievements");
        }

        private boolean time(long beat, long complete, String from) {
            if (beat <= 0 && complete <= 0) return false;
            synchronized (card) { put(put(put(card, "beat", Math.max(beat, 0)), "complete", complete > beat ? complete : 0), "timed", from); }
            tell("got", job, put(new JSONObject(), "kind", "time"));
            return true;
        }

        // SteamGridDB

        private Integer askGrid() throws IOException {
            JSONArray all = Ask.grid("/search/autocomplete/" + Ask.esc(title));
            List<String> names = new ArrayList<>();
            for (int i = 0; i < all.length(); i++) names.add(all.optJSONObject(i).optString("name"));
            int at = pick(names);
            if (at < 0) return null;
            called(names.get(at), "", false);
            return all.optJSONObject(at).optInt("id");
        }

        // Wikipedia

        private static final Pattern GAME = Pattern.compile("(?i)\\bgames?\\b"), NOT = Pattern.compile("(?i)\\b(series|franchise|console|character|company|list|studio|publisher|soundtrack|film|developer)\\b");

        private JSONObject askWiki() throws IOException {
            JSONObject got = Ask.object(Ask.WIKIPEDIA + "?action=query&format=json&formatversion=2&generator=search&gsrlimit=6&prop=extracts%7Cdescription%7Cpageprops%7Cinfo&exintro=1&explaintext=1&exlimit=6"
                    + "&inprop=url&ppprop=wikibase_item%7Cdisambiguation&redirects=1&gsrsearch=" + Ask.esc(title + " video game"));
            JSONObject q = got.optJSONObject("query");
            JSONArray pages = q == null ? null : q.optJSONArray("pages");
            List<JSONObject> all = new ArrayList<>();
            for (int i = 0; pages != null && i < pages.length(); i++) {
                JSONObject p = pages.optJSONObject(i), props = p.optJSONObject("pageprops");
                String says = p.optString("description");
                if (props != null && props.has("disambiguation") || p.optString("extract").isEmpty() || !GAME.matcher(says).find() || NOT.matcher(says).find()) continue;
                all.add(p);
            }
            all.sort((x, y) -> Integer.compare(x.optInt("index"), y.optInt("index")));
            List<String> names = new ArrayList<>();
            for (JSONObject p : all) names.add(p.optString("title"));
            int at = Names.best(title, names, Names.MORE);
            // The story of a remake is that of its original.
            for (int i = 0; at < 0 && i < names.size(); i++) if (Names.match(title, names.get(i)) == 45) at = i;
            if (at < 0 && job.optBoolean("told") && !names.isEmpty()) at = 0;
            if (at < 0) return null;
            called(names.get(at).replaceAll(" \\(.*video game\\)$", ""), all.get(at).optString("fullurl"), false);
            return all.get(at);
        }

        private boolean wikiWords() throws IOException {
            JSONObject p = wiki.get();
            if (p == null) return false;
            String maker = "", genre = "", released = "", players = "";
            JSONObject props = p.optJSONObject("pageprops");
            String item = props == null ? "" : props.optString("wikibase_item");
            if (item.matches("Q[0-9]+")) try {
                JSONObject claims = entity(Ask.object(Ask.WIKIDATA + "?action=wbgetentities&format=json&formatversion=2&props=claims&ids=" + item), item, "claims");
                List<String> by = ids(claims, "P178", 1), out = ids(claims, "P123", 1), kinds = ids(claims, "P136", 1), modes = ids(claims, "P404", 3);
                // Playing alone comes first.
                modes.sort((x, y) -> Boolean.compare(y.equals("Q208850"), x.equals("Q208850")));
                Set<String> want = new LinkedHashSet<>(by.isEmpty() ? out : by);
                want.addAll(kinds);
                want.addAll(modes);
                JSONObject labels = want.isEmpty() ? new JSONObject() : Ask.object(Ask.WIKIDATA + "?action=wbgetentities&format=json&formatversion=2&props=labels&languages=en&ids=" + String.join("%7C", want));
                maker = labels(labels, by.isEmpty() ? out : by);
                genre = labels(labels, kinds).replace(" video game", "").replace(" game", "");
                players = labels(labels, modes).replace(" video game", "").replace("-player", " player");
                released = year(claims);
                String hltb = text(claims, "P2816");
                if (hltb.matches("[0-9]+")) synchronized (card) { put(card, "hltb", hltb); }
            } catch (Ask.Busy e) { /* The story will do without. */ }
            story(trim(p.optString("extract")), "Wikipedia", maker, genre, released, players);
            return true;
        }

        private void story(String about, String from, String maker, String genre, String released, String players) {
            synchronized (card) { put(put(put(put(put(put(card, "about", about), "from", from), "maker", maker), "genre", capital(genre)), "released", released), "players", capital(players)); }
            tell("got", job, put(new JSONObject(), "kind", "words"));
        }

        /** What a place calls the game. The one with a page to read has the last word. */
        private void called(String what, String page, boolean sure) {
            synchronized (card) {
                if (sure || !page.isEmpty() || card.optString("called").isEmpty()) put(card, "called", what);
                if (!page.isEmpty() && (sure || card.optString("link").isEmpty())) put(card, "link", page);
            }
        }
    }

    // Reading answers

    private static String names(JSONArray list, int most) {
        List<String> out = new ArrayList<>();
        for (int i = 0; list != null && i < list.length() && out.size() < most; i++) out.add(list.optJSONObject(i).optString("name"));
        return String.join(", ", out);
    }

    private static String capital(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1); }

    /** The start of a text, up to the end of a sentence. */
    private static String trim(String s) {
        s = s.replaceAll("\\s*\\((?:listen|[^)]*[;ⓘ][^)]*)\\)", "").replaceAll("\\s+", " ").trim();
        if (s.length() <= 1200) return s;
        int end = Math.max(s.lastIndexOf(". ", 1200), 500);
        return s.substring(0, end + 1);
    }

    private static JSONObject entity(JSONObject all, String id, String part) {
        JSONObject e = all.optJSONObject("entities");
        e = e == null ? null : e.optJSONObject(id);
        e = e == null ? null : e.optJSONObject(part);
        return e == null ? new JSONObject() : e;
    }

    private static Object value(JSONObject claim) {
        JSONObject s = claim.optJSONObject("mainsnak"), v = s == null ? null : s.optJSONObject("datavalue");
        return v == null || claim.optString("rank").equals("deprecated") ? null : v.opt("value");
    }

    private static List<String> ids(JSONObject claims, String what, int most) {
        List<String> out = new ArrayList<>();
        JSONArray all = claims.optJSONArray(what);
        for (int i = 0; all != null && i < all.length() && out.size() < most; i++) if (value(all.optJSONObject(i)) instanceof JSONObject o && !o.optString("id").isEmpty()) out.add(o.optString("id"));
        return out;
    }

    private static String text(JSONObject claims, String what) {
        JSONArray all = claims.optJSONArray(what);
        return all != null && all.length() > 0 && value(all.optJSONObject(0)) instanceof String s ? s : "";
    }

    /** The first year it was out anywhere. */
    private static String year(JSONObject claims) {
        JSONArray all = claims.optJSONArray("P577");
        String first = "";
        for (int i = 0; all != null && i < all.length(); i++) if (value(all.optJSONObject(i)) instanceof JSONObject o && o.optString("time").matches("\\+[0-9]{4}.*")) {
            String y = o.optString("time").substring(1, 5);
            if (first.isEmpty() || y.compareTo(first) < 0) first = y;
        }
        return first;
    }

    private static String labels(JSONObject all, List<String> ids) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            JSONObject en = entity(all, id, "labels").optJSONObject("en");
            if (en != null) out.add(en.optString("value"));
        }
        return String.join(", ", out);
    }

    // libretro's shelves

    private static final Pattern FILE = Pattern.compile("href=\"([^\"/?]+)\\.png\"");
    private static final Map<String, List<String>> shelves = new HashMap<>();

    /** The names of all pictures of a kind for a system. They change rarely, so a list is good for two weeks. */
    private List<String> shelf(String system, String what) throws IOException {
        // Two hands may want the same list. The second one waits for the first.
        String key = system + "/" + what;
        synchronized (shelves) {
            List<String> have = shelves.get(key);
            if (have != null) return have;
            File kept = new File(a.getCacheDir(), "shelves/" + key.replaceAll("[^A-Za-z0-9]+", "-") + ".txt");
            List<String> names = new ArrayList<>();
            if (kept.exists() && System.currentTimeMillis() - kept.lastModified() < 14L * 86400000) names = Files.readAllLines(kept.toPath());
            else {
                byte[] page = Ask.get(Ask.LIBRETRO + Ask.esc(system) + "/" + what + "/", null, 24 << 20);
                if (page != null) for (Matcher m = FILE.matcher(new String(page, StandardCharsets.UTF_8)); m.find();) names.add(java.net.URLDecoder.decode(m.group(1).replace("&amp;", "&").replace("+", "%2B"), "UTF-8"));
                write(kept, String.join("\n", names).getBytes(StandardCharsets.UTF_8));
            }
            if (shelves.size() > 24) shelves.clear();
            shelves.put(key, names);
            return names;
        }
    }

    // Files

    private static String folder(String kind) { return kind.equals("cover") ? "covers" : kind.equals("hero") ? "hero" : "logos"; }

    private static JSONObject read(File f) {
        if (!f.exists()) return new JSONObject();
        try { return new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); } catch (IOException | JSONException e) { return new JSONObject(); }
    }

    private static void write(File to, byte[] data) throws IOException {
        File dir = to.getParentFile();
        if (dir == null || !dir.isDirectory() && !dir.mkdirs()) throw new IOException("folder");
        MainActivity.save(new ByteArrayInputStream(data), to);
    }

    /** Downloads a picture into a folder under a game's name, no larger than any screen here has a use for. The file's path, or null. */
    private static String bring(String url, File dir, String name) throws IOException {
        if (!Ask.mayFetch(url)) return null;
        byte[] data = Ask.get(url, null, 24 << 20);
        if (data == null || data.length < 12) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        int most = Math.max(o.outWidth, o.outHeight);
        if (most < 16 || o.outMimeType == null) return null;
        String ending = o.outMimeType.equals("image/png") ? ".png" : o.outMimeType.equals("image/jpeg") ? ".jpg" : o.outMimeType.equals("image/webp") ? ".webp" : "";
        if (ending.isEmpty() || most > LARGEST) {
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (most / (o.inSampleSize * 2) >= LARGEST) o.inSampleSize *= 2;
            Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (b == null) return null;
            int side = Math.max(b.getWidth(), b.getHeight());
            if (side > LARGEST) b = Bitmap.createScaledBitmap(b, Math.max(1, b.getWidth() * LARGEST / side), Math.max(1, b.getHeight() * LARGEST / side), true);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            boolean clear = b.hasAlpha();
            b.compress(clear ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 90, out);
            b.recycle();
            data = out.toByteArray();
            ending = clear ? ".png" : ".jpg";
        }
        // Android's gallery has no business in here.
        File hush = new File(MEDIA, ".nomedia");
        if (!hush.exists()) write(hush, new byte[0]);
        File to = new File(dir, name + ending);
        write(to, data);
        for (String other : ENDINGS) if (!other.equals(ending)) new File(dir, name + other).delete();
        return to.getPath();
    }

    // Choosing by hand

    void choices(String kind, JSONObject job) {
        hands.execute(() -> {
            JSONArray list = new JSONArray();
            String why = "";
            try {
                Game g = new Game(job);
                for (char c : places(job).toCharArray()) {
                    try { for (String[] x : g.pictures(kind, c, 36)) list.put(put(put(put(new JSONObject(), "url", x[0]), "thumb", x[1]), "from", x[2])); }
                    catch (Ask.Refused e) { a.clubs.turnedAway(c == 's' ? "grid" : "igdb"); }
                }
            } catch (Ask.Offline e) { why = "offline"; }
            catch (IOException e) { why = "busy"; }
            tell("choices", job, put(put(put(new JSONObject(), "kind", kind), "list", list), "why", why));
        });
    }

    private static String places(JSONObject job) { return job.optJSONArray("kinds").optJSONObject(0).optString("at"); }

    /** Puts the picture somebody picked before all others, or takes it away again. */
    void take(String kind, String url, JSONObject job) {
        hands.execute(() -> {
            String name = job.optString("name");
            File dir = new File(MEDIA, job.optString("console") + "/picked/" + kind);
            try {
                if (name.isEmpty() || name.contains("/") || !job.optString("console").matches("[a-zA-Z0-9_-]+") || !kind.matches("cover|hero|logo")) throw new IOException("name");
                String to = "";
                if (url.isEmpty()) { for (String e : ENDINGS) new File(dir, name + e).delete(); }
                else if ((to = bring(url, dir, name)) == null) throw new IOException("gone");
                tell("took", job, put(put(put(new JSONObject(), "kind", kind), "path", to), "back", url.isEmpty()));
            } catch (IOException e) { tell("failed", job, new JSONObject()); }
        });
    }
}
