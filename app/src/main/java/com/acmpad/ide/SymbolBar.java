package com.acmpad.ide;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Bottom strip of common C/C++ symbols. Keys never take focus, so tapping one keeps the soft
 * keyboard attached to the code editor.
 */
public final class SymbolBar {

    /** Single punctuation and operators first, then the multi-character tokens used most in contest code. */
    public static final String[] SYMBOLS = {
            "{", "}", "(", ")", "[", "]", ";", ",", ".", ":", "?", "#", "\"", "'",
            "<", ">", "=", "+", "-", "*", "/", "%", "!", "&", "|", "^", "~", "_", "\\",
            "->", "::", "++", "--", "<=", ">=", "==", "!=", "&&", "||", "<<", ">>", "+=", "-=", "*=", "/="
    };

    public interface Listener {
        void onSymbol(String symbol);
        void onClose();
    }

    private SymbolBar() {}

    public static LinearLayout create(Context context, Listener listener) {
        LinearLayout bar = Ui.row(context);
        bar.setBackgroundColor(Ui.PANEL);
        bar.setPadding(Ui.dp(context, 4), 0, Ui.dp(context, 2), 0);

        HorizontalScrollView scroller = new HorizontalScrollView(context);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setBackgroundColor(Ui.PANEL);
        LinearLayout keys = Ui.row(context);
        for (String symbol : SYMBOLS) {
            TextView key = key(context, symbol);
            key.setOnClickListener(v -> listener.onSymbol(symbol));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.dp(context, 40));
            lp.rightMargin = Ui.dp(context, 4);
            keys.addView(key, lp);
        }
        scroller.addView(keys, new HorizontalScrollView.LayoutParams(-2, -1));
        bar.addView(scroller, new LinearLayout.LayoutParams(0, -1, 1f));
        bar.addView(Ui.divider(context, true));

        TextView close = key(context, "×");
        close.setTextColor(Ui.MUTED);
        close.setContentDescription("收起符号栏");
        close.setOnClickListener(v -> listener.onClose());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(Ui.dp(context, 42), Ui.dp(context, 40));
        closeLp.leftMargin = Ui.dp(context, 4);
        bar.addView(close, closeLp);
        return bar;
    }

    /** Compact key that never takes focus, so the keyboard stays bound to the editor. */
    private static TextView key(Context context, String label) {
        TextView key = new TextView(context);
        key.setText(label);
        key.setTextSize(14);
        key.setTextColor(Ui.TEXT);
        key.setTypeface(Typeface.MONOSPACE);
        key.setGravity(Gravity.CENTER);
        key.setSingleLine(true);
        key.setMinWidth(Ui.dp(context, 42));
        key.setPadding(Ui.dp(context, 10), 0, Ui.dp(context, 10), 0);
        key.setFocusable(false);
        key.setFocusableInTouchMode(false);
        key.setBackground(Ui.ripple(context, Ui.ALT, 8));
        key.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(.92f).scaleY(.92f).setDuration(70).start(); break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start(); break;
            }
            return false;
        });
        return key;
    }
}