package com.acmpad.ide;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class Ui {
    public static final int BG = Color.rgb(13, 17, 23);
    public static final int PANEL = Color.rgb(22, 27, 34);
    public static final int ALT = Color.rgb(28, 33, 40);
    public static final int BORDER = Color.rgb(48, 54, 61);
    public static final int TEXT = Color.rgb(230, 237, 243);
    public static final int MUTED = Color.rgb(139, 148, 158);
    public static final int ACCENT = Color.rgb(88, 166, 255);
    public static final int GREEN = Color.rgb(63, 185, 80);
    public static final int RED = Color.rgb(248, 81, 73);
    public static final int YELLOW = Color.rgb(210, 153, 34);
    private Ui() {}

    public static int dp(Context c, float value) { return (int)(value * c.getResources().getDisplayMetrics().density + .5f); }
    public static LinearLayout column(Context c) { LinearLayout v = new LinearLayout(c); v.setOrientation(LinearLayout.VERTICAL); return v; }
    public static LinearLayout row(Context c) { LinearLayout v = new LinearLayout(c); v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
    public static TextView text(Context c, String value, float size, int color) {
        TextView v = new TextView(c); v.setText(value); v.setTextSize(size); v.setTextColor(color); v.setGravity(Gravity.CENTER_VERTICAL); return v;
    }
    public static Button button(Context c, String label, View.OnClickListener listener) { return button(c, label, ALT, listener); }
    public static Button button(Context c, String label, int background, View.OnClickListener listener) {
        return button(c, label, background, TEXT, listener);
    }

    public static Button button(Context c, String label, int background, int textColor, View.OnClickListener listener) {
        Button b = new Button(c); b.setText(label); b.setTextSize(12); b.setTextColor(textColor); b.setAllCaps(false);
        b.setMinWidth(0); b.setMinimumWidth(0);
        b.setMinHeight(dp(c, 36)); b.setMinimumHeight(dp(c, 36));
        b.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        b.setBackground(ripple(c, background, 8));
        b.setOnClickListener(listener);
        b.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(.95f).scaleY(.95f).setDuration(80).start(); break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start(); break;
            }
            return false;
        });
        return b;
    }

    /** Rounded surface with a soft ripple, used by buttons, tabs and list rows. */
    public static Drawable ripple(Context c, int color, float radiusDp) {
        GradientDrawable shape = background(color, dp(c, radiusDp));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return new RippleDrawable(ColorStateList.valueOf(0x3DFFFFFF), shape, null);
        }
        return shape;
    }
    public static EditText edit(Context c, String hint, boolean multiline) {
        EditText e = new EditText(c); e.setHint(hint); e.setHintTextColor(MUTED); e.setTextColor(TEXT); e.setTextSize(13);
        e.setBackgroundColor(ALT); e.setPadding(dp(c, 9), dp(c, 6), dp(c, 9), dp(c, 6));
        e.setSingleLine(!multiline); if (multiline) { e.setGravity(Gravity.TOP | Gravity.START); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); }
        return e;
    }
    public static View divider(Context c, boolean vertical) {
        View v = new View(c); v.setBackgroundColor(BORDER); v.setLayoutParams(new LinearLayout.LayoutParams(vertical ? dp(c, 1) : -1, vertical ? -1 : dp(c, 1))); return v;
    }
    public static GradientDrawable background(int color, float radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d;
    }
    public static void mono(TextView view) { view.setTypeface(Typeface.MONOSPACE); }
}
