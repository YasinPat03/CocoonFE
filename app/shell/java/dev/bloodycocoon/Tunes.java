package dev.bloodycocoon;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/** The music other apps play: what it is, once the person allows that, and the buttons for it, which always work. */
final class Tunes {
    private final MainActivity activity;
    private final AudioManager audio;
    private final MediaSessionManager sessions;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final File covers;
    private MediaController now;
    private boolean on, listening;
    private String last = "";

    Tunes(MainActivity activity) {
        this.activity = activity;
        audio = activity.getSystemService(AudioManager.class);
        sessions = activity.getSystemService(MediaSessionManager.class);
        covers = new File(activity.getCacheDir(), "tune");
    }

    private final AudioManager.AudioPlaybackCallback plays = new AudioManager.AudioPlaybackCallback() {
        @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> all) { send(); }
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener changed = this::pick;
    private final MediaController.Callback follow = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { if (known()) pick(sessions.getActiveSessions(ears())); }
        @Override public void onMetadataChanged(MediaMetadata m) { send(); }
        @Override public void onSessionDestroyed() { now = null; send(); }
    };

    private ComponentName ears() { return new ComponentName(activity, Ears.class); }

    private boolean known() { return activity.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(ears()); }

    void start() {
        if (on) return;
        on = true;
        last = "";
        audio.registerAudioPlaybackCallback(plays, main);
        listen();
    }

    void stop() {
        if (!on) return;
        on = false;
        audio.unregisterAudioPlaybackCallback(plays);
        if (listening) sessions.removeOnActiveSessionsChangedListener(changed);
        listening = false;
        if (now != null) now.unregisterCallback(follow);
        now = null;
    }

    /** The person may have allowed or forbidden it meanwhile. */
    void listen() {
        if (!on) return;
        if (known() && !listening) {
            try {
                sessions.addOnActiveSessionsChangedListener(changed, ears(), main);
                listening = true;
            } catch (SecurityException e) { /* Not yet. Ears says so once it is. */ }
        } else if (!known() && listening) {
            sessions.removeOnActiveSessionsChangedListener(changed);
            listening = false;
        }
        if (listening) pick(sessions.getActiveSessions(ears()));
        else { if (now != null) now.unregisterCallback(follow); now = null; send(); }
    }

    private static boolean plays(MediaController c) {
        PlaybackState s = c.getPlaybackState();
        return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING);
    }

    /** Follows whichever app is playing, or the first one that could. */
    private void pick(List<MediaController> all) {
        MediaController best = null;
        if (all != null) for (MediaController c : all) if (best == null || plays(c) && !plays(best)) best = c;
        if (best == null || now == null || !best.getSessionToken().equals(now.getSessionToken())) {
            if (now != null) now.unregisterCallback(follow);
            now = best;
            if (now != null) now.registerCallback(follow, main);
        }
        send();
    }

    /** Whether another app plays music. This one's own sounds count as a game's. */
    private boolean busy() {
        if (now != null) return plays(now);
        // Emulators play media too, and even while they wait in the background. They don't say what kind.
        for (AudioPlaybackConfiguration c : audio.getActivePlaybackConfigurations()) {
            AudioAttributes a = c.getAudioAttributes();
            if (a.getUsage() == AudioAttributes.USAGE_MEDIA && a.getContentType() != AudioAttributes.CONTENT_TYPE_UNKNOWN) return true;
        }
        return false;
    }

    private void send() {
        if (!on) return;
        JSONObject o = new JSONObject();
        try {
            boolean busy = busy();
            activity.hush(busy);
            o.put("playing", busy).put("known", known());
            MediaMetadata m = now == null ? null : now.getMetadata();
            if (m != null) {
                String title = text(m, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                String artist = text(m, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
                o.put("title", title).put("artist", artist);
                try { o.put("app", activity.getPackageManager().getApplicationLabel(activity.getPackageManager().getApplicationInfo(now.getPackageName(), 0)).toString()); }
                catch (android.content.pm.PackageManager.NameNotFoundException e) { /* It has no name, then. */ }
                Bitmap art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
                if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                if (art != null) {
                    File to = new File(covers, Integer.toHexString((title + "\n" + artist + "\n" + art.getWidth()).hashCode()) + ".png");
                    if (to.exists()) o.put("art", to.getPath()); else { Bitmap keep = art; activity.aside(() -> cover(keep, to)); }
                }
            }
        } catch (JSONException e) { throw new IllegalArgumentException(e); }
        String now = o.toString();
        if (now.equals(last)) return;
        last = now;
        activity.tune(o);
    }

    private static String text(MediaMetadata m, String... keys) {
        for (String k : keys) { CharSequence s = m.getText(k); if (s != null && s.length() > 0) return s.toString(); }
        return "";
    }

    private void cover(Bitmap from, File to) {
        if (!covers.isDirectory() && !covers.mkdirs()) return;
        File[] old = covers.listFiles();
        if (old != null && old.length > 12) for (File f : old) f.delete();
        File part = new File(to.getPath() + ".part");
        Bitmap b = from.getWidth() > 512 ? Bitmap.createScaledBitmap(from, 512, Math.max(1, from.getHeight() * 512 / from.getWidth()), true) : from;
        try (OutputStream out = new FileOutputStream(part)) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
        catch (IOException | IllegalStateException e) { part.delete(); return; }
        if (part.renameTo(to)) main.post(this::send);
    }

    /** "before", "play" or "after". */
    void press(String what) {
        if (now != null) {
            MediaController.TransportControls c = now.getTransportControls();
            if (what.equals("before")) c.skipToPrevious(); else if (what.equals("after")) c.skipToNext(); else if (plays(now)) c.pause(); else c.play();
            return;
        }
        int key = what.equals("before") ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : what.equals("after") ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        long t = SystemClock.uptimeMillis();
        audio.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0));
        audio.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, key, 0));
        // Nobody may have been there to answer.
        main.postDelayed(() -> { last = ""; send(); }, 1200);
    }
}
