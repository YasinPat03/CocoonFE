package dev.bloodycocoon;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Who of a person's friends is around, at RetroAchievements and on Steam. It only asks while somebody is looking. */
final class Friends {
    /** How many people at RetroAchievements are asked after, and how many of them each minute, since that is one question each. */
    private static final int MOST = 40, EACH = 10;
    /** A game that said something this recently, in seconds, is still going. */
    private static final int LATELY = 600;

    private final MainActivity a;
    private final ScheduledExecutorService hands = Executors.newSingleThreadScheduledExecutor();
    private final Map<String, JSONObject> steam = new LinkedHashMap<>(), cheevos = new LinkedHashMap<>();
    private ScheduledFuture<?> round;
    private volatile boolean on;
    /** The page is open, and somebody can see it. */
    private boolean open, seen = true;
    private int next;

    Friends(MainActivity a) { this.a = a; }

    void close() { on = false; hands.shutdownNow(); }

    synchronized void look(boolean yes) { open = yes; round(); }
    synchronized void seen(boolean yes) { if (yes != seen) { seen = yes; round(); } }

    private void round() {
        on = open && seen;
        if (round != null) round.cancel(false);
        round = null;
        try { if (on) round = hands.scheduleWithFixedDelay(this::ask, 0, 60, TimeUnit.SECONDS); }
        catch (java.util.concurrent.RejectedExecutionException e) { /* The app is closing. */ }
    }

    /** Somebody handed a card back or in. */
    void forget() { try { hands.execute(() -> { steam.clear(); cheevos.clear(); next = 0; }); } catch (java.util.concurrent.RejectedExecutionException e) { /* The app is closing. */ } }

    private void ask() {
        boolean any = false, all = true;
        for (String club : new String[] { "steam", "cheevos" }) {
            if (!on || !Keys.member(club)) continue;
            try {
                if (club.equals("steam")) steam(); else cheevos();
                any = true;
            } catch (Ask.Refused e) { a.clubs.turnedAway(club); all = false; }
            catch (IOException | JSONException e) { all = false; }
        }
        if (!on) return;
        try {
            if (any) tell();
            if (!all && !any) a.friends(new JSONObject().put("failed", true));
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private void tell() throws JSONException {
        JSONArray all = new JSONArray();
        for (Map<String, JSONObject> club : List.of(steam, cheevos)) for (JSONObject f : club.values()) all.put(f);
        a.friends(new JSONObject().put("friends", all));
    }

    private void steam() throws IOException, JSONException {
        JSONArray list;
        String me = "steamid=" + Keys.fact("steam", "id");
        try {
            JSONObject got = Ask.object(Ask.steam("ISteamUser/GetFriendList/v1", me + "&relationship=friend")).optJSONObject("friendslist");
            list = got == null ? new JSONArray() : got.optJSONArray("friends");
        } catch (Ask.Refused e) {
            // Either the key is no good or the list is private. The next question tells which.
            Ask.object(Ask.steam("ISteamUser/GetPlayerSummaries/v2", "steamids=" + Keys.fact("steam", "id")));
            if (on) a.told("Your Steam profile keeps your friends private");
            steam.clear();
            return;
        }
        steam.clear();
        for (int from = 0; list != null && from < list.length() && from < 300; from += 100) {
            List<String> ids = new ArrayList<>();
            for (int i = from; i < Math.min(from + 100, list.length()); i++) ids.add(list.getJSONObject(i).optString("steamid"));
            JSONObject got = Ask.object(Ask.steam("ISteamUser/GetPlayerSummaries/v2", "steamids=" + String.join(",", ids))).optJSONObject("response");
            JSONArray who = got == null ? null : got.optJSONArray("players");
            for (int i = 0; who != null && i < who.length(); i++) {
                JSONObject x = who.getJSONObject(i);
                String game = x.optString("gameextrainfo");
                int state = x.optInt("personastate");
                steam.put(x.optString("steamid"), new JSONObject().put("id", x.optString("steamid")).put("of", "steam").put("name", x.optString("personaname")).put("face", x.optString("avatarfull"))
                        .put("state", !game.isEmpty() ? "playing" : state == 0 ? "gone" : state >= 2 && state <= 4 ? "away" : "here").put("game", game).put("seen", x.optLong("lastlogoff")));
            }
        }
    }

    private void cheevos() throws IOException, JSONException {
        if (next == 0 || cheevos.isEmpty()) {
            JSONArray list = Ask.object(Ask.cheevos("GetUsersIFollow", "c=" + MOST)).optJSONArray("Results");
            Map<String, JSONObject> was = new LinkedHashMap<>(cheevos);
            cheevos.clear();
            for (int i = 0; list != null && i < list.length(); i++) {
                JSONObject x = list.getJSONObject(i);
                String name = x.optString("User");
                JSONObject f = was.containsKey(name) ? was.get(name) : new JSONObject().put("id", name).put("of", "cheevos").put("name", name).put("state", "gone").put("face", Ask.CHEEVOS_PICTURES + "/UserPic/" + Ask.esc(name) + ".png");
                cheevos.put(name, f.put("points", Math.max(x.optInt("Points"), x.optInt("PointsSoftcore"))));
            }
            // Their names are up while we ask what each is doing.
            if (was.isEmpty() && !cheevos.isEmpty()) tell();
        }
        List<String> names = new ArrayList<>(cheevos.keySet());
        for (int i = 0; i < Math.min(EACH, names.size()) && on; i++) {
            JSONObject f = cheevos.get(names.get(next % names.size())), x = Ask.object(Ask.cheevos("GetUserSummary", "g=1&a=0&u=" + Ask.esc(f.optString("id"))));
            next = (next + 1) % names.size();
            JSONArray recent = x.optJSONArray("RecentlyPlayed");
            JSONObject last = recent == null ? null : recent.optJSONObject(0);
            long at = Math.max(Trophies.when(x.optString("RichPresenceMsgDate")), last == null ? 0 : Trophies.when(last.optString("LastPlayed")));
            boolean now = at > 0 && System.currentTimeMillis() / 1000 - at < LATELY;
            f.put("state", now ? "playing" : "gone").put("seen", at).put("game", last == null ? "" : last.optString("Title")).put("doing", x.optString("RichPresenceMsg").equals("null") ? "" : x.optString("RichPresenceMsg"));
        }
    }
}
