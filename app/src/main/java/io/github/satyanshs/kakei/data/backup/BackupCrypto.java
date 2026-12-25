package io.github.satyanshs.kakei.data.backup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import io.github.satyanshs.kakei.data.model.EarlierName;
import io.github.satyanshs.kakei.lock.CredentialHasher;

/**
 * Encrypts and decrypts .kakei files with a password. The content is a stream of any length and
 * is never in memory as a whole. docs/SECURITY.md describes the format byte by byte.
 *
 * <p>The content is cut into chunks, and each is encrypted and authenticated on its own (AES-GCM).
 * The nonce of a chunk contains its number and whether it is the last one, and the header of the
 * file is authenticated with every chunk. So a chunk is accepted only in its own file and place,
 * and a file that was cut off has no last chunk.
 *
 * <p><b>Writing.</b> {@link Writer#finish()} writes the last chunk. Without it, for example after
 * an error, closing leaves a file that counts as damaged, never a shorter one that looks complete:
 * <pre>
 *   try (BackupCrypto.Writer out = BackupCrypto.encrypt(file, password)) {
 *       ... // write everything; a ZipOutputStream around it needs its own finish() first
 *       out.finish();
 *   }
 *   BackupCrypto.open(() -> reopen(file), password).close(); // checks what was really written
 * </pre>
 *
 * <p><b>Reading.</b> {@link #open} reads the whole file once and throws unless every byte of it is
 * genuine. Only then is there a {@link Verified}, the only way to get at the content, so nothing
 * can be used too early:
 * <pre>
 *   try (BackupCrypto.Verified backup = BackupCrypto.open(source, password);
 *        InputStream content = backup.content()) {
 *       ... // read it, in one database transaction
 *   }
 * </pre>
 * {@code content()} opens the file again. In case it has been changed since, reading authenticates
 * everything a second time and can still throw. The caller must therefore be able to undo what it
 * did so far: change the database in one transaction, and put photos in place only after it.
 *
 * <p>Files from before version 15 (.mebackup) differ only in their {@link Kind}, and still open.
 *
 * <p>Slow (deriving the key takes about a second), so never on the main thread. Passwords are not
 * wiped here; that is up to the caller.
 */
public final class BackupCrypto {
    /** How many bytes of a file tell whether it is a backup. */
    public static final int MAGIC_LENGTH = 8;
    static final int VERSION = 1;
    static final int KDF_PBKDF2_SHA1 = 1;
    static final int CIPHER_AES_256_GCM_CHUNKS = 1;
    static final int DEFAULT_ITERATIONS = 600_000;
    /** More would only make the app hang. */
    static final int MAX_ITERATIONS = 20_000_000;
    static final int DEFAULT_CHUNK_SIZE = 64 * 1024;
    /** A chunk must fit in memory whatever the file says. */
    static final int MAX_CHUNK_SIZE = 1024 * 1024;

    static final int SALT_LENGTH = 16;
    static final int NONCE_PREFIX_LENGTH = 7;
    static final int CHECK_LENGTH = 16;
    static final int TAG_LENGTH = 16;
    public static final int HEADER_LENGTH = 59;
    /** Magic and version: enough to know whether the rest can be understood. */
    private static final int START_LENGTH = 9;

    /** Opens the file from its beginning, each time it is called. */
    public interface Source {
        @NonNull
        InputStream open() throws IOException;
    }

    /** What a file begins with, and what its keys are made with. Never change one. */
    enum Kind {
        KAKEI("KAKEIBAK", "Kakei"),
        /** Written before version 15. Only read. */
        EARLIER("MEBACKUP", EarlierName.get());

        private final byte[] mMagic;
        private final String mKeyLabel;

        Kind(String magic, String keyLabel) {
            mMagic = magic.getBytes(StandardCharsets.US_ASCII);
            mKeyLabel = keyLabel;
        }

        /** Null if it is no backup. */
        @Nullable
        static Kind of(byte[] start) {
            if (start.length < MAGIC_LENGTH) return null;
            byte[] magic = Arrays.copyOf(start, MAGIC_LENGTH);
            for (Kind kind : values()) if (Arrays.equals(magic, kind.mMagic)) return kind;
            return null;
        }
    }

