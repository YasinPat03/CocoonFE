package dev.bloodycocoon;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

/** The menu sounds, which sounds/make.py makes, or those of a theme, and the theme's music. */
final class Sounds {
    /** Our names, and what themes for Cocoon call the same moments. */
    private static final String[][] NAMES = {
        { "move", "navigate" }, { "stop", "error" }, { "page", "pop" }, { "tab", "pop" }, { "ok", "select" }, { "open", "folder_open" },
        { "back", "back" }, { "start", "launch" }, { "lift", "reorder_pickup" }, { "drop", "reorder_place" },
    };
    private final AudioAttributes kind = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    private final SoundPool pool = new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(kind).build();
    private final Map<String, Integer> own = new HashMap<>();
    private volatile Map<String, Integer> theirs = new HashMap<>();
    private String dir = "", song = "";
    private MediaPlayer music;
    private boolean heard, closed;
    /** How loud, from 0 to 1. The ear hears the lower steps as bigger ones, so they are squared. */
    private volatile float loud = 1, tunes = 0.16f;
    private volatile boolean buzz;
    private final Vibrator motor;

    Sounds(Context context) {
        motor = context.getSystemService(Vibrator.class);
        for (String[] name : NAMES) {
            try (AssetFileDescriptor file = context.getAssets().openFd(name[0] + ".wav")) {
                own.put(name[0], pool.load(file, 1));
            } catch (java.io.IOException e) { android.util.Log.w("bloodycocoon", "no sound " + name[0]); }
        }
    }

    /** From any thread. */
    void play(String name) {
        if (buzz) tick(name);
        if (loud == 0) return;
        Integer id = theirs.get(name);
        // A theme's sound may still be loading, or be in a format Android can't read.
        if (id != null && pool.play(id, loud, loud, 1, 0, 1) != 0) return;
        id = own.get(name);
        if (id != null) pool.play(id, loud, loud, 1, 0, 1);
    }

    /** The lightest touch for moving about, a firmer one for the rest. */
    private void tick(String name) {
        if (motor == null || !motor.hasVibrator()) return;
        boolean light = name.equals("move") || name.equals("stop");
        if (Build.VERSION.SDK_INT >= 29) motor.vibrate(VibrationEffect.createPredefined(light ? VibrationEffect.EFFECT_TICK : VibrationEffect.EFFECT_CLICK));
        else motor.vibrate(VibrationEffect.createOneShot(light ? 8 : 16, VibrationEffect.DEFAULT_AMPLITUDE));
    }

    /** Puts on a theme's sounds and music, empty for none, and says how loud they are, in tenths. */
    synchronized void wear(String sounds, String tune, int sound, int part, boolean feel) {
        if (closed) return;
        loud = sound * sound / 100f;
        tunes = part * part / 100f;
        buzz = feel;
        if (music != null) music.setVolume(tunes, tunes);
        if (!sounds.equals(dir)) {
            dir = sounds;
            Map<String, Integer> old = theirs, now = new HashMap<>();
            File[] files = sounds.isEmpty() ? null : new File(sounds).listFiles();
            if (files != null) for (String[] name : NAMES) for (File f : files) {
                if (f.getName().startsWith(name[1] + ".") && f.length() > 0 && !now.containsKey(name[0])) now.put(name[0], pool.load(f.getPath(), 1));
            }
            theirs = now;
            for (int id : old.values()) pool.unload(id);
        }
        if (!tune.equals(song)) {
            song = tune;
            if (music != null) { music.release(); music = null; }
            if (!tune.isEmpty()) {
                MediaPlayer m = new MediaPlayer();
                try {
                    m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                    File at = new File(tune);
                    File[] songs = at.listFiles();
                    if (songs != null && songs.length > 0) {
                        java.util.Arrays.sort(songs);
                        at = songs[0];
                    }
                    m.setDataSource(at.getPath());
                    m.setLooping(true);
                    m.setVolume(tunes, tunes);
                    m.prepare();
                    music = m;
                } catch (java.io.IOException | IllegalStateException e) { m.release(); }
            }
        }
        heard(heard);
    }

    /** Another app's music, or a film with sound, goes first. */
    private boolean yields;

    synchronized void yield_(boolean to) { yields = to; heard(heard); }

    /** Music plays only while the library is in front of someone. */
    synchronized void heard(boolean yes) {
        heard = yes;
        if (music == null) return;
        yes = yes && !yields;
        if (yes && !music.isPlaying()) music.start();
        else if (!yes && music.isPlaying()) music.pause();
    }

    synchronized void close() {
        closed = true;
        if (music != null) { music.release(); music = null; }
        pool.release();
    }
}
