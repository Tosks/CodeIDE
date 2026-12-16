package com.acmpad.ide;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 界面基元：配色、尺寸、控件工厂集中在这里，大小两套主题共用同一批数值。
 * 线条一律 0.5dp、控件一律直角、按压一律水波纹，不画圆角卡片。
 */
public final class Ui {
    public static final int TOOLBAR = 48;
    public static final int STRIP = 40;
    public static final int FOOTER = 44;
    public static final int ROW = 52;
    public static final int ICON = 18;
    public static final int ICON_SMALL = 16;

    public static boolean dark = true;
    public static int PAPER;
    public static int PANEL;
    public static int ALT;
    public static int RULE;
    public static int INK;
    public static int MUTED;
    public static int ACCENT;
    public static int GREEN;
    public static int RED;
    public static int YELLOW;
    public static int SELECTED;
    public static int SHADE;

    /** 旧名字保留，等价于新调色板里的同名项。 */
    public static int BG;
    public static int TEXT;
    public static int BORDER;

    static { applyTheme(true); }

    private Ui() {}

    public static void applyTheme(boolean isDark) {
        dark = isDark;
        if (isDark) {
            PAPER = 0xFF1E1E1E;
            PANEL = 0xFF252526;
            ALT = 0xFF2D2D30;
            RULE = 0xFF3C3D41;
            INK = 0xFFECEFF3;
            MUTED = 0xFFABB2BF;
            ACCENT = 0xFF69AEFF;
            GREEN = 0xFF89D185;
            RED = 0xFFFF818B;
            YELLOW = 0xFFD7BA7D;
            SELECTED = 0xFF243750;
            SHADE = 0x520E1624;
        } else {
            PAPER = 0xFFFFFFFF;
            PANEL = 0xFFF3F5F8;
            ALT = 0xFFE8ECF1;
            RULE = 0xFFE1E5EA;
            INK = 0xFF202631;
            MUTED = 0xFF5C697C;
            ACCENT = 0xFF1465D4;
            GREEN = 0xFF1F7A34;
            RED = 0xFFB4564F;
            YELLOW = 0xFF946200;
            SELECTED = 0xFFE9F2FF;
            SHADE = 0x33101A2A;
        }
        BG = PAPER;
        TEXT = INK;
        BORDER = RULE;
    }

    public static int dp(Context c, float value) {
        return (int) (value * c.getResources().getDisplayMetrics().density + .5f);
    }

