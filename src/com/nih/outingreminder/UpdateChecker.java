package com.nih.outingreminder;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * v1.4 · 远程更新检查 / 下载 / 安装（纯原生 android.* + org.json，无第三方库）。
 *
 * 更新源（公开仓库，无需登录即可拉取）：
 *  1. 优先：GitHub Releases 最新版
 *     https://api.github.com/repos/AIGC66/outing-reminder/releases/latest
 *     tag_name 如 "v1.4"，assets 里找 .apk 附件的 browser_download_url，
 *     body 当更新内容。按 versionName 比较新旧。
 *  2. 降级：仓库根目录 version.json
 *     https://raw.githubusercontent.com/AIGC66/outing-reminder/main/version.json
 *     {"versionCode":5,"versionName":"1.4","apkUrl":"...","changelog":"..."}
 *     按 versionCode 比较新旧。
 * 首次还没有 Release 时（1）会 404，自动走（2）；（2）也不存在时报“检查失败”，
 * 不崩溃、不反复弹窗。
 *
 * 安装走系统安装器（ACTION_VIEW + 自定义 ApkFileProvider 提供的 content:// URI），
 * 不做静默安装——普通应用没有静默安装权限，系统安装器会让用户自己点“安装”，
 * 首次还会提示允许“安装未知应用”。
 * 注意：androidx 的 FileProvider 不可用（项目无 androidx 依赖），所以用框架
 * ContentProvider 自写的 ApkFileProvider，authority 相同：
 * com.nih.outingreminder.fileprovider，只服务 getExternalFilesDir("updates") 下的文件。
 */
public class UpdateChecker {

    public static final String OWNER = "AIGC66";
    public static final String REPO = "outing-reminder";
    public static final String RELEASES_LATEST_URL =
            "https://api.github.com/repos/" + OWNER + "/" + REPO + "/releases/latest";
    public static final String VERSION_JSON_URL =
            "https://raw.githubusercontent.com/" + OWNER + "/" + REPO + "/main/version.json";
    public static final String REPO_URL = "https://github.com/" + OWNER + "/" + REPO;

    /** 两次自动检查的最短间隔：24 小时（手动点“检查更新”不受限）。 */
    public static final long AUTO_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000;

    public static class UpdateInfo {
        public int versionCode = -1; // version.json 才有；Release 路径为 -1，用 versionName 比
        public String versionName = "";
        public String apkUrl = "";
        public String changelog = "";
        public String source = ""; // "release" 或 "version.json"
        public boolean available = false;
    }

    public interface CheckCallback {
        void onResult(UpdateInfo info); // info.available=false 表示已是最新
        void onError(String message);   // 无网络 / 请求失败 / 解析失败
    }

    public interface DownloadCallback {
        void onProgress(int percent);
        void onDone(File apkFile);
        void onError(String message);
    }

