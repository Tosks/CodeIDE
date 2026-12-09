package com.acmpad.ide.toolchain;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Local clang toolchain unpacked into the app private directory. */
public final class Toolchain {

    public final File root;
    public final File usr;
    public final File debDir;
    public final File home;
    public final File tmp;
    public final File build;

    public Toolchain(Context context) {
        root = new File(context.getFilesDir(), "toolchain");
        usr = new File(root, "usr");
        debDir = new File(root, "debs");
        home = new File(root, "home");
        tmp = new File(root, "tmp");
        build = new File(root, "build");
    }

    public static String abiName() { return RepoIndex.abiDirectory().substring("binary-".length()); }

    public static String targetTriple() {
        String abi = abiName();
        if (abi.equals("aarch64")) return "aarch64-linux-android24";
        if (abi.equals("arm")) return "armv7a-linux-androideabi24";
        if (abi.equals("x86_64")) return "x86_64-linux-android24";
        return "i686-linux-android24";
    }

    public void ensureDirs() {
        //noinspection ResultOfMethodCallIgnored
        root.mkdirs(); debDir.mkdirs();
    }

    public void ensureRuntimeDirs() {
        //noinspection ResultOfMethodCallIgnored
        usr.mkdirs(); home.mkdirs(); tmp.mkdirs(); build.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        new File(usr, "tmp").mkdirs();
        //noinspection ResultOfMethodCallIgnored
        new File(usr, "var").mkdirs();
        //noinspection ResultOfMethodCallIgnored
        new File(usr, "etc").mkdirs();
        // Idempotent: also repairs toolchains installed by earlier builds that lacked the mirrors.
        createCompatLinks();
        installUniversalHeader();
    }

    /**
     * Termux's clang hardcodes {@code <sysroot>/usr/include}, {@code <sysroot>/usr/lib} and
     * {@code <sysroot>/usr/include/c++/v1}. Our prefix is {@code toolchain/usr}, so those resolve to
     * {@code toolchain/usr/usr/...}. Mirror the two sub-directories with sibling symlinks instead of
     * guessing every search flag, and alias libc++.so to the shared runtime the package ships.
     */
    public void createCompatLinks() {
        File lib = new File(usr, "lib");
        //noinspection ResultOfMethodCallIgnored
        lib.mkdirs();
        File mirror = new File(usr, "usr");
        //noinspection ResultOfMethodCallIgnored
        mirror.mkdirs();
        link(new File(mirror, "include"), "../include");
        link(new File(mirror, "lib"), "../lib");
        link(new File(mirror, "bin"), "../bin");
        File shared = new File(lib, "libc++_shared.so");
        if (!shared.isFile()) return;
        link(new File(lib, "libc++.so"), "libc++_shared.so");
        link(new File(lib, "libc++abi.so"), "libc++_shared.so");
    }

    /**
     * Writes clang's missing {@code <bits/stdc++.h>} ("万能头") into the sysroot. Runs on every launch
     * so an already installed toolchain picks it up without reinstalling.
     */
    public void installUniversalHeader() {
        File header = new File(usr, UniversalHeader.RELATIVE_PATH);
        try {
            if (header.isFile() && header.length() == UniversalHeader.CONTENT.getBytes(StandardCharsets.UTF_8).length) return;
            File parent = header.getParentFile();
            if (parent != null) parent.mkdirs();
            java.nio.file.Files.write(header.toPath(), UniversalHeader.CONTENT.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }

    private static void link(File target, String relative) {
        if (target.exists()) return;
        try { java.nio.file.Files.createSymbolicLink(target.toPath(), java.nio.file.Paths.get(relative)); }
        catch (Exception ignored) { }
    }

    public void clearUsr() { deleteTree(usr); }

    public void clearDebCache() { deleteTree(debDir); }

    public File binary(String name) { return new File(new File(usr, "bin"), name); }

    public File clang(boolean c) { return binary(c ? "clang" : "clang++"); }

    public boolean installed() {
        File clang = binary("clang");
        return clang.isFile() && new File(usr, "lib").isDirectory();
    }

    public String marker() {
        File marker = new File(usr, ".acmpad-toolchain");
        if (!marker.isFile()) return "";
        try {
            byte[] data = java.nio.file.Files.readAllBytes(marker.toPath());
            return new String(data, StandardCharsets.UTF_8).trim();
        } catch (Exception e) { return ""; }
    }

    public void writeMarker(String mirror, int packages) {
        String text = "version=1\nabi=" + abiName() + "\nmirror=" + mirror + "\npackages=" + packages + "\n";
        try {
            java.nio.file.Files.write(new File(usr, ".acmpad-toolchain").toPath(), text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }

    public Map<String, String> environment() {
        Map<String, String> env = new HashMap<>();
        String prefix = usr.getAbsolutePath();
        env.put("PREFIX", prefix);
        env.put("HOME", home.getAbsolutePath());
        env.put("TMPDIR", tmp.getAbsolutePath());
        env.put("PATH", prefix + "/bin:/system/bin:/system/xbin:/sbin");
        env.put("LD_LIBRARY_PATH", prefix + "/lib");
        env.put("LANG", "C.UTF-8");
        env.put("LC_ALL", "C.UTF-8");
        env.put("TERM", "xterm-256color");
        env.put("SHELL", "/system/bin/sh");
        env.put("ANDROID_DATA", "/data");
        env.put("ANDROID_ROOT", "/system");
        return env;
    }

    /** Runs `clang --version` to prove the toolchain really executes in this app sandbox. */
    public String probeVersion() {
        if (!installed()) return "";
        ProcessBuilder builder = new ProcessBuilder(binary("clang").getAbsolutePath(), "--version");
        builder.directory(build);
        builder.redirectErrorStream(true);
        builder.environment().putAll(environment());
        try {
            Process process = builder.start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                    if (output.length() > 4096) break;
                }
            }
            if (!process.waitFor(15, TimeUnit.SECONDS)) { process.destroyForcibly(); return "clang 启动超时"; }
            String text = output.toString().trim();
            if (process.exitValue() != 0) return "clang 退出码 " + process.exitValue() + "：" + text;
            int newline = text.indexOf('\n');
            return newline > 0 ? text.substring(0, newline) : text;
        } catch (Exception e) {
            String message = e.getMessage();
            return "无法执行 clang：" + (message == null ? e.getClass().getSimpleName() : message);
        }
    }

    public long sizeOnDisk() {
        return size(usr);
    }

    private static long size(File file) {
        if (file == null || !file.exists()) return 0;
        if (file.isFile()) return file.length();
        long total = 0;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) total += size(child);
        return total;
    }

    public static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        try { if (java.nio.file.Files.isSymbolicLink(file.toPath())) { file.delete(); return; } } catch (Exception ignored) { }
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
