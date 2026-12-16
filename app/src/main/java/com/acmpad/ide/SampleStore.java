package com.acmpad.ide;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SampleStore {
    private final SharedPreferences prefs;

    public SampleStore(Context context) {
        prefs = context.getSharedPreferences("acm_pad_java", Context.MODE_PRIVATE);
    }

    public List<Models.Sample> loadSamples() {
        String raw = prefs.getString("samples", null);
        if (raw != null) {
            try {
                JSONArray array = new JSONArray(raw);
                List<Models.Sample> samples = new ArrayList<>();
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.getJSONObject(i);
                    samples.add(new Models.Sample(item.getString("id"), item.getString("name"), item.getString("input"),
                            item.optString("expected", "")));
                }
                if (!samples.isEmpty()) return samples;
            } catch (Exception ignored) {}
        }
        List<Models.Sample> defaults = new ArrayList<>();
        defaults.add(new Models.Sample("sample1", "样例 1", "5\n3 1 4 1 5\n", "1 1 3 4 5\n"));
        defaults.add(new Models.Sample("sample2", "样例 2", "6\n9 2 7 2 8 0\n", "0 2 2 7 8 9\n"));
        saveSamples(defaults);
        return defaults;
    }

    public void saveSamples(List<Models.Sample> samples) {
        JSONArray array = new JSONArray();
        try {
            for (Models.Sample sample : samples) {
                JSONObject item = new JSONObject();
                item.put("id", sample.id); item.put("name", sample.name); item.put("input", sample.input);
                item.put("expected", sample.expected == null ? "" : sample.expected);
                array.put(item);
            }
        } catch (Exception ignored) {}
        prefs.edit().putString("samples", array.toString()).apply();
    }

    public Models.Sample newSample(int number) {
        return new Models.Sample(UUID.randomUUID().toString().replace("-", "").substring(0, 12), "样例 " + number, "", "");
    }
    public String workspace() { return prefs.getString("workspace", null); }
    public void workspace(String uri) { prefs.edit().putString("workspace", uri).apply(); }
    public float fontSize() { return Math.max(10, Math.min(30, prefs.getFloat("fontSize", 15))); }
    public void fontSize(float size) { prefs.edit().putFloat("fontSize", size).apply(); }
    /** Remembered symbol bar state; until the user toggles it, the default follows the layout. */
    public boolean symbolBarVisible(boolean fallback) { return prefs.getBoolean("symbolBar", fallback); }
    public void saveSymbolBar(boolean visible) { prefs.edit().putBoolean("symbolBar", visible).apply(); }

    /** 0 = 跟随系统, 1 = 深色, 2 = 浅色。 */
    public int themeMode() { return prefs.getInt("themeMode", 0); }
    public void themeMode(int mode) { prefs.edit().putInt("themeMode", mode).apply(); }
    public boolean lineNumbers() { return prefs.getBoolean("lineNumbers", true); }
    public void lineNumbers(boolean show) { prefs.edit().putBoolean("lineNumbers", show).apply(); }
    public boolean wordWrap() { return prefs.getBoolean("wordWrap", false); }
    public void wordWrap(boolean wrap) { prefs.edit().putBoolean("wordWrap", wrap).apply(); }
}