    /** 供下载弹窗的“取消”按钮设置；下载线程每块数据后检查一次。 */
    public static volatile boolean cancelDownload = false;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** 当前已安装的 versionCode（Manifest 里的 android:versionCode）。 */
    public static int currentVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return (int) pi.getLongVersionCode();
            }
            return pi.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    public static String currentVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** "v1.4" / "1.4.1" 这类版本号比较：返回 a>b 为正，a==b 为 0，a<b 为负。 */
    public static int compareVersionNames(String a, String b) {
        if (a == null) a = "";
        if (b == null) b = "";
        a = a.trim();
        if (a.startsWith("v") || a.startsWith("V")) a = a.substring(1);
        b = b.trim();
        if (b.startsWith("v") || b.startsWith("V")) b = b.substring(1);
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int vb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (va != vb) return va - vb;
        }
        return 0;
    }

    private static int parseIntSafe(String s) {
        try {
            StringBuilder digits = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c >= '0' && c <= '9') digits.append(c);
                else break;
            }
            return digits.length() == 0 ? 0 : Integer.parseInt(digits.toString());
        } catch (Exception e) {
            return 0;
        }
    }

    /** 后台线程检查，回调都在主线程。manual=true 时失败也要回调 onError（给 Toast 用）。 */
    public static void checkForUpdate(final Context ctx, final boolean manual,
                                      final CheckCallback cb) {
        new Thread(new Runnable() {
            @Override public void run() {
                final UpdateInfo info = checkSync(ctx);
                final String error = info == null ? "检查失败，请检查网络后稍后再试" : null;
                MAIN.post(new Runnable() {
                    @Override public void run() {
                        if (error != null) cb.onError(error);
                        else cb.onResult(info);
                    }
                });
            }
        }).start();
    }

    /** 同步检查：先 Release，404/失败再降级 version.json；都失败返回 null。 */
    private static UpdateInfo checkSync(Context ctx) {
        int currentCode = currentVersionCode(ctx);
        String currentName = currentVersionName(ctx);
        // 1) GitHub Releases 最新版
        try {
            String body = httpGet(RELEASES_LATEST_URL);
            if (body != null) {
                JSONObject rel = new JSONObject(body);
                String tag = rel.optString("tag_name", "");
                String apkUrl = "";
                JSONArray assets = rel.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) continue;
                        String name = a.optString("name", "");
                        if (name.toLowerCase().endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "");
                            break;
                        }
                    }
                }
                if (!tag.isEmpty() && !apkUrl.isEmpty()) {
                    UpdateInfo info = new UpdateInfo();
                    info.versionName = tag;
                    info.apkUrl = apkUrl;
                    info.changelog = rel.optString("body", "");
                    info.source = "release";
                    info.available = compareVersionNames(tag, currentName) > 0;
                    return info;
                }
            }
        } catch (Exception ignored) { /* 降级到 version.json */ }
        // 2) 降级：version.json
        try {
            String body = httpGet(VERSION_JSON_URL);
            if (body == null) return null;
            JSONObject v = new JSONObject(body);
            UpdateInfo info = new UpdateInfo();
            info.versionCode = v.optInt("versionCode", -1);
            info.versionName = v.optString("versionName", "");
            info.apkUrl = v.optString("apkUrl", "");
            info.changelog = v.optString("changelog", "");
            info.source = "version.json";
            if (info.apkUrl.isEmpty() || info.versionName.isEmpty()) return null;
            if (info.versionCode > 0) {
                info.available = info.versionCode > currentCode;
            } else {
                info.available = compareVersionNames(info.versionName, currentName) > 0;
            }
            return info;
        } catch (Exception e) {
            return null;
        }
    }

    /** GET 返回响应体；非 200（如 Release 不存在时的 404）返回 null。 */
    private static String httpGet(String urlString) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "OutingReminder-Android");
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line).append('\n');
            reader.close();
            return sb.toString();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** 后台线程下载 APK 到 getExternalFilesDir("updates")，进度回调在主线程。 */
    public static void downloadApk(final Context ctx, final UpdateInfo info,
                                   final DownloadCallback cb) {
        cancelDownload = false;
        new Thread(new Runnable() {
            @Override public void run() {
                File outFile = null;
                try {
                    File dir = new File(ctx.getExternalFilesDir(null), "updates");
                    if (!dir.exists()) dir.mkdirs();
                    String fileName = "outing-reminder-" + info.versionName + ".apk";
                    outFile = new File(dir, fileName);
                    HttpURLConnection conn = (HttpURLConnection)
                            new URL(info.apkUrl).openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(15000);
                    conn.setRequestMethod("GET");
                    conn.setRequestProperty("User-Agent", "OutingReminder-Android");
                    if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                        throw new Exception("下载失败（HTTP " + conn.getResponseCode() + "）");
                    }
                    long total = conn.getContentLengthLong();
                    InputStream in = new BufferedInputStream(conn.getInputStream());
                    OutputStream out = new FileOutputStream(outFile);
                    byte[] buf = new byte[8192];
                    long done = 0;
                    int read;
                    int lastPercent = -1;
                    while ((read = in.read(buf)) != -1) {
                        if (cancelDownload) {
                            try { in.close(); } catch (Exception ignored) { }
                            try { out.close(); } catch (Exception ignored) { }
                            outFile.delete();
                            postDownloadError(cb, "已取消下载");
                            return;
                        }
                        out.write(buf, 0, read);
                        done += read;
                        if (total > 0) {
                            int pct = (int) (done * 100 / total);
                            if (pct != lastPercent) {
                                lastPercent = pct;
                                postDownloadProgress(cb, pct);
                            }
                        }
                    }
                    out.flush();
                    out.close();
                    in.close();
                    conn.disconnect();
                    final File result = outFile;
                    MAIN.post(new Runnable() {
                        @Override public void run() { cb.onDone(result); }
                    });
                } catch (final Exception e) {
                    if (outFile != null) outFile.delete();
                    postDownloadError(cb, "下载失败：" + e.getMessage());
                }
            }
        }).start();
    }

    private static void postDownloadProgress(final DownloadCallback cb, final int pct) {
        MAIN.post(new Runnable() {
            @Override public void run() { cb.onProgress(pct); }
        });
    }

    private static void postDownloadError(final DownloadCallback cb, final String msg) {
        MAIN.post(new Runnable() {
            @Override public void run() { cb.onError(msg); }
        });
    }

    /** 调起系统安装器安装已下载的 APK（会让用户自己点“安装”，首次提示允许未知来源）。 */
    public static void installApk(Context ctx, File apkFile) {
        Uri uri = ApkFileProvider.getUriForFile(ctx, apkFile);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ctx.startActivity(intent);
    }
}
