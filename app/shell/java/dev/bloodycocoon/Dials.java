package dev.bloodycocoon;

import android.Manifest;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The switches and sliders of the quick settings. Android lets no app switch Wi-Fi, and asks the person itself about
 * Bluetooth, so those two open Android's own small window.
 */
final class Dials {
    static final int BLUETOOTH = 21;

    private final MainActivity activity;
    private final AudioManager audio;
    private final NotificationManager notes;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean on;

    private final BroadcastReceiver watch = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { send(); }
    };

    Dials(MainActivity activity) {
        this.activity = activity;
        audio = activity.getSystemService(AudioManager.class);
        notes = activity.getSystemService(NotificationManager.class);
    }

    void watch(boolean yes) {
        if (yes != on) {
            on = yes;
            if (yes) {
                IntentFilter f = new IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION);
                f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
                f.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
                f.addAction("android.media.VOLUME_CHANGED_ACTION");
                activity.registerReceiver(watch, f);
            } else activity.unregisterReceiver(watch);
        }
        send();
    }

    private BluetoothAdapter blue() {
        BluetoothManager m = activity.getSystemService(BluetoothManager.class);
        return m == null ? null : m.getAdapter();
    }

    private boolean hushed() {
        int now = notes.getCurrentInterruptionFilter();
        return now != NotificationManager.INTERRUPTION_FILTER_ALL && now != NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
    }

    void send() {
        if (!on) return;
        WifiManager wifi = activity.getApplicationContext().getSystemService(WifiManager.class);
        BluetoothAdapter blue = blue();
        int light = Settings.System.getInt(activity.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        try {
            activity.dials(new JSONObject().put("wifi", wifi != null && wifi.isWifiEnabled()).put("blue", blue != null && blue.isEnabled()).put("hush", hushed())
                    .put("volume", audio.getStreamVolume(AudioManager.STREAM_MUSIC)).put("loud", audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
                    // Eyes notice small steps in the dark more, so the slider follows the root.
                    .put("light", Math.round(Math.sqrt(Math.max(light, 0) / 255.0) * 100))
                    .put("may_hush", notes.isNotificationPolicyAccessGranted()).put("may_light", Settings.System.canWrite(activity)));
        } catch (JSONException e) { throw new IllegalArgumentException(e); }
    }

    void turn(String what, int to) {
        switch (what) {
            case "wifi": go(new Intent(Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_WIFI : Settings.ACTION_WIFI_SETTINGS), Settings.ACTION_WIFI_SETTINGS); break;
            case "blue": blueTo(); break;
            case "hush": hush(); break;
            case "volume": audio.setStreamVolume(AudioManager.STREAM_MUSIC, to, 0); break;
            case "light": light(to); break;
            case "more": go(new Intent(Settings.ACTION_SETTINGS), null); break;
            case "names": names(); break;
            default: activity.tunes().press(what);
        }
    }

    private boolean go(Intent i, String otherwise) {
        try { activity.away(i); return true; }
        catch (android.content.ActivityNotFoundException | SecurityException e) {
            if (otherwise != null) return go(new Intent(otherwise), null);
            activity.told("This device keeps that somewhere else");
            return false;
        }
    }

    void blueTo() {
        BluetoothAdapter blue = blue();
        if (blue == null) { activity.told("This device has no Bluetooth"); return; }
        if (Build.VERSION.SDK_INT >= 31 && activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[] { Manifest.permission.BLUETOOTH_CONNECT }, BLUETOOTH);
            return;
        }
        go(new Intent(blue.isEnabled() ? "android.bluetooth.adapter.action.REQUEST_DISABLE" : BluetoothAdapter.ACTION_REQUEST_ENABLE), Settings.ACTION_BLUETOOTH_SETTINGS);
    }

    /** The person said no, so Android's own page has to do. */
    void blueAnswered(boolean yes) { if (yes) blueTo(); else go(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS), null); }

    private void hush() {
        if (!notes.isNotificationPolicyAccessGranted()) {
            activity.told("Switch BloodyCocoon on in there first");
            go(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), Settings.ACTION_SETTINGS);
            return;
        }
        boolean was = hushed();
        notes.setInterruptionFilter(was ? NotificationManager.INTERRUPTION_FILTER_ALL : NotificationManager.INTERRUPTION_FILTER_PRIORITY);
        // Since Android 15 an app can only end what it began itself.
        main.postDelayed(() -> { send(); if (hushed() == was) go(new Intent("android.settings.ZEN_MODE_SETTINGS"), Settings.ACTION_SETTINGS); }, 700);
    }

    private void light(int to) {
        if (!Settings.System.canWrite(activity)) {
            go(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + activity.getPackageName())), Settings.ACTION_SETTINGS);
            return;
        }
        Settings.System.putInt(activity.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        Settings.System.putInt(activity.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.max(1, Math.round(to * to / 10000f * 255)));
    }

    private void names() {
        ComponentName ears = new ComponentName(activity, Ears.class);
        Intent list = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        go(Build.VERSION.SDK_INT < 30 ? list : new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ears.flattenToString()), Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
    }
}
