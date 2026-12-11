package com.nih.outingreminder

import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v2.0.2 · 应用入口。
 *
 * 2.0.1 在小米 11 上仍闪退且连闪退日志都没有：MainActivity.onCreate 里装的
 * Java 异常处理器，只抓得到 Java 异常；闪退发生在它装好之前（类加载阶段），
 * 或者是原生崩溃（GPU 驱动里 segfault），它都抓不到。
 * 所以处理器挪到 Application.onCreate 来装——这是进程里最早能装的位置，
 * 能覆盖 MainActivity 类加载失败等 Java 异常。
 *
 * 再加 StartupTrace：启动每走一步就往下载文件夹的“出门提醒-启动记录.txt”
 * 里记一行。看最后停在哪一行，就知道死在哪一步。
 */
class OutingApp : Application() {
    override fun onCreate() {
        installCrashHandler(this)
        StartupTrace.mark(this, "应用启动 Application.onCreate")
        super.onCreate()
    }
}

/** 启动记录：每步追加一行，同时写进下载文件夹（用户能直接看到）和应用专属目录。 */
object StartupTrace {
    private val lines = StringBuilder()
    private const val NAME = "出门提醒-启动记录.txt"

    @Synchronized
    fun mark(ctx: Context, stage: String) {
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.CHINA).format(Date())
        lines.append("[$ts] $stage\n")
        val text = lines.toString()
        try {
            java.io.File(ctx.getExternalFilesDir(null), NAME).writeText(text)
        } catch (_: Exception) {
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = ctx.contentResolver
                // 先删掉之前写过的同名文件，再写一份最新的，避免下载里出现一堆副本
                resolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DISPLAY_NAME}=?",
                    arrayOf(NAME),
                    null
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        resolver.delete(
                            ContentUris.withAppendedId(
                                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                id
                            ),
                            null,
                            null
                        )
                    }
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, NAME)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = resolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values
                )
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use {
                        it.write(text.toByteArray())
                    }
                }
            }
        } catch (_: Exception) {
        }
    }
}

/**
 * 闪退日志：万一再闪退，把堆栈写进“下载”文件夹里的“出门提醒-闪退日志.txt”，
 * 文件管理里能直接看到，发给我就能定位；同时也写一份到应用专属目录。
 * 写完后照常走系统默认的闪退流程。
 */
fun installCrashHandler(ctx: Context) {
    val prev = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
        try {
            val trace = buildString {
                appendLine("出门物品提醒 闪退日志")
                appendLine("机型：${Build.MODEL} Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("版本：2.0.2 (11)")
                appendLine(
                    "时间：" + SimpleDateFormat(
                        "yyyy-MM-dd HH:mm:ss",
                        Locale.CHINA
                    ).format(Date())
                )
                appendLine()
                appendLine(e.stackTraceToString())
            }
            val name = "出门提醒-闪退日志.txt"
            try {
                java.io.File(ctx.getExternalFilesDir(null), name).writeText(trace)
            } catch (_: Exception) {
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = ctx.contentResolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        values
                    )
                    if (uri != null) {
                        ctx.contentResolver.openOutputStream(uri)?.use {
                            it.write(trace.toByteArray())
                        }
                    }
                }
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        }
        prev?.uncaughtException(t, e)
    }
}
