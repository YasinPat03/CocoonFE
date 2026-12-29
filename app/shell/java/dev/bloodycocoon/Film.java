package dev.bloodycocoon;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import org.json.JSONException;
import org.json.JSONObject;

/** Plays one video at a time over the place Blood keeps for it, in the picture tube of its telly. On the main thread. */
final class Film extends FrameLayout implements TextureView.SurfaceTextureListener {
    interface Ear { void hear(JSONObject what); }

    private final Ear ear;
    private TextureView tube;
    private MediaPlayer player;
    private Surface surface;
    private String path = "";
    private float round;
    /** The first picture has been drawn, and the telly has taken its shape. */
    private boolean drawn, ready;

    Film(Context context, Ear ear) { super(context); this.ear = ear; }

    /** What Blood asked for last, to pick up again when the screen is back. */
    private JSONObject last;
    private boolean seen = true;

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        seen = visible;
        if (!visible) end(); else if (last != null) show(last);
    }

    void show(JSONObject c) {
        last = c;
        if (!seen) return;
        String to = c.optString("path");
        if (!c.optBoolean("on") || to.isEmpty()) { end(); return; }
        float dp = getResources().getDisplayMetrics().density;
        LayoutParams at = new LayoutParams(Math.round((float) c.optDouble("w") * dp), Math.round((float) c.optDouble("h") * dp));
        at.leftMargin = Math.round((float) c.optDouble("x") * dp);
        at.topMargin = Math.round((float) c.optDouble("y") * dp);
        round = (float) c.optDouble("round") * dp;
        ready = c.optBoolean("ready");
        if (!to.equals(path)) {
            end();
            path = to;
            tube = new TextureView(getContext());
            tube.setOpaque(false);
            // Not quite unseen, or Android wouldn't give it anything to draw on.
            tube.setAlpha(0.004f);
            tube.setSurfaceTextureListener(this);
            tube.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), round); }
            });
            tube.setClipToOutline(true);
            addView(tube, at);
        } else if (tube != null) { tube.setLayoutParams(at); tube.invalidateOutline(); }
        if (player != null) loud(c.optBoolean("sound"));
        sound = c.optBoolean("sound");
        light();
    }

    private boolean sound;

    private void loud(boolean yes) { try { player.setVolume(yes ? 0.8f : 0, yes ? 0.8f : 0); } catch (IllegalStateException e) { /* It is over. */ } }

    private void light() { if (tube != null && drawn && ready && tube.getAlpha() < 0.5f) tube.animate().alpha(1).setDuration(260).start(); }

    void end() {
        path = "";
        drawn = false;
        if (player != null) { player.release(); player = null; }
        if (surface != null) { surface.release(); surface = null; }
        if (tube != null) { tube.setSurfaceTextureListener(null); removeView(tube); tube = null; }
    }

    private void say(String of, String state, int w, int h) {
        try { ear.hear(new JSONObject().put("path", of).put("state", state).put("w", w).put("h", h)); }
        catch (JSONException e) { throw new IllegalArgumentException(e); }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture on, int w, int h) {
        String of = path;
        MediaPlayer m = player = new MediaPlayer();
        surface = new Surface(on);
        try {
            m.setSurface(surface);
            m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
            m.setDataSource(of);
            m.setLooping(true);
            m.setOnPreparedListener(x -> { if (x != player) return; loud(sound); say(of, "size", x.getVideoWidth(), x.getVideoHeight()); x.start(); });
            m.setOnInfoListener((x, what, more) -> { if (x == player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) { drawn = true; light(); } return false; });
            m.setOnErrorListener((x, what, more) -> { if (x == player) { end(); say(of, "failed", 0, 0); } return true; });
            m.prepareAsync();
        } catch (java.io.IOException | IllegalStateException | IllegalArgumentException e) { end(); say(of, "failed", 0, 0); }
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture on, int w, int h) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture on) { return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture on) { }
    @Override protected void onDetachedFromWindow() { end(); super.onDetachedFromWindow(); }
}
