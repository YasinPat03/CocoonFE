package dev.bloodycocoon;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.Consumer;
import org.json.JSONObject;

/** A slip of paper to write one line on with Android's keyboard, in the colours of the theme. */
final class Slip {
    private final Activity a;
    private final float dp;
    /** Panel, text, faint text, inset, and the accent's two. */
    private final int[] dyes = { 0xFFFFFFFF, 0xFF24242A, 0xFF6A6A76, 0xFFE4E4EC, 0xFF6FD69A, 0xFF1FC8A9 };
    private final Typeface plain, bold;
    private EditText field;

    private Slip(Activity a, String dyes) {
        this.a = a;
        dp = a.getResources().getDisplayMetrics().density;
        String[] all = dyes.split(",");
        for (int i = 0; i < all.length && i < this.dyes.length; i++) if (all[i].matches("[0-9]{1,8}")) this.dyes[i] = 0xFF000000 | Integer.parseInt(all[i]);
        plain = Typeface.createFromAsset(a.getAssets(), "Nunito-SemiBold.ttf");
        bold = Typeface.createFromAsset(a.getAssets(), "Nunito-Bold.ttf");
    }

    /**
     * Asks for a line of text. `c` has a title, perhaps a few words about it, and the dyes. A `secret` can be seen while it is typed,
     * since a long key is hard to get right blindly, but it stays out of screenshots and off other screens.
     */
    static void ask(Activity a, JSONObject c, String value, String yes, boolean secret, boolean paste, Consumer<String> then) { new Slip(a, c.optString("dyes")).show(c, value, yes, secret, paste, then); }

    private void show(JSONObject c, String value, String yes, boolean secret, boolean paste, Consumer<String> then) {
        Dialog dialog = new Dialog(a) {
            private boolean closing;
            @Override public void dismiss() {
                if (!secret || closing || getWindow() == null) { super.dismiss(); return; }
                // Android 16 leaves the whole app out of screenshots when a secure window goes away, so it stops being one first,
                // with nothing left on it to see.
                closing = true;
                if (field != null) field.setText("");
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                getWindow().getDecorView().postDelayed(super::dismiss, 50);
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout all = new LinearLayout(a);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setPadding(px(22), px(16), px(22), px(16));
        all.setBackground(round(dyes[0], 22));
        all.addView(words(c.optString("title"), 20, bold, dyes[1]));
        if (!c.optString("about").isEmpty()) all.addView(words(c.optString("about"), 14, plain, dyes[2]));

        field = new EditText(a);
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_TEXT | (paste ? InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS : 0) | (secret ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : 0));
        field.setTypeface(secret ? Typeface.MONOSPACE : plain);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN | (paste ? EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING : 0));
        field.setTextSize(17);
        field.setTextColor(dyes[1]);
        field.setHighlightColor(dyes[4] & 0xFFFFFF | 0x66000000);
        field.setBackground(ringed(dyes[3], 14));
        field.setPadding(px(14), px(10), px(14), px(10));
        field.setText(value);
        field.selectAll();
        all.addView(field, room(LinearLayout.LayoutParams.MATCH_PARENT, 10));

        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        boolean[] over = { false };
        // Enter comes twice from some keyboards.
        Runnable done = () -> {
            if (over[0]) return;
            over[0] = true;
            then.accept(field.getText().toString().trim());
            dialog.dismiss();
        };
        View write = button(yes, dyes[4], dyes[5], done);
        if (paste) row.addView(button("Paste", dyes[3], dyes[3], () -> {
            ClipData clip = a.getSystemService(ClipboardManager.class).getPrimaryClip();
            CharSequence text = clip == null || clip.getItemCount() == 0 ? "" : clip.getItemAt(0).coerceToText(a);
            if (text.toString().trim().isEmpty()) return;
            field.setText(text.toString().trim());
            field.setSelection(field.length());
            // Then all that is left is to write it down.
            write.requestFocus();
        }));
        row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
        row.addView(button("Cancel", dyes[3], dyes[3], dialog::dismiss));
        row.addView(new View(a), new LinearLayout.LayoutParams(px(8), 1));
        row.addView(write);
        all.addView(row, room(LinearLayout.LayoutParams.MATCH_PARENT, 14));

        field.setOnEditorActionListener((v, id, e) -> { done.run(); return true; });
        dialog.setContentView(all);
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setLayout(Math.min(px(480), a.getResources().getDisplayMetrics().widthPixels - px(40)), WindowManager.LayoutParams.WRAP_CONTENT);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        if (secret) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        field.requestFocus();
    }

    private int px(float n) { return Math.round(n * dp); }

    private static LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT); }
    private LinearLayout.LayoutParams room(int wide, int above) {
        LinearLayout.LayoutParams p = wrap();
        p.width = wide;
        p.topMargin = px(above);
        return p;
    }

    private TextView words(String s, int size, Typeface face, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTypeface(face);
        t.setTextColor(color);
        return t;
    }

    private View button(String name, int from, int to, Runnable then) {
        // The same rule as ink_on in view.blood.
        boolean light = (to >> 16 & 255) * 3 + (to >> 8 & 255) * 6 + (to & 255) > 1400;
        TextView t = words(name, 15, bold, to == dyes[3] ? dyes[1] : light ? 0xFF000000 | (to >> 16 & 255) / 5 << 16 | (to >> 8 & 255) / 5 << 8 | (to & 255) / 5 : 0xFFFFFFFF);
        t.setPadding(px(18), px(9), px(18), px(9));
        t.setMinHeight(px(42));
        t.setGravity(Gravity.CENTER);
        t.setFocusable(true);
        t.setClickable(true);
        StateListDrawable back = new StateListDrawable();
        GradientDrawable on = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { from, to });
        on.setCornerRadius(px(14));
        on.setStroke(px(3), dyes[1]);
        GradientDrawable off = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { from, to });
        off.setCornerRadius(px(14));
        back.addState(new int[] { android.R.attr.state_focused }, on);
        back.addState(new int[] { android.R.attr.state_pressed }, on);
        back.addState(new int[0], off);
        t.setBackground(back);
        t.setOnClickListener(v -> then.run());
        t.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo i) { super.onInitializeAccessibilityNodeInfo(v, i); i.setClassName("android.widget.Button"); }
        });
        return t;
    }

    private Drawable round(int color, int corner) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(ColorStateList.valueOf(color));
        d.setCornerRadius(px(corner));
        return d;
    }

    private Drawable ringed(int color, int corner) {
        GradientDrawable on = (GradientDrawable) round(color, corner);
        on.setStroke(px(2), dyes[5]);
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[] { android.R.attr.state_focused }, on);
        d.addState(new int[0], round(color, corner));
        return d;
    }
}
