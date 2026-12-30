package dev.bloodycocoon;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the same game under another spelling. A wrong game is worse than none, so when in doubt it finds nothing. */
final class Names {
    private static final Pattern TAGS = Pattern.compile("[(\\[{][^)\\]}]*[)\\]}]");
    /** What people's tools leave in file names. */
    private static final Pattern LITTER = Pattern.compile("(?i)[ _.-]+(decrypted|encrypted|trimmed|patched|piratelegit|standard|rev ?[0-9a-z]|v[0-9]+(\\.[0-9]+)+)(?=$|[ _.-])");
    private static final Set<String> SMALL = new HashSet<>(Arrays.asList("the", "a", "an", "and", "version", "edition"));
    private static final List<String> ROMAN = Arrays.asList("i", "ii", "iii", "iv", "v", "vi", "vii", "viii", "ix", "x", "xi", "xii", "xiii", "xiv", "xv", "xvi");

    /** A title as a person would write it: no tags, no litter, and "Legend of Zelda, The" the right way round. */
    static String tidy(String name) {
        String s = TAGS.matcher(name).replaceAll(" ");
        for (String was = ""; !was.equals(s);) { was = s; s = LITTER.matcher(s).replaceAll(""); }
        if (!s.trim().contains(" ")) s = s.replace('_', ' ').replace('.', ' ');
        s = s.replace('_', ' ').replaceAll("\\s+", " ").replaceAll("[ -]+$", "").trim();
        return s.replaceFirst("(?i)^(.*?), (The|A|An)(?= -|:|$)", "$2 $1");
    }

    /** The words that count, all in one spelling. */
    static List<String> words(String title) {
        String s = Normalizer.normalize(tidy(title), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replace("&", " and ").replaceAll("['\u2019`.]", "");
        List<String> out = new ArrayList<>();
        for (String w : s.split("[^\\p{L}\\p{N}]+")) {
            if (w.isEmpty() || SMALL.contains(w)) continue;
            int roman = ROMAN.indexOf(w);
            // A lone I or X is a word more often than a number.
            out.add(roman > 0 && roman != 9 ? "" + (roman + 1) : w);
        }
        return out;
    }

    private static List<String> numbers(List<String> words) {
        List<String> out = new ArrayList<>();
        for (String w : words) if (Character.isDigit(w.charAt(0))) out.add(w);
        java.util.Collections.sort(out);
        return out;
    }

    /** From 0 to 100: how sure it is that `there` is `want`. 100 is the same title. */
    static int match(String want, String there) {
        List<String> a = words(want), b = words(there);
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b) || String.join("", a).equals(String.join("", b))) return 100;
        // The second game isn't the first.
        if (!numbers(a).equals(numbers(b))) return 0;
        Set<String> sa = new HashSet<>(a), sb = new HashSet<>(b);
        if (sa.equals(sb)) return 95;
        if (sb.containsAll(sa)) return 40 + 50 * sa.size() / sb.size();
        if (sa.containsAll(sb) && sb.size() * 4 >= sa.size() * 3 && sb.size() > 2) return 45;
        return 0;
    }

    /** What {@link #match} gives the same title, and a title that says more than was asked for. */
    static final int SAME = 95, MORE = 60;

    /**
     * The best of these, or -1. The first wins among equals. Below {@link #SAME} it has to be the only one of its kind, since the
     * start of one game's name is often the start of another's: `alone` says how sure that has to be.
     */
    static int best(String want, List<String> there, int alone) {
        int at = -1, top = 0;
        Set<List<String>> kinds = new HashSet<>();
        for (int i = 0; i < there.size(); i++) {
            int m = match(want, there.get(i));
            if (m >= alone && m < SAME) kinds.add(words(there.get(i)));
            if (m > top) { top = m; at = i; }
        }
        return top >= SAME || top >= alone && kinds.size() == 1 ? at : -1;
    }

    private static final List<String> REGIONS = Arrays.asList("usa", "world", "europe", "australia", "uk", "japan");

    /** Of files that are all the right game, the one closest to `file`: the same part of the world, and a proper release. */
    static int closest(String file, List<String> all) {
        String own = tags(file);
        int at = -1, top = Integer.MIN_VALUE;
        for (int i = 0; i < all.size(); i++) {
            String t = tags(all.get(i));
            int score = t.equals(own) ? 200 : 0;
            for (int r = 0; r < REGIONS.size(); r++) if (t.contains(REGIONS.get(r))) { score += own.contains(REGIONS.get(r)) ? 60 : 12 - r; break; }
            for (String odd : new String[] { "beta", "proto", "demo", "sample", "kiosk", "pirate", "unl", "hack", "aftermarket", "virtual console", "rev" }) if (t.contains(odd) && !own.contains(odd)) score -= 40;
            score -= t.length() / 12;
            if (score > top) { top = score; at = i; }
        }
        return at;
    }

    private static String tags(String name) {
        StringBuilder out = new StringBuilder();
        for (Matcher m = TAGS.matcher(name); m.find();) out.append(m.group().toLowerCase(Locale.ROOT));
        return out.toString();
    }

    private Names() { }
}
