package com.nih.outingreminder;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * v1.4 · 供系统安装器读取已下载 APK 的 ContentProvider。
 *
 * 项目无 androidx 依赖，androidx.core.content.FileProvider 不可用，
 * 所以用框架 ContentProvider 自写一个最小实现，authority 与任务约定一致：
 * com.nih.outingreminder.fileprovider。
 * 只服务 getExternalFilesDir("updates") 下的文件（即 UpdateChecker 的下载目录），
 * 其他路径一律拒绝；exported=false + grantUriPermissions，由安装 Intent 临时授权。
 */
public class ApkFileProvider extends ContentProvider {

    public static final String AUTHORITY = "com.nih.outingreminder.fileprovider";

    public static Uri getUriForFile(Context ctx, File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(file.getName())
                .build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Context ctx = getContext();
        if (ctx == null) throw new FileNotFoundException("no context");
        // 只允许下载目录下的文件，防路径穿越
        String name = uri.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException("illegal path");
        }
        File dir = new File(ctx.getExternalFilesDir(null), "updates");
        File file = new File(dir, name);
        if (!file.exists()) throw new FileNotFoundException("apk not found");
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
