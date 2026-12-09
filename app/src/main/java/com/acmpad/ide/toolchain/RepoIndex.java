package com.acmpad.ide.toolchain;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/** Reads a Termux APT repository index (Packages.gz) and resolves a dependency closure. */
public final class RepoIndex {

    public static final class Pkg {
        public String name = "";
        public String version = "";
        public String filename = "";
        public String depends = "";
        public String preDepends = "";
        public String sha256 = "";
        public long size;
        public String toString() { return name + " " + version + " (" + (size >> 20) + " MiB)"; }
    }

    /** Domestic mirrors first, official Termux repository as last resort. */
    public static final String[][] MIRRORS = {
            {"清华 TUNA", "https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main"},
            {"中科大 USTC", "https://mirrors.ustc.edu.cn/termux/apt/termux-main"},
            {"北外 BFSU", "https://mirrors.bfsu.edu.cn/termux/apt/termux-main"},
            {"Termux 官方", "https://packages.termux.dev/apt/termux-main"}
    };

    private final Map<String, Pkg> packages = new LinkedHashMap<>();
    public final String baseUrl;

    private RepoIndex(String baseUrl) { this.baseUrl = baseUrl; }

    public static String abiDirectory() {
        String[] abis = android.os.Build.SUPPORTED_ABIS;
        String primary = abis.length > 0 ? abis[0] : "arm64-v8a";
        if (primary.startsWith("arm64")) return "binary-aarch64";
        if (primary.startsWith("armeabi")) return "binary-arm";
        if (primary.equals("x86_64")) return "binary-x86_64";
        return "binary-i686";
    }

    public static RepoIndex load(String baseUrl, int timeoutMs) throws IOException {
        return load(baseUrl, abiDirectory(), timeoutMs);
    }

    public static RepoIndex load(String baseUrl, String abiDir, int timeoutMs) throws IOException {
        String url = baseUrl + "/dists/stable/main/" + abiDir + "/Packages.gz";
        HttpURLConnection connection = open(url, timeoutMs);
        try (InputStream raw = connection.getInputStream();
             GZIPInputStream gzip = new GZIPInputStream(new java.io.BufferedInputStream(raw, 1 << 15), 1 << 15);
             BufferedReader reader = new BufferedReader(new InputStreamReader(gzip, StandardCharsets.UTF_8))) {
            RepoIndex index = new RepoIndex(baseUrl);
            Pkg current = new Pkg();
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (!current.name.isEmpty()) index.packages.put(current.name, current);
                    current = new Pkg();
                    continue;
                }
                if (line.charAt(0) == ' ' || line.charAt(0) == '\t') continue;
                int colon = line.indexOf(':');
                if (colon <= 0) continue;
                String key = line.substring(0, colon);
                String value = line.substring(colon + 1).trim();
                switch (key) {
                    case "Package": current.name = value; break;
                    case "Version": current.version = value; break;
                    case "Filename": current.filename = value; break;
                    case "Depends": current.depends = value; break;
                    case "Pre-Depends": current.preDepends = value; break;
                    case "SHA256": current.sha256 = value; break;
                    case "Size": current.size = parseLong(value); break;
                    default: break;
                }
            }
            if (!current.name.isEmpty()) index.packages.put(current.name, current);
            if (index.packages.isEmpty()) throw new IOException("软件源索引为空");
            return index;
        } finally {
            connection.disconnect();
        }
    }

    public int size() { return packages.size(); }

    public boolean has(String name) { return packages.containsKey(name); }

    /** Breadth-first dependency resolution; missing packages are reported, not fatal. */
    public List<Pkg> resolve(List<String> roots, List<String> missing) {
        Set<String> seen = new LinkedHashSet<>();
        List<Pkg> ordered = new ArrayList<>();
        Deque<String> queue = new ArrayDeque<>(roots);
        while (!queue.isEmpty()) {
            String name = queue.poll();
            if (name.isEmpty() || seen.contains(name)) continue;
            Pkg pkg = packages.get(name);
            if (pkg == null) { if (missing != null) missing.add(name); seen.add(name); continue; }
            seen.add(name);
            ordered.add(pkg);
            for (String dependency : splitDependencies(pkg.preDepends)) queue.add(dependency);
            for (String dependency : splitDependencies(pkg.depends)) queue.add(dependency);
        }
        return ordered;
    }

    public static long totalSize(List<Pkg> pkgs) { long total = 0; for (Pkg pkg : pkgs) total += pkg.size; return total; }

    public String downloadUrl(Pkg pkg) { return baseUrl + "/" + pkg.filename; }

    static List<String> splitDependencies(String value) {
        List<String> names = new ArrayList<>();
        if (value == null || value.isEmpty()) return names;
        for (String part : value.split(",")) {
            String token = part.trim();
            if (token.isEmpty()) continue;
            int alternative = token.indexOf('|');
            if (alternative > 0) token = token.substring(0, alternative).trim();
            int cut = token.length();
            for (int i = 0; i < token.length(); i++) {
                char c = token.charAt(i);
                if (c == ' ' || c == '(' || c == ':') { cut = i; break; }
            }
            String name = token.substring(0, cut).trim();
            if (!name.isEmpty()) names.add(name);
        }
        return names;
    }

    static HttpURLConnection open(String url, int timeoutMs) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(timeoutMs);
        connection.setReadTimeout(timeoutMs * 2);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "ACMPad/1.2 (Android)");
        int code = connection.getResponseCode();
        if (code != 200) {
            connection.disconnect();
            throw new IOException("HTTP " + code + " " + url);
        }
        return connection;
    }

    private static long parseLong(String value) {
        try { return Long.parseLong(value.trim()); } catch (Exception e) { return 0; }
    }
}
