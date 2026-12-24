package androidsamples.java.ManageExpenses.lock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Where {@link PinManager} keeps its data: a private preferences file, or a map in tests. */
public interface SecurityStore {
    /** Null if there is no such text. */
    @Nullable
    String getString(@NonNull String key);

    long getLong(@NonNull String key, long defaultValue);

    @NonNull
    Editor edit();

    /** Changes that are written together by {@link #commit()}. */
    interface Editor {
        @NonNull
        Editor putString(@NonNull String key, @NonNull String value);

        @NonNull
        Editor putLong(@NonNull String key, long value);

        @NonNull
        Editor remove(@NonNull String key);

        /** Returns only when the changes are in storage. False if they could not be written. */
        boolean commit();
    }
}
