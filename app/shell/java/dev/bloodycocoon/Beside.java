package dev.bloodycocoon;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.lang.ref.WeakReference;

/**
 * The window on the second screen. {@link MainActivity} decides whether it holds the library or what goes with it, and
 * gets every button. During a game elsewhere it refuses the focus, so that touching it doesn't take the buttons from the game.
 */
public final class Beside extends Activity {
    static WeakReference<Beside> current = new WeakReference<>(null);

    /** Something else, such as a game, was in front. */
    private boolean covered;
    /** This is the front window of its screen. */
    boolean shown;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Beside old = current.get();
        if (old != null && old != this) old.finish();
        current = new WeakReference<>(this);
        fill();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, this::back);
        }
    }

    /** Puts the library here, or what goes with it. */
    void fill() {
        MainActivity main = MainActivity.current.get();
        if (main == null) finish();
        else setContentView(main.lower() ? main.library(this) : new Glance(this).both);
    }

    private void back() {
        MainActivity main = MainActivity.current.get();
        if (main == null || main.playingHere()) finish(); else main.back();
    }

    @Override public void onBackPressed() { back(); }

    /** Whether Android sends buttons to this screen. */
    private boolean front;

    @Override public void onTopResumedActivityChanged(boolean top) {
        super.onTopResumedActivityChanged(top);
        front = top;
        refuse();
    }

    void refuse() {
        MainActivity main = MainActivity.current.get();
        MainActivity.refuse(this, main != null && main.playingHere() && !front);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        MainActivity main = MainActivity.current.get();
        if (main == null) return super.dispatchKeyEvent(e);
        // A game's own second screen closed and left the buttons here. Making way sends them to the game again.
        if (main.playingHere()) { finish(); return true; }
        return main.takes(e) ? main.dispatchKeyEvent(e) : super.dispatchKeyEvent(e);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        MainActivity main = MainActivity.current.get();
        return main != null && e.isFromSource(InputDevice.SOURCE_JOYSTICK) ? main.dispatchGenericMotionEvent(e) : super.dispatchGenericMotionEvent(e);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        MainActivity main = MainActivity.current.get();
        if (main != null && main.lower()) main.touched(e);
        return super.dispatchTouchEvent(e);
    }

    @Override protected void onStart() {
        super.onStart();
        MainActivity main = MainActivity.current.get();
        // Android moves this to the main screen when its own goes away.
        if (main == null || main.isFinishing() || main.otherDisplay() == null
                || getDisplay().getDisplayId() != main.otherDisplay().getDisplayId()) { finish(); return; }
        if (covered) main.uncovered();
        covered = false;
    }

    @Override protected void onResume() {
        super.onResume();
        shown = true;
        MainActivity main = MainActivity.current.get();
        if (main != null) { main.arrived(); main.drift(); }
    }

    // Android may stop a covered window only seconds later, but pauses it at once.
    @Override protected void onPause() {
        shown = false;
        MainActivity main = MainActivity.current.get();
        if (main != null) main.drift();
        super.onPause();
    }

    @Override protected void onStop() {
        covered = getSystemService(android.os.PowerManager.class).isInteractive();
        super.onStop();
    }

    @Override public void onConfigurationChanged(Configuration to) {
        super.onConfigurationChanged(to);
        MainActivity main = MainActivity.current.get();
        if (main == null || main.getDisplay() == null || getDisplay() == null
                || main.getDisplay().getDisplayId() == getDisplay().getDisplayId()) finish();
    }

    @Override protected void onDestroy() {
        if (current.get() == this) current.clear();
        super.onDestroy();
    }
}
