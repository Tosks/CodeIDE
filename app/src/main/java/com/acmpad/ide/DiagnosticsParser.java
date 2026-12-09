package com.acmpad.ide;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DiagnosticsParser {
    private static final Pattern PATTERN = Pattern.compile(
        "(?:^|\\n)([^\\n:]+):(\\d+):(\\d+):\\s+(fatal error|error|warning|note):\\s*([^\\n]+)"
    );
    private DiagnosticsParser() {}

    public static List<Models.Diagnostic> parse(String log) {
        List<Models.Diagnostic> result = new ArrayList<>();
        if (log == null) return result;
        Matcher matcher = PATTERN.matcher(log);
        while (matcher.find()) {
            result.add(new Models.Diagnostic(
                parseInt(matcher.group(2)), parseInt(matcher.group(3)),
                matcher.group(4), matcher.group(5)
            ));
        }
        return result;
    }

    private static int parseInt(String value) {
        try { return Integer.parseInt(value); } catch (Exception ignored) { return 1; }
    }
}
