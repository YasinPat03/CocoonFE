package dev.bloodycocoon;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** The membership cards: fills them in, shows them at the door and hands them back. What is typed stays in here and in {@link Keys}. */
final class Clubs {
    private final MainActivity a;
    private final ExecutorService hands = Executors.newSingleThreadExecutor();

    Clubs(MainActivity a) { this.a = a; }

    void close() { hands.shutdownNow(); }

    void tell() { try { hands.execute(() -> a.cards(Keys.all())); } catch (java.util.concurrent.RejectedExecutionException e) { /* The app is closing. */ } }

    void act(JSONObject c) {
        String of = c.optString("of");
        switch (c.optString("what")) {
            case "page": a.browse(page(of)); break;
            case "fill": a.runOnUiThread(() -> fill(of, c)); break;
            case "join": hands.execute(() -> join(of)); break;
            case "visit": a.browse(of.equals("steam") ? "https://steamcommunity.com/profiles/" + Ask.esc(c.optString("who")) : "https://retroachievements.org/user/" + Ask.esc(c.optString("who"))); break;
            case "leave": hands.execute(() -> { Keys.drop(of); changed(of); }); break;
            default: break;
        }
    }

    private static String page(String of) {
        switch (of) {
            case "cheevos": return "https://retroachievements.org/settings";
            case "steam": return "https://steamcommunity.com/dev/apikey";
            case "grid": return "https://www.steamgriddb.com/profile/preferences/api";
            default: return "https://dev.twitch.tv/console/apps/create";
        }
    }

    private void changed(String of) {
        if (of.equals("igdb")) Ask.forgetToken();
        if (of.equals("cheevos") || of.equals("steam")) { a.trophies.forgetAll(); a.friends.forget(); }
        a.cards(Keys.all());
    }

    /** A line of a card is typed or pasted. Keys are long, so pasting comes first. */
    private void fill(String of, JSONObject c) {
        a.front();
        int line = c.optInt("line");
        // The first line is a name, except where there is only a key.
        boolean secret = line == 1 || of.equals("grid");
        Slip.ask(a, c, secret ? "" : Keys.get(of, line), "Write it down", secret, true, value -> hands.execute(() -> {
            try { Keys.fill(of, line, value); } catch (IOException e) { a.told("Couldn't write that down"); }
            changed(of);
        }));
    }

    // At the door

    private void join(String of) {
        try {
            String name = "", id = "";
            switch (of) {
                case "cheevos": {
                    JSONObject me = Ask.object(Ask.cheevos("GetUserProfile", "u=" + Ask.esc(Keys.get(of, 0))));
                    name = me.optString("User");
                    if (name.isEmpty()) throw new Ask.Refused("Nobody there goes by that name");
                    break;
                }
                case "steam": {
                    id = steamId(Keys.get(of, 0));
                    JSONObject got = Ask.object(Ask.steam("ISteamUser/GetPlayerSummaries/v2", "steamids=" + id)).optJSONObject("response");
                    JSONArray who = got == null ? null : got.optJSONArray("players");
                    if (who == null || who.length() == 0) throw new Ask.Refused("Nobody there has that profile");
                    name = who.optJSONObject(0).optString("personaname");
                    break;
                }
                case "grid": Ask.grid("/search/autocomplete/tetris"); break;
                default: Ask.igdb("platforms", "fields id; limit 1;"); break;
            }
            Keys.stamp(of, "in", name, id, "");
        } catch (Ask.Refused e) { lost(of, e.getMessage()); }
        catch (Ask.Offline e) { lost(of, "Couldn't ask. This device is offline"); }
        catch (IOException e) { lost(of, e instanceof Ask.Busy ? e.getMessage() : "Couldn't ask just now"); }
        changed(of);
    }

    private static void lost(String of, String why) { try { Keys.stamp(of, "lost", "", "", why); } catch (IOException e) { /* It stays as it was. */ } }

    /** A profile's number, from that number, its name, or a link to it. */
    private static String steamId(String profile) throws IOException {
        Matcher number = Pattern.compile("(?:^|/profiles/)(7656[0-9]{13})(?:$|[/?])").matcher(profile);
        if (number.find()) return number.group(1);
        Matcher link = Pattern.compile("/id/([^/?]+)").matcher(profile);
        String name = link.find() ? link.group(1) : profile;
        JSONObject got = Ask.object(Ask.steam("ISteamUser/ResolveVanityURL/v1", "vanityurl=" + Ask.esc(name))).optJSONObject("response");
        if (got == null || got.optString("steamid").isEmpty()) throw new Ask.Refused("Nobody there has that profile");
        return got.optString("steamid");
    }

    /** A club didn't accept a card that was fine before, so it is out until it is shown again. */
    void turnedAway(String of) {
        if (of.isEmpty() || !Keys.member(of)) return;
        lost(of, "They stopped accepting this key");
        a.cards(Keys.all());
    }
}
