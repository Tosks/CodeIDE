package com.acmpad.ide;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

public final class TermuxRunner {
    private final Context context;
    public TermuxRunner(Context context) { this.context = context.getApplicationContext(); }

    public boolean isInstalled() {
        try { context.getPackageManager().getPackageInfo("com.termux", 0); return true; }
        catch (PackageManager.NameNotFoundException e) { return false; }
    }

    public void run(Models.RunSession session, String sourcePath, String language) throws Exception {
        String script;
        try (java.io.InputStream input = context.getAssets().open("runner.sh");
             java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(input))) {
            StringBuilder text = new StringBuilder(); String line;
            while ((line = reader.readLine()) != null) text.append(line).append('\n');
            script = text.toString();
        }
        Intent intent = command(script, new String[]{"acmpad", session.path, sourcePath, language});
        intent.putExtra("com.termux.RUN_COMMAND_WORKDIR", session.path.split("/\\.acmpad/")[0]);
        launch(intent);
    }

    public void cancel(String sessionId) {
        try { launch(command("pkill -KILL -f \"$1\" >/dev/null 2>&1 || true", new String[]{"acmpad-cancel", sessionId})); }
        catch (Exception ignored) {}
    }

    public void openSite() {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://termux.dev/en/"));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    private Intent command(String script, String[] args) {
        String[] bashArgs = new String[args.length + 2];
        bashArgs[0] = "-lc"; bashArgs[1] = script;
        System.arraycopy(args, 0, bashArgs, 2, args.length);
        Intent intent = new Intent("com.termux.RUN_COMMAND");
        intent.setClassName("com.termux", "com.termux.app.RunCommandService");
        intent.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash");
        intent.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", bashArgs);
        intent.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);
        intent.putExtra("com.termux.RUN_COMMAND_COMMAND_LABEL", "Code IDE");
        return intent;
    }

    private void launch(Intent intent) {
        try { context.startService(intent); }
        catch (ActivityNotFoundException e) { throw new IllegalStateException("未检测到 Termux，请先安装", e); }
        catch (SecurityException e) { throw new IllegalStateException("Termux 权限未授予，或 allow-external-apps 未开启", e); }
        catch (IllegalStateException e) { throw new IllegalStateException("系统阻止后台执行，请打开 Termux 后重试", e); }
    }
}
