package dev.bloodycocoon;

import android.service.notification.NotificationListenerService;

/**
 * Android tells an app which song is playing only when it may listen to notifications. This listens to none of them: the
 * manifest turns every kind off, and nothing here reads one.
 */
public final class Ears extends NotificationListenerService {
    @Override public void onListenerConnected() { tell(); }
    @Override public void onListenerDisconnected() { tell(); }

    private static void tell() {
        MainActivity a = MainActivity.current.get();
        if (a != null) a.runOnUiThread(a::listen);
    }
}
