package dev.bloodycocoon;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.view.GestureDetector;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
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
            SWIPE = 8, HOLD = 9, COVER = 10, TOLD = 11, START = 12, PLATFORMS = 13, DRIFT = 14, PICKED = 15, WIDGETS = 16, WIDGET = 17;
    private static final int PICK = 10;

    private static WeakReference<MainActivity> current = new WeakReference<>(null);

    private final ExecutorService pictures = Executors.newFixedThreadPool(2);
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private BloodView view;
    private GestureDetector touch;
    private Widgets widgets;
    private boolean started;
    private long screenOff, away;
    private Object stay;
    private int stick;
    private boolean moving, showing;
    private long restAt;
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

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Android starts a second copy when an app that is already open becomes home. Two would overwrite each other's settings.
        MainActivity old = current.get();
        if (old != null) old.finishAndRemoveTask();
        current = new WeakReference<>(this);
        view = new BloodView(this);
        view.setId(1);
        view.setKeepScreenOn(false);
        widgets = new Widgets(this);
        FrameLayout both = new FrameLayout(this);
        both.addView(view);
        both.addView(widgets.layer);
        setContentView(both);
        view.requestFocus();
        touch = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(MotionEvent from, MotionEvent to, float vx, float vy) {
                if (from != null && Math.abs(to.getX() - from.getX()) > 80 && Math.abs(vx) > Math.abs(vy) * 1.5f) {
                    post(SWIPE, put(new JSONObject(), "by", vx < 0 ? "1" : "-1"));
                } else if (from != null && Math.abs(to.getY() - from.getY()) > 80 && Math.abs(vy) > Math.abs(vx) * 1.5f) {
                    post(SWIPE, put(put(new JSONObject(), "by", vy < 0 ? "1" : "-1"), "way", "up"));
                }
                return false;
            }
            @Override public void onLongPress(MotionEvent e) {
                widgets.release();
                float scale = getResources().getDisplayMetrics().density;
                post(HOLD, put(put(new JSONObject(), "x", (int) (e.getX() / scale)), "y", (int) (e.getY() / scale)));
            }
        });
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(watch, filter);
    }

    /** Moves the background ten times a second, until nobody has touched the device for a while. */
    private void drift() {
        view.removeCallbacks(drift);
        if (!moving || !showing || SystemClock.elapsedRealtime() > restAt) return;
        send(DRIFT, null);
        view.postDelayed(drift, 100);
    }

    private void active() {
        restAt = SystemClock.elapsedRealtime() + 12000;
        view.removeCallbacks(drift);
        view.postDelayed(drift, 100);
    }

    @Override protected void onStart() {
        super.onStart();
        widgets.start();
    }

    @Override protected void onStop() {
        widgets.stop();
        super.onStop();
    }

    @Override protected void onPause() {
        showing = false;
        super.onPause();
    }

    @Override public void onConfigurationChanged(Configuration to) {
        super.onConfigurationChanged(to);
        status(STATUS);
    }

    @Override protected void onDestroy() {
        unregisterReceiver(watch);
        pictures.shutdownNow();
        network.shutdownNow();
        super.onDestroy();
    }

    @Override protected void onResume() {
        super.onResume();
        current = new WeakReference<>(this);
        holdBack();
        wake();
        status(started ? BACK_AGAIN : START);
        started = true;
        showing = true;
        active();
    }

    /** There is nothing behind a home app to go back to, so Back mustn't close it. */
    private boolean isHome() {
        android.content.pm.ResolveInfo home = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return home != null && getPackageName().equals(home.activityInfo.packageName);
    }

    @Override public void onBackPressed() { if (!isHome()) super.onBackPressed(); }

    /** From Android 13 Back goes to a callback instead. BloodView's own is added later, so it still goes first. */
    private void holdBack() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean home = isHome();
        if (home == (stay != null)) return;
        android.window.OnBackInvokedDispatcher to = getOnBackInvokedDispatcher();
        if (home) {
            android.window.OnBackInvokedCallback nothing = () -> { };
            stay = nothing;
            to.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, nothing);
        } else {
            to.unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) stay);
            stay = null;
        }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    // Input

    private static int button(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP: return 0;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 1;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 2;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 3;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_ENTER: return 4;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_ESCAPE: return 5;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_MENU: return 6;
            case KeyEvent.KEYCODE_BUTTON_Y: case KeyEvent.KEYCODE_Y: return 7;
            case KeyEvent.KEYCODE_BUTTON_X: case KeyEvent.KEYCODE_X: return 8;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_PAGE_UP: return 9;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_PAGE_DOWN: return 10;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_SEARCH: return 11;
            default: return -1;
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int b = button(e.getKeyCode());
        if (b < 0) return super.dispatchKeyEvent(e);
        active();
        if (e.getAction() == KeyEvent.ACTION_DOWN && (e.getRepeatCount() == 0 || b < 4)) press(b);
        return true;
    }

    private void press(int b) { send(BUTTON, new byte[] { (byte) b }); }

    /** Turns the hat and left stick into single presses. */
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK || e.getAction() != MotionEvent.ACTION_MOVE) {
            return super.dispatchGenericMotionEvent(e);
        }
        float x = e.getAxisValue(MotionEvent.AXIS_HAT_X) + e.getAxisValue(MotionEvent.AXIS_X);
        float y = e.getAxisValue(MotionEvent.AXIS_HAT_Y) + e.getAxisValue(MotionEvent.AXIS_Y);
        int now = Math.max(Math.abs(x), Math.abs(y)) < 0.5f ? 0
                : Math.abs(x) > Math.abs(y) ? (x < 0 ? 3 : 4) : (y < 0 ? 1 : 2);
        if (now != stick && now != 0) press(now - 1);
        stick = now;
        return true;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        active();
        touch.onTouchEvent(e);
        return super.dispatchTouchEvent(e);
    }

    // To Blood

    /** The view takes events once its thread runs, a moment after the Activity resumes. */
    private void send(int code, byte[] data) {
        if (!view.postEvent(code, data) && !isDestroyed()) view.postDelayed(() -> send(code, data), 4);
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

    private void status(int code) {
        long now = System.currentTimeMillis();
        BatteryManager battery = getSystemService(BatteryManager.class);
        JSONObject o = new JSONObject();
        put(o, "now", now / 1000);
        put(o, "tz", TimeZone.getDefault().getOffset(now) / 1000);
        put(o, "battery", battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY));
        put(o, "charging", battery.isCharging());
        put(o, "granted", granted());
        put(o, "online", getSystemService(ConnectivityManager.class).getActiveNetwork() != null);
        put(o, "night", (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
        if (code == BACK_AGAIN) put(o, "away", away / 1000);
        if (code == START) {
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
                case "picture": a.pictures.execute(() -> a.picture(c.optString("path"), c.optInt("size", 256))); break;
                case "apps": a.pictures.execute(() -> a.apps(c.optJSONArray("list"))); break;
                case "covers": a.network.execute(() -> Net.covers(a, c.optJSONArray("list"))); break;
                case "update": a.network.execute(() -> Net.update(a)); break;
                case "launch": a.runOnUiThread(() -> a.launch(c)); break;
                case "ask": a.runOnUiThread(() -> a.ask(c)); break;
                case "pin": a.runOnUiThread(a::pick); break;
                case "unpin": a.pictures.execute(() -> a.unpin(c.optString("path"))); break;
                case "providers": a.pictures.execute(a::offer); break;
                case "widget": a.runOnUiThread(() -> a.added(a.widgets.add(c.optString("of")))); break;
                case "unwidget": a.runOnUiThread(() -> a.widgets.remove(c.optInt("id"))); break;
                case "widgets": a.runOnUiThread(() -> a.widgets.place(c.optJSONArray("list"))); break;
                case "open": a.runOnUiThread(() -> a.open(c.optInt("id"))); break;
                case "motion": a.runOnUiThread(() -> { a.moving = c.optBoolean("on"); a.active(); }); break;
                case "grant": a.runOnUiThread(a::grant); break;
                default: break;
            }
        } catch (JSONException e) { throw new IllegalArgumentException(e); }
        catch (java.util.concurrent.RejectedExecutionException e) { /* The Activity is closing. */ }
    }

    void cover(String key, String path) { post(COVER, put(put(new JSONObject(), "key", key), "path", path)); }
    void told(String text) { tell(TOLD, text); }
    void newPlatforms() { send(PLATFORMS, null); tell(TOLD, "Platforms updated"); }

    private void picture(String path, int size) {
        byte[] data = Pictures.load(path, size);
        if (data != null) send(PICTURE, data);
    }

    private void apps(JSONArray list) {
        JSONArray found = new JSONArray();
        for (int i = 0; i < list.length(); i++) {
            try {
                getPackageManager().getPackageInfo(list.optString(i), 0);
                found.put(list.optString(i));
            } catch (PackageManager.NameNotFoundException e) { /* Not installed. */ }
        }
        post(APPS, found);
    }

    // Things people put on the home screen

    private void pick() {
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

    private void added(int id) { if (id != 0) post(WIDGET, put(new JSONObject(), "id", id)); }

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
        if (Build.VERSION.SDK_INT >= 30) {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
        } else requestPermissions(new String[] { Manifest.permission.READ_EXTERNAL_STORAGE }, 1);
    }

    private void ask(JSONObject c) {
        EditText field = new EditText(this);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setSingleLine();
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        field.setText(c.optString("value"));
        field.selectAll();
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(c.optString("title")).setView(field)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("OK", (d, w) -> post(TYPED, put(put(new JSONObject(), "tag", c.optString("tag")), "value", field.getText().toString())))
                .create();
        field.setOnEditorActionListener((v, id, e) -> { dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); return true; });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        field.requestFocus();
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
            startActivity(intent(c));
        } catch (android.content.ActivityNotFoundException e) {
            tell(FAILED, "The player couldn't be started");
        } catch (SecurityException e) {
            tell(FAILED, "The player doesn't let other apps start it");
        } catch (NumberFormatException e) {
            tell(FAILED, "This file has no ID the player can use");
        }
    }
}
