package dev.bloodycocoon;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.hardware.display.DisplayManager;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.GestureDetector;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bloodlang.ui.BloodView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Does what only Android can. Blood decides everything and sends commands to {@link #call}. */
public final class MainActivity extends Activity {
    static { System.loadLibrary("bloody"); }

    private static final int BUTTON = 1, STATUS = 2, PICTURE = 3, TYPED = 4, APPS = 5, BACK_AGAIN = 6, FAILED = 7,
            SWIPE = 8, HOLD = 9, TOLD = 11, START = 12, PLATFORMS = 13, DRIFT = 14, PICKED = 15, WIDGETS = 16, WIDGET = 17,
            SAID = 19, REST = 20, DIALS = 21, TUNE = 22, SHELVES = 23, NEWS = 24, LOOK = 26, CLUB = 27, PRIZES = 28, FRIENDS = 29, DRAWER = 30;
    static final int FULL = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
    /** Where the game that was started is. */
    private static final int NOWHERE = 0, HERE = 1, OTHER = 2;
    private static final int PICK = 10;

    static WeakReference<MainActivity> current = new WeakReference<>(null);

    private final ExecutorService pictures = Executors.newFixedThreadPool(2);
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    /** Previews of themes, the latest one asked for first. */
    private final ExecutorService previews = new java.util.concurrent.ThreadPoolExecutor(3, 3, 0, java.util.concurrent.TimeUnit.SECONDS,
            new java.util.concurrent.LinkedBlockingDeque<Runnable>() { @Override public boolean offer(Runnable r) { return offerFirst(r); } });
    private final Handler main = new Handler(Looper.getMainLooper());
    /** The library, which may be in {@link Beside}'s window. Null until that window exists. */
    private volatile BloodView view;
    /** What came for the library while it had no window. */
    private final List<Object[]> waiting = new ArrayList<>();
    private GestureDetector touch;
    private Widgets widgets;
    private Sounds sounds;
    private Dials dials;
    private Tunes tunes;
    Clubs clubs;
    Trophies trophies;
    Friends friends;
    private Apps drawer;
    private Lookup lookup;
    private long screenOff, away;
    /** Where the library was, for when its view has to be made again. */
    private volatile String place = "";
    /** Back has something to close in the library. */
    private volatile boolean busy;
    /** An Android screen is open that answers to the library. */
    private boolean asking;
    private int playing = NOWHERE;
    private boolean moving, showing;
    private final Runnable drift = this::drift;

    private final BroadcastReceiver watch = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) screenOff = SystemClock.elapsedRealtime();
            else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) wake();
            else status(STATUS);
        }
    };

    private void wake() {
        if (screenOff == 0) return;
        away += SystemClock.elapsedRealtime() - screenOff;
        screenOff = 0;
    }

    private boolean online;
    /** Says so at once when the connection comes or goes. */
    private final ConnectivityManager.NetworkCallback wires = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(android.net.Network n) { turn(true); }
        @Override public void onLost(android.net.Network n) { turn(false); }
        private void turn(boolean to) { if (online != to) { online = to; status(STATUS); } }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Android starts a second copy when an app that is already open becomes home. Two would overwrite each other's settings.
        MainActivity old = current.get();
        if (old != null) old.finishAndRemoveTask();
        current = new WeakReference<>(this);
        widgets = new Widgets(this);
        sounds = new Sounds(this);
        dials = new Dials(this);
        tunes = new Tunes(this);
        Press.open(getAssets());
        Shop.open(getCacheDir());
        Keys.open(this);
        previews.execute(() -> Ask.open(getCacheDir()));
        clubs = new Clubs(this);
        trophies = new Trophies(this);
        friends = new Friends(this);
        lookup = new Lookup(this);
        drawer = new Apps(this);
        touch = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public void onLongPress(MotionEvent e) {
                swipe = false;
                widgets.release();
                float scale = view.getResources().getDisplayMetrics().density;
                post(HOLD, put(put(new JSONObject(), "x", (int) (e.getX() / scale)), "y", (int) (e.getY() / scale)));
            }
        });
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(watch, filter);
        online = getSystemService(ConnectivityManager.class).getActiveNetwork() != null;
        getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(wires, main);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, this::back);
        }
        lower = belongsLower();
        fill();
        getSystemService(DisplayManager.class).registerDisplayListener(displays, null);
    }

    // The other screen

    private final DisplayManager.DisplayListener displays = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { screens(); }
        @Override public void onDisplayRemoved(int id) { screens(); }
        @Override public void onDisplayChanged(int id) { }
    };

    private void screens() { if (showing) { seat(); status(STATUS); } }

    /** The library is in {@link Beside}'s window, and what goes with it in this one. */
    private boolean lower;

    boolean lower() { return lower; }

    /** The library belongs on the smaller screen, the bottom one, unless the person swapped them. */
    private boolean belongsLower() {
        Display other = otherDisplay();
        return other != null && (inches(other) < inches(here())) != getPreferences(0).getBoolean("swapped", false);
    }

    /** Puts the library on the screen it belongs on, and sees that the other screen shows what goes with it. */
    private void seat() {
        boolean to = belongsLower();
        if (to != lower) {
            lower = to;
            fill();
            if (Beside.current.get() != null) Beside.current.get().fill();
        }
        beside();
    }

    private void fill() {
        if (!lower) setContentView(library(this));
        else {
            view = null;
            setContentView(new Glance(this).both);
        }
    }

    private long swapped;

    private void swap() {
        // Both screens start over, so they get the time for it.
        if (SystemClock.uptimeMillis() - swapped < 900) return;
        swapped = SystemClock.uptimeMillis();
        getPreferences(0).edit().putBoolean("swapped", !getPreferences(0).getBoolean("swapped", false)).apply();
        seat();
    }

    /** Makes the library's view for a window. It starts from where the last one was. */
    View library(Activity in) {
        BloodView made = new BloodView(in);
        made.setId(1);
        made.setKeepScreenOn(false);
        FrameLayout both = new FrameLayout(in);
        both.addView(made);
        both.addView(widgets.layer(in));
        both.setSystemUiVisibility(FULL);
        made.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { attached(made); }
            @Override public void onViewDetachedFromWindow(View v) { if (view == made) view = null; }
        });
        return both;
    }

    private void attached(BloodView made) {
        busy = false;
        grip = -1;
        view = made;
        status(START);
        clubs.tell();
        drawer.tell();
        List<Object[]> late;
        synchronized (waiting) { late = new ArrayList<>(waiting); waiting.clear(); }
        for (Object[] x : late) send((Integer) x[0], (byte[]) x[1]);
    }

    private Display here() { return Build.VERSION.SDK_INT >= 30 ? getDisplay() : getWindowManager().getDefaultDisplay(); }

    /** The first screen that apps may use besides this window's, or null. */
    Display otherDisplay() {
        Display here = here();
        if (Build.VERSION.SDK_INT < 30 || here == null) return null;
        DisplayManager all = getSystemService(DisplayManager.class);
        // Another launcher may have opened this app on the second screen.
        if (here.getDisplayId() != Display.DEFAULT_DISPLAY) return all.getDisplay(Display.DEFAULT_DISPLAY);
        for (Display d : all.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (d.getDisplayId() != here.getDisplayId() && (d.getFlags() & Display.FLAG_PRIVATE) == 0) return d;
        }
        return null;
    }

    private static double inches(Display d) {
        DisplayMetrics m = new DisplayMetrics();
        d.getRealMetrics(m);
        return Math.hypot(m.widthPixels / m.xdpi, m.heightPixels / m.ydpi);
    }

    /** Puts {@link Beside} on the other screen, if there is one and it isn't there. */
    private void beside() {
        Display other = otherDisplay();
        Beside there = Beside.current.get();
        if (there != null && !there.isFinishing()) {
            if (other != null && there.getDisplay() != null && there.getDisplay().getDisplayId() == other.getDisplayId()) {
                // When it is under an app that the person opened there, it stays there until they press Home.
                return;
            }
            there.finish();
        }
        if (other == null) return;
        main.removeCallbacks(alone);
        main.postDelayed(alone, 2000);
        open(other);
    }

    private void open(Display other) {
        try {
            startActivity(new Intent(this, Beside.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION),
                    ActivityOptions.makeBasic().setLaunchDisplayId(other.getDisplayId()).toBundle());
        } catch (SecurityException e) { alone(); }
    }

    private final Runnable alone = this::alone;

    /** The other screen turned out to be closed to apps, so the library comes here. */
    private void alone() {
        if (!lower || !showing || Beside.current.get() != null) return;
        lower = false;
        fill();
    }

    /** {@link Beside} is up. When it took so long that the library stopped waiting and came here, the library goes to its own screen after all. */
    void arrived() {
        main.removeCallbacks(alone);
        if (showing && playing == NOWHERE && belongsLower() != lower) seat();
    }

    /** The other screen is showing {@link Beside} again, so a game there has ended. */
    void uncovered() { if (playing == OTHER) returned(); }

    private void returned() {
        playing = NOWHERE;
        refuse(this, false);
        status(BACK_AGAIN);
    }

    /** Whether Android sends buttons to this screen. */
    private boolean front;

    @Override public void onTopResumedActivityChanged(boolean top) {
        super.onTopResumedActivityChanged(top);
        front = top;
        refuse(this, playing == OTHER && !front);
    }

    /**
     * Has a window refuse the focus, so that touching it doesn't take the buttons from a game on the other screen.
     * The screen that Android sends buttons to must always have a window that takes them, or it calls the app frozen.
     */
    static void refuse(Activity a, boolean on) {
        if (on) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        else a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
    }

    boolean playingHere() { return playing == HERE; }

    private void toFront() {
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION),
                here() == null ? null : ActivityOptions.makeBasic().setLaunchDisplayId(here().getDisplayId()).toBundle());
    }

    /** Whether the library has a use for this key. */
    boolean takes(KeyEvent e) {
        int key = e.getKeyCode();
        return playing == NOWHERE && button(key) >= 0;
    }

    /** Back to the library while a game may still be running. */
    private void library() {
        if (playing == OTHER) returned();
        toFront();
    }

    /** Somebody can see the library, in this window or in {@link Beside} while an app is over this one. */
    private boolean live() {
        Beside there = Beside.current.get();
        return showing || playing == NOWHERE && lower && there != null && there.shown;
    }

    /** Tells both screens whether anybody can see them, which is when things move by themselves. Says so again now and then, for a view that is new. */
    void drift() {
        main.removeCallbacks(drift);
        boolean on = moving && live();
        int code = on ? DRIFT : REST;
        send(code, null);
        Glance there = Glance.current.get();
        if (there != null) there.send(code, null);
        if (on) main.postDelayed(drift, 1000);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // The Home button, pressed during a game on the other screen.
        if (playing == OTHER) { returned(); return; }
        // Home sends one screen at a time to the home app, so ours can still be here while the other one is under it.
        Beside there = Beside.current.get();
        Display other = otherDisplay();
        if (playing == NOWHERE && there != null && !there.isFinishing() && !there.shown && other != null) open(other);
    }

    @Override protected void onStart() {
        super.onStart();
        sounds.heard(true);
        widgets.start();
        tunes.start();
        friends.seen(true);
    }

    @Override protected void onStop() {
        widgets.stop();
        tunes.stop();
        friends.seen(false);
        // Leaving for something other than a game, or for sleep, gives the other screen back.
        Beside there = Beside.current.get();
        if (there != null && playing == NOWHERE && !asking && getSystemService(PowerManager.class).isInteractive()) there.finish();
        sounds.heard(false);
        super.onStop();
    }

    @Override protected void onPause() {
        showing = false;
        drift();
        stick(-1);
        trigger(-1, false);
        held = -1;
        main.removeCallbacks(grab);
        super.onPause();
    }

    @Override public void onConfigurationChanged(Configuration to) {
        super.onConfigurationChanged(to);
        status(STATUS);
    }

    @Override protected void onDestroy() {
        unregisterReceiver(watch);
        getSystemService(ConnectivityManager.class).unregisterNetworkCallback(wires);
        getSystemService(DisplayManager.class).unregisterDisplayListener(displays);
        main.removeCallbacksAndMessages(null);
        sounds.close();
        dials.watch(false);
        Shop.stop();
        clubs.close();
        trophies.close();
        friends.close();
        lookup.close();
        drawer.close();
        previews.shutdownNow();
        if (current.get() == this && Beside.current.get() != null) Beside.current.get().finish();
        pictures.shutdownNow();
        network.shutdownNow();
        super.onDestroy();
    }

    @Override protected void onResume() {
        super.onResume();
        current = new WeakReference<>(this);
        asking = false;
        wake();
        // Back in front, so a game here has ended. So has one whose screen went away.
        if (playing == HERE || otherDisplay() == null) playing = NOWHERE;
        refuse(this, playing == OTHER && !front);
        if (Beside.current.get() != null) Beside.current.get().refuse();
        // Waking up beside a game on the other screen isn't coming back from it.
        status(playing == OTHER ? STATUS : BACK_AGAIN);
        showing = true;
        dials.send();
        tunes.listen();
        seat();
        drift();
    }

    /** There is nothing behind a home app to go back to, so Back mustn't close it. */
    private boolean isHome() {
        android.content.pm.ResolveInfo home = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return home != null && getPackageName().equals(home.activityInfo.packageName);
    }

    @Override public void onBackPressed() { back(); }

    /** Back, on either screen. */
    void back() {
        if (busy) press(16); else if (!isHome()) moveTaskToBack(true);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) getWindow().getDecorView().setSystemUiVisibility(FULL);
    }

    // Input

    private static int button(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP: return 0;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 1;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 2;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 3;
            case KeyEvent.KEYCODE_BUTTON_A: return 4;
            case KeyEvent.KEYCODE_BUTTON_B: return 5;
            // These mean the same however A and B lie.
            case KeyEvent.KEYCODE_ESCAPE: return 16;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: return 17;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_MENU: return 6;
            case KeyEvent.KEYCODE_BUTTON_Y: case KeyEvent.KEYCODE_Y: return 7;
            case KeyEvent.KEYCODE_BUTTON_X: case KeyEvent.KEYCODE_X: return 8;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_PAGE_UP: return 9;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_PAGE_DOWN: return 10;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_SEARCH: return 11;
            case KeyEvent.KEYCODE_BUTTON_L2: return 12;
            case KeyEvent.KEYCODE_BUTTON_R2: return 13;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return 14;
            default: return -1;
        }
    }

    /** The D-pad key that is down, or -1. */
    private int pad = -1;
    /** The last D-pad key and when it changed. The hat stays quiet about it until it lets go. */
    private int told = -1;
    private long toldAt;
    /** Where the stick or hat points, or -1, and when it got there. */
    private int stick = -1;
    private long stickAt;
    private final Runnable again = this::again;

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int key = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        int b = button(key);
        if (b < 0) return super.dispatchKeyEvent(e);
        if (b == 12 || b == 13) {
            // The same pull may come as an axis too. The key wins from then on.
            boolean twice = trigger == b;
            triggerKeys = true;
            // Letting go of one leaves the other going.
            if (down || twice) trigger(down ? b : -1, twice);
            return true;
        }
        if (b == 4 || b == 5) {
            if (down && e.getRepeatCount() == 0 && b == grip) {
                held = b;
                main.postDelayed(grab, 420);
                return true;
            }
            if (held == b) {
                if (!down) {
                    held = -1;
                    main.removeCallbacks(grab);
                    if (!e.isCanceled()) press(b);
                }
                return true;
            }
        }
        if (b < 4) {
            // A pad may report one press both as a key and as a hat. The key wins.
            boolean twice = down && e.getRepeatCount() == 0 && stick == b && SystemClock.uptimeMillis() - stickAt < 60;
            pad = down ? b : -1;
            told = b;
            toldAt = SystemClock.uptimeMillis();
            if (down) stick(-1);
            if (twice) return true;
        }
        if (down && (e.getRepeatCount() == 0 || b < 4)) press(b);
        return true;
    }

    /** The button that does something else when it is held, or -1. Then it counts when it is let go of. */
    private volatile int grip = -1;
    /** That button, while it is down and hasn't been held for long enough yet. */
    private int held = -1;
    private final Runnable grab = () -> { held = -1; if (live()) press(15); };

    /** The trigger that is pulled, or -1. */
    private int trigger = -1;
    /** The triggers of this pad come as keys, so their axes say nothing new. */
    private boolean triggerKeys;
    private final Runnable pull = this::pull;

    /** Pulls a trigger, which goes on for as long as it is held. -1 lets go. `quiet` when it did its first page already. */
    private void trigger(int way, boolean quiet) {
        if (way == trigger) return;
        main.removeCallbacks(pull);
        trigger = way;
        if (way < 0) return;
        if (!quiet) press(way);
        main.postDelayed(pull, 420);
    }

    private void pull() {
        if (trigger < 0 || !live()) return;
        press(trigger);
        main.postDelayed(pull, 170);
    }

    private void press(int b) { send(BUTTON, new byte[] { (byte) b }); }

    /** Presses `way` now and, while it is held, again and again. -1 lets go. */
    private void stick(int way) {
        main.removeCallbacks(again);
        stick = way;
        if (way < 0) return;
        stickAt = SystemClock.uptimeMillis();
        press(way);
        main.postDelayed(again, 380);
    }

    private void again() {
        if (stick < 0 || !live()) return;
        press(stick);
        main.postDelayed(again, 80);
    }

    /** Turns the hat and left stick into presses. */
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK || e.getAction() != MotionEvent.ACTION_MOVE) {
            return super.dispatchGenericMotionEvent(e);
        }
        if (!triggerKeys) {
            float left = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE));
            float right = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
            float most = trigger < 0 ? 0.5f : 0.3f;
            trigger(left > most && left >= right ? 12 : right > most ? 13 : -1, false);
        }
        float x = e.getAxisValue(MotionEvent.AXIS_HAT_X) + e.getAxisValue(MotionEvent.AXIS_X);
        float y = e.getAxisValue(MotionEvent.AXIS_HAT_Y) + e.getAxisValue(MotionEvent.AXIS_Y);
        float far = Math.max(Math.abs(x), Math.abs(y));
        int now = Math.abs(x) > Math.abs(y) ? (x < 0 ? 2 : 3) : (y < 0 ? 0 : 1);
        // Lets go later than it takes hold, so a stick resting near the edge doesn't chatter.
        if (far < (stick < 0 ? 0.55f : 0.4f)) now = -1;
        if (now != told && pad < 0 && SystemClock.uptimeMillis() - toldAt > 60) told = -1;
        if (now != stick && (now < 0 || (pad < 0 && now != told))) stick(now);
        return true;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (!lower) touched(e);
        return super.dispatchTouchEvent(e);
    }

    /** A touch on the library, in whichever window it is. */
    void touched(MotionEvent e) {
        if (view == null) return;
        touch.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: swipe = true; fromX = e.getX(); fromY = e.getY(); break;
            case MotionEvent.ACTION_POINTER_DOWN: case MotionEvent.ACTION_CANCEL: swipe = false; break;
            case MotionEvent.ACTION_UP: if (swipe) swiped(e.getX() - fromX, e.getY() - fromY); break;
        }
    }

    /** This touch may become a swipe. A second finger or a long press makes it something else. */
    private boolean swipe;
    private float fromX, fromY;

    /** How far counts, not how fast, so a slow drag turns the page too. */
    private void swiped(float x, float y) {
        float far = 40 * view.getResources().getDisplayMetrics().density;
        if (Math.abs(x) > far && Math.abs(x) > Math.abs(y) * 1.5f) post(SWIPE, put(new JSONObject(), "by", x < 0 ? "1" : "-1"));
        else if (Math.abs(y) > far && Math.abs(y) > Math.abs(x) * 1.5f) post(SWIPE, put(put(new JSONObject(), "by", y < 0 ? "1" : "-1"), "way", "up"));
    }

    // To Blood

    private void send(int code, byte[] data) {
        BloodView to = view;
        if (to != null && to.postEvent(code, data)) return;
        // The library asks for these itself when it starts.
        if (code == DRIFT || code == REST || code == STATUS || code == START || code == BACK_AGAIN || code == BUTTON) return;
        synchronized (waiting) { waiting.add(new Object[] { code, data }); }
    }

    private static JSONObject put(JSONObject o, String key, Object value) {
        try { return o.put(key, value); } catch (JSONException e) { throw new IllegalArgumentException(e); }
    }

    private void post(int code, Object json) { send(code, json.toString().getBytes(StandardCharsets.UTF_8)); }

    private void tell(int code, String text) { post(code, put(new JSONObject(), "text", text)); }

    private boolean granted() {
        return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager()
                : checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    /** Memory cards and USB drives: a line for each, with its path, a tab and its name. */
    private String drives() {
        StringBuilder s = new StringBuilder();
        for (StorageVolume v : getSystemService(StorageManager.class).getStorageVolumes()) {
            if (v.isPrimary() || v.getUuid() == null || !v.getState().startsWith(Environment.MEDIA_MOUNTED)) continue;
            File at = Build.VERSION.SDK_INT >= 30 ? v.getDirectory() : new File("/storage/" + v.getUuid());
            if (at != null) s.append(at.getPath()).append('\t').append(v.getDescription(this)).append('\n');
        }
        return s.toString();
    }

    private void status(int code) {
        long now = System.currentTimeMillis();
        BatteryManager battery = getSystemService(BatteryManager.class);
        JSONObject o = new JSONObject();
        put(o, "now", now / 1000);
        put(o, "tz", TimeZone.getDefault().getOffset(now) / 1000);
        put(o, "battery", battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY));
        put(o, "charging", battery.isCharging());
        Display other = otherDisplay();
        put(o, "other", other == null ? "" : (inches(other) > inches(here())) != lower ? "large" : "small");
        put(o, "granted", granted());
        put(o, "half", !android.text.format.DateFormat.is24HourFormat(this));
        char[] order = android.text.format.DateFormat.getDateFormatOrder(this);
        put(o, "month_first", order[0] == 'M');
        put(o, "online", online);
        put(o, "drives", drives());
        put(o, "night", (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
        if (code != STATUS) put(o, "away", away / 1000);
        if (code == START) {
            put(o, "playing", playing != NOWHERE);
            put(o, "covers", playing == (lower ? OTHER : HERE));
            put(o, "place", place);
            unpack();
            put(o, "home", getFilesDir().getPath());
        }
        post(code, o);
    }

    /** Copies the catalogue out of the app the first time each version runs. */
    private void unpack() {
        File to = new File(getFilesDir(), "catalogue.json");
        long version;
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime; }
        catch (PackageManager.NameNotFoundException e) { version = 0; }
        if (to.exists() && getPreferences(0).getLong("unpacked", -1) == version) return;
        try (InputStream in = getAssets().open("catalogue.json")) {
            save(in, to);
            getPreferences(0).edit().putLong("unpacked", version).apply();
        } catch (java.io.IOException e) { tell(TOLD, "Couldn't unpack the platforms"); }
    }

    static void save(InputStream in, File to) throws java.io.IOException {
        File part = new File(to.getPath() + ".part");
        try (OutputStream out = new FileOutputStream(part)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) > 0;) out.write(buffer, 0, n);
        }
        if (!part.renameTo(to)) throw new java.io.IOException("rename");
    }

    // From Blood, on its render thread

    static void call(byte[] data) {
        MainActivity a = current.get();
        if (a == null) return;
        try {
            JSONObject c = new JSONObject(new String(data, StandardCharsets.UTF_8));
            switch (c.getString("do")) {
                case "picture": (c.optString("path").matches("(?s)(shop|u):.*") ? a.previews : a.pictures).execute(() -> a.picture(c.optString("path"), c.optInt("size", 256), c.optBoolean("second"))); break;
                case "side": {
                    Glance.latest = data;
                    Glance there = Glance.current.get();
                    if (there != null) there.refresh();
                    break;
                }
                case "say": {
                    if (c.optString("what").equals("library")) a.runOnUiThread(a::library); else a.post(SAID, c);
                    break;
                }
                case "film": a.runOnUiThread(() -> {
                    Glance there = Glance.current.get();
                    if (there == null) return;
                    there.film.show(c);
                    a.loud = c.optBoolean("on") && c.optBoolean("sound");
                    a.sounds.yield_(a.loud || a.hushed);
                }); break;
                case "dials": a.runOnUiThread(() -> a.dials.watch(c.optString("on").equals("true"))); break;
                case "dial": a.runOnUiThread(() -> a.dials.turn(c.optString("what"), c.optInt("to"))); break;
                case "shelves": a.network.execute(() -> Shop.shelves(a)); break;
                case "get": a.network.execute(() -> Shop.get(a, c.optString("id"), c.optString("sure").equals("true"))); break;
                case "stop": Shop.stop(); break;
                case "sweep": a.network.execute(Shop::sweep); break;
                case "share": a.pictures.execute(() -> a.share(c)); break;
                case "copy": a.pictures.execute(() -> a.copy(c)); break;
                case "scanned": android.media.MediaScannerConnection.scanFile(a, new String[] { c.optString("path") }, null, null); break;
                case "sound": a.sounds.play(c.optString("name")); break;
                case "tune": a.pictures.execute(() -> a.sounds.wear(c.optString("sounds"), c.optString("music"), c.optInt("loud", 10), c.optInt("tunes", 4), c.optBoolean("buzz"))); break;
                case "place": a.place = c.optString("at"); a.busy = c.optBoolean("busy"); a.grip = c.optInt("grip", -1); break;
                case "swap": a.runOnUiThread(a::swap); break;
                case "apps": a.pictures.execute(() -> a.apps(c.optJSONArray("list"))); break;
                case "lookup": a.lookup.add(c.optJSONArray("list"), c.optBoolean("first")); break;
                case "lookup stop": a.lookup.stop(); break;
                case "lookup choices": a.lookup.choices(c.optString("kind"), c.optJSONObject("job")); break;
                case "lookup take": a.lookup.take(c.optString("kind"), c.optString("url"), c.optJSONObject("job")); break;
                case "browse": a.browse(c.optString("url")); break;
                case "club": a.clubs.act(c); break;
                case "prizes": a.trophies.want(c.optJSONObject("job")); break;
                case "prizes forget": a.trophies.forget(c.optString("key")); break;
                case "prizes cousins": a.trophies.cousins(c.optJSONObject("job"), c.optString("title")); break;
                case "prizes page": a.trophies.page(c.optJSONObject("job")); break;
                case "friends": a.friends.look(c.optString("on").equals("true")); break;
                case "app": a.drawer.act(c); break;
                case "update": a.network.execute(() -> Net.update(a)); break;
                case "launch": a.runOnUiThread(() -> a.launch(c)); break;
                case "ask": a.runOnUiThread(() -> a.ask(c)); break;
                case "pin": a.runOnUiThread(a::pick); break;
                case "unpin": a.pictures.execute(() -> a.unpin(c.optString("path"))); break;
                case "providers": a.pictures.execute(a::offer); break;
                case "widget": a.runOnUiThread(() -> { a.asking = true; a.added(a.widgets.add(c.optString("of"))); }); break;
                case "unwidget": a.runOnUiThread(() -> a.widgets.remove(c.optInt("id"))); break;
                case "widgets": a.runOnUiThread(() -> a.widgets.place(c.optJSONArray("list"))); break;
                case "open": a.runOnUiThread(() -> a.open(c.optInt("id"))); break;
                case "motion": a.runOnUiThread(() -> { a.moving = c.optBoolean("on"); a.drift(); }); break;
                case "grant": a.runOnUiThread(a::grant); break;
                default: break;
            }
        } catch (JSONException e) { throw new IllegalArgumentException(e); }
        catch (java.util.concurrent.RejectedExecutionException e) { /* The Activity is closing. */ }
    }

    private boolean loud, hushed;

    /** Another app started or stopped playing music, so the theme's own steps back. */
    void hush(boolean yes) { hushed = yes; sounds.yield_(loud || hushed); }

    Tunes tunes() { return tunes; }
    void listen() { tunes.listen(); }
    void aside(Runnable r) { try { pictures.execute(r); } catch (java.util.concurrent.RejectedExecutionException e) { /* The Activity is closing. */ } }
    void dials(JSONObject o) { post(DIALS, o); }
    void tune(JSONObject o) { post(TUNE, o); }
    void shelves(JSONObject o) { post(SHELVES, o); }
    void looked(JSONObject o) { post(LOOK, o); }
    void cards(JSONObject o) { post(CLUB, o); }
    void trophies(JSONObject o) { post(PRIZES, o); }
    void friends(JSONObject o) { post(FRIENDS, o); }
    void drawer(JSONObject o) { post(DRAWER, o); }

    void news(String id, String state, int part, String what, long size) {
        post(NEWS, put(put(put(put(put(put(new JSONObject(), "id", id), "state", state), "part", part), "what", what), "why", what), "size", size));
    }

    /** Opens a page in whatever browser there is. */
    void browse(String url) {
        if (!url.startsWith("https://")) return;
        runOnUiThread(() -> {
            try { away(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
            catch (android.content.ActivityNotFoundException e) { tell(TOLD, "This device has no browser"); }
        });
    }

    /** Android shows its keyboard on the main screen, so the buttons have to go there too. */
    void front() { if (lower) toFront(); }

    /** Opens an Android screen that comes back here. */
    void away(Intent i) {
        asking = true;
        startActivityForResult(i, 0);
    }

    /** Opens another app. The library stays where it is when that is the other screen. */
    void visit(Intent i, boolean other) {
        Display to = other != lower ? otherDisplay() : null;
        startActivity(i, to == null ? here() == null ? null : ActivityOptions.makeBasic().setLaunchDisplayId(here().getDisplayId()).toBundle()
                : ActivityOptions.makeBasic().setLaunchDisplayId(to.getDisplayId()).toBundle());
        if (to == null) asking = true;
    }

    @Override public void onRequestPermissionsResult(int request, String[] what, int[] answers) {
        super.onRequestPermissionsResult(request, what, answers);
        if (request == Dials.BLUETOOTH) dials.blueAnswered(answers.length > 0 && answers[0] == PackageManager.PERMISSION_GRANTED);
    }

    private void share(JSONObject c) {
        try {
            Intent i = Share.of(this, c);
            runOnUiThread(() -> away(i));
        } catch (java.io.IOException | OutOfMemoryError e) { tell(TOLD, "Couldn't wrap that picture up"); }
    }

    /** Gives a game its recording. Copies in pieces, since recordings are large. */
    private void copy(JSONObject c) {
        File from = new File(c.optString("from")), to = new File(c.optString("to")), dir = to.getParentFile();
        try (InputStream in = new java.io.FileInputStream(from)) {
            if (dir == null || !dir.isDirectory() && !dir.mkdirs()) throw new java.io.IOException("folder");
            save(in, to);
            tell(TOLD, c.optString("of") + " has a video now");
        } catch (java.io.IOException e) { tell(TOLD, "Couldn't copy the recording"); }
    }

    void told(String text) { tell(TOLD, text); }
    void newPlatforms() { send(PLATFORMS, null); tell(TOLD, "Platforms updated"); }

    private void picture(String path, int size, boolean second) {
        byte[] data = Pictures.load(path, size);
        if (data == null) return;
        if (!second) { send(PICTURE, data); return; }
        Glance there = Glance.current.get();
        if (there != null) there.send(PICTURE, data);
    }

    /** Which of these apps are there, the newest first, and whether each was ever opened. */
    private void apps(JSONArray list) {
        List<android.content.pm.PackageInfo> there = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            try { there.add(getPackageManager().getPackageInfo(list.optString(i), 0)); }
            catch (PackageManager.NameNotFoundException e) { /* Not installed. */ }
        }
        there.sort((a, b) -> Long.compare(b.firstInstallTime, a.firstInstallTime));
        JSONArray found = new JSONArray();
        for (android.content.pm.PackageInfo p : there) {
            found.put(put(put(new JSONObject(), "app", p.packageName), "asleep", (p.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_STOPPED) != 0));
        }
        post(APPS, found);
    }

    // Things people put on the home screen

    private void pick() {
        asking = true;
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK);
        } catch (android.content.ActivityNotFoundException e) { tell(TOLD, "This device has no file picker"); }
    }

    private File pins() { return new File(getFilesDir(), "pins"); }

    /** Keeps a copy, since the original may move or its permission may lapse. */
    private void pin(Uri from) {
        File to = new File(pins(), System.currentTimeMillis() + ".img");
        try (InputStream in = getContentResolver().openInputStream(from)) {
            if (in == null || !pins().isDirectory() && !pins().mkdirs()) throw new java.io.IOException("open");
            save(in, to);
        } catch (java.io.IOException | SecurityException e) { tell(TOLD, "Couldn't read that picture"); return; }
        if (Pictures.load(to.getPath(), 16) == null) {
            to.delete();
            tell(TOLD, "That file isn't a picture");
        } else post(PICKED, put(new JSONObject(), "path", to.getPath()));
    }

    /** Deletes a copy made by {@link #pin}, and nothing else. */
    private void unpin(String path) {
        File f = new File(path);
        if (pins().equals(f.getParentFile()) && f.getName().matches("[0-9]+\\.img")) f.delete();
    }

    private void offer() {
        try { post(WIDGETS, widgets.offered()); } catch (JSONException e) { throw new IllegalArgumentException(e); }
    }

    private void added(int id) {
        if (id != 0) post(WIDGET, put(new JSONObject(), "id", id));
    }

    private void open(int id) {
        android.appwidget.AppWidgetProviderInfo info = widgets.info(id);
        Intent i = info == null ? null : getPackageManager().getLaunchIntentForPackage(info.provider.getPackageName());
        if (i == null) tell(TOLD, "This widget's app has no screen to open"); else startActivity(i);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK) {
            if (result == RESULT_OK && data != null && data.getData() != null) { Uri from = data.getData(); pictures.execute(() -> pin(from)); }
        } else if (request == Widgets.BIND || request == Widgets.SET_UP) added(widgets.answered(request, result == RESULT_OK));
    }

    private void grant() {
        asking = true;
        if (Build.VERSION.SDK_INT >= 30) {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
        } else requestPermissions(new String[] { Manifest.permission.READ_EXTERNAL_STORAGE }, 1);
    }

    private void ask(JSONObject c) {
        front();
        Slip.ask(this, c, c.optString("value"), "Done", false, false, value -> post(TYPED, put(put(new JSONObject(), "tag", c.optString("tag")), "value", value)));
    }

    // Playing

    private Intent intent(JSONObject c) {
        Intent i = new Intent(c.has("action") ? c.optString("action") : Intent.ACTION_MAIN);
        ComponentName component = ComponentName.unflattenFromString(c.optString("component"));
        i.setComponent(component);
        Uri file = Files.uri(new File(c.optString("path")));
        String target = component == null ? "" : component.getPackageName();
        String data = c.optString("data").replace("{file.uri}", file.toString());
        String type = c.optString("type");
        if (!data.isEmpty() && !type.isEmpty()) i.setDataAndType(Uri.parse(data), type);
        else if (!data.isEmpty()) i.setData(Uri.parse(data));
        else if (!type.isEmpty()) i.setType(type);
        JSONArray cats = c.optJSONArray("categories"), flags = c.optJSONArray("flags"), extras = c.optJSONArray("extras");
        for (int k = 0; k < cats.length(); k++) i.addCategory(cats.optString(k));
        for (int k = 0; k < flags.length(); k++) {
            if (flags.optString(k).equals("--activity-clear-task")) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
            if (flags.optString(k).equals("--activity-clear-top")) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        }
        for (int k = 0; k < extras.length(); k++) {
            JSONArray x = extras.optJSONArray(k);
            String key = x.optString(1), value = x.optString(2).replace("{file.uri}", file.toString());
            switch (x.optString(0)) {
                case "bool": i.putExtra(key, value.equals("true")); break;
                case "int": i.putExtra(key, Integer.parseInt(value.trim())); break;
                case "long": i.putExtra(key, Long.parseLong(value.trim())); break;
                case "uri": i.putExtra(key, Uri.parse(value)); break;
                case "list": i.putExtra(key, value.split(",")); break;
                case "ints": {
                    String[] parts = value.split(",");
                    int[] out = new int[parts.length];
                    for (int n = 0; n < parts.length; n++) out[n] = Integer.parseInt(parts[n].trim());
                    i.putExtra(key, out);
                    break;
                }
                default: i.putExtra(key, value);
            }
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        // An extra's address isn't covered by the intent's own grant.
        if (!target.isEmpty()) grantUriPermission(target, file, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        return i;
    }

    private void launch(JSONObject c) {
        away = 0;
        screenOff = 0;
        try {
            // The other screen from the library's may be this window's own.
            Display to = c.optBoolean("other") != lower ? otherDisplay() : null;
            boolean away = to != null;
            if (to == null) to = here();
            playing = away ? OTHER : HERE;
            startActivity(intent(c), to == null ? null : ActivityOptions.makeBasic().setLaunchDisplayId(to.getDisplayId()).toBundle());
            // Touching the free screen mustn't take the buttons from the game on the other.
            Beside there = Beside.current.get();
            if (away) refuse(this, !front); else if (there != null) there.refuse();
            return;
        } catch (android.content.ActivityNotFoundException e) {
            tell(FAILED, "The player couldn't be started");
        } catch (SecurityException e) {
            tell(FAILED, "The player doesn't let other apps start it");
        } catch (NumberFormatException e) {
            tell(FAILED, "This file has no ID the player can use");
        }
        playing = NOWHERE;
    }
}
