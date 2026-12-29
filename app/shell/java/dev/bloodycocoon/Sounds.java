package dev.bloodycocoon;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.SoundPool;
import java.util.HashMap;
import java.util.Map;

/** The menu sounds. sounds/make.py makes them. */
final class Sounds {
    private static final String[] NAMES = { "move", "stop", "page", "tab", "ok", "open", "back", "start" };

    private final SoundPool pool = new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
    private final Map<String, Integer> loaded = new HashMap<>();

    Sounds(Context context) {
        for (String name : NAMES) {
            try (AssetFileDescriptor file = context.getAssets().openFd(name + ".wav")) {
                loaded.put(name, pool.load(file, 1));
            } catch (java.io.IOException e) { android.util.Log.w("bloodycocoon", "no sound " + name); }
        }
    }

    /** From any thread. */
    void play(String name) {
        Integer id = loaded.get(name);
        if (id != null) pool.play(id, 1, 1, 1, 0, 1);
    }

    void close() { pool.release(); }
}
