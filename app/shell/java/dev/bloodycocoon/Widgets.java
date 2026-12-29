package dev.bloodycocoon;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Outline;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Other apps' widgets, laid over the places Blood keeps for them. */
final class Widgets {
    static final int BIND = 11, SET_UP = 12;

    private final Activity activity;
    private final AppWidgetManager manager;
    private final AppWidgetHost host;
    private FrameLayout layer;
    private int waiting = AppWidgetManager.INVALID_APPWIDGET_ID;

    Widgets(Activity activity) {
        this.activity = activity;
        manager = AppWidgetManager.getInstance(activity);
        host = new AppWidgetHost(activity.getApplicationContext(), 1);
        layer = new FrameLayout(activity);
    }

    /** A new, empty layer for a window. The library says again what goes on it. */
    FrameLayout layer(Activity in) { return layer = new FrameLayout(in); }

    void start() { host.startListening(); }
    void stop() { host.stopListening(); }

    /** Every widget on the device: its component and "App: widget". */
    JSONArray offered() throws JSONException {
        PackageManager packages = activity.getPackageManager();
        List<String[]> found = new ArrayList<>();
        for (AppWidgetProviderInfo p : manager.getInstalledProviders()) {
            String app;
            try { app = packages.getApplicationLabel(packages.getApplicationInfo(p.provider.getPackageName(), 0)).toString(); }
            catch (PackageManager.NameNotFoundException e) { continue; }
            String label = p.loadLabel(packages);
            found.add(new String[] { p.provider.flattenToString(), label.equals(app) ? app : app + ": " + label });
        }
        found.sort((a, b) -> a[1].compareToIgnoreCase(b[1]));
        JSONArray out = new JSONArray();
        for (String[] f : found) out.put(new JSONObject().put("of", f[0]).put("name", f[1]));
        return out;
    }

    /** Starts adding a widget. Returns its ID when nothing more has to be asked, otherwise 0. */
    int add(String component) {
        ComponentName provider = ComponentName.unflattenFromString(component);
        if (provider == null) return 0;
        waiting = host.allocateAppWidgetId();
        if (manager.bindAppWidgetIdIfAllowed(waiting, provider)) return setUp();
        try {
            activity.startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, waiting).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider), BIND);
        } catch (ActivityNotFoundException e) { drop(); }
        return 0;
    }

    /** Carries on after a question. Returns the ID once the widget is ready, otherwise 0. */
    int answered(int request, boolean yes) {
        if (waiting == AppWidgetManager.INVALID_APPWIDGET_ID) return 0;
        if (!yes) { drop(); return 0; }
        return request == BIND ? setUp() : done();
    }

    private int setUp() {
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(waiting);
        if (info == null) { drop(); return 0; }
        if (info.configure == null) return done();
        try { host.startAppWidgetConfigureActivityForResult(activity, waiting, 0, SET_UP, null); }
        catch (ActivityNotFoundException | SecurityException e) { return done(); }
        return 0;
    }

    private int done() {
        int id = waiting;
        waiting = AppWidgetManager.INVALID_APPWIDGET_ID;
        return id;
    }

    private void drop() { remove(done()); }

    void remove(int id) { host.deleteAppWidgetId(id); }

    AppWidgetProviderInfo info(int id) { return manager.getAppWidgetInfo(id); }

    /** Shows exactly these widgets: [id, x, y, width, height] in dp. */
    void place(JSONArray list) {
        float dp = layer.getResources().getDisplayMetrics().density;
        List<View> keep = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONArray at = list.optJSONArray(i);
            int id = at.optInt(0);
            AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
            if (info == null) continue;
            View shown = layer.findViewWithTag(id);
            if (shown == null) {
                AppWidgetHostView made = host.createView(activity.getApplicationContext(), id, info);
                made.setTag(id);
                made.setPadding(0, 0, 0, 0);
                float radius = 18 * dp;
                made.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius); }
                });
                made.setClipToOutline(true);
                layer.addView(made);
                shown = made;
            }
            int w = at.optInt(3), h = at.optInt(4);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Math.round(w * dp), Math.round(h * dp));
            p.leftMargin = Math.round(at.optInt(1) * dp);
            p.topMargin = Math.round(at.optInt(2) * dp);
            shown.setLayoutParams(p);
            ((AppWidgetHostView) shown).updateAppWidgetSize(new Bundle(), w, h, w, h);
            keep.add(shown);
        }
        for (int i = layer.getChildCount() - 1; i >= 0; i--) if (!keep.contains(layer.getChildAt(i))) layer.removeViewAt(i);
    }

    /** Takes a touch back from a widget once it turns out to be a long press. */
    void release() {
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        layer.dispatchTouchEvent(cancel);
        cancel.recycle();
    }
}
