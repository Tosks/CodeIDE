package com.acmpad.ide.toolchain;

import org.tukaani.xz.XZInputStream;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

/**
 * Minimal Debian package extractor: ar container + tar payload (xz/gz/plain).
 * Termux packages store everything under data/data/com.termux/files/usr, that
 * prefix is stripped so the payload lands in this app's private usr directory.
 */
public final class DebExtractor {
    private static final String TERMUX_PREFIX = "data/data/com.termux/files/usr/";
    private static final int BLOCK = 512;

    public static final class Stats {
        public int files, dirs, links, skipped;
        public long bytes;
        public String toString() { return files + " files, " + dirs + " dirs, " + links + " links, " + skipped + " skipped, " + (bytes >> 20) + " MiB"; }
    }

    private DebExtractor() {}

    public static Stats extract(File deb, File usr) throws IOException {
        try (InputStream raw = new BufferedInputStream(new FileInputStream(deb), 1 << 16)) {
            byte[] magic = new byte[8];
            if (readFully(raw, magic) != 8 || !new String(magic, StandardCharsets.US_ASCII).equals("!<arch>\n"))
                throw new IOException("不是有效的 deb 包");
            byte[] header = new byte[60];
            while (true) {
                int read = readFully(raw, header);
                if (read == 0) break;
                if (read < 60) throw new IOException("deb 头被截断");
                String name = new String(header, 0, 16, StandardCharsets.US_ASCII).trim().replaceAll("/$", "");
                long size = parseDecimal(new String(header, 48, 10, StandardCharsets.US_ASCII));
                if (name.startsWith("data.tar")) {
                    InputStream payload = name.endsWith(".xz") ? new XZInputStream(raw)
                            : name.endsWith(".gz") ? new GZIPInputStream(raw) : raw;
                    Stats stats = extractTar(payload, usr);
                    return stats;
                }
                skipFully(raw, size + (size & 1));
            }
        }
        throw new IOException("deb 内没有 data.tar 载荷");
    }

