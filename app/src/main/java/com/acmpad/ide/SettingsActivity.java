package com.acmpad.ide;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** 设置页：外观、编辑器、面板、关于，行高 52dp、左侧 20dp 缩进，与主界面同一套配色。 */
public class SettingsActivity extends Activity {
    private SampleStore store;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new SampleStore(this);
        Ui.applyTheme(resolveDark());

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.PAPER);

        LinearLayout header = Ui.row(this);
        header.setBackgroundColor(Ui.PANEL);
        header.addView(Ui.iconButton(this, R.drawable.ic_back, Ui.MUTED, v -> finish()));
        header.addView(Ui.title(this, "设置"), new LinearLayout.LayoutParams(-2, -1));
        root.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));
        root.addView(Ui.rule(this));

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = Ui.column(this);
        body.setPadding(0, 0, 0, Ui.dp(this, 24));

        body.addView(Ui.section(this, "外观"));

        RadioGroup theme = new RadioGroup(this);
        theme.setOrientation(RadioGroup.HORIZONTAL);
        theme.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        theme.addView(radio("跟随系统", 100), weight(this, 1f));
        theme.addView(radio("深色", 101), weight(this, 1f));
        theme.addView(radio("浅色", 102), weight(this, 1f));
        int mode = store.themeMode();
        ((RadioButton) theme.getChildAt(mode)).setChecked(true);
        theme.setOnCheckedChangeListener((group, checkedId) -> {
            store.themeMode(checkedId - 100);
            Ui.applyTheme(resolveDark());
            recreate();
        });
        body.addView(theme, new LinearLayout.LayoutParams(-1, Ui.dp(this, 48)));
        body.addView(Ui.rule(this));

        body.addView(Ui.section(this, "编辑器"));

        Switch lineNumbers = toggle("显示行号", store.lineNumbers());
        lineNumbers.setOnCheckedChangeListener((v, checked) -> store.lineNumbers(checked));
        body.addView(lineNumbers, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.ROW)));

        Switch wordWrap = toggle("自动换行", store.wordWrap());
        wordWrap.setOnCheckedChangeListener((v, checked) -> store.wordWrap(checked));
        body.addView(wordWrap, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.ROW)));

        LinearLayout fontRow = Ui.column(this);
        fontRow.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), 0);
        final TextView fontLabel = Ui.text(this, "字号 " + (int) store.fontSize(), 16, Ui.INK);
        fontRow.addView(fontLabel);
        SeekBar font = new SeekBar(this);
        font.setMax(20);
        font.setProgress((int) store.fontSize() - 10);
        font.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                store.fontSize(10 + progress);
                fontLabel.setText("字号 " + (10 + progress));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        fontRow.addView(font, new LinearLayout.LayoutParams(-1, Ui.dp(this, 40)));
        body.addView(fontRow, new LinearLayout.LayoutParams(-1, -2));
        body.addView(Ui.rule(this));

        body.addView(Ui.section(this, "面板"));

        boolean compact = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density < 560;
        Switch symbols = toggle("底部符号栏", store.symbolBarVisible(compact));
        symbols.setOnCheckedChangeListener((v, checked) -> store.saveSymbolBar(checked));
        body.addView(symbols, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.ROW)));
        body.addView(Ui.rule(this));

        body.addView(Ui.section(this, "关于"));
        body.addView(info("版本", "1.1.0"));
        body.addView(info("源码", "github.com/Tosks/CodeIDE"));
        body.addView(info("许可", "PolyForm Noncommercial 1.0.0"));

        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        getWindow().setStatusBarColor(Ui.PANEL);
        getWindow().setNavigationBarColor(Ui.PANEL);
        int flags = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        if (!Ui.dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private boolean resolveDark() {
        int mode = store.themeMode();
        if (mode == 1) return true;
        if (mode == 2) return false;
        return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    private RadioButton radio(String label, int id) {
        RadioButton button = new RadioButton(this);
        button.setId(id);
        button.setText(label);
        button.setTextSize(14);
        button.setTextColor(Ui.INK);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        return button;
    }

    private Switch toggle(String label, boolean checked) {
        Switch view = new Switch(this);
        view.setText(label);
        view.setTextSize(16);
        view.setTextColor(Ui.INK);
        view.setChecked(checked);
        view.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        view.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        return view;
    }

    private LinearLayout info(String label, String value) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12));
        TextView name = Ui.text(this, label, 14, Ui.MUTED);
        row.addView(name, new LinearLayout.LayoutParams(0, -1, 1));
        row.addView(Ui.text(this, value, 14, Ui.INK));
        return row;
    }

    private LinearLayout.LayoutParams weight(Activity activity, float value) {
        return new LinearLayout.LayoutParams(0, -1, value);
    }
}
