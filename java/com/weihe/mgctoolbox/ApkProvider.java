package com.weihe.mgctoolbox;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 极简 FileProvider（零第三方依赖，MIT）：
 * 把 Toolbox/outputs/ 下的产物 APK 以 content:// 暴露给系统安装器，避免 Android 7+ 的 file:// 限制。
 */
public final class ApkProvider extends ContentProvider {

    public static final String AUTHORITY = "com.weihe.mgctoolbox.files";

    public static Uri uriFor(Context c, File apk) {
        Uri.Builder b = new Uri.Builder()
                .scheme("content")
                .authority(c.getPackageName() + ".files");
        File parent = apk.getParentFile();
        if (parent != null && "downloads".equalsIgnoreCase(parent.getName())) {
            b.appendPath("downloads");
        }
        b.appendPath(apk.getName());
        return b.build();
    }

    private File toolboxDir() {
        return new File(new File(Environment.getExternalStorageDirectory(), "MGCModpack"),
                "Toolbox");
    }

    private File outputsDir() {
        return new File(toolboxDir(), "outputs");
    }

    private File downloadsDir() {
        return new File(toolboxDir(), "downloads");
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (uri == null || uri.getPathSegments().isEmpty()) {
            throw new FileNotFoundException("empty uri");
        }
        boolean inDownloads = false;
        String name;
        if (uri.getPathSegments().size() >= 2 && "downloads".equalsIgnoreCase(uri.getPathSegments().get(0))) {
            inDownloads = true;
            name = uri.getPathSegments().get(1);
        } else {
            name = uri.getLastPathSegment();
        }
        if (name == null || name.indexOf('/') >= 0 || name.indexOf("..") >= 0) {
            throw new FileNotFoundException("bad name");
        }
        File f = new File(inDownloads ? downloadsDir() : outputsDir(), name);
        if (!f.exists() || !f.isFile()) throw new FileNotFoundException(f.getAbsolutePath());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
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
