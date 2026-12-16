package com.acmpad.ide;

import org.junit.Test;
import static org.junit.Assert.*;

public class SymbolBarTest {

    @Test
    public void symbolsAreNonEmptyAndUnique() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String symbol : SymbolBar.SYMBOLS) {
            assertNotNull(symbol);
            assertFalse("blank symbol", symbol.isEmpty());
            assertTrue("duplicate: " + symbol, seen.add(symbol));
        }
    }

    @Test
    public void coversCoreContestSymbols() {
        java.util.Set<String> all = new java.util.HashSet<>(java.util.Arrays.asList(SymbolBar.SYMBOLS));
        for (String required : new String[]{"{", "}", "(", ")", "[", "]", ";", ",", "#", "\"", "'", "<", ">", "=", "&", "|", "!", "->", "::", "<=", ">=", "=="}) {
            assertTrue("missing: " + required, all.contains(required));
        }
    }
}