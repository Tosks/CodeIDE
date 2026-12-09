package com.acmpad.ide;

/** Pure text rules for Enter auto-indent, kept separate so they can be unit tested. */
public final class AutoIndent {

    public static final String INDENT = "    ";

    private AutoIndent() {}

    /** Result of pressing Enter: what to insert and where the caret lands inside that insertion. */
    public static final class Edit {
        public final String text;
        public final int caret;
        Edit(String text, int caret) { this.text = text; this.caret = caret; }
    }

    /**
     * @param lineText full text of the caret line
     * @param column   caret column
     * @return insertion starting with "\n" plus the caret offset inside it
     */
    public static Edit newline(String lineText, int column) {
        String line = lineText == null ? "" : lineText;
        int caret = Math.max(0, Math.min(column, line.length()));
        int indentEnd = 0;
        while (indentEnd < caret && (line.charAt(indentEnd) == ' ' || line.charAt(indentEnd) == '\t')) indentEnd++;
        String baseIndent = line.substring(0, indentEnd);
        String before = line.substring(indentEnd, caret).trim();
        boolean opensBlock = before.endsWith("{");
        boolean closesNext = caret < line.length() && line.charAt(caret) == '}';

        String inner = baseIndent + (opensBlock ? INDENT : "");
        StringBuilder text = new StringBuilder("\n").append(inner);
        if (opensBlock && closesNext) text.append('\n').append(baseIndent);
        return new Edit(text.toString(), inner.length());
    }

    /** True when the character at the caret is the given closing bracket. */
    public static boolean hasClosingAt(String lineText, int column, char closing) {
        return lineText != null && column >= 0 && column < lineText.length() && lineText.charAt(column) == closing;
    }

    /**
     * True when the caret sits inside an open literal of the given quote: an odd number of
     * unescaped quotes already appeared earlier on the line. Typing a quote there closes the
     * literal instead of opening another pair.
     */
    public static boolean opensLiteral(String lineText, int column, char quote) {
        if (lineText == null) return false;
        int end = Math.max(0, Math.min(column, lineText.length()));
        int count = 0;
        for (int i = 0; i < end; i++) {
            char c = lineText.charAt(i);
            if (c == '\\') { i++; continue; }
            if (c == quote) count++;
        }
        return (count & 1) == 1;
    }
}
