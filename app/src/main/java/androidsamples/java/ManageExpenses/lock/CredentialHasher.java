package androidsamples.java.ManageExpenses.lock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Slow, salted hashes of the PIN and the security answer, stored as one text:
 *
 * <pre>v1:pbkdf2-sha1:&lt;iterations&gt;:&lt;salt as hex&gt;:&lt;hash as hex&gt;</pre>
 *
 * PBKDF2 with SHA-1 is the variant that every supported Android version has (SHA-256 needs
 * Android 8). SHA-1 has no known weakness in this use.
 *
 * <p>Secrets come as {@code char[]}, which the caller wipes; this class only wipes its own copies.
 */
public final class CredentialHasher {
    /** For new records: a few tenths of a second on a phone. */
    static final int DEFAULT_ITERATIONS = 100_000;
    /** A record with more is treated as unreadable: checking it would hang. */
    static final int MAX_ITERATIONS = 10_000_000;
    static final int SALT_BYTES = 16;
    static final int HASH_BYTES = 20;

    private static final String PREFIX = "v1";
    private static final String ALGORITHM = "pbkdf2-sha1";

    enum Verification {
        MATCH,
        /** Correct, but the record has fewer iterations than new ones and should be replaced. */
        MATCH_NEEDS_REHASH,
        NO_MATCH,
        /** The record cannot be read. Counts as a wrong try. */
        MALFORMED
    }

    private final SecureRandom mRandom = new SecureRandom();
    private final int mIterations;

    /** @param iterations {@link #DEFAULT_ITERATIONS}; tests use fewer, to be fast */
    public CredentialHasher(int iterations) {
        if (iterations < 1 || iterations > MAX_ITERATIONS) {
            throw new IllegalArgumentException("iterations: " + iterations);
        }
        mIterations = iterations;
    }

    @NonNull
    String hash(@NonNull char[] secret) {
        if (secret.length == 0) throw new IllegalArgumentException("empty secret");
        byte[] salt = new byte[SALT_BYTES];
        mRandom.nextBytes(salt);
        byte[] hash = pbkdf2(secret, salt, mIterations, HASH_BYTES);
        String record = PREFIX + ":" + ALGORITHM + ":" + mIterations + ":" + toHex(salt) + ":"
            + toHex(hash);
        Arrays.fill(hash, (byte) 0);
        return record;
    }

    @NonNull
    Verification verify(@NonNull char[] secret, @Nullable String record) {
        Record parsed = Record.parse(record);
        if (parsed == null) return Verification.MALFORMED;
        if (secret.length == 0) return Verification.NO_MATCH;
        byte[] actual = pbkdf2(secret, parsed.salt, parsed.iterations, parsed.hash.length);
        boolean match = constantTimeEquals(actual, parsed.hash);
        Arrays.fill(actual, (byte) 0);
        if (!match) return Verification.NO_MATCH;
        return parsed.iterations < mIterations
            ? Verification.MATCH_NEEDS_REHASH : Verification.MATCH;
    }

    static final class Record {
        final int iterations;
        final byte[] salt;
        final byte[] hash;

        private Record(int iterations, byte[] salt, byte[] hash) {
            this.iterations = iterations;
            this.salt = salt;
            this.hash = hash;
        }

        /** Null if the text is missing or not exactly in the format above. */
        @Nullable
        static Record parse(@Nullable String record) {
            if (record == null) return null;
            String[] parts = record.split(":", -1);
            if (parts.length != 5 || !PREFIX.equals(parts[0]) || !ALGORITHM.equals(parts[1])
                // parseInt alone would also accept a sign.
                || !parts[2].matches("[0-9]{1,9}")) {
                return null;
            }
            int iterations = Integer.parseInt(parts[2]);
            if (iterations < 1 || iterations > MAX_ITERATIONS) return null;
            try {
                byte[] salt = fromHex(parts[3]);
                byte[] hash = fromHex(parts[4]);
                if (salt.length != SALT_BYTES || hash.length != HASH_BYTES) return null;
                return new Record(iterations, salt, hash);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    @NonNull
    public static byte[] pbkdf2(@NonNull char[] secret, @NonNull byte[] salt, int iterations,
                                int lengthBytes) {
        PBEKeySpec spec = new PBEKeySpec(secret, salt, iterations, lengthBytes * 8);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec)
                .getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 is missing", e); // every Android has it
        } finally {
            spec.clearPassword();
        }
    }

    /** Takes equally long wherever the arrays differ, so that the time gives nothing away. */
    public static boolean constantTimeEquals(@Nullable byte[] a, @Nullable byte[] b) {
        if (a == null || b == null || a.length != b.length) return false;
        int difference = 0;
        for (int i = 0; i < a.length; i++) difference |= a[i] ^ b[i];
        return difference == 0;
    }

    public static boolean constantTimeEquals(@Nullable char[] a, @Nullable char[] b) {
        if (a == null || b == null || a.length != b.length) return false;
        int difference = 0;
        for (int i = 0; i < a.length; i++) difference |= a[i] ^ b[i];
        return difference == 0;
    }

    /**
     * Keeps only letters and digits, in lower case, so that "Mr. Fluffy" and "mrfluffy" are the
     * same answer. Strings used in between cannot be wiped.
     */
    @NonNull
    static char[] normalizeAnswer(@NonNull CharSequence answer) {
        String lower = Normalizer.normalize(answer, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder kept = new StringBuilder(lower.length());
        lower.codePoints().filter(Character::isLetterOrDigit).forEach(kept::appendCodePoint);
        char[] result = new char[kept.length()];
        kept.getChars(0, kept.length(), result, 0);
        for (int i = 0; i < kept.length(); i++) kept.setCharAt(i, '\0');
        return result;
    }

    @NonNull
    public static String toHex(@NonNull byte[] bytes) {
        String digits = "0123456789abcdef";
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) hex.append(digits.charAt((b >> 4) & 15)).append(digits.charAt(b & 15));
        return hex.toString();
    }

    @NonNull
    public static byte[] fromHex(@NonNull String hex) {
        if (hex.length() % 2 != 0) throw new IllegalArgumentException("odd length");
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (hexValue(hex.charAt(2 * i)) << 4 | hexValue(hex.charAt(2 * i + 1)));
        }
        return bytes;
    }

    /** Character.digit would also accept digits of other scripts. */
    private static int hexValue(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        throw new IllegalArgumentException("not hex");
    }
}
