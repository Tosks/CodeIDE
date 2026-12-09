package com.acmpad.ide;

import com.acmpad.ide.toolchain.UniversalHeader;
import org.junit.Test;
import static org.junit.Assert.*;

/** The generated shim has to stay well formed: it is compiled by every "万能头" solution. */
public class UniversalHeaderTest {

    @Test
    public void directivesAreBalanced() {
        int open = 0, close = 0;
        for (String line : UniversalHeader.CONTENT.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#if")) open++;
            else if (trimmed.startsWith("#endif")) close++;
        }
        assertEquals(open, close);
        assertTrue(open > 10);
    }

    @Test
    public void everyIncludeIsGuardedByHasInclude() {
        String[] lines = UniversalHeader.CONTENT.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if (!trimmed.startsWith("#include")) continue;
            assertTrue("unguarded: " + trimmed, i > 0 && lines[i - 1].trim().startsWith("#if"));
        }
    }

    @Test
    public void coversTheUsualCompetitionHeaders() {
        for (String header : new String[]{"<iostream>", "<vector>", "<algorithm>", "<map>", "<queue>",
                "<string>", "<cstdio>", "<cmath>", "<set>", "<utility>"}) {
            assertTrue(header, UniversalHeader.CONTENT.contains("#include " + header));
        }
    }
}
