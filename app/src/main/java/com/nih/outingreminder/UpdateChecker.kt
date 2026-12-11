package com.nih.outingreminder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * v1.4 · 远程更新检查 / 下载 / 安装。v2.0：Java 原样翻译成 Kotlin，逻辑不变。
 * 更新源：1. 优先 GitHub Releases 最新版（tag + .apk 附件），按 versionName 比较；
 * 2. 降级仓库根目录 version.json，按 versionCode 比较。
 * 安装走系统安装器（ACTION_VIEW + FileProvider 的 content:// URI），不做静默安装。
 * v2.0 改动：有 androidx 后改用官方 androidx.core.content.FileProvider，
 * authority 与 v1.x 保持一致：com.nih.outingreminder.fileprovider。
 */
object UpdateChecker {
    const val OWNER = "AIGC66"
    const val REPO = "outing-reminder"
    const val RELEASES_LATEST_URL = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
    const val VERSION_JSON_URL = "https://raw.githubusercontent.com/$OWNER/$REPO/main/version.json"
    const val REPO_URL = "https://github.com/$OWNER/$REPO"
    const val AUTO_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    class UpdateInfo {
        var versionCode = -1
        var versionName = ""
        var apkUrl = ""
        var changelog = ""
        var source = ""
        var available = false
    }

    interface CheckCallback {
        fun onResult(info: UpdateInfo)
        fun onError(message: String)
    }

    interface DownloadCallback {
        fun onProgress(percent: Int)
        fun onDone(apkFile: File)
        fun onError(message: String)
    }

    @Volatile var cancelDownload = false

    private val MAIN = Handler(Looper.getMainLooper())

    fun currentVersionCode(ctx: Context): Int {
        return try {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode.toInt() else {
                @Suppress("DEPRECATION")
                pi.versionCode
            }
        } catch (_: Exception) {
            0
        }
    }

    fun currentVersionName(ctx: Context): String {
        return try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    fun compareVersionNames(a: String?, b: String?): Int {
        var x = (a ?: "").trim().removePrefix("v").removePrefix("V")
        var y = (b ?: "").trim().removePrefix("v").removePrefix("V")
        val pa = x.split(".")
        val pb = y.split(".")
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val va = if (i < pa.size) parseIntSafe(pa[i]) else 0
            val vb = if (i < pb.size) parseIntSafe(pb[i]) else 0
            if (va != vb) return va - vb
        }
        return 0
    }

    private fun parseIntSafe(s: String): Int {
        return try {
            val digits = StringBuilder()
            for (c in s) {
                if (c in '0'..'9') digits.append(c) else break
            }
            if (digits.isEmpty()) 0 else digits.toString().toInt()
        } catch (_: Exception) {
            0
        }
    }

    fun checkForUpdate(ctx: Context, manual: Boolean, cb: CheckCallback) {
        Thread {
            val info = checkSync(ctx)
            MAIN.post {
                if (info == null) cb.onError("检查失败，请检查网络后稍后再试")
                else cb.onResult(info)
            }
        }.start()
    }

    private fun checkSync(ctx: Context): UpdateInfo? {
        val currentCode = currentVersionCode(ctx)
        val currentName = currentVersionName(ctx)
        // 1) GitHub Releases 最新版
        try {
            val body = httpGet(RELEASES_LATEST_URL)
            if (body != null) {
                val rel = JSONObject(body)
                val tag = rel.optString("tag_name", "")
                var apkUrl = ""
                val assets: JSONArray? = rel.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val name = a.optString("name", "")
                        if (name.lowercase().endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "")
                            break
                        }
                    }
                }
                if (tag.isNotEmpty() && apkUrl.isNotEmpty()) {
                    val info = UpdateInfo()
                    info.versionName = tag
                    info.apkUrl = apkUrl
                    info.changelog = rel.optString("body", "")
                    info.source = "release"
                    info.available = compareVersionNames(tag, currentName) > 0
                    return info
                }
            }
        } catch (_: Exception) {
        }
        // 2) 降级：version.json
        return try {
            val body = httpGet(VERSION_JSON_URL) ?: return null
            val v = JSONObject(body)
            val info = UpdateInfo()
            info.versionCode = v.optInt("versionCode", -1)
            info.versionName = v.optString("versionName", "")
            info.apkUrl = v.optString("apkUrl", "")
            info.changelog = v.optString("changelog", "")
            info.source = "version.json"
            if (info.apkUrl.isEmpty() || info.versionName.isEmpty()) return null
            info.available = if (info.versionCode > 0) info.versionCode > currentCode
            else compareVersionNames(info.versionName, currentName) > 0
            info
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(urlString).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "OutingReminder-Android")
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val reader = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
            val sb = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) sb.append(line).append('\n')
            reader.close()
            sb.toString()
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun downloadApk(ctx: Context, info: UpdateInfo, cb: DownloadCallback) {
        cancelDownload = false
        Thread {
            var outFile: File? = null
            try {
                val dir = File(ctx.getExternalFilesDir(null), "updates")
                if (!dir.exists()) dir.mkdirs()
                val fileName = "outing-reminder-${info.versionName}.apk"
                outFile = File(dir, fileName)
                val conn = URL(info.apkUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", "OutingReminder-Android")
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    throw Exception("下载失败（HTTP ${conn.responseCode}）")
                }
                val total = conn.contentLengthLong
                val input = BufferedInputStream(conn.inputStream)
                val out = FileOutputStream(outFile)
                val buf = ByteArray(8192)
                var done = 0L
                var read: Int
                var lastPercent = -1
                while (input.read(buf).also { read = it } != -1) {
                    if (cancelDownload) {
                        try { input.close() } catch (_: Exception) {}
                        try { out.close() } catch (_: Exception) {}
                        outFile.delete()
                        MAIN.post { cb.onError("已取消下载") }
                        return@Thread
                    }
                    out.write(buf, 0, read)
                    done += read
                    if (total > 0) {
                        val pct = (done * 100 / total).toInt()
                        if (pct != lastPercent) {
                            lastPercent = pct
                            MAIN.post { cb.onProgress(pct) }
                        }
                    }
                }
                out.flush()
                out.close()
                input.close()
                conn.disconnect()
                val result = outFile
                MAIN.post { cb.onDone(result) }
            } catch (e: Exception) {
                outFile?.delete()
                val msg = "下载失败：${e.message}"
                MAIN.post { cb.onError(msg) }
            }
        }.start()
    }

    fun installApk(ctx: Context, apkFile: File) {
        val uri: Uri = FileProvider.getUriForFile(
            ctx, "com.nih.outingreminder.fileprovider", apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(intent)
    }
}
