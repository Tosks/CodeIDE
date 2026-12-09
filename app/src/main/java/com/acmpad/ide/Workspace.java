package com.acmpad.ide;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;
import androidx.documentfile.provider.DocumentFile;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public final class Workspace {
    private static final int MAX_OUTPUT = 1024 * 1024;
    private static final Pattern FILE_NAME = Pattern.compile("[A-Za-z0-9_.-]+\\.(c|cc|cpp|cxx|h|hpp)");
    private static final String DEFAULT_CPP = "#include <iostream>\n#include <vector>\n#include <algorithm>\nusing namespace std;\n\nint main() {\n    ios::sync_with_stdio(false);\n    cin.tie(nullptr);\n    int n;\n    if (!(cin >> n)) return 0;\n    vector<int> a(n);\n    for (int &x : a) cin >> x;\n    sort(a.begin(), a.end());\n    for (int i = 0; i < n; ++i) {\n        if (i) cout << ' ';\n        cout << a[i];\n    }\n    cout << '\\n';\n    return 0;\n}\n";

    private final Context context;
    private DocumentFile root;
    public String path = "";
    public String name = "";

    public Workspace(Context context) { this.context = context.getApplicationContext(); }

    public List<Models.SourceFile> openTree(Uri uri) throws Exception {
        String documentId = DocumentsContract.getTreeDocumentId(uri);
        if (!documentId.startsWith("primary:")) throw new IllegalArgumentException("请选择内部存储目录，例如 Documents/CodeIDE");
        DocumentFile selected = DocumentFile.fromTreeUri(context, uri);
        if (selected == null || !selected.canWrite()) throw new IllegalArgumentException("目录不可写，请重新授权");
        root = selected;
        name = selected.getName() == null ? "CodeIDE" : selected.getName();
        path = "/storage/emulated/0/" + Uri.decode(documentId.substring("primary:".length()));
        if (findByName(listFiles(), "main.cpp") == null) createFile("main.cpp", DEFAULT_CPP);
        return listFiles();
    }

    public List<Models.SourceFile> listFiles() {
        List<Models.SourceFile> result = new ArrayList<>();
        if (root != null) visit(root, "", 0, result);
        return result;
    }

    private void visit(DocumentFile directory, String prefix, int depth, List<Models.SourceFile> result) {
        if (depth > 5) return;
        DocumentFile[] children = directory.listFiles();
        java.util.Arrays.sort(children, Comparator.comparing(DocumentFile::isDirectory).reversed().thenComparing(f -> f.getName() == null ? "" : f.getName()));
        for (DocumentFile item : children) {
            String itemName = item.getName();
            if (itemName == null || itemName.equals(".codeide")) continue;
            String relative = prefix.isEmpty() ? itemName : prefix + "/" + itemName;
            if (item.isDirectory()) visit(item, relative, depth + 1, result);
            else if (isSource(itemName)) result.add(new Models.SourceFile(item.getUri(), itemName, relative));
        }
    }

    public String read(Uri uri) throws Exception {
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) return "";
            return readAll(input);
        }
    }

    public void write(Uri uri, String content) throws Exception {
        try (java.io.OutputStream output = context.getContentResolver().openOutputStream(uri, "wt")) {
            if (output == null) throw new IllegalStateException("无法写入文件");
            OutputStreamWriter writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
            writer.write(content); writer.flush();
        }
    }

    public Models.SourceFile createFile(String fileName, String content) throws Exception {
        if (!FILE_NAME.matcher(fileName).matches()) throw new IllegalArgumentException("文件名须以 c/cpp/cc/cxx/h/hpp 结尾，且不能包含路径");
        if (root == null) throw new IllegalStateException("尚未选择工作区");
        if (root.findFile(fileName) != null) throw new IllegalArgumentException("同名文件已存在");
        DocumentFile created = root.createFile("application/octet-stream", fileName);
        if (created == null) throw new IllegalStateException("系统未能创建文件");
        if (!content.isEmpty()) write(created.getUri(), content);
        return new Models.SourceFile(created.getUri(), created.getName() == null ? fileName : created.getName(), created.getName() == null ? fileName : created.getName());
    }

    public String directPath(Models.SourceFile file) { return path + "/" + file.relativePath; }

    public Models.RunSession createRunSession(List<Models.Sample> samples) throws Exception {
        if (root == null) throw new IllegalStateException("尚未选择工作区");
        DocumentFile runtime = directory(root, ".codeide");
        String id = "run-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        DocumentFile session = runtime.createDirectory(id);
        if (session == null) throw new IllegalStateException("无法创建运行目录");
        DocumentFile inputs = session.createDirectory("inputs");
        if (inputs == null || session.createDirectory("outputs") == null) throw new IllegalStateException("无法创建输入输出目录");
        StringBuilder manifest = new StringBuilder();
        for (Models.Sample sample : samples) manifest.append(sample.id).append('\t').append(sample.name.replace('\t', ' ')).append('\n');
        child(session, "manifest.tsv", manifest.toString());
        child(session, "status.properties", "state=PREPARING\nmessage=等待 Termux 接收任务\n");
        for (Models.Sample sample : samples) child(inputs, sample.id + ".in", sample.input);
        return new Models.RunSession(id, path + "/.codeide/" + id);
    }

    public Models.RunSnapshot readRunSnapshot(String id, List<Models.Sample> knownSamples) throws Exception {
        Models.RunSnapshot snapshot = new Models.RunSnapshot();
        DocumentFile session = root == null ? null : root.findFile(".codeide") == null ? null : root.findFile(".codeide").findFile(id);
        if (session == null) return snapshot;
        Map<String, String> properties = properties(session.findFile("status.properties"));
        snapshot.status = properties.getOrDefault("state", "PREPARING");
        snapshot.message = properties.getOrDefault("message", "正在运行");
        snapshot.compileLog = limited(session.findFile("compile.log"));
        DocumentFile resultFile = session.findFile("results.tsv");
        Map<String, Models.SampleResult> results = new HashMap<>();
        if (resultFile != null) {
            String text = limited(resultFile);
            for (String line : text.split("\\n")) {
                String[] columns = line.split("\\t");
                if (columns.length < 5) continue;
                DocumentFile outputs = session.findFile("outputs");
                String stdout = outputs == null ? "" : limited(outputs.findFile(columns[0] + ".out"));
                String stderr = outputs == null ? "" : limited(outputs.findFile(columns[0] + ".err"));
                Models.SampleResult result = new Models.SampleResult(columns[0], columns[1], columns[4], parseInt(columns[2]), parseLong(columns[3]), stdout, stderr);
                results.put(result.sampleId, result);
            }
        }
        for (Models.Sample sample : knownSamples) if (results.containsKey(sample.id)) snapshot.results.add(results.get(sample.id));
        return snapshot;
    }

    private Map<String, String> properties(DocumentFile file) throws Exception {
        Map<String, String> result = new HashMap<>();
        for (String line : limited(file).split("\\n")) {
            int index = line.indexOf('=');
            if (index > 0) result.put(line.substring(0, index), line.substring(index + 1));
        }
        return result;
    }

    private DocumentFile directory(DocumentFile parent, String childName) {
        DocumentFile existing = parent.findFile(childName);
        return existing != null && existing.isDirectory() ? existing : parent.createDirectory(childName);
    }

    private void child(DocumentFile parent, String childName, String content) throws Exception {
        DocumentFile child = parent.findFile(childName);
        if (child == null) child = parent.createFile("application/octet-stream", childName);
        if (child == null) throw new IllegalStateException("无法创建 " + childName);
        write(child.getUri(), content);
    }

    private String limited(DocumentFile file) throws Exception {
        if (file == null) return "";
        try (InputStream input = context.getContentResolver().openInputStream(file.getUri())) {
            if (input == null) return "";
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            while (output.size() < MAX_OUTPUT) {
                int count = input.read(buffer, 0, Math.min(buffer.length, MAX_OUTPUT - output.size()));
                if (count < 0) break;
                output.write(buffer, 0, count);
            }
            boolean truncated = input.read() >= 0;
            return output.toString(StandardCharsets.UTF_8.name()) + (truncated ? "\n… 输出超过 1 MiB，已截断 …" : "");
        }
    }

    private static String readAll(InputStream input) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        StringBuilder result = new StringBuilder(); char[] buffer = new char[8192]; int count;
        while ((count = reader.read(buffer)) >= 0) result.append(buffer, 0, count);
        return result.toString();
    }
    private static int parseInt(String value) { try { return Integer.parseInt(value); } catch (Exception e) { return -1; } }
    private static long parseLong(String value) { try { return Long.parseLong(value); } catch (Exception e) { return 0; } }
    private static Models.SourceFile findByName(List<Models.SourceFile> files, String name) { for (Models.SourceFile f : files) if (f.name.equals(name)) return f; return null; }
    private static boolean isSource(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) return false;
        String ext = name.substring(dot + 1).toLowerCase();
        return ext.matches("c|cc|cpp|cxx|h|hpp");
    }
}
