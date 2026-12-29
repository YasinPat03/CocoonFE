package dev.bloodycocoon;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.lang.ref.WeakReference;
import org.bloodlang.ui.BloodView;

/**
 * The screen the library isn't on. It shows what the library sends it. Buttons pressed while it has the focus go to
 * the library. During a game it refuses the focus, so that touching it doesn't take the buttons from the game.
 */
public final class Beside extends Activity {
    private static final int SIDE = 18;
    /** What to show. Written on the library's thread. */
    static volatile byte[] latest;
    static WeakReference<Beside> current = new WeakReference<>(null);

    private BloodView view;
    /** Something else, such as a game, was in front. */
    private boolean covered;
    private final Runnable show = () -> { if (latest != null) send(SIDE, latest); };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Beside old = current.get();
        if (old != null && old != this) old.finish();
        current = new WeakReference<>(this);
        view = new BloodView(this);
        setContentView(view);
        view.setSystemUiVisibility(MainActivity.FULL);
        show.run();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, this::back);
        }
    }

    /** Back is for the library too. This screen has nothing of its own to leave. */
    private void back() {
        MainActivity library = MainActivity.current.get();
        if (library == null || library.playingHere()) { finish(); return; }
        library.front();
        library.back();
    }

    /** Whether Android sends buttons to this screen. */
    private boolean front;

    @Override public void onTopResumedActivityChanged(boolean top) {
        super.onTopResumedActivityChanged(top);
        front = top;
        refuse();
    }

    void refuse() {
        MainActivity library = MainActivity.current.get();
        MainActivity.refuse(this, library != null && library.playingHere() && !front);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        MainActivity library = MainActivity.current.get();
        if (library == null) return super.dispatchKeyEvent(e);
        // A game's own second screen closed and left the buttons here. Making way sends them to the game again.
        if (library.playingHere()) { finish(); return true; }
        if (!library.takes(e)) return super.dispatchKeyEvent(e);
        library.front();
        return library.dispatchKeyEvent(e);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        MainActivity library = MainActivity.current.get();
        return library != null && e.isFromSource(InputDevice.SOURCE_JOYSTICK) ? library.dispatchGenericMotionEvent(e) : super.dispatchGenericMotionEvent(e);
    }

    /** Waits until the selection rests, so that scrolling through games costs this screen nothing. */
    void refresh() {
        view.removeCallbacks(show);
        view.postDelayed(show, 90);
    }

    void send(int code, byte[] data) {
        if (!view.postEvent(code, data) && !isDestroyed()) view.postDelayed(() -> send(code, data), 4);
    }

    @Override protected void onStart() {
        super.onStart();
        MainActivity library = MainActivity.current.get();
        // Android moves this to the main screen when its own goes away.
        if (library == null || library.isFinishing() || library.otherDisplay() == null
                || getDisplay().getDisplayId() != library.otherDisplay().getDisplayId()) { finish(); return; }
        if (covered) library.uncovered();
        covered = false;
    }

    @Override protected void onStop() {
        covered = getSystemService(android.os.PowerManager.class).isInteractive();
        super.onStop();
    }

    @Override public void onConfigurationChanged(Configuration to) {
        super.onConfigurationChanged(to);
        MainActivity library = MainActivity.current.get();
        if (library == null || library.getDisplay() == null || getDisplay() == null
                || library.getDisplay().getDisplayId() == getDisplay().getDisplayId()) finish();
    }

    @Override protected void onDestroy() {
        if (current.get() == this) current.clear();
        super.onDestroy();
    }

    @Override public void onBackPressed() { back(); }
}
