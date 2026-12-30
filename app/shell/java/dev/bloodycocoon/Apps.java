package dev.bloodycocoon;

import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;
import android.util.DisplayMetrics;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The apps on the device: which there are, their icons, and opening them. */
final class Apps {
    private final MainActivity a;
    private final ScheduledExecutorService hands = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> soon;
    private final BroadcastReceiver watch = new BroadcastReceiver() {
        // An update is an app that goes and one that comes, so this waits for the second.
        @Override public void onReceive(Context context, Intent intent) { look(600); }
    };

    Apps(MainActivity a) {
        this.a = a;
        IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        a.registerReceiver(watch, filter);
    }

    void close() { a.unregisterReceiver(watch); hands.shutdownNow(); }

    void tell() { look(0); }

    private synchronized void look(int wait) {
        if (soon != null) soon.cancel(false);
        try { soon = hands.schedule(this::list, wait, TimeUnit.MILLISECONDS); }
        catch (RejectedExecutionException e) { /* The app is closing. */ }
    }

    private static Intent front() { return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER); }

    private void list() {
        JSONObject out = new JSONObject();
        try {
            PackageManager pm = a.getPackageManager();
            JSONArray all = new JSONArray();
            try {
                List<ResolveInfo> found = pm.queryIntentActivities(front(), 0);
                for (ResolveInfo r : found) {
                    String of = r.activityInfo.packageName;
                    if (of.equals(a.getPackageName())) continue;
                    JSONObject x = new JSONObject().put("id", new ComponentName(of, r.activityInfo.name).flattenToShortString()).put("name", String.valueOf(r.loadLabel(pm)));
                    try {
                        PackageInfo p = pm.getPackageInfo(of, 0);
                        x.put("version", p.versionName == null ? "" : p.versionName).put("since", p.lastUpdateTime / 1000);
                    } catch (PackageManager.NameNotFoundException e) { continue; }
                    all.put(x);
                }
                out.put("apps", all);
            } catch (RuntimeException e) { out = new JSONObject().put("failed", true); }
        } catch (JSONException e) { throw new IllegalStateException(e); }
        a.drawer(out);
    }

    /** What the library asks for. */
    void act(JSONObject c) {
        String id = c.optString("id");
        switch (c.optString("what")) {
            case "list": tell(); break;
            case "open": a.runOnUiThread(() -> open(id, c.optString("other").equals("true"))); break;
            case "info": a.runOnUiThread(() -> {
                try { a.away(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", id.split("/")[0], null))); }
                catch (ActivityNotFoundException e) { a.told("This device has no page for that"); }
            }); break;
            default: break;
        }
    }

    private void open(String id, boolean other) {
        ComponentName c = ComponentName.unflattenFromString(id);
        try {
            if (c == null) throw new ActivityNotFoundException();
            a.visit(front().setComponent(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), other);
        } catch (ActivityNotFoundException | SecurityException e) {
            a.told("That app couldn't be opened");
            tell();
        }
    }

    /** An app's icon as a square, for a number, ":" and a component. Null when there is none. Whoever draws it rounds it off. */
    static Bitmap icon(String what, int size) {
        MainActivity a = MainActivity.current.get();
        ComponentName c = ComponentName.unflattenFromString(what.substring(what.indexOf(':') + 1));
        if (a == null || c == null) return null;
        try {
            PackageManager pm = a.getPackageManager();
            ActivityInfo info = pm.getActivityInfo(c, 0);
            Drawable d = null;
            // The one for the sharpest screens, whatever this one is.
            try { if (info.getIconResource() != 0) d = pm.getResourcesForApplication(info.applicationInfo).getDrawableForDensity(info.getIconResource(), DisplayMetrics.DENSITY_XXXHIGH, null); }
            catch (Resources.NotFoundException e) { /* The usual one will do. */ }
            if (d == null) d = info.loadIcon(pm);
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas on = new Canvas(out);
            if (d instanceof AdaptiveIconDrawable) {
                // Both layers reach out on every side of what is meant to be seen.
                int over = Math.round(size * AdaptiveIconDrawable.getExtraInsetFraction());
                for (Drawable layer : new Drawable[] { ((AdaptiveIconDrawable) d).getBackground(), ((AdaptiveIconDrawable) d).getForeground() }) {
                    if (layer == null) continue;
                    layer.setBounds(-over, -over, size + over, size + over);
                    layer.draw(on);
                }
                return out;
            }
            draw(d, on, size, 0);
            int in = size / 40, last = size - 1 - in;
            // One with a shape of its own lies on the plate. A full square covers it.
            boolean full = true;
            for (int[] p : new int[][] { { in, in }, { last, in }, { in, last }, { last, last } }) full &= Color.alpha(out.getPixel(p[0], p[1])) > 200;
            if (!full) { out.eraseColor(0); draw(d, on, size, size / 9); }
            return out;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) { return null; }
    }

    private static void draw(Drawable d, Canvas on, int size, int edge) {
        int room = size - edge * 2, w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight();
        if (w <= 0 || h <= 0) w = h = 1;
        int tw = w >= h ? room : room * w / h, th = h >= w ? room : room * h / w;
        d.setBounds((size - tw) / 2, (size - th) / 2, (size + tw) / 2, (size + th) / 2);
        d.draw(on);
    }
}
