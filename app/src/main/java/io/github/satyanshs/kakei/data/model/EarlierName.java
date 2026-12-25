package io.github.satyanshs.kakei.data.model;

import androidx.annotation.NonNull;

import java.nio.charset.StandardCharsets;

/**
 * The name that the app had before version 15. Encrypted backups from that time and the ids of
 * recurring expenses were computed with it, so it is needed to read them, and it must never change.
 * It is written as bytes because it is data here: the app has no other name than its own.
 */
public final class EarlierName {
    private static final byte[] NAME = {
        77, 97, 110, 97, 103, 101, 69, 120, 112, 101, 110, 115, 101, 115};

    private EarlierName() {}

    @NonNull
    public static String get() {
        return new String(NAME, StandardCharsets.US_ASCII);
    }
}
