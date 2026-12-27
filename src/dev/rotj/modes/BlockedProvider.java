package dev.rotj.modes;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import java.util.HashSet;
import java.util.Set;

/**
 * Read-only list of the packages that are blocked right now, so the Kawa launcher can hide them:
 *   content://dev.rotj.modes.blocked  → rows with one column, "package".
 */
public class BlockedProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri uri, String[] proj, String sel, String[] args, String sort) {
        MatrixCursor c = new MatrixCursor(new String[]{"package"});
        Set<String> all = new HashSet<>(Config.DISTRACTING);
        all.addAll(Config.NIGHT_EXTRA);
        for (String p : all) if (Modes.blockReason(getContext(), p) != null) c.addRow(new Object[]{p});
        return c;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
