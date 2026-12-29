package dev.bloodycocoon;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/** Lends one game file to the player it was opened with. Not exported: each address needs a grant. */
public final class Files extends ContentProvider {
    static Uri uri(File file) {
        return new Uri.Builder().scheme("content").authority("dev.bloodycocoon.files").path(file.getPath()).build();
    }

    private static File file(Uri uri) throws FileNotFoundException {
        try {
            File f = new File(uri.getPath()).getCanonicalFile();
            if (!f.getPath().startsWith("/storage/")) throw new FileNotFoundException(uri.toString());
            return f;
        } catch (IOException e) { throw new FileNotFoundException(uri.toString()); }
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.parseMode(mode));
    }

    @Override public Cursor query(Uri uri, String[] want, String where, String[] args, String order) {
        try {
            File f = file(uri);
            MatrixCursor c = new MatrixCursor(new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE, "_data" });
            c.addRow(new Object[] { f.getName(), f.length(), f.getPath() });
            return c;
        } catch (FileNotFoundException e) { return null; }
    }

    /** Players get every game as plain bytes. Pictures and films from the scrapbook go to apps that ask what they are. */
    static String type(String name) {
        String low = name.toLowerCase(java.util.Locale.ROOT), end = low.substring(low.lastIndexOf('.') + 1);
        switch (end) {
            case "png": case "webp": return "image/" + end;
            case "jpg": case "jpeg": return "image/jpeg";
            case "mp4": case "webm": return "video/" + end;
            default: return "application/octet-stream";
        }
    }

    @Override public String getType(Uri uri) { return type(uri.getPath()); }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String where, String[] args) { throw new UnsupportedOperationException(); }
}
