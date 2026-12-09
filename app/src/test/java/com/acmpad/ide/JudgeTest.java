package com.acmpad.ide;

import org.junit.Test;
import static org.junit.Assert.*;

public class JudgeTest {
    @Test
    public void ignoresTrailingSpacesAndBlankLines() {
        assertTrue(Judge.accepted("1 1 3 4 5\n", "1 1 3 4 5   \n\n"));
        assertTrue(Judge.accepted("3\n1 2 3", "3\r\n1 2 3\r\n"));
        assertFalse(Judge.accepted("1 2 3", "1 2 4"));
    }

    @Test
    public void reportsFirstDifferingLine() {
        assertEquals(1, Judge.firstDiffLine("a\nb\nc", "a\nx\nc"));
        assertEquals(1, Judge.firstDiffLine("a\nb", "a"));
        assertEquals(-1, Judge.firstDiffLine("a\nb", "a\nb\n"));
    }

    @Test
    public void waReportPointsAtTheLine() {
        String report = Judge.report("样例 1", "1 1 3 4 5", "1 3 4 5 5", Judge.WA);
        assertTrue(report.contains("WA"));
        assertTrue(report.contains("第 1 行"));
        assertTrue(report.contains("期望：1 1 3 4 5"));
        assertTrue(report.contains("实际：1 3 4 5 5"));
    }
}
