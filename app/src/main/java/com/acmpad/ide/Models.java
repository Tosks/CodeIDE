package com.acmpad.ide;

import android.net.Uri;
import java.util.ArrayList;
import java.util.List;

public final class Models {
    private Models() {}

    public static final class SourceFile {
        public final Uri uri;
        public final String name;
        public final String relativePath;
        public SourceFile(Uri uri, String name, String relativePath) {
            this.uri = uri; this.name = name; this.relativePath = relativePath;
        }
    }

    public static final class Document {
        public final SourceFile file;
        public String content;
        public String savedContent;
        public Document(SourceFile file, String content) {
            this.file = file; this.content = content; this.savedContent = content;
        }
        public boolean dirty() { return !content.equals(savedContent); }
    }

    public static final class Sample {
        public final String id;
        public String name;
        public String input;
        /** Expected stdout used for judging; empty means "just show the output". */
        public String expected;
        public Sample(String id, String name, String input) { this(id, name, input, ""); }
        public Sample(String id, String name, String input, String expected) {
            this.id = id; this.name = name; this.input = input; this.expected = expected == null ? "" : expected;
        }
        public boolean judged() { return !expected.trim().isEmpty(); }
        public Sample copy() { return new Sample(id, name, input, expected); }
    }

    public static final class Diagnostic {
        public final int line;
        public final int column;
        public final String severity;
        public final String message;
        public Diagnostic(int line, int column, String severity, String message) {
            this.line = line; this.column = column; this.severity = severity; this.message = message;
        }
    }

    public static final class SampleResult {
        public final String sampleId;
        public final String sampleName;
        public final String state;
        public final int exitCode;
        public final long timeMs;
        public final String stdout;
        public final String stderr;
        /** AC / WA / RE / TLE, empty when the sample carries no expected output. */
        public String verdict = "";
        public String expected = "";
        public SampleResult(String sampleId, String sampleName, String state, int exitCode, long timeMs, String stdout, String stderr) {
            this.sampleId = sampleId; this.sampleName = sampleName; this.state = state;
            this.exitCode = exitCode; this.timeMs = timeMs; this.stdout = stdout; this.stderr = stderr;
        }
        public boolean judged() { return !verdict.isEmpty(); }
    }

    public static final class RunSession {
        public final String id;
        public final String path;
        public RunSession(String id, String path) { this.id = id; this.path = path; }
    }

    public static final class RunSnapshot {
        public String status = "PREPARING";
        public String message = "正在准备";
        public String compileLog = "";
        public final List<SampleResult> results = new ArrayList<>();
    }
}
