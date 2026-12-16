package com.acmpad.ide;

import android.content.Context;
import android.graphics.Typeface;
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel;
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver;
import io.github.rosemoe.sora.widget.CodeEditor;
import org.eclipse.tm4e.core.registry.IThemeSource;

public final class EditorController {
    private static boolean initialized;
    private static String currentTheme;
    public final AcmCodeEditor editor;

    public EditorController(Context context) throws Exception {
        initialize(context);
        editor = new AcmCodeEditor(context);
        editor.setLayoutParams(new android.widget.LinearLayout.LayoutParams(-1, -1));
        editor.setTypefaceText(Typeface.MONOSPACE);
        editor.setLineNumberEnabled(true);
        editor.setWordwrap(false);
        editor.setScalable(true);
        editor.setTextSize(15);
        editor.setColorScheme(TextMateColorScheme.create(ThemeRegistry.getInstance()));
    }

    public void setDocument(Models.Document document) {
        if (document == null) { editor.setText(""); return; }
        editor.setText(document.content);
        String scope = document.file.name.toLowerCase().endsWith(".c") ? "source.c" : "source.cpp";
        editor.setEditorLanguage(TextMateLanguage.create(scope, true));
        editor.requestFocus();
    }
    public String text() { return editor.getText().toString(); }

    /** Replaces the whole buffer through the content model so the change stays in the undo stack. */
    public void replaceText(String content) {
        int line = 0, column = 0;
        try {
            line = editor.getCursor().getLeftLine();
            column = editor.getCursor().getLeftColumn();
        } catch (Exception ignored) { }
        try {
            editor.getText().replace(0, editor.getText().length(), content);
        } catch (Exception e) {
            editor.setText(content);
        }
        restoreCursor(line, column);
    }

    /** Puts the caret back on the same line/column, clamped to whatever the new text still has. */
    public void restoreCursor(int line, int column) {
        try {
            io.github.rosemoe.sora.text.Content text = editor.getText();
            int targetLine = Math.max(0, Math.min(line, text.getLineCount() - 1));
            String content = text.getLineString(targetLine);
            int targetColumn = Math.max(0, Math.min(column, content.length()));
            editor.setSelection(targetLine, targetColumn);
            editor.ensureSelectionVisible();
        } catch (Exception ignored) { }
    }
    public void undo() { editor.undo(); }
    public void redo() { editor.redo(); }
    /** 跳到行列；越界的行/列（例如 note 指向 include 的头文件）夹取到当前文件的有效位置，不再抛异常。 */
    public void goTo(int line, int column) {
        editor.requestFocus();
        restoreCursor(Math.max(0, line - 1), Math.max(0, column - 1));
    }

    public boolean find(String query) {
        if (query == null || query.isEmpty()) return false;
        String source = text();
        int start = offsetOf(source, editor.getCursor().getRightLine(), editor.getCursor().getRightColumn());
        int index = source.toLowerCase().indexOf(query.toLowerCase(), Math.max(0, Math.min(start, source.length())));
        if (index < 0) index = source.toLowerCase().indexOf(query.toLowerCase());
        if (index < 0) return false;
        int[] startPos = positionOf(source, index);
        int[] endPos = positionOf(source, index + query.length());
        editor.setSelectionRegion(startPos[0], startPos[1], endPos[0], endPos[1]);
        return true;
    }

    public int replaceAll(String query, String replacement) {
        if (query == null || query.isEmpty()) return 0;
        String source = text(); String lower = source.toLowerCase(); String needle = query.toLowerCase();
        int count = 0, at = 0;
        while ((at = lower.indexOf(needle, at)) >= 0) { count++; at += needle.length(); }
        if (count > 0) editor.setText(source.replace(query, replacement));
        return count;
    }

    private static int offsetOf(String source, int line, int column) {
        int current = 0, offset = 0;
        while (current < line && offset < source.length()) {
            int next = source.indexOf('\n', offset); if (next < 0) return source.length();
            offset = next + 1; current++;
        }
        return Math.min(source.length(), offset + Math.max(0, column));
    }
    private static int[] positionOf(String source, int offset) {
        int safe = Math.max(0, Math.min(source.length(), offset)), line = 0, last = -1;
        for (int i = 0; i < safe; i++) if (source.charAt(i) == '\n') { line++; last = i; }
        return new int[]{line, safe - last - 1};
    }

    private static synchronized void initialize(Context context) throws Exception {
        if (!initialized) {
            FileProviderRegistry.getInstance().addFileProvider(new AssetsFileResolver(context.getApplicationContext().getAssets()));
            load("textmate/dark_plus.json", "dark-plus", true);
            load("textmate/light_plus.json", "light-plus", false);
            GrammarRegistry.getInstance().loadGrammars("textmate/languages.json");
            initialized = true;
        }
        String theme = Ui.dark ? "dark-plus" : "light-plus";
        if (!theme.equals(currentTheme)) {
            ThemeRegistry.getInstance().setTheme(theme);
            currentTheme = theme;
        }
    }

    private static void load(String path, String name, boolean dark) throws Exception {
        ThemeModel model = new ThemeModel(
                IThemeSource.fromInputStream(FileProviderRegistry.getInstance().tryGetInputStream(path), path, null), name);
        model.setDark(dark);
        ThemeRegistry.getInstance().loadTheme(model);
    }
}