    public static LinearLayout column(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    public static LinearLayout row(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    public static TextView text(Context c, String value, float size, int color) {
        TextView v = new TextView(c);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    /** 顶栏标题：17sp 中粗、单行省略。 */
    public static TextView title(Context c, String value) {
        TextView v = text(c, value, 17, INK);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }

    /** 分组小标题：14sp 中粗、次要色、左右 20dp。 */
    public static TextView section(Context c, String value) {
        TextView v = text(c, value, 14, MUTED);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setPadding(dp(c, 20), dp(c, 14), dp(c, 20), dp(c, 6));
        return v;
    }

    public static ImageView icon(Context c, int res, int sizeDp, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setColorFilter(color);
        int box = dp(c, sizeDp);
        v.setLayoutParams(new LinearLayout.LayoutParams(box, box));
        return v;
    }

    /** 48dp 触摸区的图标按钮，图标本身 18dp 居中。 */
    public static ImageView iconButton(Context c, int res, int color, View.OnClickListener listener) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setColorFilter(color);
        v.setPadding(dp(c, (TOOLBAR - ICON) / 2.0f), dp(c, (TOOLBAR - ICON) / 2.0f),
                dp(c, (TOOLBAR - ICON) / 2.0f), dp(c, (TOOLBAR - ICON) / 2.0f));
        v.setBackground(pressable(0, 0));
        if (listener != null) {
            v.setOnClickListener(listener);
            v.setClickable(true);
            v.setFocusable(false);
        }
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, TOOLBAR), -1));
        return v;
    }

    /** 动作条上的文字动作：14sp、40dp 高、10dp 内边距，只有水波纹没有底色。 */
    public static TextView action(Context c, String label, View.OnClickListener listener) {
        TextView v = text(c, label, 14, INK);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(c, 10), 0, dp(c, 10), 0);
        v.setBackground(pressable(0, 0));
        v.setSingleLine(true);
        if (listener != null) {
            v.setOnClickListener(listener);
            v.setClickable(true);
            v.setFocusable(false);
        }
        v.setLayoutParams(new LinearLayout.LayoutParams(-2, -1));
        return v;
    }

    /** 底栏动作：13sp 文字 + 前置 16dp 图标。 */
    public static LinearLayout footAction(Context c, int res, String label, View.OnClickListener listener) {
        LinearLayout v = row(c);
        if (res != 0) {
            ImageView icon = icon(c, res, ICON_SMALL, MUTED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, ICON_SMALL), dp(c, ICON_SMALL));
            lp.rightMargin = dp(c, 5);
            v.addView(icon, lp);
        }
        v.addView(text(c, label, 13, MUTED));
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        v.setBackground(pressable(0, 0));
        if (listener != null) {
            v.setOnClickListener(listener);
            v.setClickable(true);
            v.setFocusable(false);
        }
        return v;
    }

    public static Button button(Context c, String label, View.OnClickListener listener) {
        return button(c, label, 0, listener);
    }

    public static Button button(Context c, String label, int background, View.OnClickListener listener) {
        return button(c, label, background, INK, listener);
    }

    public static Button button(Context c, String label, int background, int textColor, View.OnClickListener listener) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(13);
        b.setTextColor(textColor);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        b.setBackground(pressable(background, 0));
        b.setStateListAnimator(null);
        if (listener != null) b.setOnClickListener(listener);
        return b;
    }

    /** 直角底 + 圆形水波纹（椭圆遮罩铺满控件，波纹按触点在圆内扩散）；背景传 0 表示透明。 */
    public static Drawable pressable(int color, float radiusDp) {
        GradientDrawable shape = background(color, radiusDp);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            GradientDrawable mask = new GradientDrawable();
            mask.setShape(GradientDrawable.OVAL);
            mask.setColor(0xFFFFFFFF);
            return new RippleDrawable(ColorStateList.valueOf(dark ? 0x42FFFFFF : 0x26000000), shape, mask);
        }
        return shape;
    }

    public static Drawable ripple(Context c, int color, float radiusDp) {
        return pressable(color, radiusDp);
    }

    public static EditText edit(Context c, String hint, boolean multiline) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(INK);
        e.setTextSize(14);
        e.setBackground(background(ALT, 0));
        e.setPadding(dp(c, 10), dp(c, 7), dp(c, 10), dp(c, 7));
        e.setSingleLine(!multiline);
        if (multiline) {
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        }
        return e;
    }

    /** 0.5dp 横线。 */
    public static View rule(Context c) {
        View v = new View(c);
        v.setBackgroundColor(RULE);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, .5f))));
        return v;
    }

    public static View vrule(Context c) {
        View v = new View(c);
        v.setBackgroundColor(RULE);
        v.setLayoutParams(new LinearLayout.LayoutParams(Math.max(1, dp(c, .5f)), -1));
        return v;
    }

    public static View divider(Context c, boolean vertical) {
        return vertical ? vrule(c) : rule(c);
    }

    public static GradientDrawable background(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    public static void mono(TextView view) {
        view.setTypeface(Typeface.MONOSPACE);
    }

    /** 输出区等宽文本：13sp、左右 10dp、上下 6dp。 */
    public static TextView output(Context c, String value) {
        TextView v = text(c, value, 13, INK);
        mono(v);
        v.setTextIsSelectable(true);
        v.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 6));
        v.setLineSpacing(dp(c, 2), 1f);
        return v;
    }
}
