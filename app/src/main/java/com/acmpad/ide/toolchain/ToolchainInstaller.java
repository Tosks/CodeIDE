package com.acmpad.ide.toolchain;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * One-tap installer: fetch the Termux package index from a domestic mirror, resolve the
 * clang closure, download every deb, verify SHA-256 and unpack into the app private usr tree.
 */
public final class ToolchainInstaller {

    public interface Listener {
        void onStage(String message);
        void onProgress(long downloaded, long total, String detail);
        void onLog(String line);
    }

    public static final class Result {
        public boolean ok;
        public String message = "";
        public String mirror = "";
        public int packages;
        public long bytes;
        public long elapsedMs;
        public final List<String> missing = new ArrayList<>();
    }

    private static final String[] ROOTS = {"clang", "libc++", "lld"};

    private ToolchainInstaller() {}

    public static Result install(Toolchain toolchain, int mirrorIndex, Listener listener) {
        Result result = new Result();
        long started = System.currentTimeMillis();
        toolchain.ensureDirs();
        String lastError = "";
        for (int attempt = 0; attempt < RepoIndex.MIRRORS.length; attempt++) {
            int index = (mirrorIndex + attempt) % RepoIndex.MIRRORS.length;
            String label = RepoIndex.MIRRORS[index][0];
            String base = RepoIndex.MIRRORS[index][1];
            try {
                listener.onStage("连接镜像：" + label);
                RepoIndex repo = RepoIndex.load(base, 20000);
                listener.onLog(label + " 索引 " + repo.size() + " 个包");

                List<String> roots = new ArrayList<>();
                for (String root : ROOTS) if (repo.has(root)) roots.add(root);
                if (roots.isEmpty()) throw new IOException("镜像中找不到 clang");

                List<String> missing = new ArrayList<>();
                List<RepoIndex.Pkg> plan = repo.resolve(roots, missing);
                long total = RepoIndex.totalSize(plan);
                result.missing.addAll(missing);
                listener.onLog("需要 " + plan.size() + " 个包，共 " + (total >> 20) + " MiB");
                listener.onStage("下载工具链：" + (total >> 20) + " MiB");

                long done = 0;
                for (RepoIndex.Pkg pkg : plan) {
                    File deb = new File(toolchain.debDir, pkg.name + "_" + pkg.version + "_" + Toolchain.abiName() + ".deb");
                    if (!valid(deb, pkg)) {
                        download(repo.downloadUrl(pkg), deb, pkg, done, total, listener);
                    } else {
                        listener.onLog("已缓存 " + pkg.name);
                    }
                    done += pkg.size;
                    listener.onProgress(done, total, pkg.name);
                }

                listener.onStage("解包到应用私有目录");
                toolchain.clearUsr();
                toolchain.ensureDirs();
                int count = 0;
                for (RepoIndex.Pkg pkg : plan) {
                    File deb = new File(toolchain.debDir, pkg.name + "_" + pkg.version + "_" + Toolchain.abiName() + ".deb");
                    DebExtractor.Stats stats = DebExtractor.extract(deb, toolchain.usr);
                    listener.onLog(pkg.name + " → " + stats);
                    count++;
                }
                toolchain.ensureRuntimeDirs();
                toolchain.createCompatLinks();
                toolchain.writeMarker(label, plan.size());
                // Drop the deb cache, the unpacked tree is what we need.
                toolchain.clearDebCache();

                result.ok = true;
                result.packages = count;
                result.bytes = total;
                result.mirror = label;
                result.elapsedMs = System.currentTimeMillis() - started;
                result.message = "编译环境已就绪：" + count + " 个包，来自" + label;
                return result;
            } catch (Exception e) {
                lastError = label + "：" + describe(e);
                listener.onLog("失败 " + lastError);
            }
        }
        result.ok = false;
        result.elapsedMs = System.currentTimeMillis() - started;
        result.message = "安装失败：" + lastError;
        return result;
    }

    private static String describe(Exception e) {
        String message = e.getMessage();
        if (message == null || message.isEmpty()) message = e.getClass().getSimpleName();
        return message;
    }

    private static boolean valid(File deb, RepoIndex.Pkg pkg) {
        if (!deb.isFile()) return false;
        if (pkg.size > 0 && Math.abs(deb.length() - pkg.size) > 4096) return false;
        if (pkg.sha256.isEmpty()) return true;
        try {
            return pkg.sha256.equalsIgnoreCase(sha256(deb));
        } catch (Exception e) { return false; }
    }

    private static void download(String url, File target, RepoIndex.Pkg pkg, long done, long total, Listener listener) throws IOException {
        File temp = new File(target.getPath() + ".part");
        HttpURLConnection connection = RepoIndex.open(url, 20000);
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (Exception e) { throw new IOException("缺少 SHA-256 支持", e); }
        long received = 0;
        try (InputStream input = new BufferedInputStream(connection.getInputStream(), 1 << 16);
             OutputStream output = new FileOutputStream(temp)) {
            byte[] buffer = new byte[1 << 15];
            long lastReport = 0;
            int count;
            while ((count = input.read(buffer)) > 0) {
                output.write(buffer, 0, count);
                digest.update(buffer, 0, count);
                received += count;
                long now = System.currentTimeMillis();
                if (now - lastReport > 200) {
                    lastReport = now;
                    listener.onProgress(done + received, total, pkg.name);
                }
            }
        } finally {
            connection.disconnect();
        }
        if (pkg.size > 0 && Math.abs(received - pkg.size) > 4096) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new IOException(pkg.name + " 下载不完整：" + received + "/" + pkg.size);
        }
        if (!pkg.sha256.isEmpty()) {
            String actual = toHex(digest.digest());
            if (!pkg.sha256.equalsIgnoreCase(actual)) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
                throw new IOException(pkg.name + " 校验失败");
            }
        }
        //noinspection ResultOfMethodCallIgnored
        target.delete();
        if (!temp.renameTo(target)) throw new IOException("无法写入 " + target.getName());
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new BufferedInputStream(new FileInputStream(file), 1 << 16)) {
            byte[] buffer = new byte[1 << 15];
            int count;
            while ((count = input.read(buffer)) > 0) digest.update(buffer, 0, count);
        }
        return toHex(digest.digest());
    }

    private static String toHex(byte[] data) {
        StringBuilder builder = new StringBuilder(data.length * 2);
        for (byte b : data) builder.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        return builder.toString();
    }
}
