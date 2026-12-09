package com.acmpad.ide;

import com.acmpad.ide.toolchain.Toolchain;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Compiles and runs a single source file with the locally installed clang. */
public final class LocalRunner {

    public static final long COMPILE_TIMEOUT_MS = 30_000;
    public static final long RUN_TIMEOUT_MS = 3_000;
    private static final int MAX_CAPTURE = 1024 * 1024;

    public interface Cancel { boolean cancelled(); }

    public interface Listener {
        void onStatus(String status, String message);
        void onCompileLog(String log);
        void onResult(Models.SampleResult result);
    }

    public static final class Outcome {
        public String status = "PREPARING";
        public String message = "正在准备";
        public String compileLog = "";
        public long compileMs;
        public int compileExit;
        public boolean cancelled;
        public final List<Models.SampleResult> results = new ArrayList<>();
    }

    private LocalRunner() {}

    public static Outcome run(Toolchain toolchain, File source, boolean cSource, List<Models.Sample> samples, Cancel cancel) {
        return run(toolchain, source, cSource, samples, cancel, null);
    }

    public static Outcome run(Toolchain toolchain, File source, boolean cSource, List<Models.Sample> samples, Cancel cancel, Listener listener) {
        Outcome outcome = new Outcome();
        toolchain.ensureRuntimeDirs();
        File output = new File(toolchain.build, "a.out");
        //noinspection ResultOfMethodCallIgnored
        output.delete();

        outcome.status = "COMPILING";
        outcome.message = "正在编译";
        if (listener != null) listener.onStatus(outcome.status, outcome.message);
        long started = System.currentTimeMillis();
        Exec compiled = exec(compileCommand(toolchain, source, cSource, output, false), toolchain, null, COMPILE_TIMEOUT_MS, cancel);
        if (compiled.exitCode != 0 && !cSource && !compiled.timedOut && needsSharedLibcxx(compiled)) {
            // Some clang builds link -lc++ while the package only ships libc++_shared.so.
            Exec retry = exec(compileCommand(toolchain, source, cSource, output, true), toolchain, null, COMPILE_TIMEOUT_MS, cancel);
            if (retry.exitCode == 0) {
                retry.stdout = compiled.stdout.isEmpty() ? retry.stdout : compiled.stdout + "\n" + retry.stdout;
                retry.stderr = (compiled.stderr.isEmpty() ? "" : compiled.stderr + "\n") + retry.stderr;
                compiled = retry;
            }
        }
        if (compiled.exitCode == 0 && !output.isFile() && !cSource) {
            // Linker fell back silently; retry once with the shared C++ runtime.
            Exec retry = exec(compileCommand(toolchain, source, cSource, output, true), toolchain, null, COMPILE_TIMEOUT_MS, cancel);
            if (retry.exitCode == 0) compiled = retry;
        }
        outcome.compileMs = System.currentTimeMillis() - started;
        outcome.compileExit = compiled.exitCode;
        StringBuilder log = new StringBuilder(compiled.stdout);
        if (!compiled.stderr.isEmpty()) {
            if (log.length() > 0) log.append('\n');
            log.append(compiled.stderr);
        }
        if (compiled.timedOut) log.append("\n[Code IDE] 编译超时（").append(COMPILE_TIMEOUT_MS / 1000).append(" 秒）");
        if (compiled.cancelled) {
            outcome.cancelled = true; outcome.status = "CANCELLED"; outcome.message = "已停止";
            outcome.compileLog = log.toString();
            return outcome;
        }
        log.append("\n[Code IDE] 编译退出码 ").append(compiled.exitCode).append(" · 耗时 ").append(outcome.compileMs).append(" ms");
        outcome.compileLog = log.toString();
        if (listener != null) listener.onCompileLog(outcome.compileLog);

        if (compiled.exitCode != 0 || !output.isFile()) {
            outcome.status = "COMPILE_ERROR";
            outcome.message = compiled.timedOut ? "编译超时" : "编译失败，退出码 " + compiled.exitCode;
            return outcome;
        }
        //noinspection ResultOfMethodCallIgnored
        output.setExecutable(true, false);

        outcome.status = "RUNNING";
        for (Models.Sample sample : samples) {
            if (cancel != null && cancel.cancelled()) {
                outcome.cancelled = true; outcome.status = "CANCELLED"; outcome.message = "已停止";
                return outcome;
            }
            outcome.message = "正在运行：" + sample.name;
            if (listener != null) listener.onStatus("RUNNING", outcome.message);
            File input = new File(toolchain.build, "input.in");
            try (OutputStream out = new FileOutputStream(input)) {
                out.write(sample.input.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                outcome.results.add(new Models.SampleResult(sample.id, sample.name, "ERROR", -1, 0, "", "写入样例失败：" + e.getMessage()));
                continue;
            }
            long runStart = System.currentTimeMillis();
            Exec run = exec(java.util.Collections.singletonList(output.getAbsolutePath()), toolchain, input, RUN_TIMEOUT_MS, cancel);
            long elapsed = System.currentTimeMillis() - runStart;
            String state;
            if (run.timedOut) state = "TIMEOUT";
            else if (run.cancelled) state = "CANCELLED";
            else if (run.exitCode != 0) state = "FAILED";
            else state = "SUCCESS";
            String stderr = run.stderr;
            if (run.timedOut) stderr = (stderr.isEmpty() ? "" : stderr + "\n") + "[Code IDE] 运行超过 " + (RUN_TIMEOUT_MS) + " ms，已强制结束";
            Models.SampleResult sampleResult = new Models.SampleResult(sample.id, sample.name, state, run.exitCode, elapsed, run.stdout, stderr);
            if (sample.judged()) {
                sampleResult.expected = sample.expected;
                if (run.timedOut) sampleResult.verdict = Judge.TLE;
                else if (run.cancelled) sampleResult.verdict = "";
                else if (run.exitCode != 0) sampleResult.verdict = Judge.RE;
                else sampleResult.verdict = Judge.accepted(sample.expected, run.stdout) ? Judge.AC : Judge.WA;
            }
            outcome.results.add(sampleResult);
            if (listener != null) listener.onResult(sampleResult);
        }
        outcome.status = "DONE";
        outcome.message = summary(outcome.results);
        if (listener != null) listener.onStatus(outcome.status, outcome.message);
        //noinspection ResultOfMethodCallIgnored
        output.delete();
        return outcome;
    }

    /** "全部样例运行完成 · 2/3 AC" when the samples were judged. */
    private static String summary(List<Models.SampleResult> results) {
        int judged = 0, accepted = 0;
        for (Models.SampleResult result : results) {
            if (!result.judged()) continue;
            judged++;
            if (Judge.AC.equals(result.verdict)) accepted++;
        }
        if (judged == 0) return "全部样例运行完成";
        return "运行完成 · " + accepted + "/" + judged + " AC" + (accepted == judged ? " ✓" : "");
    }

    private static List<String> compileCommand(Toolchain toolchain, File source, boolean cSource, File output, boolean sharedLibcxx) {
        List<String> command = new ArrayList<>();
        command.add(toolchain.clang(cSource).getAbsolutePath());
        command.add("--target=" + Toolchain.targetTriple());
        command.add("--sysroot=" + toolchain.usr.getAbsolutePath());
        command.add(cSource ? "-std=c11" : "-std=c++11");
        // Termux's driver resolves headers/crt/libs under <sysroot>/usr/*; make every root explicit
        // as well as mirroring them with symlinks in Toolchain.createCompatLinks().
        String includeRoot = new File(toolchain.usr, "include").getAbsolutePath();
        String libRoot = new File(toolchain.usr, "lib").getAbsolutePath();
        if (!cSource) {
            command.add("-stdlib=libc++");
            command.add("-isystem");
            command.add(includeRoot + "/c++/v1");
        }
        command.add("-isystem");
        command.add(includeRoot);
        command.add("-isystem");
        command.add(includeRoot + "/" + archIncludeDir());
        command.add("-L" + libRoot);
        command.add("-B" + libRoot + "/");
        command.add("-O2");
        command.add("-Wall");
        command.add("-Wno-unused-result");
        command.add("-fdiagnostics-color=never");
        command.add("-fno-crash-diagnostics");
        if (sharedLibcxx) {
            command.add("-nostdlib++");
            command.add("-lc++_shared");
            command.add("-Wl,-rpath," + new File(toolchain.usr, "lib").getAbsolutePath());
        }
        command.add("-o");
        command.add(output.getAbsolutePath());
        command.add(source.getAbsolutePath());
        return command;
    }

    private static String archIncludeDir() {
        String triple = Toolchain.targetTriple();
        int end = triple.length();
        while (end > 0 && Character.isDigit(triple.charAt(end - 1))) end--;
        return triple.substring(0, end);
    }

    private static boolean needsSharedLibcxx(Exec compiled) {
        String log = compiled.stderr + compiled.stdout;
        return log.contains("cannot find -lc++") || log.contains("unable to find library -lc++")
                || log.contains("cannot find -lc++abi") || log.contains("ld.lld: error: unable to find library");
    }

    /** Compiles and runs a tiny C++11 program to prove the whole chain works on this device. */
    public static String selfTest(Toolchain toolchain) {
        try {
            toolchain.ensureRuntimeDirs();
            File source = new File(toolchain.build, "selftest.cpp");
            String code = "#include <cstdio>\n#include <vector>\n#include <algorithm>\nint main(){std::vector<int> v{3,1,2};std::sort(v.begin(),v.end());printf(\"CODEIDE_OK %d %d\\n\", v[0], 42);return 0;}\n";
            java.nio.file.Files.write(source.toPath(), code.getBytes(StandardCharsets.UTF_8));
            Models.Sample sample = new Models.Sample("selftest", "自检", "");
            Outcome outcome = run(toolchain, source, false, java.util.Collections.singletonList(sample), null);
            if (!"DONE".equals(outcome.status)) {
                String log = outcome.compileLog;
                if (log.length() > 600) log = log.substring(log.length() - 600);
                return "自检失败（" + outcome.message + "）：\n" + log;
            }
            Models.SampleResult result = outcome.results.isEmpty() ? null : outcome.results.get(0);
            if (result == null) return "自检失败：没有运行结果";
            String output = result.stdout.trim();
            return "自检" + (output.contains("CODEIDE_OK 1 42") ? "通过" : "异常") + "：" + output;
        } catch (Exception e) {
            return "自检失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    private static final class Exec {
        String stdout = "";
        String stderr = "";
        int exitCode = -1;
        boolean timedOut;
        boolean cancelled;
    }

    private static Exec exec(List<String> command, Toolchain toolchain, File stdin, long timeoutMs, Cancel cancel) {
        Exec result = new Exec();
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(toolchain.build);
        builder.environment().putAll(toolchain.environment());
        if (stdin != null) builder.redirectInput(ProcessBuilder.Redirect.from(stdin));
        Process process;
        try {
            process = builder.start();
        } catch (Exception e) {
            result.exitCode = -1;
            result.stderr = "启动失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return result;
        }
        StreamPump out = new StreamPump(process.getInputStream(), MAX_CAPTURE);
        StreamPump err = new StreamPump(process.getErrorStream(), MAX_CAPTURE);
        Thread outThread = new Thread(out, "codeide-stdout"); outThread.start();
        Thread errThread = new Thread(err, "codeide-stderr"); errThread.start();
        long deadline = System.currentTimeMillis() + timeoutMs;
        try {
            while (true) {
                if (process.waitFor(80, TimeUnit.MILLISECONDS)) { result.exitCode = process.exitValue(); break; }
                if (cancel != null && cancel.cancelled()) { result.cancelled = true; kill(process); break; }
                if (System.currentTimeMillis() > deadline) { result.timedOut = true; kill(process); break; }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); kill(process); result.cancelled = true;
        }
        try { outThread.join(600); errThread.join(600); } catch (InterruptedException ignored) { }
        result.stdout = out.text();
        result.stderr = err.text();
        return result;
    }

    private static void kill(Process process) {
        process.destroy();
        try { if (!process.waitFor(150, TimeUnit.MILLISECONDS)) process.destroyForcibly(); }
        catch (InterruptedException ignored) { process.destroyForcibly(); }
    }

    private static final class StreamPump implements Runnable {
        private final InputStream input;
        private final int limit;
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        StreamPump(InputStream input, int limit) { this.input = input; this.limit = limit; }
        @Override public void run() {
            byte[] chunk = new byte[8192];
            try {
                int count;
                while ((count = input.read(chunk)) > 0) {
                    synchronized (buffer) {
                        if (buffer.size() < limit) buffer.write(chunk, 0, Math.min(count, limit - buffer.size()));
                    }
                }
            } catch (Exception ignored) { }
        }
        String text() {
            synchronized (buffer) {
                String value = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
                if (buffer.size() >= limit) value += "\n… 输出超过 1 MiB，已截断 …";
                return value;
            }
        }
    }
}