    private BackupCrypto() {}

    /** @param start the first 8 bytes of a file, or more */
    public static boolean isEncryptedBackup(@NonNull byte[] start) {
        return Kind.of(start) != null;
    }

    /** @param out the file; closed together with the returned stream */
    @NonNull
    public static Writer encrypt(@NonNull OutputStream out, @NonNull char[] password) throws IOException {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT_LENGTH];
        byte[] noncePrefix = new byte[NONCE_PREFIX_LENGTH];
        random.nextBytes(salt);
        random.nextBytes(noncePrefix);
        return encrypt(out, password, DEFAULT_ITERATIONS, DEFAULT_CHUNK_SIZE, salt, noncePrefix);
    }

    /** Salt and nonce are parameters only for tests. Used twice, they would break the encryption. */
    @VisibleForTesting
    @NonNull
    public static Writer encrypt(@NonNull OutputStream out, @NonNull char[] password, int iterations,
                                 int chunkSize, @NonNull byte[] salt, @NonNull byte[] noncePrefix)
        throws IOException {
        if (password.length == 0) throw new IllegalArgumentException("empty password");
        Keys keys = Keys.derive(Kind.KAKEI, password, salt, iterations);
        byte[] header = ByteBuffer.allocate(HEADER_LENGTH)
            .put(Kind.KAKEI.mMagic)
            .put((byte) VERSION)
            .put((byte) 0) // flags
            .put((byte) KDF_PBKDF2_SHA1)
            .put((byte) CIPHER_AES_256_GCM_CHUNKS)
            .putInt(iterations)
            .putInt(chunkSize)
            .put(salt)
            .put(noncePrefix)
            .put(keys.check)
            .array();
        out.write(header);
        return new Writer(out, new ChunkCipher(Cipher.ENCRYPT_MODE, keys, header, noncePrefix),
            chunkSize);
    }

    /**
     * Checks the whole file.
     *
     * @throws BackupException if it is not a complete, unchanged backup with this password
     * @throws IOException if it cannot be read
     */
    @NonNull
    public static Verified open(@NonNull Source source, @NonNull char[] password) throws IOException {
        Header header;
        Keys keys;
        long length = 0;
        try (InputStream file = source.open()) {
            header = Header.read(file);
            if (password.length == 0) {
                throw new BackupException(BackupException.Reason.WRONG_PASSWORD);
            }
            keys = Keys.derive(header.kind, password, header.salt, header.iterations);
            if (!CredentialHasher.constantTimeEquals(keys.check, header.check)) {
                throw new BackupException(BackupException.Reason.WRONG_PASSWORD);
            }
            Reader content = new Reader(file, header, keys);
            while (content.nextChunk()) length += content.mAvailable;
        }
        return new Verified(source, header, keys, length);
    }

    /** A backup that has been checked from beginning to end. Closing it wipes the key. */
    public static final class Verified implements Closeable {
        /** Length of the content in bytes. */
        final long length;
        private final Source mSource;
        private final Header mHeader;
        private final Keys mKeys;

        private Verified(Source source, Header header, Keys keys, long length) {
            mSource = source;
            mHeader = header;
            mKeys = keys;
            this.length = length;
        }

        /**
         * The content from its beginning, each time it is called. Reading it throws a
         * {@link BackupException} if the file has been changed since it was checked.
         */
        @NonNull
        public InputStream content() throws IOException {
            InputStream file = mSource.open();
            try {
                Header header = Header.read(file);
                if (!Arrays.equals(header.bytes, mHeader.bytes)) {
                    throw new BackupException(BackupException.Reason.DAMAGED);
                }
                return new Reader(file, header, mKeys);
            } catch (IOException | RuntimeException e) {
                file.close();
                throw e;
            }
        }

        @Override
        public void close() {
            Arrays.fill(mKeys.encryption, (byte) 0);
        }
    }

    /** Encrypts what is written to it. */
    public static final class Writer extends OutputStream {
        private final OutputStream mOut;
        private final ChunkCipher mCipher;
        private final byte[] mChunk;
        private int mLength;
        private boolean mFinished;
        private boolean mClosed;

        private Writer(OutputStream out, ChunkCipher cipher, int chunkSize) {
            mOut = out;
            mCipher = cipher;
            mChunk = new byte[chunkSize];
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        @Override
        public void write(@NonNull byte[] bytes, int offset, int length) throws IOException {
            if (mFinished || mClosed) throw new IOException("already finished");
            while (length > 0) {
                // A full chunk waits until more comes: only then is it certainly not the last one.
                if (mLength == mChunk.length) writeChunk(false);
                int count = Math.min(length, mChunk.length - mLength);
                System.arraycopy(bytes, offset, mChunk, mLength, count);
                mLength += count;
                offset += count;
                length -= count;
            }
        }

        /** Completes the file. Call only when everything has been written. */
        public void finish() throws IOException {
            if (mFinished) return;
            if (mClosed) throw new IOException("closed before it was finished");
            writeChunk(true);
            mFinished = true;
            mOut.flush();
        }

        /** Without {@link #finish()} before it, the file stays incomplete and cannot be opened. */
        @Override
        public void close() throws IOException {
            mClosed = true;
            Arrays.fill(mChunk, (byte) 0);
            mOut.close();
        }

        private void writeChunk(boolean last) throws IOException {
            try {
                mOut.write(mCipher.next(mChunk, mLength, last));
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("AES-GCM failed", e);
            }
            mLength = 0;
        }
    }

    /** Decrypts chunk by chunk. Nothing of a chunk is given out before all of it was checked. */
    private static final class Reader extends InputStream {
        private final InputStream mFile;
        private final ChunkCipher mCipher;
        /** One chunk with its tag, and the first byte of the next one. */
        private final byte[] mBuffer;
        private int mBuffered;
        private byte[] mContent = {};
        private int mPosition;
        private int mAvailable;
        private boolean mEnded;
        private boolean mFailed;

        Reader(InputStream file, Header header, Keys keys) {
            mFile = file;
            mCipher = new ChunkCipher(Cipher.DECRYPT_MODE, keys, header.bytes, header.noncePrefix);
            mBuffer = new byte[header.chunkSize + TAG_LENGTH + 1];
        }

        /** Returns false after the last chunk. */
        boolean nextChunk() throws IOException {
            if (mFailed) throw new BackupException(BackupException.Reason.DAMAGED);
            if (mEnded) return false;
            mAvailable = 0;
            mBuffered += readFully(mFile, mBuffer, mBuffered);
            boolean last = mBuffered < mBuffer.length;
            int length = last ? mBuffered : mBuffer.length - 1;
            // Stays set after a failure, so that a caller who ignores it gets no more content.
            mFailed = true;
            if (length < TAG_LENGTH) throw new BackupException(BackupException.Reason.DAMAGED);
            try {
                mContent = mCipher.next(mBuffer, length, last);
            } catch (GeneralSecurityException e) {
                throw new BackupException(BackupException.Reason.DAMAGED);
            }
            mFailed = false;
            mPosition = 0;
            mAvailable = mContent.length;
            mEnded = last;
            if (!last) {
                mBuffer[0] = mBuffer[length];
                mBuffered = 1;
            }
            return true;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
        }

        @Override
        public int read(@NonNull byte[] bytes, int offset, int length) throws IOException {
            if (length == 0) return 0;
            while (mAvailable == 0) {
                if (!nextChunk()) return -1;
            }
            int count = Math.min(length, mAvailable);
            System.arraycopy(mContent, mPosition, bytes, offset, count);
            mPosition += count;
            mAvailable -= count;
            return count;
        }

        @Override
        public void close() throws IOException {
            mFile.close();
        }
    }

    /** Encrypts or decrypts the chunks of one file, in order. */
    private static final class ChunkCipher {
        private final int mMode;
        private final SecretKeySpec mKey;
        private final byte[] mHeader;
        private final byte[] mNoncePrefix;
        private final Cipher mCipher;
        private long mNumber;

        ChunkCipher(int mode, Keys keys, byte[] header, byte[] noncePrefix) {
            mMode = mode;
            mKey = new SecretKeySpec(keys.encryption, "AES");
            mHeader = header;
            mNoncePrefix = noncePrefix;
            try {
                mCipher = Cipher.getInstance("AES/GCM/NoPadding");
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("AES-GCM is missing", e); // every Android has it
            }
        }

        byte[] next(byte[] chunk, int length, boolean last) throws GeneralSecurityException {
            // Numbers must not repeat, or two chunks would share a nonce. That is after 256 TB.
            if (mNumber > 0xFFFFFFFFL) throw new IllegalStateException("too long");
            byte[] nonce = ByteBuffer.allocate(NONCE_PREFIX_LENGTH + 5)
                .put(mNoncePrefix)
                .putInt((int) mNumber++)
                .put((byte) (last ? 1 : 0))
                .array();
            mCipher.init(mMode, mKey, new GCMParameterSpec(TAG_LENGTH * 8, nonce));
            mCipher.updateAAD(mHeader);
            return mCipher.doFinal(chunk, 0, length);
        }
    }

    private static final class Header {
        final byte[] bytes = new byte[HEADER_LENGTH];
        final Kind kind;
        final int iterations;
        final int chunkSize;
        final byte[] salt = new byte[SALT_LENGTH];
        final byte[] noncePrefix = new byte[NONCE_PREFIX_LENGTH];
        final byte[] check = new byte[CHECK_LENGTH];

        private Header(InputStream file) throws IOException {
            int length = readFully(file, bytes, 0);
            kind = Kind.of(Arrays.copyOf(bytes, length));
            if (kind == null) throw new BackupException(BackupException.Reason.NOT_A_BACKUP);
            // Before the length, because the header of another version may be shorter.
            if (length >= START_LENGTH && bytes[MAGIC_LENGTH] != VERSION) {
                throw new BackupException(BackupException.Reason.UNSUPPORTED_VERSION);
            }
            if (length < HEADER_LENGTH) throw new BackupException(BackupException.Reason.DAMAGED);

            ByteBuffer rest = ByteBuffer.wrap(bytes);
            rest.position(START_LENGTH);
            int flags = rest.get();
            int kdf = rest.get();
            int cipher = rest.get();
            if (flags != 0 || kdf != KDF_PBKDF2_SHA1 || cipher != CIPHER_AES_256_GCM_CHUNKS) {
                throw new BackupException(BackupException.Reason.UNSUPPORTED_VERSION);
            }
            iterations = rest.getInt();
            chunkSize = rest.getInt();
            if (iterations < 1 || iterations > MAX_ITERATIONS
                || chunkSize < 1 || chunkSize > MAX_CHUNK_SIZE) {
                throw new BackupException(BackupException.Reason.DAMAGED);
            }
            rest.get(salt).get(noncePrefix).get(check);
        }

        static Header read(InputStream file) throws IOException {
            return new Header(file);
        }
    }

    private static final class Keys {
        final byte[] encryption;
        /** Stored in the file, to tell a wrong password from a damaged file. */
        final byte[] check;

        private Keys(byte[] encryption, byte[] check) {
            this.encryption = encryption;
            this.check = check;
        }

        static Keys derive(Kind kind, char[] password, byte[] salt, int iterations) {
            // The same letter with an accent can be typed as one or as two characters.
            char[] normalized = Normalizer.normalize(CharBuffer.wrap(password), Normalizer.Form.NFC)
                .toCharArray();
            byte[] master = CredentialHasher.pbkdf2(normalized, salt, iterations, 20);
            Arrays.fill(normalized, '\0');
            try {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(master, "HmacSHA256"));
                byte[] encryption = mac.doFinal(label(kind, "enc"));
                byte[] check = Arrays.copyOf(mac.doFinal(label(kind, "check")), CHECK_LENGTH);
                return new Keys(encryption, check);
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("HMAC is missing", e); // every Android has it
            } finally {
                Arrays.fill(master, (byte) 0);
            }
        }

        private static byte[] label(Kind kind, String use) {
            return (kind.mKeyLabel + " backup v1 " + use + "\u0001")
                .getBytes(StandardCharsets.US_ASCII);
        }
    }

    /** Fills the buffer from a position on, unless the file ends. Returns how much it read. */
    private static int readFully(InputStream in, byte[] buffer, int from) throws IOException {
        int position = from;
        while (position < buffer.length) {
            int count = in.read(buffer, position, buffer.length - position);
            if (count < 0) break;
            position += count;
        }
        return position - from;
    }
}
