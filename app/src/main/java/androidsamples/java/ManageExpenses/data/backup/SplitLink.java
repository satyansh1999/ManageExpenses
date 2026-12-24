package androidsamples.java.ManageExpenses.data.backup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.UUID;

/**
 * How files name the split that an expense is part of: 32 hexadecimal digits. Without the hyphens of
 * an id, because {@link CsvBackup} looks for an id to find the end of a title that has commas.
 */
public final class SplitLink {
    private SplitLink() {}

    @NonNull
    public static String write(@NonNull UUID splitId) {
        return splitId.toString().replace("-", "");
    }

    /** @return null if it is no such value. With the hyphens it is one, too. */
    @Nullable
    static UUID parse(@Nullable String text) {
        if (text == null) return null;
        String digits = text.trim();
        if (digits.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
            digits = digits.replace("-", "");
        }
        if (!digits.matches("[0-9a-fA-F]{32}")) return null;
        return new UUID(Long.parseUnsignedLong(digits.substring(0, 16), 16),
            Long.parseUnsignedLong(digits.substring(16), 16));
    }
}
