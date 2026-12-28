package dev.bloodycocoon;

import android.app.Activity;
import android.os.Bundle;
import org.bloodlang.ui.BloodView;

public final class MainActivity extends Activity {
    static { System.loadLibrary("bloody"); }
    static void call(byte[] data) {}

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        BloodView view = new BloodView(this);
        view.setId(1);
        setContentView(view);
        view.requestFocus();
    }
}
