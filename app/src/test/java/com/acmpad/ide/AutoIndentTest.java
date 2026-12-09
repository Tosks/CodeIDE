package com.acmpad.ide;

import org.junit.Test;
import static org.junit.Assert.*;

public class AutoIndentTest {

    @Test
    public void keepsIndentAndAddsLevelAfterBrace() {
        AutoIndent.Edit edit = AutoIndent.newline("    for (int i = 0; i < n; i++) {", 33);
        assertEquals("\n        ", edit.text);
        assertEquals(8, edit.caret);
    }

    @Test
    public void plainLineKeepsOnlyIndent() {
        AutoIndent.Edit edit = AutoIndent.newline("    cin >> n;", 4);
        assertEquals("\n    ", edit.text);
        assertEquals(4, edit.caret);
    }

    @Test
    public void splitsBracePairOntoTwoLines() {
        AutoIndent.Edit edit = AutoIndent.newline("if (x) {}", 8);
        assertEquals("\n    \n", edit.text);
        assertEquals(4, edit.caret);
    }

    @Test
    public void topLevelLineStaysFlush() {
        AutoIndent.Edit edit = AutoIndent.newline("int main(){", 11);
        assertEquals("\n    ", edit.text);
        assertEquals(4, edit.caret);
    }

    @Test
    public void detectsClosingBracketsAtCaret() {
        assertTrue(AutoIndent.hasClosingAt("if (x) {}", 8, '}'));
        assertTrue(AutoIndent.hasClosingAt("f(a)", 3, ')'));
        assertFalse(AutoIndent.hasClosingAt("if (x) {}", 9, '}'));
    }

    @Test
    public void quoteAtLineStartOpensLiteral() {
        assertFalse(AutoIndent.opensLiteral("printf(", 7, '"'));
        assertTrue(AutoIndent.opensLiteral("printf(\"", 8, '"'));
        assertTrue(AutoIndent.opensLiteral("printf(\"abc", 11, '"'));
    }

    @Test
    public void closesLiteralAfterOddQuoteCount() {
        String line = "cout << \"hi\" << 'x";
        assertTrue(AutoIndent.opensLiteral(line, line.length(), '\''));
        assertFalse(AutoIndent.opensLiteral("cout << \"hi\" << ", 17, '"'));
    }

    @Test
    public void escapedQuoteDoesNotCount() {
        assertFalse(AutoIndent.opensLiteral("printf(\"a\\\"b\");", 16, '"'));
        assertTrue(AutoIndent.opensLiteral("printf(\"a\\\"b", 12, '"'));
    }
}
