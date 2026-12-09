package com.acmpad.ide;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * A real POSIX shell (Android sh) running inside the app sandbox with the local toolchain on PATH.
 *
 * <p>We deliberately avoid `setsid`: it forks and exits immediately, so the Process handle would
 * already be dead while the real shell keeps running detached. Instead the shell is a direct child,
 * and Ctrl+C / stop walk the /proc process tree (all children share our UID, so signals are allowed).
 */
public final class TerminalSession {

    public interface Listener {
        void onOutput(String text);
        void onExit(int code);
    }

    private Process process;
    private OutputStream stdin;
    private Thread reader;
    private volatile boolean running;
    private long pid = -1;

    public boolean alive() { return running && process != null && process.isAlive(); }
    public long pid() { return pid; }

    public boolean start(File cwd, Map<String, String> environment, Listener listener) {
        stop();
        try {
            ProcessBuilder builder = new ProcessBuilder("/system/bin/sh");
            builder.directory(cwd);
            builder.redirectErrorStream(true);
            builder.environment().putAll(environment);
            builder.environment().put("PS1", "");
            process = builder.start();
            pid = pidOf(process);
            stdin = process.getOutputStream();
            running = true;
            final Process current = process;
            reader = new Thread(() -> pump(current, listener), "codeide-term");
            reader.setDaemon(true);
            reader.start();
            writeRaw("export PS1=''\n");
            writeRaw("cd '" + cwd.getAbsolutePath() + "'\n");
            return true;
        } catch (Exception e) {
            running = false;
            if (listener != null) listener.onOutput("无法启动 shell：" + message(e) + "\n");
            return false;
        }
    }

    private void pump(Process current, Listener listener) {
        try (BufferedReader source = new BufferedReader(new InputStreamReader(current.getInputStream(), StandardCharsets.UTF_8), 1 << 13)) {
            char[] buffer = new char[4096];
            int count;
            while ((count = source.read(buffer)) > 0) {
                if (listener != null) listener.onOutput(new String(buffer, 0, count));
            }
        } catch (IOException ignored) { }
        running = false;
        int code = -1;
        try { if (current.waitFor(300, TimeUnit.MILLISECONDS)) code = current.exitValue(); } catch (InterruptedException ignored) { }
        if (listener != null) listener.onExit(code);
    }

    public void writeRaw(String text) {
        if (stdin == null) return;
        try {
            stdin.write(text.getBytes(StandardCharsets.UTF_8));
            stdin.flush();
        } catch (IOException ignored) { }
    }

    /** Sends a command line, then asks the shell to report its working directory. */
    public void exec(String command) {
        writeRaw(command + "\n");
        writeRaw("printf '\\n@@PWD@@%s@@\\n' \"$PWD\"\n");
    }

    /** SIGINT the running child program, or the shell itself when it is idle. */
    public void interrupt() {
        long child = firstChild(pid);
        long target = child > 0 ? child : pid;
        if (target > 0) {
            try { android.os.Process.sendSignal((int) target, 2); } catch (Exception ignored) { }
        }
        writeRaw("\n");
    }

    public void stop() {
        running = false;
        killTree(pid, 0);
        if (process != null) {
            try { process.destroy(); } catch (Exception ignored) { }
            try { if (!process.waitFor(200, TimeUnit.MILLISECONDS)) process.destroyForcibly(); } catch (Exception ignored) { }
            process = null;
        }
        stdin = null;
        pid = -1;
    }

    private static void killTree(long target, int depth) {
        if (target <= 0 || depth > 6) return;
        for (long child : childrenOf(target)) killTree(child, depth + 1);
        try { android.os.Process.sendSignal((int) target, 9); } catch (Exception ignored) { }
        try { android.os.Process.killProcess((int) target); } catch (Exception ignored) { }
    }

    private static long firstChild(long parent) {
        List<Long> children = childrenOf(parent);
        return children.isEmpty() ? -1 : children.get(0);
    }

    /** Scans /proc for direct children; the shell only ever has a handful. */
    private static List<Long> childrenOf(long parent) {
        List<Long> result = new ArrayList<>();
        if (parent <= 0) return result;
        File[] entries = new File("/proc").listFiles();
        if (entries == null) return result;
        for (File entry : entries) {
            String name = entry.getName();
            if (name.isEmpty() || !Character.isDigit(name.charAt(0))) continue;
            long childPid;
            try { childPid = Long.parseLong(name); } catch (Exception e) { continue; }
            if (statField(childPid, 1) == parent) result.add(childPid);
        }
        return result;
    }

    /** Reads a field of /proc/<pid>/stat: 1 = ppid, 2 = pgrp. */
    private static long statField(long target, int index) {
        try {
            byte[] data = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("/proc/" + target + "/stat"));
            String stat = new String(data, StandardCharsets.UTF_8);
            int close = stat.lastIndexOf(')');
            if (close < 0) return -1;
            String[] fields = stat.substring(close + 2).split(" ");
            return fields.length > index ? Long.parseLong(fields[index]) : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private static long pidOf(Process process) {
        try {
            java.lang.reflect.Field field = process.getClass().getDeclaredField("pid");
            field.setAccessible(true);
            Object value = field.get(process);
            if (value instanceof Number) return ((Number) value).longValue();
        } catch (Exception ignored) { }
        return -1;
    }

    private static String message(Exception e) {
        String text = e.getMessage();
        return text == null || text.isEmpty() ? e.getClass().getSimpleName() : text;
    }
}
