package androidsamples.java.ManageExpenses.data.backup;

import androidx.annotation.NonNull;

import java.io.IOException;

/**
 * A backup file that was read, but cannot be used. An {@link IOException}, so that streams can
 * throw it; any other IOException means that the file could not be read or written at all.
 */
public final class BackupException extends IOException {
    enum Reason {
        /** The file is something else. */
        NOT_A_BACKUP,
        WRONG_PASSWORD,
        /** Incomplete or changed. */
        DAMAGED,
        /** Made by a newer version of the app. */
        UNSUPPORTED_VERSION
    }

    @NonNull final Reason reason;

    BackupException(@NonNull Reason reason) {
        super(reason.name());
        this.reason = reason;
    }
}
