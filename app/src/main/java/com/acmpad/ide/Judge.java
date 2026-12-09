package com.acmpad.ide;

/** Compares program stdout with the expected output the user typed into the sample. */
public final class Judge {

    public static final String AC = "AC";
    public static final String WA = "WA";
    public static final String RE = "RE";
    public static final String TLE = "TLE";

    private Judge() {}

    /** ACM style: trailing spaces on each line and trailing blank lines are ignored. */
    public static String normalize(String text) {
        if (text == null) return "";
        String value = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = value.split("\n", -1);
        int last = lines.length - 1;
        while (last >= 0 && stripRight(lines[last]).isEmpty()) last--;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i <= last; i++) {
            if (i > 0) out.append('\n');
            out.append(stripRight(lines[i]));
        }
        return out.toString();
    }

    public static boolean accepted(String expected, String actual) {
        return normalize(expected).equals(normalize(actual));
    }

    public static String[] expectedLines(String expected) {
        String normalized = normalize(expected);
        return normalized.isEmpty() ? new String[0] : normalized.split("\n", -1);
    }

    public static String[] actualLines(String actual) {
        String normalized = normalize(actual);
        return normalized.isEmpty() ? new String[0] : normalized.split("\n", -1);
    }

    /** 0-based index of the first line that differs, or -1 when both sides match. */
    public static int firstDiffLine(String expected, String actual) {
        String[] want = expectedLines(expected);
        String[] got = actualLines(actual);
        int limit = Math.max(want.length, got.length);
        for (int i = 0; i < limit; i++) {
            String a = i < want.length ? want[i] : null;
            String b = i < got.length ? got[i] : null;
            if (a == null || b == null || !a.equals(b)) return i;
        }
        return -1;
    }

    /** A short human readable verdict block shown in the output panel. */
    public static String report(String sampleName, String expected, String actual, String verdict) {
        StringBuilder out = new StringBuilder();
        out.append("[判题] ").append(sampleName).append("  ").append(verdict);
        if (!AC.equals(verdict)) {
            if (TLE.equals(verdict)) {
                out.append("\n程序未在时限内结束，按超时计算。");
                return out.toString();
            }
            if (RE.equals(verdict)) {
                out.append("\n程序非正常退出（见退出码与 stderr），按运行错误计算。");
                return out.toString();
            }
            int line = firstDiffLine(expected, actual);
            String[] want = expectedLines(expected);
            String[] got = actualLines(actual);
            if (line < 0) return out.toString();
            out.append("\n第 ").append(line + 1).append(" 行不一致");
            out.append("\n  期望：").append(line < want.length ? want[line] : "<无此行>");
            out.append("\n  实际：").append(line < got.length ? got[line] : "<无此行>");
            out.append("\n期望共 ").append(want.length).append(" 行，实际共 ").append(got.length).append(" 行。");
        }
        return out.toString();
    }

    private static String stripRight(String line) {
        int end = line.length();
        while (end > 0 && Character.isWhitespace(line.charAt(end - 1))) end--;
        return line.substring(0, end);
    }
}
