package androidsamples.java.ManageExpenses.data.backup;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** A file that a backup is written to or read from. */
interface BackupTarget {
    /** Empties the file. */
    @NonNull
    OutputStream openOutput() throws IOException;

    /** The file from its beginning, each time it is called. */
    @NonNull
    InputStream openInput() throws IOException;

    /** Deletes the file if possible. Never throws. */
    void delete();
}
