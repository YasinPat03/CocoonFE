package dev.bloodycocoon;

import android.app.Activity;
import android.view.View;
import java.lang.ref.WeakReference;
import org.bloodlang.ui.BloodView;

/** The view on the screen the library isn't on. It shows what the library sends it. */
final class Glance {
    private static final int SIDE = 18, FILM = 25;
    /** What to show. Written on the library's thread. */
    static volatile byte[] latest;
    static volatile WeakReference<Glance> current = new WeakReference<>(null);

    private final BloodView view;
    /** The view, and the film over it. */
    final android.widget.FrameLayout both;
    final Film film;
    /** When the first change came in that isn't shown yet. */
    private volatile long since;
    private final Runnable show = () -> { since = 0; if (latest != null) send(SIDE, latest); };

    Glance(Activity in) {
        view = new BloodView(in);
        both = new android.widget.FrameLayout(in);
        film = new Film(in, x -> send(FILM, x.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        both.addView(view);
        both.addView(film);
        both.setSystemUiVisibility(MainActivity.FULL);
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { show.run(); }
            @Override public void onViewDetachedFromWindow(View v) { view.removeCallbacks(show); }
        });
        current = new WeakReference<>(this);
    }

    /** Waits until the selection rests, so that scrolling through games costs this screen nothing. */
    void refresh() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - since > 1000) since = now;
        view.removeCallbacks(show);
        // Something that keeps changing, as a download does, gets its turn all the same.
        view.postDelayed(show, now - since > 300 ? 0 : 90);
    }

    /** Lost when the view is gone. It gets the latest when it is back. */
    void send(int code, byte[] data) { view.postEvent(code, data); }
}
