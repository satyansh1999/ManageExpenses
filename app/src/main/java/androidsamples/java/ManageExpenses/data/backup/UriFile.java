package androidsamples.java.ManageExpenses.data.backup;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** A file that the user chose in the system's file picker, or one in a folder chosen there. */
public final class UriFile implements BackupTarget {
    private final Context mContext;
    private final Uri mUri;

    public UriFile(@NonNull Context context, @NonNull Uri uri) {
        mContext = context;
        mUri = uri;
    }

    @NonNull
    @Override
    public OutputStream openOutput() throws IOException {
        // "t" truncates; with plain "w" a longer old file keeps its end.
        OutputStream out = mContext.getContentResolver().openOutputStream(mUri, "wt");
        if (out == null) throw new IOException("Cannot open the file for writing");
        return out;
    }

    @NonNull
    @Override
    public InputStream openInput() throws IOException {
        InputStream in = mContext.getContentResolver().openInputStream(mUri);
        if (in == null) throw new IOException("Cannot open the file for reading");
        return in;
    }

    @Override
    public void delete() {
        try {
            DocumentsContract.deleteDocument(mContext.getContentResolver(), mUri);
        } catch (IOException | RuntimeException e) {
            // Not every app that offers files can delete them. The file stays, incomplete.
        }
    }
}
