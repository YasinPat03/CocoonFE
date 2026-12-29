package dev.bloodycocoon;

import android.app.Activity;
import android.view.View;
import java.lang.ref.WeakReference;
import org.bloodlang.ui.BloodView;

/** The view on the screen the library isn't on. It shows what the library sends it. */
final class Glance {
    private static final int SIDE = 18;
    /** What to show. Written on the library's thread. */
    static volatile byte[] latest;
    static volatile WeakReference<Glance> current = new WeakReference<>(null);

    final BloodView view;
    private final Runnable show = () -> { if (latest != null) send(SIDE, latest); };

    Glance(Activity in) {
        view = new BloodView(in);
        view.setSystemUiVisibility(MainActivity.FULL);
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { show.run(); }
            @Override public void onViewDetachedFromWindow(View v) { view.removeCallbacks(show); }
        });
        current = new WeakReference<>(this);
    }

    /** Waits until the selection rests, so that scrolling through games costs this screen nothing. */
    void refresh() {
        view.removeCallbacks(show);
        view.postDelayed(show, 90);
    }

    /** Lost when the view is gone. It gets the latest when it is back. */
    void send(int code, byte[] data) { view.postEvent(code, data); }
}
