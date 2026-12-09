package com.acmpad.ide;

import com.acmpad.ide.toolchain.Toolchain;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Code formatting: real clang-format when the toolchain is installed, built-in re-indenter otherwise. */
public final class CodeFormatter {

    private static final String STYLE = "{BasedOnStyle: LLVM, IndentWidth: 4, TabWidth: 4, UseTab: Never,"
            + " ColumnLimit: 0, BreakBeforeBraces: Attach, AllowShortFunctionsOnASingleLine: None,"
            + " AllowShortIfStatementsOnASingleLine: Never, AllowShortLoopsOnASingleLine: false,"
            + " IndentCaseLabels: true, PointerAlignment: Right, SpaceBeforeParens: ControlStatements,"
            + " Cpp11BracedListStyle: true, SortIncludes: Never}";

    public static final class Result {
        public String text = "";
        public String engine = "内置格式化";
        public boolean changed;
    }

    private CodeFormatter() {}

    public static Result format(Toolchain toolchain, String source, boolean cpp) {
        Result result = new Result();
        String formatted = null;
        File clangFormat = toolchain == null ? null : toolchain.binary("clang-format");
        if (clangFormat != null && clangFormat.isFile()) {
            formatted = runClangFormat(toolchain, clangFormat, source, cpp);
            if (formatted != null) result.engine = "clang-format";
        }
        if (formatted == null || formatted.trim().isEmpty()) formatted = reindent(source);
        if (source.endsWith("\n") && !formatted.endsWith("\n")) formatted = formatted + "\n";
        result.text = formatted;
        result.changed = !formatted.equals(source);
        return result;
    }

    private static String runClangFormat(Toolchain toolchain, File binary, String source, boolean cpp) {
        try {
            ProcessBuilder builder = new ProcessBuilder(binary.getAbsolutePath(),
                    "-style=" + STYLE,
                    "-assume-filename=" + (cpp ? "main.cpp" : "main.c"));
            builder.directory(toolchain.build);
            builder.environment().putAll(toolchain.environment());
            Process process = builder.start();
            final Process started = process;
            Thread writer = new Thread(() -> {
                try (OutputStream stdin = started.getOutputStream()) {
                    stdin.write(source.getBytes(StandardCharsets.UTF_8));
                } catch (Exception ignored) { }
            });
            writer.setDaemon(true);
            writer.start();
            ByteArrayOutputStream stdout = new ByteArrayOutputStream();
            ByteArrayOutputStream stderr = new ByteArrayOutputStream();
            Thread outPump = pump(process.getInputStream(), stdout);
            Thread errPump = pump(process.getErrorStream(), stderr);
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            outPump.join(500);
            errPump.join(500);
            if (process.exitValue() != 0) return null;
            String text = new String(stdout.toByteArray(), StandardCharsets.UTF_8);
            return text.isEmpty() ? null : text;
        } catch (Exception e) {
            return null;
        }
    }

    private static Thread pump(java.io.InputStream input, ByteArrayOutputStream sink) {
        Thread thread = new Thread(() -> {
            byte[] buffer = new byte[8192];
            try {
                int count;
                while ((count = input.read(buffer)) > 0) sink.write(buffer, 0, count);
            } catch (Exception ignored) { }
        });
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    /**
     * Conservative re-indenter: keeps the author's line breaks and inner spacing, rebuilds leading
     * whitespace from brace depth, pulls preprocessor lines to column 0 and aligns case labels.
     */
    public static String reindent(String source) {
        List<String> lines = splitLines(source);
        StringBuilder output = new StringBuilder(source.length() + 64);
        int depth = 0;
        boolean inBlockComment = false;
        boolean preprocessorContinuation = false;
        int blankRun = 0;

        for (String raw : lines) {
            String line = stripTrailing(raw);
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                if (blankRun >= 1) continue;
                blankRun++;
                output.append('\n');
                continue;
            }
            blankRun = 0;

            if (inBlockComment) {
                String aligned = trimmed.startsWith("*") ? " " + trimmed : trimmed;
                output.append(indent(depth)).append(aligned).append('\n');
                if (trimmed.contains("*/")) inBlockComment = false;
                continue;
            }
            if (preprocessorContinuation) {
                output.append("    ").append(trimmed).append('\n');
                preprocessorContinuation = trimmed.endsWith("\\");
                continue;
            }

            boolean preprocessor = trimmed.startsWith("#");
            boolean caseLabel = trimmed.startsWith("case ") || trimmed.startsWith("default:");
            boolean accessLabel = trimmed.matches("(public|private|protected|signals|slots)\\s*:.*");
            boolean closesFirst = trimmed.startsWith("}") || trimmed.startsWith(")") || trimmed.startsWith("]");
            boolean bareLabel = depth <= 1 && !caseLabel && !accessLabel
                    && trimmed.matches("[A-Za-z_][A-Za-z0-9_]*\\s*:.*");

            int lineDepth = depth;
            if (closesFirst) lineDepth = depth - 1;
            if (caseLabel || accessLabel) lineDepth = depth - 1;
            if (preprocessor || bareLabel) lineDepth = 0;
            if (lineDepth < 0) lineDepth = 0;

            output.append(indent(lineDepth)).append(trimmed).append('\n');

            if (preprocessor) {
                preprocessorContinuation = trimmed.endsWith("\\");
                continue;
            }

            boolean[] blockFlag = {false};
            depth += braceDelta(trimmed, blockFlag);
            if (depth < 0) depth = 0;
            if (blockFlag[0]) inBlockComment = true;
        }

        String text = output.toString().replaceAll("\n{3,}", "\n\n");
        if (!source.endsWith("\n")) text = text.replaceAll("\n+$", "");
        return text;
    }

    private static List<String> splitLines(String source) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < source.length(); i++) {
            if (source.charAt(i) == '\n') {
                lines.add(source.substring(start, i));
                start = i + 1;
            }
        }
        if (start < source.length()) lines.add(source.substring(start));
        return lines;
    }

    private static String stripTrailing(String line) {
        int end = line.length();
        while (end > 0 && Character.isWhitespace(line.charAt(end - 1))) end--;
        return line.substring(0, end);
    }

    private static String indent(int depth) {
        if (depth <= 0) return "";
        StringBuilder builder = new StringBuilder(depth * 4);
        for (int i = 0; i < depth; i++) builder.append("    ");
        return builder.toString();
    }

    /** Net brace change of one logical line, ignoring strings, chars and comments. */
    private static int braceDelta(String line, boolean[] insideBlockComment) {
        int delta = 0;
        boolean inString = false, inChar = false, inBlock = insideBlockComment[0];
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            char next = i + 1 < line.length() ? line.charAt(i + 1) : '\0';
            if (inBlock) {
                if (c == '*' && next == '/') { inBlock = false; i++; }
                continue;
            }
            if (inString) {
                if (c == '\\') { i++; continue; }
                if (c == '"') inString = false;
                continue;
            }
            if (inChar) {
                if (c == '\\') { i++; continue; }
                if (c == '\'') inChar = false;
                continue;
            }
            if (c == '/' && next == '/') break;
            if (c == '/' && next == '*') { inBlock = true; insideBlockComment[0] = true; i++; continue; }
            if (c == '"') { inString = true; continue; }
            if (c == '\'') { inChar = true; continue; }
            if (c == '{') delta++;
            else if (c == '}') delta--;
        }
        if (!inBlock) insideBlockComment[0] = false;
        return delta;
    }
}
