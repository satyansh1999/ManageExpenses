package androidsamples.java.ManageExpenses.lock;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** The parts of Android that the lock needs, behind interfaces that tests can replace. */
final class SecurityEnv {
    private SecurityEnv() {}

    static final SecurityClock CLOCK = new SecurityClock() {
        @Override
        public long elapsedRealtime() {
            return SystemClock.elapsedRealtime();
        }

        @Override
        public long currentTimeMillis() {
            return System.currentTimeMillis();
        }
    };

    /**
     * Ordinary preferences, not encrypted ones: they hold only salted hashes, and whoever can read
     * this private file can also read the database next to it, which is not encrypted.
     */
    @NonNull
    static SecurityStore store(@NonNull Context context, @NonNull String name) {
        SharedPreferences prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE);
        return new SecurityStore() {
            @Nullable
            @Override
            public String getString(@NonNull String key) {
                return prefs.getString(key, null);
            }

            @Override
            public long getLong(@NonNull String key, long defaultValue) {
                return prefs.getLong(key, defaultValue);
            }

            @NonNull
            @Override
            public Editor edit() {
                return new PrefsEditor(prefs.edit());
            }
        };
    }

    private static final class PrefsEditor implements SecurityStore.Editor {
        private final SharedPreferences.Editor mEditor;

        PrefsEditor(SharedPreferences.Editor editor) {
            mEditor = editor;
        }

        @NonNull
        @Override
        public SecurityStore.Editor putString(@NonNull String key, @NonNull String value) {
            mEditor.putString(key, value);
            return this;
        }

        @NonNull
        @Override
        public SecurityStore.Editor putLong(@NonNull String key, long value) {
            mEditor.putLong(key, value);
            return this;
        }

        @NonNull
        @Override
        public SecurityStore.Editor remove(@NonNull String key) {
            mEditor.remove(key);
            return this;
        }

        @Override
        public boolean commit() {
            // Not apply(): a wrong try must be in storage before the PIN is checked.
            return mEditor.commit();
        }
    }
}
