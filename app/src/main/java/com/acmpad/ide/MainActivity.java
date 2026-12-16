package com.acmpad.ide;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.acmpad.ide.toolchain.RepoIndex;
import com.acmpad.ide.toolchain.Toolchain;
import com.acmpad.ide.toolchain.ToolchainInstaller;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_WORKSPACE = 42;
    private static final int TERMUX_PERMISSION = 43;
    private static final int TAB_OUTPUT = 0;
    private static final int TAB_PROBLEMS = 1;
    private static final int TAB_COMPILE = 2;
    private static final int TAB_TERMINAL = 3;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService setupIo = Executors.newSingleThreadExecutor();
    private final List<Models.SourceFile> files = new ArrayList<>();
    private final List<Models.Document> openFiles = new ArrayList<>();
    private final List<Models.SampleResult> results = new ArrayList<>();
    private List<Models.Sample> samples = new ArrayList<>();

    private Workspace workspace;
    private SampleStore store;
    private TermuxRunner runner;
    private Toolchain toolchain;
    private EditorController editor;
    private TerminalView terminalView;
    private LinearLayout root;
    private LinearLayout leftPanel;
    private LinearLayout rightPanel;
    private LinearLayout bottomPanel;
    private LinearLayout symbolBar;
    private View leftRule;
    private View rightRule;
    private LinearLayout fileList;
    private LinearLayout tabList;
    private HorizontalScrollView tabScroller;
    private ValueAnimator bottomAnimator;
    private LinearLayout sampleTabList;
    private final List<TextView> outputTabs = new ArrayList<>();
    private final List<View> outputTabBars = new ArrayList<>();
    private LinearLayout findBar;
    private FrameLayout editorContainer;
    private FrameLayout outputContent;
    private FrameLayout panelHost;
    private TextView statusText;
    private TextView runStateText;
    private TextView workspaceText;
    private EditText sampleName;
    private EditText sampleInput;
    private EditText sampleExpected;
    private EditText findQuery;
    private EditText replaceQuery;
    private ImageView runButton;
    private TextView outputFootLabel;
    private boolean appliedDark = true;
    private View outputHeader;
    private View statusBarRow;
    private float touchDownX, touchDownY;
    private int touchZone;

    private String activeUri;
    private String selectedSampleId;
    private String selectedResultId;
    private String sessionId;
    private String runStatus = "IDLE";
    private String runMessage = "就绪";
    private String compileLog = "";
    private String toolchainVersion = "";
    private int outputTab;
    private volatile boolean stopRequested;
    private boolean outputVisible = true;
    private boolean showFiles = true;
    private boolean showSamples = true;
    private boolean showSymbols;
    private boolean compact;
    private boolean updatingSample;
    private boolean polling;
    private long hintUntil;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new SampleStore(this);
        Ui.applyTheme(resolveDark());
        appliedDark = Ui.dark;
        workspace = new Workspace(this);
        runner = new TermuxRunner(this);
        toolchain = new Toolchain(this);
        toolchain.ensureDirs();
        samples = store.loadSamples();
        selectedSampleId = samples.get(0).id;
        compact = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density < 560;
        if (compact) { showFiles = false; showSamples = false; }
        showSymbols = store.symbolBarVisible(compact);
        String saved = store.workspace();
        if (saved == null) showWelcome(null);
        else openWorkspace(Uri.parse(saved));
        handler.postDelayed(autoSave, 1000);
        probeToolchainAsync();
    }

    /** 0 跟随系统、1 深色、2 浅色。 */
    private boolean resolveDark() {
        int mode = store.themeMode();
        if (mode == 1) return true;
        if (mode == 2) return false;
        return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    private void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private void paintSystemBars() {
        getWindow().setStatusBarColor(Ui.PANEL);
        getWindow().setNavigationBarColor(Ui.PANEL);
        int flags = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        if (!Ui.dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void probeToolchainAsync() {
        if (!toolchain.installed()) { toolchainVersion = ""; return; }
        io.execute(() -> {
            String version = toolchain.probeVersion();
            runOnUiThread(() -> { toolchainVersion = version; refreshStatus(); });
        });
    }

    private void showWelcome(String error) {
        disposeEditor();
        root = Ui.column(this);
        root.setBackgroundColor(Ui.PANEL);
        LinearLayout center = Ui.column(this);
        center.setGravity(Gravity.CENTER);
        center.setPadding(Ui.dp(this, 40), 0, Ui.dp(this, 40), 0);
        TextView title = Ui.text(this, "Code IDE", 26, Ui.INK);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setGravity(Gravity.CENTER);
        TextView subtitle = Ui.text(this, "C / C++11 · 内置 clang 与终端", 14, Ui.MUTED);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 28));
        center.addView(title);
        center.addView(subtitle);

        TextView pick = Ui.action(this, "选择工作区", v -> pickWorkspace());
        pick.setGravity(Gravity.CENTER);
        pick.setTextColor(Ui.ACCENT);
        pick.setBackground(Ui.pressable(Ui.SELECTED, 0));
        center.addView(pick, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44)));
        View gap = new View(this);
        center.addView(gap, new LinearLayout.LayoutParams(-1, Ui.dp(this, 10)));
        TextView setup = Ui.action(this, "配置编译环境（约 90 MB）", v -> showEnvironment("首次安装 clang 工具链"));
        setup.setGravity(Gravity.CENTER);
        setup.setBackground(Ui.pressable(Ui.ALT, 0));
        center.addView(setup, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44)));

        String env = toolchain.installed() ? "编译环境已就绪 · " + Toolchain.abiName() : "编译环境未安装";
        TextView hint = Ui.text(this, env + "\n全部离线内置，无需安装 Termux\n工作区建议选 Documents/CodeIDE", 12, Ui.MUTED);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(Ui.dp(this, 3), 1f);
        hint.setPadding(0, Ui.dp(this, 24), 0, 0);
        center.addView(hint);
        if (error != null) {
            TextView errorView = Ui.text(this, error, 12, Ui.RED);
            errorView.setPadding(0, Ui.dp(this, 16), 0, 0);
            center.addView(errorView);
        }
        root.addView(center, new LinearLayout.LayoutParams(-1, -1));
        setContentView(root);
        paintSystemBars();
        applySystemBarInsets();
    }

    private void buildIde() {
        disposeEditor();
        appliedDark = Ui.dark;
        if (terminalView != null) {
            terminalView.detach();
            if (terminalView.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) terminalView.getParent()).removeView(terminalView);
            }
            terminalView = null;
        }
        root = Ui.column(this);
        root.setBackgroundColor(Ui.PANEL);
        buildToolbar();
        buildTabs();
        root.addView(Ui.rule(this));
        buildFindBar();
        LinearLayout main = Ui.row(this);
        main.setBackgroundColor(Ui.PAPER);
        main.setGravity(Gravity.TOP);
        buildFilePanel();
        leftRule = Ui.vrule(this);
        main.addView(leftPanel);
        main.addView(leftRule);
        editorContainer = new FrameLayout(this);
        editorContainer.setBackgroundColor(Ui.PAPER);
        try {
            editor = new EditorController(this);
            editor.editor.setTextSize(store.fontSize());
            editor.editor.setLineNumberEnabled(store.lineNumbers());
            editor.editor.setWordwrap(store.wordWrap());
            editorContainer.addView(editor.editor);
        } catch (Exception e) {
            TextView error = Ui.text(this, "编辑器初始化失败：" + e.getMessage(), 14, Ui.RED);
            error.setPadding(24, 24, 24, 24);
            editorContainer.addView(error);
        }
        main.addView(editorContainer, new LinearLayout.LayoutParams(0, -1, 1));
        rightRule = Ui.vrule(this);
        main.addView(rightRule);
        buildSamplesPanel();
        main.addView(rightPanel);
        root.addView(main, new LinearLayout.LayoutParams(-1, 0, 1));
        buildOutputPanel();
        root.addView(bottomPanel);
        buildSymbolBar();
        root.addView(symbolBar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 46)));
        buildStatusBar();
        if (leftPanel != null) { leftPanel.setVisibility(showFiles ? View.VISIBLE : View.GONE); leftPanel.setTag(showFiles); }
        if (rightPanel != null) { rightPanel.setVisibility(showSamples ? View.VISIBLE : View.GONE); rightPanel.setTag(showSamples); }
        if (bottomPanel != null) { bottomPanel.setVisibility(outputVisible ? View.VISIBLE : View.GONE); bottomPanel.setTag(outputVisible); }
        setContentView(root);
        paintSystemBars();
        applySystemBarInsets();
        refreshVisibility();
        refreshFiles();
        refreshTabs();
        refreshSampleTabs();
        refreshOutput();
        if (getActive() != null && editor != null) editor.setDocument(getActive());
    }

    /**
     * 一行 48dp：左侧菜单，中间文件名，右侧一串图标动作，主操作（运行）用强调色。
     * 动作不再堆成按钮墙，图标按钮的触摸区固定 48dp，图标 18dp。
     */
    private void buildToolbar() {
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Ui.PANEL);
        bar.addView(Ui.iconButton(this, R.drawable.ic_menu, Ui.MUTED, v -> { showFiles = !showFiles; refreshVisibility(); }));
        LinearLayout titleBox = Ui.column(this);
        titleBox.setGravity(Gravity.CENTER_VERTICAL);
        titleBox.setPadding(0, 0, Ui.dp(this, 8), 0);
        TextView title = Ui.title(this, "Code IDE");
        title.setSingleLine(true);
        workspaceText = Ui.text(this, workspace.name, 11, Ui.MUTED);
        workspaceText.setSingleLine(true);
        workspaceText.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        titleBox.addView(title);
        titleBox.addView(workspaceText);
        bar.addView(titleBox, new LinearLayout.LayoutParams(0, -1, 1));

        if (!compact) {
            bar.addView(Ui.iconButton(this, R.drawable.ic_undo, Ui.MUTED, v -> { if (editor != null) editor.undo(); }));
            bar.addView(Ui.iconButton(this, R.drawable.ic_redo, Ui.MUTED, v -> { if (editor != null) editor.redo(); }));
            bar.addView(Ui.iconButton(this, R.drawable.ic_search, Ui.MUTED, v -> toggleFind()));
        }
        bar.addView(Ui.iconButton(this, R.drawable.ic_save, Ui.MUTED, v -> saveActive(true)));
        runButton = Ui.iconButton(this, R.drawable.ic_run, Ui.ACCENT, v -> { if (isRunning()) stopRun(); else runSelected(); });
        bar.addView(runButton);
        bar.addView(Ui.iconButton(this, R.drawable.ic_settings, Ui.MUTED, v -> openSettings()));
        root.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.TOOLBAR)));

        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setBackgroundColor(Ui.PANEL);
        strip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout actions = Ui.row(this);
        actions.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        actions.addView(Ui.action(this, "格式化", v -> formatDocument()));
        actions.addView(Ui.action(this, "全部运行", v -> runSamples(copySamples(samples))));
        actions.addView(Ui.action(this, "样例", v -> { showSamples = !showSamples; refreshVisibility(); }));
        actions.addView(Ui.action(this, "符号", v -> toggleSymbolBar()));
        actions.addView(Ui.action(this, "查找替换", v -> toggleFind()));
        actions.addView(Ui.action(this, "新建", v -> showNewFile()));
        actions.addView(Ui.action(this, "工作区", v -> pickWorkspace()));
        actions.addView(Ui.action(this, "终端", v -> { outputTab = TAB_TERMINAL; outputVisible = true; refreshVisibility(); refreshOutput(); }));
        actions.addView(Ui.action(this, "环境", v -> showEnvironment(null)));
        actions.addView(Ui.action(this, "字体 −", v -> changeFont(-1)));
        actions.addView(Ui.action(this, "字体 +", v -> changeFont(1)));
        strip.addView(actions, new HorizontalScrollView.LayoutParams(-2, -1));
        root.addView(strip, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.STRIP)));
        root.addView(Ui.rule(this));
    }

    private void buildTabs() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setBackgroundColor(Ui.PANEL);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabScroller = scroll;
        tabList = Ui.row(this);
        scroll.addView(tabList);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, Ui.dp(this, 40)));
    }

    private void buildFindBar() {
        findBar = Ui.column(this);
        findBar.setBackgroundColor(Ui.PANEL);
        LinearLayout line = Ui.row(this);
        line.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        findQuery = Ui.edit(this, "查找", false);
        replaceQuery = Ui.edit(this, "替换为", false);
        line.addView(findQuery, new LinearLayout.LayoutParams(0, Ui.dp(this, 30), 1.2f));
        View gap = new View(this);
        line.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 6), 1));
        line.addView(replaceQuery, new LinearLayout.LayoutParams(0, Ui.dp(this, 30), 1f));
        line.addView(Ui.action(this, "查找", v -> {
            if (editor != null && !editor.find(findQuery.getText().toString())) toast("未找到");
        }), new LinearLayout.LayoutParams(-2, Ui.dp(this, Ui.STRIP)));
        line.addView(Ui.action(this, "全部替换", v -> {
            if (editor == null) return;
            int count = editor.replaceAll(findQuery.getText().toString(), replaceQuery.getText().toString());
            Models.Document doc = getActive();
            if (doc != null) doc.content = editor.text();
            toast("已替换 " + count + " 处");
            saveActive(false);
        }), new LinearLayout.LayoutParams(-2, Ui.dp(this, Ui.STRIP)));
        ImageView closeFind = Ui.iconButton(this, R.drawable.ic_close, Ui.MUTED, v -> toggleFind());
        closeFind.setPadding(Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11), Ui.dp(this, 11));
        line.addView(closeFind, new LinearLayout.LayoutParams(Ui.dp(this, Ui.STRIP), -1));
        findBar.addView(line, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.STRIP)));
        findBar.addView(Ui.rule(this));
        findBar.setVisibility(View.GONE);
        root.addView(findBar, new LinearLayout.LayoutParams(-1, -2));
    }

    private void buildFilePanel() {
        leftPanel = Ui.column(this);
        leftPanel.setBackgroundColor(Ui.PANEL);
        LinearLayout header = Ui.row(this);
        TextView title = Ui.text(this, "资源管理器", 14, Ui.INK);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(Ui.dp(this, 14), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, -1, 1));
        header.addView(Ui.iconButton(this, R.drawable.ic_create, Ui.MUTED, v -> showNewFile()));
        header.addView(Ui.iconButton(this, R.drawable.ic_refresh, Ui.MUTED, v -> refreshFiles()));
        leftPanel.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.FOOTER)));
        leftPanel.addView(Ui.rule(this));
        ScrollView scroll = new ScrollView(this);
        fileList = Ui.column(this);
        fileList.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        scroll.addView(fileList);
        leftPanel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        leftPanel.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, compact ? 220 : 248), -1));
    }

    private void buildSamplesPanel() {
        rightPanel = Ui.column(this);
        rightPanel.setBackgroundColor(Ui.PANEL);
        LinearLayout header = Ui.row(this);
        TextView title = Ui.text(this, "样例", 14, Ui.INK);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(Ui.dp(this, 14), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, -1, 1));
        header.addView(Ui.iconButton(this, R.drawable.ic_create, Ui.MUTED, v -> addSample()));
        header.addView(Ui.iconButton(this, R.drawable.ic_collapse, Ui.MUTED, v -> { showSamples = false; refreshVisibility(); }));
        rightPanel.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.FOOTER)));
        rightPanel.addView(Ui.rule(this));

        HorizontalScrollView tabs = new HorizontalScrollView(this);
        tabs.setHorizontalScrollBarEnabled(false);
        tabs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sampleTabList = Ui.row(this);
        tabs.addView(sampleTabList);
        rightPanel.addView(tabs, new LinearLayout.LayoutParams(-1, Ui.dp(this, 38)));

        LinearLayout fields = Ui.column(this);
        fields.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), 0);
        sampleName = Ui.edit(this, "样例名称", false);
        fields.addView(sampleName, new LinearLayout.LayoutParams(-1, Ui.dp(this, 34)));
        TextView inputLabel = Ui.text(this, "标准输入 stdin", 12, Ui.MUTED);
        inputLabel.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 3));
        fields.addView(inputLabel);
        sampleInput = Ui.edit(this, "例如：\n5\n3 1 4 1 5", true);
        Ui.mono(sampleInput);
        fields.addView(sampleInput, new LinearLayout.LayoutParams(-1, 0, 3));
        TextView expectedLabel = Ui.text(this, "标准输出 · 填入后运行即判题", 12, Ui.MUTED);
        expectedLabel.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 3));
        fields.addView(expectedLabel);
        sampleExpected = Ui.edit(this, "例如：\n1 1 3 4 5", true);
        Ui.mono(sampleExpected);
        fields.addView(sampleExpected, new LinearLayout.LayoutParams(-1, 0, 2));
        rightPanel.addView(fields, new LinearLayout.LayoutParams(-1, 0, 1));

        sampleName.addTextChangedListener(sampleWatcher(0));
        sampleInput.addTextChangedListener(sampleWatcher(1));
        sampleExpected.addTextChangedListener(sampleWatcher(2));

        LinearLayout actions = Ui.row(this);
        actions.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 8));
        android.widget.Button run = Ui.button(this, "填入并运行", Ui.ACCENT, v -> runSelected());
        run.setTextColor(Ui.dark ? 0xFF10161F : Color.WHITE);
        run.setTextSize(14);
        LinearLayout.LayoutParams primary = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1);
        primary.rightMargin = Ui.dp(this, 8);
        actions.addView(run, primary);
        actions.addView(Ui.iconButton(this, R.drawable.ic_close, Ui.MUTED, v -> deleteSample()));
        rightPanel.addView(actions);
        rightPanel.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, compact ? 260 : 300), -1));
    }

    /** field: 0 = name, 1 = stdin, 2 = expected stdout. */
    private TextWatcher sampleWatcher(final int field) {
        return new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                if (updatingSample) return;
                Models.Sample sample = selectedSample(); if (sample == null) return;
                if (field == 1) sample.input = s.toString();
                else if (field == 2) sample.expected = s.toString();
                else { sample.name = s.toString(); refreshSampleTabs(); }
                store.saveSamples(samples);
            }
        };
    }

    private void buildOutputPanel() {
        bottomPanel = Ui.column(this);
        bottomPanel.setBackgroundColor(Ui.PANEL);
        bottomPanel.addView(Ui.rule(this));
        LinearLayout header = Ui.row(this);
        outputHeader = header;
        outputTabs.clear();
        outputTabBars.clear();
        LinearLayout tabRow = Ui.row(this);
        tabRow.addView(outputTab("输出", TAB_OUTPUT));
        tabRow.addView(outputTab("问题", TAB_PROBLEMS));
        tabRow.addView(outputTab("编译日志", TAB_COMPILE));
        tabRow.addView(outputTab("终端", TAB_TERMINAL));
        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabScroll.addView(tabRow, new HorizontalScrollView.LayoutParams(-2, -1));
        header.addView(tabScroll, new LinearLayout.LayoutParams(0, -1, 1));
        runStateText = Ui.text(this, runMessage, 12, Ui.MUTED);
        runStateText.setSingleLine(true);
        runStateText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        runStateText.setMaxWidth(Ui.dp(this, compact ? 84 : 180));
        runStateText.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        header.addView(runStateText, new LinearLayout.LayoutParams(-2, -1));
        ImageView copy = Ui.iconButton(this, R.drawable.ic_copy, Ui.MUTED, v -> copy("output", currentOutputText()));
        copy.setPadding(Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13));
        header.addView(copy, new LinearLayout.LayoutParams(Ui.dp(this, Ui.FOOTER), -1));
        ImageView collapse = Ui.iconButton(this, R.drawable.ic_collapse, Ui.MUTED, v -> { outputVisible = false; refreshVisibility(); });
        collapse.setPadding(Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13));
        header.addView(collapse, new LinearLayout.LayoutParams(Ui.dp(this, Ui.FOOTER), -1));
        bottomPanel.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, Ui.FOOTER)));
        bottomPanel.addView(Ui.rule(this));
        panelHost = new FrameLayout(this);
        panelHost.setBackgroundColor(Ui.PAPER);
        bottomPanel.addView(panelHost, new LinearLayout.LayoutParams(-1, 0, 1));
        outputContent = new FrameLayout(this);
        panelHost.addView(outputContent, new FrameLayout.LayoutParams(-1, -1));
        bottomPanel.setLayoutParams(new LinearLayout.LayoutParams(-1, Ui.dp(this, 250)));
    }

    /** 输出面板的页签：选中时文字转正文色并亮起底部 2dp 指示条；点击区域是整块 holder。 */
    private View outputTab(String label, int tab) {
        FrameLayout holder = new FrameLayout(this);
        holder.setBackground(Ui.pressable(0, 0));
        holder.setClickable(true);
        holder.setFocusable(false);
        holder.setOnClickListener(v -> openTab(tab));
        TextView view = Ui.text(this, label, 13, tab == outputTab ? Ui.INK : Ui.MUTED);
        view.setGravity(Gravity.CENTER);
        view.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        view.setClickable(false);
        view.setDuplicateParentStateEnabled(true);
        holder.addView(view, new FrameLayout.LayoutParams(-2, -1));
        View bar = new View(this);
        bar.setBackgroundColor(Ui.ACCENT);
        bar.setVisibility(tab == outputTab ? View.VISIBLE : View.GONE);
        holder.addView(bar, new FrameLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 2)), Gravity.BOTTOM));
        outputTabs.add(view);
        outputTabBars.add(bar);
        holder.setLayoutParams(new LinearLayout.LayoutParams(-2, -1));
        return holder;
    }

    private void syncOutputTabs() {
        int[] order = {TAB_OUTPUT, TAB_PROBLEMS, TAB_COMPILE, TAB_TERMINAL};
        for (int i = 0; i < outputTabs.size() && i < order.length; i++) {
            boolean active = order[i] == outputTab;
            outputTabs.get(i).setTextColor(active ? Ui.INK : Ui.MUTED);
            outputTabBars.get(i).setVisibility(active ? View.VISIBLE : View.GONE);
        }
    }

    /** Common C/C++ symbols; off by default on tablets, on by default on narrow screens. */
    private void buildSymbolBar() {
        symbolBar = SymbolBar.create(this, new SymbolBar.Listener() {
            @Override public void onSymbol(String symbol) {
                if (editor == null || getActive() == null) { hintNeutral("请先打开 C/C++ 源文件"); return; }
                editor.editor.requestFocus();
                editor.editor.insertSymbol(symbol);
            }
            @Override public void onClose() { setSymbolBarVisible(false); }
        });
        symbolBar.setTag(showSymbols);
        symbolBar.setVisibility(showSymbols ? View.VISIBLE : View.GONE);
    }

    private void toggleSymbolBar() { setSymbolBarVisible(!showSymbols); }

    private void setSymbolBarVisible(boolean show) {
        if (showSymbols == show) { refreshVisibility(); return; }
        showSymbols = show;
        store.saveSymbolBar(show);
        refreshVisibility();
        hintNeutral(show ? "符号栏已开启" : "符号栏已关闭");
    }

    private void openTab(int tab) { outputTab = tab; outputVisible = true; refreshVisibility(); syncOutputTabs(); refreshOutput(); }

    /** 从底栏上滑调出输出面板，在输出面板标题栏下滑收起；阈值大于 44dp，不会和点击冲突。 */
    private void openBottomPanel() {
        outputVisible = true;
        refreshVisibility();
        syncOutputTabs();
        refreshOutput();
    }

    private int swipeZone(float rawY) {
        if (statusBarRow != null && statusBarRow.isShown()) {
            int[] loc = new int[2];
            statusBarRow.getLocationOnScreen(loc);
            if (rawY >= loc[1] && rawY <= loc[1] + statusBarRow.getHeight()) return 1;
        }
        if (outputVisible && outputHeader != null && outputHeader.isShown()) {
            int[] loc = new int[2];
            outputHeader.getLocationOnScreen(loc);
            if (rawY >= loc[1] && rawY <= loc[1] + outputHeader.getHeight()) return 2;
        }
        return 0;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touchDownX = ev.getRawX();
            touchDownY = ev.getRawY();
            touchZone = swipeZone(touchDownY);
        } else if (action == MotionEvent.ACTION_UP && touchZone != 0) {
            float dx = ev.getRawX() - touchDownX;
            float dy = ev.getRawY() - touchDownY;
            int threshold = Ui.dp(this, 48);
            if (Math.abs(dy) > Math.abs(dx)) {
                if (touchZone == 1 && dy < -threshold) openBottomPanel();
                else if (touchZone == 2 && dy > threshold) { outputVisible = false; refreshVisibility(); }
            }
            touchZone = 0;
        } else if (action == MotionEvent.ACTION_CANCEL) {
            touchZone = 0;
        }
        return super.dispatchTouchEvent(ev);
    }

    private void buildStatusBar() {
        // 纵向容器：横向会把 match_parent 的分隔线拉满整行，把下面那行内容挤成 0 宽。
        LinearLayout status = Ui.column(this);
        status.setBackgroundColor(Ui.PANEL);
        status.addView(Ui.rule(this), new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, .5f))));
        LinearLayout bar = Ui.row(this);
        statusBarRow = bar;
        statusText = Ui.text(this, "", 11, Ui.MUTED);
        statusText.setSingleLine(true);
        statusText.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        statusText.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 6), 0);
        statusText.setOnClickListener(v -> showEnvironment(null));
        bar.addView(statusText, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout outputFoot = Ui.footAction(this, R.drawable.ic_document, outputVisible ? "收起" : "输出", v -> {
            outputVisible = !outputVisible;
            refreshVisibility();
        });
        outputFootLabel = (TextView) outputFoot.getChildAt(outputFoot.getChildCount() - 1);
        bar.addView(outputFoot, new LinearLayout.LayoutParams(-2, -1));
        bar.addView(Ui.footAction(this, R.drawable.ic_console, "终端", v -> openTab(TAB_TERMINAL)), new LinearLayout.LayoutParams(-2, -1));
        status.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 30)));
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));
    }

    private void refreshVisibility() {
        animateSidePanel(leftPanel, showFiles, -1);
        animateSidePanel(rightPanel, showSamples, 1);
        if (leftRule != null) leftRule.setVisibility(showFiles ? View.VISIBLE : View.GONE);
        if (rightRule != null) rightRule.setVisibility(showSamples ? View.VISIBLE : View.GONE);
        animateBottomPanel(outputVisible);
        if (outputFootLabel != null) outputFootLabel.setText(outputVisible ? "收起" : "输出");
        animateSymbolBar(showSymbols);
        if (runButton != null) {
            runButton.setImageResource(isRunning() ? R.drawable.ic_stop : R.drawable.ic_run);
            runButton.setColorFilter(isRunning() ? Ui.RED : Ui.ACCENT);
            runButton.animate().alpha(1f).setDuration(120).start();
        }
    }

    /** Slides a side panel in from the centre instead of popping it in. */
    private void animateSidePanel(View panel, boolean show, int direction) {
        if (panel == null) return;
        if (alreadyHeadingTo(panel, show)) return;
        panel.setTag(show);
        panel.animate().cancel();
        if (show) {
            panel.setVisibility(View.VISIBLE);
            panel.setAlpha(0f);
            panel.setTranslationX(Ui.dp(this, 16 * direction));
            panel.animate().alpha(1f).translationX(0f).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator(2f)).start();
        } else {
            panel.animate().alpha(0f).translationX(Ui.dp(this, 16 * direction)).setDuration(130)
                    .withEndAction(() -> { panel.setVisibility(View.GONE); panel.setAlpha(1f); panel.setTranslationX(0f); })
                    .start();
        }
    }

    /** Slides the symbol strip up from the bottom edge instead of popping it in. */
    private void animateSymbolBar(boolean show) {
        if (symbolBar == null) return;
        if (alreadyHeadingTo(symbolBar, show)) return;
        symbolBar.setTag(show);
        symbolBar.animate().cancel();
        if (show) {
            symbolBar.setVisibility(View.VISIBLE);
            symbolBar.setAlpha(0f);
            symbolBar.setTranslationY(Ui.dp(this, 16));
            symbolBar.animate().alpha(1f).translationY(0f).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator(2f)).start();
        } else {
            symbolBar.animate().alpha(0f).translationY(Ui.dp(this, 16)).setDuration(130)
                    .withEndAction(() -> { symbolBar.setVisibility(View.GONE); symbolBar.setAlpha(1f); symbolBar.setTranslationY(0f); })
                    .start();
        }
    }

    /** Expands and collapses the output drawer by height so the editor grows smoothly. */
    /** True when the panel is already visible/hidden as requested, so a repeated toggle cannot cancel itself. */
    private boolean alreadyHeadingTo(View panel, boolean show) {
        Object tag = panel.getTag();
        if (tag instanceof Boolean) return (Boolean) tag == show;
        if ((panel.getVisibility() == View.VISIBLE) == show) { panel.setTag(show); return true; }
        return false;
    }

    private void animateBottomPanel(boolean show) {
        if (bottomPanel == null) return;
        if (alreadyHeadingTo(bottomPanel, show)) return;
        bottomPanel.setTag(show);
        if (bottomAnimator != null) bottomAnimator.cancel();
        final int full = Ui.dp(this, 250);
        ViewGroup.LayoutParams params = bottomPanel.getLayoutParams();
        final int from = params.height < 0 ? full : params.height;
        final int to = show ? full : 0;
        if (show) {
            bottomPanel.setVisibility(View.VISIBLE);
            bottomPanel.setAlpha(0f);
            bottomPanel.animate().alpha(1f).setDuration(160).start();
        }
        ValueAnimator animator = ValueAnimator.ofInt(from, to);
        animator.setDuration(show ? 200 : 150);
        animator.setInterpolator(new DecelerateInterpolator(2f));
        animator.addUpdateListener(value -> {
            ViewGroup.LayoutParams lp = bottomPanel.getLayoutParams();
            lp.height = (int) value.getAnimatedValue();
            bottomPanel.setLayoutParams(lp);
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                ViewGroup.LayoutParams lp = bottomPanel.getLayoutParams();
                lp.height = show ? full : 0;
                bottomPanel.setLayoutParams(lp);
                if (!show) { bottomPanel.setVisibility(View.GONE); bottomPanel.setAlpha(1f); }
            }
        });
        bottomAnimator = animator;
        animator.start();
    }

    /** Transient message in the status bar; no popup for routine actions. */
    private void hint(String message) {
        if (statusText == null) return;
        handler.removeCallbacks(clearHint);
        statusText.setText(message);
        statusText.setTextColor(Ui.GREEN);
        hintUntil = System.currentTimeMillis() + 2400;
        handler.postDelayed(clearHint, 2400);
    }

    private void hintNeutral(String message) {
        if (statusText == null) return;
        handler.removeCallbacks(clearHint);
        statusText.setText(message);
        statusText.setTextColor(Ui.MUTED);
        hintUntil = System.currentTimeMillis() + 2000;
        handler.postDelayed(clearHint, 2000);
    }

    private final Runnable clearHint = () -> { hintUntil = 0; refreshStatus(); };

    private void refreshFiles() {
        if (workspace.path.isEmpty()) return;
        io.execute(() -> {
            List<Models.SourceFile> loaded = workspace.listFiles();
            runOnUiThread(() -> { files.clear(); files.addAll(loaded); renderFileList(); });
        });
    }

    private void renderFileList() {
        if (fileList == null) return;
        fileList.removeAllViews();
        for (Models.SourceFile file : files) {
            boolean active = file.uri.toString().equals(activeUri);
            int depth = count(file.relativePath, '/');
            LinearLayout row = Ui.row(this);
            row.setBackground(Ui.pressable(active ? Ui.SELECTED : 0, 0));
            String lower = file.name.toLowerCase();
            boolean java = lower.endsWith(".java");
            ImageView icon = Ui.icon(this, java ? R.drawable.ic_java : R.drawable.ic_document, 16,
                    active ? Ui.ACCENT : Ui.MUTED);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16));
            iconParams.leftMargin = Ui.dp(this, 12 + Math.min(depth, 6) * 12);
            iconParams.rightMargin = Ui.dp(this, 8);
            row.addView(icon, iconParams);
            TextView name = Ui.text(this, file.name, 13, active ? Ui.INK : Ui.MUTED);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            row.addView(name, new LinearLayout.LayoutParams(0, -1, 1));
            row.setOnClickListener(v -> openFile(file));
            fileList.addView(row, new LinearLayout.LayoutParams(-1, Ui.dp(this, 38)));
        }
    }

    private void refreshTabs() {
        if (tabList == null) return;
        tabList.removeAllViews();
        for (Models.Document doc : openFiles) {
            boolean active = doc.file.uri.toString().equals(activeUri);
            FrameLayout holder = new FrameLayout(this);
            LinearLayout tab = Ui.row(this);
            tab.setBackground(Ui.pressable(active ? Ui.PAPER : Ui.PANEL, 0));
            TextView name = Ui.text(this, doc.file.name + (doc.dirty() ? " ●" : ""), 13, active ? Ui.INK : Ui.MUTED);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            name.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 4), 0);
            tab.addView(name, new LinearLayout.LayoutParams(0, -1, 1));
            ImageView close = Ui.icon(this, R.drawable.ic_close, 14, active ? Ui.MUTED : Ui.MUTED);
            close.setPadding(Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7));
            close.setBackground(Ui.pressable(0, 0));
            close.setOnClickListener(v -> closeFile(doc.file.uri.toString()));
            tab.addView(close, new LinearLayout.LayoutParams(Ui.dp(this, 28), -1));
            holder.addView(tab, new FrameLayout.LayoutParams(-1, -1));
            if (active) {
                View bar = new View(this);
                bar.setBackgroundColor(Ui.ACCENT);
                holder.addView(bar, new FrameLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 2)), Gravity.BOTTOM));
            }
            tab.setOnTouchListener(new TabDrag(holder, doc));
            tabList.addView(holder, new LinearLayout.LayoutParams(Ui.dp(this, compact ? 150 : 172), -1));
        }
        refreshStatus();
    }

    /** Long press a tab and slide left/right to move it; a plain tap still switches files. */
    private final class TabDrag implements View.OnTouchListener {
        private final View tab;
        private final Models.Document doc;
        private final int slop;
        private float downX, lastX;
        private boolean dragging, moved;
        private int targetIndex;
        private final Runnable activate = this::startDrag;

        TabDrag(View tab, Models.Document doc) {
            this.tab = tab; this.doc = doc;
            this.slop = ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
        }

        private void startDrag() {
            if (moved || tabList == null) return;
            dragging = true;
            targetIndex = tabList.indexOfChild(tab);
            tab.setElevation(Ui.dp(MainActivity.this, 12));
            tab.animate().scaleX(1.04f).scaleY(1.04f).alpha(.95f).setDuration(110).start();
            tab.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }

        @Override public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = lastX = event.getRawX();
                    dragging = false; moved = false;
                    tab.setPressed(true);
                    if (tabScroller != null) tabScroller.requestDisallowInterceptTouchEvent(true);
                    tab.postDelayed(activate, 300);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float x = event.getRawX();
                    if (!dragging) {
                        if (Math.abs(x - downX) > slop) { moved = true; tab.removeCallbacks(activate); }
                        if (tabScroller != null) tabScroller.scrollBy((int) (lastX - x), 0);
                    } else {
                        tab.setTranslationX(x - downX);
                        moveTarget(x);
                    }
                    lastX = x;
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    tab.removeCallbacks(activate);
                    if (dragging) commitDrag(); else if (!moved) switchFile(doc.file.uri.toString());
                    releaseTab();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    tab.removeCallbacks(activate);
                    if (dragging) commitDrag();
                    releaseTab();
                    return true;
                default:
                    return true;
            }
        }

        /** Shifts the other tabs aside so the gap follows the finger. */
        private void moveTarget(float rawX) {
            if (tabList == null) return;
            int[] origin = new int[2];
            tabList.getLocationOnScreen(origin);
            float x = rawX - origin[0];
            int count = tabList.getChildCount();
            int rank = 0;
            for (int i = 0; i < count; i++) {
                View child = tabList.getChildAt(i);
                if (child == tab) continue;
                if (x > child.getX() - child.getTranslationX() + child.getWidth() / 2f) rank++;
            }
            targetIndex = rank;
            int width = Math.max(1, tab.getWidth());
            int r = 0;
            for (int i = 0; i < count; i++) {
                View child = tabList.getChildAt(i);
                if (child == tab) continue;
                int newIndex = r + (r >= targetIndex ? 1 : 0);
                child.animate().translationX((newIndex - i) * width).setDuration(90).start();
                r++;
            }
        }

        private void commitDrag() {
            int from = openFiles.indexOf(doc);
            int to = Math.max(0, Math.min(targetIndex, openFiles.size() - 1));
            if (from >= 0 && to != from) {
                openFiles.remove(from);
                openFiles.add(to, doc);
                tabList.post(() -> { refreshTabs(); hintNeutral("标签顺序已更新"); });
            } else {
                tabList.post(() -> refreshTabs());
            }
        }

        private void releaseTab() {
            if (tabScroller != null) tabScroller.requestDisallowInterceptTouchEvent(false);
            tab.setPressed(false);
            tab.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(120).start();
            tab.setTranslationX(0f);
            tab.setElevation(0f);
        }
    }

    private void refreshSampleTabs() {
        if (sampleTabList == null) return;
        sampleTabList.removeAllViews();
        for (Models.Sample sample : samples) {
            boolean active = sample.id.equals(selectedSampleId);
            Models.SampleResult verdict = verdictOf(sample.id);
            LinearLayout chip = Ui.row(this);
            chip.setBackground(Ui.pressable(active ? Ui.SELECTED : 0, 0));
            TextView label = Ui.text(this, sample.name, 13,
                    verdict != null ? verdictColor(verdict.verdict) : (active ? Ui.INK : Ui.MUTED));
            label.setSingleLine(true);
            label.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
            chip.addView(label, new LinearLayout.LayoutParams(-2, -1));
            chip.setOnClickListener(v -> { selectedSampleId = sample.id; refreshSampleTabs(); showSelectedSample(); });
            sampleTabList.addView(chip, new LinearLayout.LayoutParams(-2, Ui.dp(this, 30)));
        }
        showSelectedSample();
    }

    private void showSelectedSample() {
        Models.Sample sample = selectedSample(); if (sample == null || sampleName == null) return;
        updatingSample = true;
        sampleName.setText(sample.name);
        sampleInput.setText(sample.input);
        if (sampleExpected != null) sampleExpected.setText(sample.expected == null ? "" : sample.expected);
        updatingSample = false;
    }

    private void refreshOutput() {
        if (outputContent == null) return;
        if (runStateText != null) { runStateText.setText(runMessage); runStateText.setTextColor(runColor()); }
        if (outputTab == TAB_TERMINAL) {
            ensureTerminal();
            outputContent.setVisibility(View.GONE);
            terminalView.setVisibility(View.VISIBLE);
            refreshStatus();
            return;
        }
        if (terminalView != null) terminalView.setVisibility(View.GONE);
        outputContent.setVisibility(View.VISIBLE);
        outputContent.removeAllViews();
        if (outputTab == TAB_OUTPUT) renderProgramOutput();
        else if (outputTab == TAB_PROBLEMS) renderProblems();
        else outputContent.addView(logView(compileLog.isEmpty() ? "暂无编译日志" : compileLog));
        refreshStatus();
    }

    private void ensureTerminal() {
        if (terminalView != null) { terminalView.attach(); return; }
        terminalView = new TerminalView(this, toolchain);
        panelHost.addView(terminalView, new FrameLayout.LayoutParams(-1, -1));
        terminalView.attach();
    }

    private void renderProgramOutput() {
        LinearLayout column = Ui.column(this); outputContent.addView(column, new FrameLayout.LayoutParams(-1, -1));
        if (!results.isEmpty()) {
            HorizontalScrollView scroll = new HorizontalScrollView(this); scroll.setHorizontalScrollBarEnabled(false); LinearLayout list = Ui.row(this);
            for (Models.SampleResult result : results) {
                String label = result.sampleName + " · " + result.timeMs + "ms · " + (result.judged() ? result.verdict : result.state);
                android.widget.Button item = Ui.button(this, label, Ui.ALT,
                        result.judged() ? verdictColor(result.verdict) : Ui.INK,
                        v -> { selectedResultId = result.sampleId; refreshOutput(); });
                list.addView(item, new LinearLayout.LayoutParams(-2, Ui.dp(this, 40)));
            }
            scroll.addView(list); column.addView(scroll, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44)));
        }
        column.addView(logView(currentOutputText()), new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private String currentOutputText() {
        if (outputTab == TAB_COMPILE) return compileLog;
        Models.SampleResult selected = null;
        for (Models.SampleResult result : results) if (result.sampleId.equals(selectedResultId)) { selected = result; break; }
        if (selected == null && !results.isEmpty()) selected = results.get(0);
        if (selected != null) {
            StringBuilder out = new StringBuilder();
            if (selected.judged()) out.append(Judge.report(selected.sampleName, selected.expected, selected.stdout, selected.verdict)).append("\n\n");
            out.append(selected.stdout);
            if (!selected.stderr.isEmpty()) out.append("\n[stderr]\n").append(selected.stderr);
            out.append("\n\n[退出码 ").append(selected.exitCode).append(" · ").append(selected.timeMs).append(" ms · ").append(selected.state);
            if (selected.judged()) out.append(" · ").append(selected.verdict);
            out.append("]");
            return out.toString();
        }
        if ("COMPILE_ERROR".equals(runStatus)) return "编译失败，请查看“问题”或“编译日志”。";
        return runMessage + "\n运行后显示 stdout、stderr、退出码和耗时。";
    }

    private void renderProblems() {
        List<Models.Diagnostic> diagnostics = DiagnosticsParser.parse(compileLog);
        if (diagnostics.isEmpty()) { outputContent.addView(logView("没有诊断信息。编译错误会显示在这里，点击可跳转。")); return; }
        ScrollView scroll = new ScrollView(this); LinearLayout list = Ui.column(this);
        for (Models.Diagnostic diagnostic : diagnostics) {
            int color = diagnostic.severity.contains("error") ? Ui.RED
                    : diagnostic.severity.equals("note") ? Ui.MUTED : Ui.YELLOW;
            TextView item = Ui.text(this, diagnostic.severity + "  " + diagnostic.message + "  [" + diagnostic.line + ":" + diagnostic.column + "]", 12, color);
            item.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
            item.setBackground(Ui.pressable(0, 0));
            item.setOnClickListener(v -> { if (editor == null) return; try { editor.goTo(diagnostic.line, diagnostic.column); } catch (Exception ignored) { toast("该位置不在当前文件中"); } });
            list.addView(item);
        }
        scroll.addView(list); outputContent.addView(scroll);
    }

    private View logView(String text) {
        ScrollView vertical = new ScrollView(this);
        vertical.setBackgroundColor(Ui.PAPER);
        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        TextView view = Ui.output(this, text);
        horizontal.addView(view);
        vertical.addView(horizontal);
        return vertical;
    }

    private void refreshStatus() {
        if (statusText == null) return;
        if (System.currentTimeMillis() < hintUntil) return;
        statusText.setTextColor(Ui.MUTED);
        Models.Document doc = getActive();
        String env = toolchain.installed() ? (toolchainVersion.isEmpty() ? "clang ✓" : shortVersion()) : "clang 未安装";
        String path = doc == null ? "未打开文件" : doc.file.relativePath;
        statusText.setText(path + "   ·   " + env + "   ·   " + (int) store.fontSize() + "sp");
    }

    private String shortVersion() {
        String value = toolchainVersion;
        int index = value.indexOf('(');
        if (index > 0) value = value.substring(0, index).trim();
        return value.length() > 28 ? value.substring(0, 28) : value;
    }

    private void openWorkspace(Uri uri) {
        try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); } catch (Exception ignored) {}
        io.execute(() -> {
            try {
                List<Models.SourceFile> loaded = workspace.openTree(uri);
                runOnUiThread(() -> {
                    store.workspace(uri.toString()); files.clear(); files.addAll(loaded); buildIde();
                    Models.SourceFile main = null; for (Models.SourceFile f : files) if (f.name.equals("main.cpp")) { main = f; break; }
                    if (main != null) openFile(main); else if (!files.isEmpty()) openFile(files.get(0));
                    toast("工作区已就绪");
                });
            } catch (Exception e) { runOnUiThread(() -> showWelcome("无法打开工作区：" + e.getMessage())); }
        });
    }

    private void openFile(Models.SourceFile file) {
        for (Models.Document doc : openFiles) if (doc.file.uri.equals(file.uri)) { switchFile(file.uri.toString()); return; }
        saveActive(false);
        io.execute(() -> {
            try {
                String content = workspace.read(file.uri);
                runOnUiThread(() -> {
                    Models.Document doc = new Models.Document(file, content); openFiles.add(doc); activeUri = file.uri.toString();
                    if (editor != null) editor.setDocument(doc);
                    if (editorContainer != null) { editorContainer.setAlpha(.45f); editorContainer.animate().alpha(1f).setDuration(160).start(); }
                    resetRun(); refreshTabs(); renderFileList();
                });
            } catch (Exception e) { runOnUiThread(() -> toast("打开文件失败：" + e.getMessage())); }
        });
    }

    private void switchFile(String uri) {
        if (uri.equals(activeUri)) return; saveActive(false); activeUri = uri;
        Models.Document doc = getActive(); if (editor != null && doc != null) editor.setDocument(doc);
        if (editorContainer != null) {
            editorContainer.setAlpha(.45f);
            editorContainer.animate().alpha(1f).setDuration(160).start();
        }
        resetRun(); refreshTabs(); renderFileList();
    }

    private void closeFile(String uri) {
        if (uri.equals(activeUri)) saveActive(false);
        Models.Document removed = null;
        for (Models.Document doc : openFiles) if (doc.file.uri.toString().equals(uri)) { removed = doc; break; }
        if (removed != null) openFiles.remove(removed);
        if (uri.equals(activeUri)) {
            activeUri = openFiles.isEmpty() ? null : openFiles.get(openFiles.size() - 1).file.uri.toString();
            if (editor != null) editor.setDocument(getActive());
        }
        refreshTabs(); renderFileList();
    }

    /** Ctrl+Shift+A (and the VS Code style Shift+Alt+F) re-indents the active buffer. */
    private void formatDocument() {
        Models.Document doc = getActive();
        if (doc == null || editor == null) { toast("请先打开 C/C++ 源文件"); return; }
        final String original = editor.text();
        final boolean cpp = !doc.file.name.toLowerCase().endsWith(".c");
        hintNeutral("正在格式化…");
        io.execute(() -> {
            CodeFormatter.Result result = CodeFormatter.format(toolchain, original, cpp);
            runOnUiThread(() -> {
                if (!result.changed) { hintNeutral("已是规范格式 · " + result.engine); return; }
                editor.replaceText(result.text);
                doc.content = editor.text();
                refreshTabs();
                saveActive(false);
                hint("已格式化 · " + result.engine);
            });
        });
    }

    private void saveActive(boolean notify) {
        Models.Document doc = getActive(); if (doc == null || editor == null) return;
        doc.content = editor.text(); if (!doc.dirty()) { if (notify) toast("已保存"); return; }
        String content = doc.content;
        io.execute(() -> {
            try { workspace.write(doc.file.uri, content); runOnUiThread(() -> { doc.savedContent = content; refreshTabs(); if (notify) toast("已保存"); }); }
            catch (Exception e) { runOnUiThread(() -> toast("保存失败：" + e.getMessage())); }
        });
    }

    private final Runnable autoSave = new Runnable() {
        @Override public void run() {
            Models.Document doc = getActive();
            if (doc != null && editor != null && !editor.text().equals(doc.savedContent)) { doc.content = editor.text(); saveActive(false); }
            handler.postDelayed(this, 1000);
        }
    };

    private Models.SampleResult verdictOf(String sampleId) {
        Models.SampleResult found = null;
        for (Models.SampleResult result : results) {
            if (result.judged() && result.sampleId.equals(sampleId)) found = result;
        }
        return found;
    }

    private int verdictColor(String verdict) {
        if (Judge.AC.equals(verdict)) return Ui.GREEN;
        if (Judge.WA.equals(verdict)) return Ui.RED;
        return Ui.YELLOW;
    }

    private void addSample() {
        Models.Sample sample = store.newSample(samples.size() + 1); samples.add(sample); selectedSampleId = sample.id;
        store.saveSamples(samples); showSamples = true; refreshVisibility(); refreshSampleTabs();
    }

    private void deleteSample() {
        if (samples.size() <= 1) { toast("至少保留一个样例"); return; }
        Models.Sample selected = selectedSample(); if (selected == null) return;
        samples.remove(selected); selectedSampleId = samples.get(0).id; store.saveSamples(samples); refreshSampleTabs();
    }

    /** 运行键：自动带着全部样例跑一遍并逐条判题，不再只跑当前选中的那一条。 */
    private void runSelected() {
        List<Models.Sample> all = copySamples(samples);
        if (all.isEmpty()) { toast("请先添加样例"); return; }
        runSamples(all);
    }

    private void runSamples(List<Models.Sample> requested) {
        if (isRunning()) { toast("已有任务正在运行"); return; }
        Models.Document doc = getActive(); if (doc == null || editor == null) { toast("请先打开 C/C++ 源文件"); return; }
        String ext = extension(doc.file.name);
        if (ext.equals("h") || ext.equals("hpp")) { toast("头文件不能直接运行"); return; }
        doc.content = editor.text();
        compileLog = ""; results.clear(); selectedResultId = requested.get(0).id;
        outputVisible = true; outputTab = TAB_OUTPUT; refreshVisibility(); refreshOutput();

        if (!toolchain.installed()) {
            if (runner.isInstalled()) { runViaTermux(doc, ext, requested); return; }
            runStatus = "ERROR"; runMessage = "尚未安装编译环境"; refreshOutput();
            showEnvironment("运行前需要先安装 clang 工具链");
            return;
        }

        stopRequested = false;
        runStatus = "COMPILING"; runMessage = "正在编译"; sessionId = "local-" + System.currentTimeMillis();
        final String id = sessionId;
        final File source = new File(toolchain.build, "Main." + (ext.equals("c") ? "c" : "cpp"));
        final boolean cSource = ext.equals("c");
        io.execute(() -> {
            try {
                java.nio.file.Files.write(source.toPath(), doc.content.getBytes(StandardCharsets.UTF_8));
                doc.savedContent = doc.content;
                LocalRunner.Outcome outcome = LocalRunner.run(toolchain, source, cSource, requested,
                        () -> stopRequested, new LocalRunner.Listener() {
                            @Override public void onStatus(String status, String message) {
                                runOnUiThread(() -> { if (!id.equals(sessionId)) return; runStatus = status; runMessage = message; refreshOutput(); });
                            }
                            @Override public void onCompileLog(String log) {
                                runOnUiThread(() -> { if (!id.equals(sessionId)) return; compileLog = log; });
                            }
                            @Override public void onResult(Models.SampleResult result) {
                                runOnUiThread(() -> { if (!id.equals(sessionId)) return; results.add(result); selectedResultId = result.sampleId; refreshOutput(); });
                            }
                        });
                runOnUiThread(() -> {
                    if (!id.equals(sessionId)) return;
                    runStatus = outcome.status; runMessage = outcome.message; compileLog = outcome.compileLog;
                    results.clear(); results.addAll(outcome.results);
                    if (!outcome.results.isEmpty()) selectedResultId = outcome.results.get(outcome.results.size() - 1).sampleId;
                    if ("COMPILE_ERROR".equals(outcome.status)) outputTab = TAB_PROBLEMS;
                    refreshVisibility(); refreshOutput();
                });
            } catch (Exception e) {
                runOnUiThread(() -> { runStatus = "ERROR"; runMessage = e.getMessage() == null ? "运行失败" : e.getMessage(); refreshOutput(); });
            }
        });
    }

    /** Legacy path: hand the job to Termux when the user already has it installed. */
    private void runViaTermux(Models.Document doc, String ext, List<Models.Sample> requested) {
        runStatus = "PREPARING"; runMessage = "正在保存并准备任务（Termux）"; compileLog = "";
        outputVisible = true; outputTab = TAB_OUTPUT; refreshVisibility(); refreshOutput();
        io.execute(() -> {
            try {
                workspace.write(doc.file.uri, doc.content); doc.savedContent = doc.content;
                Models.RunSession created = workspace.createRunSession(requested);
                runOnUiThread(() -> sessionId = created.id);
                runner.run(created, workspace.directPath(doc.file), ext.equals("c") ? "c" : "cpp");
                runOnUiThread(() -> { runStatus = "COMPILING"; runMessage = "Termux 已接收任务"; polling = true; refreshOutput(); poll(created.id, requested); });
            } catch (Exception e) {
                runOnUiThread(() -> { runStatus = "ERROR"; runMessage = e.getMessage() == null ? "启动失败" : e.getMessage(); refreshOutput(); showEnvironment(null); });
            }
        });
    }

    private void poll(String expectedSession, List<Models.Sample> requested) {
        if (!polling || !expectedSession.equals(sessionId)) return;
        io.execute(() -> {
            try {
                Models.RunSnapshot snapshot = workspace.readRunSnapshot(expectedSession, requested);
                runOnUiThread(() -> {
                    if (!polling || !expectedSession.equals(sessionId)) return;
                    runStatus = snapshot.status; runMessage = snapshot.message; compileLog = snapshot.compileLog;
                    results.clear(); results.addAll(snapshot.results); if (!snapshot.results.isEmpty()) selectedResultId = snapshot.results.get(snapshot.results.size() - 1).sampleId;
                    refreshOutput();
                    if (runStatus.equals("DONE") || runStatus.equals("COMPILE_ERROR") || runStatus.equals("ERROR")) {
                        polling = false; if (runStatus.equals("COMPILE_ERROR")) outputTab = TAB_PROBLEMS; refreshVisibility(); refreshOutput();
                    } else handler.postDelayed(() -> poll(expectedSession, requested), 250);
                });
            } catch (Exception e) { runOnUiThread(() -> { if (polling) { runMessage = "读取结果失败：" + e.getMessage(); refreshOutput(); handler.postDelayed(() -> poll(expectedSession, requested), 700); } }); }
        });
    }

    private void stopRun() {
        stopRequested = true;
        if (sessionId == null) return;
        polling = false;
        if (sessionId.startsWith("local-")) { runStatus = "CANCELLED"; runMessage = "已停止"; refreshVisibility(); refreshOutput(); return; }
        runner.cancel(sessionId); runStatus = "CANCELLED"; runMessage = "已请求停止，timeout 将继续兜底清理"; refreshVisibility(); refreshOutput();
    }

    private void resetRun() { polling = false; runStatus = "IDLE"; runMessage = "就绪"; compileLog = ""; results.clear(); sessionId = null; refreshOutput(); }

    private void showNewFile() {
        EditText input = Ui.edit(this, "solution.cpp", true); input.setSingleLine(true); input.setText("solution.cpp");
        dialogBuilder().setTitle("新建源文件").setView(input).setPositiveButton("创建", (d, w) -> {
            io.execute(() -> {
                try { Models.SourceFile created = workspace.createFile(input.getText().toString().trim(), ""); runOnUiThread(() -> { refreshFiles(); openFile(created); }); }
                catch (Exception e) { runOnUiThread(() -> toast("创建失败：" + e.getMessage())); }
            });
        }).setNegativeButton("取消", null).show();
    }

    /** Built-in environment manager: mirror choice, one-tap install, live progress and a verification command. */
    private void showEnvironment(String reason) {
        LinearLayout content = Ui.column(this);
        content.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), 0);

        TextView status = Ui.text(this, "", 13, Ui.TEXT);
        TextView detail = Ui.text(this, "", 11, Ui.MUTED);
        detail.setPadding(0, Ui.dp(this, 4), 0, 0);
        updateEnvironmentStatus(status, detail);
        content.addView(status); content.addView(detail);

        TextView mirrorTitle = Ui.text(this, "下载镜像（国内优先，失败自动切换）", 12, Ui.MUTED);
        mirrorTitle.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4)); content.addView(mirrorTitle);
        RadioGroup mirrors = new RadioGroup(this); mirrors.setOrientation(RadioGroup.VERTICAL);
        for (int i = 0; i < RepoIndex.MIRRORS.length; i++) {
            RadioButton option = new RadioButton(this);
            option.setText(RepoIndex.MIRRORS[i][0]);
            option.setTextSize(12); option.setTextColor(Ui.TEXT); option.setId(1000 + i);
            if (i == 0) option.setChecked(true);
            mirrors.addView(option);
        }
        content.addView(mirrors);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100); bar.setProgress(0); bar.setVisibility(View.GONE);
        content.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 10)));

        TextView log = Ui.text(this, "", 10, Ui.MUTED);
        Ui.mono(log);
        ScrollView logScroll = new ScrollView(this); logScroll.addView(log);
        logScroll.setBackgroundColor(Ui.BG);
        content.addView(logScroll, new LinearLayout.LayoutParams(-1, Ui.dp(this, 130)));

        ScrollView scroll = new ScrollView(this); scroll.addView(content);
        AlertDialog dialog = dialogBuilder()
                .setTitle("编译环境")
                .setView(scroll)
                .setPositiveButton("一键安装 / 修复", null)
                .setNeutralButton("在终端验证", (d, w) -> {
                    if (!toolchain.installed()) { toast("请先安装编译环境"); return; }
                    outputTab = TAB_TERMINAL; outputVisible = true; refreshVisibility();
                    outputContent.post(() -> { refreshOutput(); if (terminalView != null) terminalView.runCommand("clang++ --version && echo OK"); });
                })
                .setNegativeButton("关闭", null)
                .create();
        dialog.setOnShowListener(d -> {
            if (reason != null) log.append(reason + "\n");
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                int index = 0;
                int checked = mirrors.getCheckedRadioButtonId();
                if (checked >= 1000) index = checked - 1000;
                installToolchain(index, dialog, status, detail, bar, log, v);
            });
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(Ui.background(Ui.PANEL, 0));
        }
    }

    private void updateEnvironmentStatus(TextView status, TextView detail) {
        boolean ready = toolchain.installed();
        status.setText(ready ? "状态：已就绪" : "状态：未安装");
        status.setTextColor(ready ? Ui.GREEN : Ui.YELLOW);
        if (ready) {
            long mb = toolchain.sizeOnDisk() >> 20;
            String marker = toolchain.marker().replace('\n', ' ');
            detail.setText("架构 " + Toolchain.abiName() + " · 目标 " + Toolchain.targetTriple() + " · 占用 " + mb + " MiB · " + marker);
        } else {
            detail.setText("将安装 clang + lld + libc++（约 90 MB 下载，解压后约 350 MiB），安装后完全离线可用。");
        }
    }

    private void installToolchain(int mirrorIndex, AlertDialog dialog, TextView status, TextView detail, ProgressBar bar, TextView log, View button) {
        button.setEnabled(false);
        bar.setVisibility(View.VISIBLE);
        bar.setProgress(0);
        log.append("开始安装，来源：" + RepoIndex.MIRRORS[mirrorIndex][0] + "\n");
        setupIo.execute(() -> {
            ToolchainInstaller.Result result = ToolchainInstaller.install(toolchain, mirrorIndex, new ToolchainInstaller.Listener() {
                @Override public void onStage(String message) {
                    handler.post(() -> { status.setText("状态：" + message); status.setTextColor(Ui.YELLOW); });
                }
                @Override public void onProgress(long done, long total, String name) {
                    int percent = total <= 0 ? 0 : (int) (done * 100 / total);
                    handler.post(() -> {
                        bar.setProgress(percent);
                        detail.setText("下载 " + (done >> 20) + " / " + (total >> 20) + " MiB · " + percent + "% · " + name);
                    });
                }
                @Override public void onLog(String line) {
                    handler.post(() -> log.append(line + "\n"));
                }
            });
            handler.post(() -> {
                button.setEnabled(true);
                bar.setVisibility(View.GONE);
                if (!result.ok) {
                    status.setText("状态：安装失败"); status.setTextColor(Ui.RED);
                    detail.setText(result.message);
                    log.append(result.message + "\n");
                    return;
                }
                log.append("完成：" + result.packages + " 个包，" + (result.bytes >> 20) + " MiB，用时 " + (result.elapsedMs / 1000) + " 秒\n");
                updateEnvironmentStatus(status, detail);
                refreshVisibility();
                probeToolchainAsync();
                if (terminalView != null) { terminalView.detach(); terminalView.attach(); }
                toast("编译环境安装完成");
                setupIo.execute(() -> {
                    String version = toolchain.probeVersion();
                    String selfTest = LocalRunner.selfTest(toolchain);
                    handler.post(() -> {
                        toolchainVersion = version;
                        log.append(version + "\n");
                        log.append(selfTest + "\n");
                        toast(selfTest.startsWith("自检通过") ? "编译环境自检通过" : "编译环境自检未通过，请查看日志");
                        refreshStatus();
                    });
                });
            });
        });
    }

    /** 对话框跟随深浅主题，浅色时用 Light 主题，标题与按钮才读得清。 */
    private AlertDialog.Builder dialogBuilder() {
        return new AlertDialog.Builder(this, Ui.dark
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert);
    }

    private void pickWorkspace() { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK_WORKSPACE); }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_WORKSPACE && resultCode == RESULT_OK && data != null && data.getData() != null) openWorkspace(data.getData());
    }

    /** Editor views can swallow key events, so the formatting shortcuts are caught first. */
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && !(getCurrentFocus() instanceof EditText)) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_A && event.isCtrlPressed() && event.isShiftPressed()) { formatDocument(); return true; }
            if (code == KeyEvent.KEYCODE_F && event.isShiftPressed() && event.isAltPressed()) { formatDocument(); return true; }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_A && event.isCtrlPressed() && event.isShiftPressed()) { formatDocument(); return true; }
        if (keyCode == KeyEvent.KEYCODE_F && event.isShiftPressed() && event.isAltPressed()) { formatDocument(); return true; }
        if (event.isCtrlPressed()) {
            if (keyCode == KeyEvent.KEYCODE_S) { saveActive(true); return true; }
            if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) { runSelected(); return true; }
            if (keyCode == KeyEvent.KEYCODE_F) { toggleFind(); return true; }
            if (keyCode == KeyEvent.KEYCODE_GRAVE) { openTab(TAB_TERMINAL); return true; }
            if (keyCode == KeyEvent.KEYCODE_EQUALS || keyCode == KeyEvent.KEYCODE_NUMPAD_ADD) { changeFont(1); return true; }
            if (keyCode == KeyEvent.KEYCODE_MINUS || keyCode == KeyEvent.KEYCODE_NUMPAD_SUBTRACT) { changeFont(-1); return true; }
            if (keyCode == KeyEvent.KEYCODE_0) { float size = 15; store.fontSize(size); if (editor != null) editor.editor.setTextSize(size); refreshStatus(); return true; }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void changeFont(float delta) { float size = Math.max(10, Math.min(30, store.fontSize() + delta)); store.fontSize(size); if (editor != null) editor.editor.setTextSize(size); refreshStatus(); }
    private void toggleFind() { if (findBar != null) { findBar.setVisibility(findBar.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE); findQuery.requestFocus(); } }
    private Models.Document getActive() { for (Models.Document doc : openFiles) if (doc.file.uri.toString().equals(activeUri)) return doc; return null; }
    private Models.Sample selectedSample() { for (Models.Sample sample : samples) if (sample.id.equals(selectedSampleId)) return sample; return samples.isEmpty() ? null : samples.get(0); }
    private boolean isRunning() { return runStatus.equals("PREPARING") || runStatus.equals("COMPILING") || runStatus.equals("RUNNING"); }
    private int runColor() { if (runStatus.equals("DONE")) return Ui.GREEN; if (runStatus.matches("COMPILE_ERROR|ERROR|CANCELLED")) return Ui.RED; if (isRunning()) return Ui.YELLOW; return Ui.MUTED; }
    private void copy(String label, String value) { ClipboardManager manager = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE); manager.setPrimaryClip(ClipData.newPlainText(label, value)); toast("已复制"); }
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
    private int count(String value, char target) { int n = 0; for (char c : value.toCharArray()) if (c == target) n++; return n; }
    private String extension(String name) { int dot = name.lastIndexOf('.'); return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(); }
    private List<Models.Sample> copySamples(List<Models.Sample> source) { List<Models.Sample> result = new ArrayList<>(); for (Models.Sample sample : source) result.add(sample.copy()); return result; }

    private void applySystemBarInsets() {
        if (root == null) return;
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        root.requestApplyInsets();
    }

    /** The activity is not recreated on rotation, so the compact/wide layout must be re-chosen here. */
    @Override public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean nextCompact = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density < 560;
        boolean wantDark = resolveDark();
        if (nextCompact == compact && wantDark == appliedDark) return;
        compact = nextCompact;
        saveActive(false);
        if (wantDark != appliedDark) { appliedDark = wantDark; Ui.applyTheme(wantDark); }
        showFiles = !compact;
        showSamples = !compact;
        showSymbols = store.symbolBarVisible(compact);
        if (workspace == null || workspace.path.isEmpty()) { showWelcome(null); return; }
        buildIde();
    }

    private void disposeEditor() { if (editor != null) { editor.editor.release(); editor = null; } }

    /** 设置页可能改了主题、字号、行号或符号栏，回来时对齐并重建。 */
    @Override protected void onResume() {
        super.onResume();
        boolean wantDark = resolveDark();
        if (wantDark != appliedDark) {
            appliedDark = wantDark;
            Ui.applyTheme(wantDark);
            Models.Document active = getActive();
            if (active != null && editor != null) active.content = editor.text();
            if (workspace != null && !workspace.path.isEmpty()) buildIde();
            else showWelcome(null);
            return;
        }
        if (editor != null) {
            editor.editor.setLineNumberEnabled(store.lineNumbers());
            editor.editor.setWordwrap(store.wordWrap());
            editor.editor.setTextSize(store.fontSize());
        }
        boolean wantSymbols = store.symbolBarVisible(compact);
        if (showSymbols != wantSymbols) {
            showSymbols = wantSymbols;
            animateSymbolBar(showSymbols);
        }
        refreshStatus();
    }
    @Override protected void onPause() { saveActive(false); super.onPause(); }
    @Override protected void onDestroy() {
        polling = false; stopRequested = true;
        handler.removeCallbacksAndMessages(null);
        if (terminalView != null) terminalView.detach();
        disposeEditor(); io.shutdownNow(); setupIo.shutdownNow(); super.onDestroy();
    }
}
