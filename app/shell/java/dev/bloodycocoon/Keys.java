package dev.bloodycocoon;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What a person wrote on their membership cards. Each card is a file that only this app on this device can read: its key never leaves
 * Android's keystore, and it isn't part of backups.
 */
final class Keys {
    static final String[] CLUBS = { "cheevos", "steam", "grid", "igdb" };
    private static final String ALIAS = "membership cards";
    private static File home;
    private static final Map<String, JSONObject> cards = new HashMap<>();

    static synchronized void open(Context c) { home = new File(c.getNoBackupFilesDir(), "cards"); }

    private static SecretKey key() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.getKey(ALIAS, null) instanceof SecretKey k) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    private static JSONObject card(String club) {
        if (!Arrays.asList(CLUBS).contains(club)) throw new IllegalArgumentException(club);
        return cards.computeIfAbsent(club, k -> {
            File f = new File(home, club);
            if (!f.exists()) return new JSONObject();
            try {
                byte[] all = Files.readAllBytes(f.toPath());
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, all, 0, 12));
                return new JSONObject(new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8));
            } catch (GeneralSecurityException | IOException | JSONException | RuntimeException e) { return new JSONObject(); }
        });
    }

    private static void keep(String club) throws IOException {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] shut = c.doFinal(card(club).toString().getBytes(StandardCharsets.UTF_8));
            if (!home.isDirectory() && !home.mkdirs()) throw new IOException("no room");
            File part = new File(home, club + ".part");
            try (OutputStream out = new FileOutputStream(part)) { out.write(c.getIV()); out.write(shut); }
            if (!part.renameTo(new File(home, club))) throw new IOException("rename");
        } catch (GeneralSecurityException e) { throw new IOException("the keystore is closed"); }
    }

    /** A line of a card, or nothing. */
    static synchronized String get(String club, int line) { return card(club).optString("" + line); }
    /** Something else that belongs to a card. */
    static synchronized String fact(String club, String what) { return card(club).optString(what); }
    static synchronized boolean member(String club) { return fact(club, "state").equals("in"); }

    /** Writes on a card, which has to be shown again after that. */
    static synchronized void fill(String club, int line, String value) throws IOException {
        try { card(club).put("" + line, value).put("state", "out").put("why", ""); } catch (JSONException e) { throw new IllegalStateException(e); }
        keep(club);
    }

    /** What the club said to the card. */
    static synchronized void stamp(String club, String state, String name, String id, String why) throws IOException {
        try { card(club).put("state", state).put("name", name).put("id", id).put("why", why); } catch (JSONException e) { throw new IllegalStateException(e); }
        keep(club);
    }

    static synchronized void drop(String club) {
        new File(home, club).delete();
        cards.put(club, new JSONObject());
    }

    /** What the library may know: which cards there are, but not a word of what is on them besides the name. */
    static synchronized JSONObject all() {
        JSONArray list = new JSONArray();
        try {
            for (String club : CLUBS) {
                JSONObject c = card(club);
                JSONArray filled = new JSONArray();
                for (int i = 0; i < 2; i++) if (!c.optString("" + i).isEmpty()) filled.put("" + i);
                list.put(new JSONObject().put("of", club).put("state", c.optString("state", "out")).put("name", c.optString("name")).put("why", c.optString("why")).put("filled", filled));
            }
            return new JSONObject().put("cards", list);
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    private Keys() { }
}
