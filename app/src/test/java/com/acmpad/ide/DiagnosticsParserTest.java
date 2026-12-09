package com.acmpad.ide;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class DiagnosticsParserTest {
    @Test
    public void parsesClangDiagnostics() {
        String log = "/sdcard/Documents/ACMPad/main.cpp:4:5: error: use of undeclared identifier 'x'\n" +
            "/sdcard/Documents/ACMPad/main.cpp:8:1: warning: control reaches end of non-void function";
        List<Models.Diagnostic> diagnostics = DiagnosticsParser.parse(log);
        assertEquals(2, diagnostics.size());
        assertEquals(4, diagnostics.get(0).line);
        assertEquals(5, diagnostics.get(0).column);
        assertEquals("error", diagnostics.get(0).severity);
        assertEquals("use of undeclared identifier 'x'", diagnostics.get(0).message);
    }

    @Test
    public void ignoresNormalOutput() {
        assertTrue(DiagnosticsParser.parse("1 2 3\nexit code: 0").isEmpty());
    }
}
