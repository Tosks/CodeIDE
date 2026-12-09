package com.acmpad.ide;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.acmpad.ide.toolchain.Toolchain;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** In-app terminal: real shell, scrollback, ANSI stripping, quick command keys. */
public final class TerminalView extends LinearLayout {

    private static final int MAX_CHARS = 240_000;
    private static final Pattern ANSI = Pattern.compile("\u001B\\[[0-9;?]*[ -/]*[@-~]|\u001B\\][^\u0007]*\u0007|\u001B[@-_]");
    private static final Pattern PWD = Pattern.compile("@@PWD@@(.*?)@@");

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Toolchain toolchain;
    private final TextView output;
    private final ScrollView scroll;
    private final EditText input;
    private final TextView cwdLabel;
    private final List<String> history = new ArrayList<>();
    private int historyIndex = 0;
    private final StringBuilder buffer = new StringBuilder();
    private TerminalSession session;
    private File cwd;

    public TerminalView(Context context, Toolchain toolchain) {
        super(context);
        this.toolchain = toolchain;
        setOrientation(VERTICAL);
        setBackgroundColor(Ui.BG);

        LinearLayout header = Ui.row(context);
        header.setBackgroundColor(Ui.ALT);
        header.setPadding(Ui.dp(context, 8), 0, Ui.dp(context, 6), 0);
        cwdLabel = Ui.text(context, "~", 11, Ui.MUTED);
        Ui.mono(cwdLabel);
        header.addView(cwdLabel, new LinearLayout.LayoutParams(0, -1, 1));
        header.addView(Ui.button(context, "清屏", v -> clear()));
        header.addView(Ui.button(context, "Ctrl+C", v -> { if (session != null) session.interrupt(); append("\n^C\n"); }));
        header.addView(Ui.button(context, "重开", v -> restart()));
        addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(context, 44)));

        scroll = new ScrollView(context);
        scroll.setBackgroundColor(Ui.BG);
        output = new TextView(context);
        output.setTextSize(12);
        output.setTextColor(Ui.TEXT);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextIsSelectable(true);
        output.setPadding(Ui.dp(context, 10), Ui.dp(context, 6), Ui.dp(context, 10), Ui.dp(context, 6));
        scroll.addView(output);
        addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout inputRow = Ui.row(context);
        inputRow.setBackgroundColor(Ui.ALT);
        inputRow.setPadding(Ui.dp(context, 6), Ui.dp(context, 4), Ui.dp(context, 6), Ui.dp(context, 4));
        TextView prompt = Ui.text(context, "$", 13, Ui.GREEN);
        Ui.mono(prompt);
        prompt.setPadding(Ui.dp(context, 4), 0, Ui.dp(context, 6), 0);
        inputRow.addView(prompt);
        input = Ui.edit(context, "输入命令，例如 clang++ --version", true);
        Ui.mono(input);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                submit(input.getText().toString());
                return true;
            }
            return false;
        });
        inputRow.addView(input, new LinearLayout.LayoutParams(0, Ui.dp(context, 40), 1));
        inputRow.addView(Ui.button(context, "↑", v -> recall(-1)));
        inputRow.addView(Ui.button(context, "运行", Ui.ACCENT, v -> submit(input.getText().toString())));
        addView(inputRow, new LinearLayout.LayoutParams(-1, -2));

        append("Code IDE 终端 · " + Toolchain.abiName() + " · 内置 shell\n");
        if (toolchain.installed()) append("编译环境已就绪，直接输入 clang++ 即可。输入 help 查看常用命令。\n");
        else append("尚未安装编译环境，请先点上方「配置」一键安装 clang。\n");
    }

    public void attach() {
        if (session != null && session.alive()) return;
        restart();
    }

    public void restart() {
        if (session != null) session.stop();
        cwd = toolchain.installed() ? toolchain.build : toolchain.root;
        //noinspection ResultOfMethodCallIgnored
        cwd.mkdirs();
        session = new TerminalSession();
        boolean ok = session.start(cwd, toolchain.environment(), new TerminalSession.Listener() {
            @Override public void onOutput(String text) { append(text); }
            @Override public void onExit(int code) { append("\n[shell 已退出，退出码 " + code + "]\n"); }
        });
        if (!ok) append("shell 启动失败，请查看日志或重启应用。\n");
        updateCwd();
    }

    public void detach() { if (session != null) session.stop(); }

    public void clear() {
        buffer.setLength(0);
        output.setText("");
    }

    /** Lets other screens push a command into the terminal (e.g. verify toolchain). */
    public void runCommand(String command) {
        attach();
        input.setText(command);
        submit(command);
    }

    private void submit(String raw) {
        String command = raw == null ? "" : raw.trim();
        input.setText("");
        if (command.isEmpty()) return;
        attach();
        if (command.equals("clear") || command.equals("cls")) { clear(); return; }
        if (command.equals("help")) { append(helpText()); return; }
        history.add(command);
        historyIndex = history.size();
        append("$ " + command + "\n");
        if (session != null && session.alive()) session.exec(command);
        else append("shell 未运行，请点「重开」。\n");
    }

    private void recall(int direction) {
        if (history.isEmpty()) return;
        historyIndex = Math.max(0, Math.min(history.size() - 1, historyIndex + direction));
        input.setText(history.get(historyIndex));
        input.setSelection(input.getText().length());
    }

    private String helpText() {
        return "常用命令：\n"
                + "  clang++ --version          查看编译器版本\n"
                + "  clang++ -std=c++11 -O2 a.cpp -o a && ./a    编译并运行\n"
                + "  cd /sdcard/Documents       进入共享目录\n"
                + "  ls / pwd / cat / rm        文件操作\n"
                + "  Ctrl+C                     中断当前程序\n";
    }

    private void updateCwd() {
        if (cwd != null) cwdLabel.setText("进程 " + (session != null ? session.pid() : 0) + " · " + cwd.getAbsolutePath());
    }

    /** Shell output arrives on a worker thread; every touch of the view hops back to the main thread. */
    private void append(String text) {
        if (text == null || text.isEmpty()) return;
        String plain = ANSI.matcher(text).replaceAll("");
        String clean = PWD.matcher(plain).replaceAll("");
        if (Looper.myLooper() == Looper.getMainLooper()) render(clean);
        else main.post(() -> render(clean));
    }

    private void render(String clean) {
        buffer.append(clean);
        if (buffer.length() > MAX_CHARS) buffer.delete(0, buffer.length() - MAX_CHARS);
        output.setText(buffer);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }
}
