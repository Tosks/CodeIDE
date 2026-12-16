package com.acmpad.ide;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 底部符号条：常见 C/C++ 符号与运算符。按键不抢焦点，点按后软键盘仍挂在编辑器上。
 */
public final class SymbolBar {

    /** 单个标点在前，后面是刷题高频的多字符运算符。 */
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
        bar.setPadding(Ui.dp(context, 2), 0, 0, 0);

        HorizontalScrollView scroller = new HorizontalScrollView(context);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout keys = Ui.row(context);
        keys.setPadding(0, Ui.dp(context, 4), 0, Ui.dp(context, 4));
        for (String symbol : SYMBOLS) {
            TextView key = key(context, symbol);
            key.setOnClickListener(v -> listener.onSymbol(symbol));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -1);
            lp.rightMargin = Ui.dp(context, 2);
            keys.addView(key, lp);
        }
        scroller.addView(keys, new HorizontalScrollView.LayoutParams(-2, -1));
        bar.addView(scroller, new LinearLayout.LayoutParams(0, -1, 1f));
        bar.addView(Ui.vrule(context));

        TextView close = key(context, "×");
        close.setTextColor(Ui.MUTED);
        close.setContentDescription("收起符号栏");
        close.setOnClickListener(v -> listener.onClose());
        bar.addView(close, new LinearLayout.LayoutParams(Ui.dp(context, 40), -1));
        return bar;
    }

    /** 紧凑按键：不抢焦点，键盘留在编辑器上；只有水波纹，不做缩放。 */
    private static TextView key(Context context, String label) {
        TextView key = new TextView(context);
        key.setText(label);
        key.setTextSize(14);
        key.setTextColor(Ui.INK);
        key.setTypeface(Typeface.MONOSPACE);
        key.setGravity(Gravity.CENTER);
        key.setSingleLine(true);
        key.setMinWidth(Ui.dp(context, 34));
        key.setPadding(Ui.dp(context, 8), 0, Ui.dp(context, 8), 0);
        key.setFocusable(false);
        key.setFocusableInTouchMode(false);
        key.setBackground(Ui.pressable(0, 0));
        return key;
    }
}
