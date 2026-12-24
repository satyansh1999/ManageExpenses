package androidsamples.java.ManageExpenses.data.backup;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;

/**
 * The folder for the automatic backups, which the user chose with the system's folder picker
 * ({@code ACTION_OPEN_DOCUMENT_TREE}). Nothing here ever lists the files in it.
 */
final class BackupFolder {
    /** The folder was deleted or renamed, its app is gone, or the permission was taken back. */
    static final class LostException extends IOException {
        LostException(@Nullable Throwable cause) {
            super("The folder is not available", cause);
        }
    }

    /** A file in the folder. */
    static final class Document {
        /** Stays the same as long as the file is neither renamed nor moved. */
        @NonNull final String id;
        @NonNull final String name;
        /** In bytes, or -1 if unknown. */
        final long size;

        Document(@NonNull String id, @NonNull String name, long size) {
            this.id = id;
            this.name = name;
            this.size = size;
        }
    }

    private static final int PERMISSIONS =
        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

    private final Context mContext;
    private final ContentResolver mResolver;
    private final Uri mTree;

    BackupFolder(@NonNull Context context, @NonNull Uri tree) {
        mContext = context;
        mResolver = context.getContentResolver();
        mTree = tree;
    }

    /** Keeps the permission for the folder across restarts of the phone. */
    void keepPermission() throws LostException {
        try {
            mResolver.takePersistableUriPermission(mTree, PERMISSIONS);
        } catch (SecurityException e) {
            throw new LostException(e);
        }
    }

    void releasePermission() {
        try {
            mResolver.releasePersistableUriPermission(mTree, PERMISSIONS);
        } catch (SecurityException e) {
            // It was gone already.
        }
    }

    /**
     * Makes sure that the folder can be used.
     *
     * @return its name
     */
    @NonNull
    String check() throws LostException {
        boolean permitted = false;
        for (UriPermission permission : mResolver.getPersistedUriPermissions()) {
            permitted |= permission.getUri().equals(mTree) && permission.isReadPermission()
                && permission.isWritePermission();
        }
        if (!permitted) throw new LostException(null);
        Document folder;
        try {
            folder = query(DocumentsContract.getTreeDocumentId(mTree));
        } catch (RuntimeException e) {
            throw new LostException(e);
        }
        if (folder == null) throw new LostException(null);
        return folder.name;
    }

    /** Creates an empty file. The app of the folder may give it a slightly different name. */
    @NonNull
    Document create(@NonNull String name, @NonNull String mimeType) throws IOException {
        try {
            Uri uri = DocumentsContract.createDocument(
                mResolver, uri(DocumentsContract.getTreeDocumentId(mTree)), mimeType, name);
            if (uri == null) throw new IOException("Cannot create a file");
            Document created = find(DocumentsContract.getDocumentId(uri));
            if (created == null) throw new IOException("Cannot find the new file");
            return created;
        } catch (RuntimeException e) {
            throw new IOException("Cannot create a file", e);
        }
    }

    /** @return null if the file no longer exists, or not in this folder */
    @Nullable
    Document find(@NonNull String id) {
        try {
            return query(id);
        } catch (RuntimeException e) {
            return null; // how some apps say that there is no such file
        }
    }

    @Nullable
    private Document query(String id) {
        String[] columns = {DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE};
        try (Cursor c = mResolver.query(uri(id), columns, null, null, null)) {
            if (c == null || !c.moveToFirst()) return null;
            String name = c.getString(0);
            return new Document(id, name == null ? "" : name, c.isNull(1) ? -1 : c.getLong(1));
        }
    }

    @NonNull
    BackupTarget file(@NonNull String id) {
        return new UriFile(mContext, uri(id));
    }

    private Uri uri(String id) {
        return DocumentsContract.buildDocumentUriUsingTree(mTree, id);
    }
}