    private static Stats extractTar(InputStream in, File usr) throws IOException {
        Stats stats = new Stats();
        byte[] header = new byte[BLOCK];
        String pendingName = null;
        String pendingPaxPath = null;
        while (true) {
            int read = readFully(in, header);
            if (read == 0) break;
            if (read < BLOCK) throw new IOException("tar 头被截断");
            boolean zero = true;
            for (byte b : header) if (b != 0) { zero = false; break; }
            if (zero) break;
            String name = cString(header, 0, 100);
            long size = parseNumber(cString(header, 124, 12).trim());
            char type = (char) (header[156] == 0 ? '0' : header[156]);
            String linkName = cString(header, 157, 100);
            long mode = parseNumber(cString(header, 100, 8));
            String prefix = cString(header, 345, 155);
            if (!prefix.isEmpty() && type != 'L' && type != 'K') name = prefix + "/" + name;
            if (pendingName != null && type != 'L') { name = pendingName; pendingName = null; }
            if (pendingPaxPath != null && type != 'x' && type != 'g') { name = pendingPaxPath; pendingPaxPath = null; }

            if (type == 'L' || type == 'K') {
                byte[] body = readBody(in, size);
                String value = cString(body, 0, body.length);
                if (type == 'L') pendingName = value; else linkName = value;
                continue;
            }
            if (type == 'x' || type == 'g') {
                byte[] body = readBody(in, size);
                pendingPaxPath = paxPath(body);
                continue;
            }
            if (type == '5') {
                File dir = target(usr, name);
                if (dir != null) {
                    if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("无法创建目录 " + dir);
                    stats.dirs++;
                } else stats.skipped++;
                continue;
            }
            if (type == '2') {
                File link = target(usr, name);
                if (link == null) { stats.skipped++; continue; }
                File parent = link.getParentFile();
                if (parent != null) parent.mkdirs();
                deleteQuietly(link);
                try {
                    java.nio.file.Files.createSymbolicLink(link.toPath(), java.nio.file.Paths.get(linkName));
                    stats.links++;
                } catch (Exception e) { stats.skipped++; }
                continue;
            }
            if (type == '1') {
                File link = target(usr, name);
                File source = target(usr, linkName);
                if (link == null || source == null || !source.isFile()) { stats.skipped++; continue; }
                File parent = link.getParentFile();
                if (parent != null) parent.mkdirs();
                deleteQuietly(link);
                java.nio.file.Files.copy(source.toPath(), link.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                stats.files++;
                continue;
            }
            if (type != '0' && type != '7') { skipFully(in, size + padding(size)); stats.skipped++; continue; }

            File file = target(usr, name);
            if (file == null) { skipFully(in, size + padding(size)); stats.skipped++; continue; }
            File parent = file.getParentFile();
            if (parent != null) parent.mkdirs();
            deleteQuietly(file);
            long written = copyExact(in, file, size);
            stats.bytes += written;
            stats.files++;
            skipFully(in, padding(size));
            applyMode(file, mode);
        }
        return stats;
    }

    private static long copyExact(InputStream in, File file, long size) throws IOException {
        try (OutputStream out = new java.io.BufferedOutputStream(new FileOutputStream(file), 1 << 16)) {
            byte[] buffer = new byte[1 << 16];
            long left = size;
            while (left > 0) {
                int want = (int) Math.min(buffer.length, left);
                int count = in.read(buffer, 0, want);
                if (count < 0) throw new IOException("tar 数据被截断");
                out.write(buffer, 0, count);
                left -= count;
            }
            return size;
        }
    }

    private static byte[] readBody(InputStream in, long size) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(size, 1 << 20));
        byte[] buffer = new byte[8192];
        long left = size;
        while (left > 0) {
            int count = in.read(buffer, 0, (int) Math.min(buffer.length, left));
            if (count < 0) break;
            out.write(buffer, 0, count);
            left -= count;
        }
        skipFully(in, padding(size));
        return out.toByteArray();
    }

    private static long padding(long size) { long rest = size % BLOCK; return rest == 0 ? 0 : BLOCK - rest; }

    private static String paxPath(byte[] body) {
        String text = new String(body, StandardCharsets.UTF_8);
        for (String record : text.split("\n")) {
            int space = record.indexOf(' ');
            if (space <= 0) continue;
            String key = record.substring(0, space);
            if (key.equals("path") || key.startsWith("path=")) {
                int eq = record.indexOf('=');
                if (eq > 0) return record.substring(eq + 1);
            }
        }
        return null;
    }

    private static File target(File usr, String name) {
        String clean = name;
        while (clean.startsWith("./")) clean = clean.substring(2);
        if (clean.startsWith("/")) clean = clean.substring(1);
        if (clean.equals("data") || clean.equals("data/data") || clean.equals("data/data/com.termux")
                || clean.equals("data/data/com.termux/files") || clean.isEmpty()) return null;
        if (!clean.startsWith(TERMUX_PREFIX)) return null;
        String relative = clean.substring(TERMUX_PREFIX.length());
        if (relative.isEmpty()) return null;
        for (String part : relative.split("/")) if (part.equals("..")) return null;
        return new File(usr, relative);
    }

    private static void applyMode(File file, long mode) {
        File parent = file.getParentFile();
        boolean inBin = parent != null && parent.getName().equals("bin");
        boolean executable = (mode & 0111) != 0 || inBin;
        if (executable) file.setExecutable(true, false);
    }

    private static void deleteQuietly(File file) {
        if (!file.exists()) return;
        if (file.isDirectory()) return;
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static String cString(byte[] data, int offset, int length) {
        int end = offset;
        while (end < offset + length && end < data.length && data[end] != 0) end++;
        return new String(data, offset, end - offset, StandardCharsets.UTF_8);
    }

    private static long parseDecimal(String value) throws IOException {
        String text = value.trim();
        if (text.isEmpty()) return 0;
        try { return Long.parseLong(text); }
        catch (NumberFormatException e) { throw new IOException("无法解析 deb 长度字段: " + value); }
    }

    private static long parseNumber(String value) throws IOException {
        String text = value.trim();
        if (text.isEmpty()) return 0;
        try {
            return Long.parseLong(text, 8);
        } catch (NumberFormatException e) {
            throw new IOException("无法解析 tar 数字字段: " + value);
        }
    }

    private static int readFully(InputStream in, byte[] buffer) throws IOException {
        int total = 0;
        while (total < buffer.length) {
            int count = in.read(buffer, total, buffer.length - total);
            if (count < 0) break;
            total += count;
        }
        return total;
    }

    private static void skipFully(InputStream in, long count) throws IOException {
        long left = count;
        byte[] scratch = new byte[8192];
        while (left > 0) {
            int read = in.read(scratch, 0, (int) Math.min(scratch.length, left));
            if (read < 0) return;
            left -= read;
        }
    }
}
