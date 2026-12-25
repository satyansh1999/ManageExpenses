package io.github.satyanshs.kakei.data.backup;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import io.github.satyanshs.kakei.lock.CredentialHasher;

public class BackupCryptoTest {
    private static final int FAST = 1_000;
    private static final int CHUNK = 16;
    private static final int SEALED_CHUNK = CHUNK + BackupCrypto.TAG_LENGTH;
    private static final char[] PASSWORD = "correct horse battery".toCharArray();

    /**
     * "Rent 1200, Food 43.50 ☃" with the password above, 1,000 iterations, chunks of 16 bytes,
     * salt 00 to 0f and nonce prefix a0 to a6. Checked with the Python program in docs/SECURITY.md.
     * Never change it: if it can no longer be opened, neither can the backups of the users.
     */
    private static final String GOLDEN =
        "4b414b454942414b01000101000003e800000010000102030405060708090a0b0c0d0e0fa0a1a2a3"
        + "a4a5a67a9cd2b509fd82df5d0a588908291db302b62a48b58fc102b647b8643b3fae52052bd95115"
        + "6ba52caf3a09e883501ed88a8c883ed4e6c0d00472ca65fc4e24d7d1cffc3a4d58733a55";
    private static final String EARLIER_GOLDEN =
        "4d454241434b555001000101000003e800000010000102030405060708090a0b0c0d0e0fa0a1a2a3"
        + "a4a5a61d8e3f4cd5be90dca172f6ac61ebae8345a607e17eeb8e215d6c90b9ef24ad775b0aa427ad"
        + "f484b24d60bffd88bec5e4267965c553ebd13fc4e10ad671217977b156fb33844ce23a2f";
    private static final byte[] GOLDEN_CONTENT =
        "Rent 1200, Food 43.50 ☃".getBytes(StandardCharsets.UTF_8);

    private static byte[] sequence(int start, int length) {
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) bytes[i] = (byte) (start + i);
        return bytes;
    }

    private static byte[] encrypt(byte[] content, char[] password, int saltStart)
        throws IOException {
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        try (BackupCrypto.Writer out = BackupCrypto.encrypt(file, password, FAST, CHUNK,
            sequence(saltStart, 16), sequence(0xA0, 7))) {
            out.write(content);
            out.finish();
        }
        return file.toByteArray();
    }

    private static byte[] encrypt(byte[] content) throws IOException {
        return encrypt(content, PASSWORD, 0);
    }

    private static byte[] decrypt(byte[] file, char[] password) throws IOException {
        try (BackupCrypto.Verified backup =
                 BackupCrypto.open(() -> new ByteArrayInputStream(file), password);
             InputStream content = backup.content()) {
            byte[] bytes = readAll(content);
            assertEquals(bytes.length, backup.length);
            return bytes;
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[7]; // not a multiple of the chunk size
        for (int count; (count = in.read(buffer)) >= 0; ) out.write(buffer, 0, count);
        return out.toByteArray();
    }

    private static void assertRefused(String what, BackupException.Reason reason, byte[] file,
                                      char[] password) {
        BackupException e = assertThrows(what, BackupException.class,
            () -> BackupCrypto.open(() -> new ByteArrayInputStream(file), password));
        assertEquals(what, reason, e.reason);
    }

    private static void assertDamaged(String what, byte[] file) {
        assertRefused(what, BackupException.Reason.DAMAGED, file, PASSWORD);
    }

    /** The header, then each chunk. */
    private static List<byte[]> split(byte[] file) {
        List<byte[]> parts = new ArrayList<>();
        parts.add(Arrays.copyOf(file, BackupCrypto.HEADER_LENGTH));
        for (int at = BackupCrypto.HEADER_LENGTH; at < file.length; at += SEALED_CHUNK) {
            parts.add(Arrays.copyOfRange(file, at, Math.min(at + SEALED_CHUNK, file.length)));
        }
        return parts;
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        for (byte[] part : parts) file.write(part, 0, part.length);
        return file.toByteArray();
    }

    @Test
    public void roundTrip_ofEveryLengthAroundTheChunkSize() throws IOException {
        for (int length = 0; length <= 3 * CHUNK + 1; length++) {
            byte[] content = sequence(7, length);
            byte[] file = encrypt(content);
            int chunks = Math.max(1, (length + CHUNK - 1) / CHUNK);
            assertEquals(BackupCrypto.HEADER_LENGTH + length + chunks * BackupCrypto.TAG_LENGTH,
                file.length);
            assertArrayEquals("length " + length, content, decrypt(file, PASSWORD));
        }
    }

    @Test
    public void howTheContentIsWritten_doesNotMatter() throws IOException {
        byte[] content = sequence(0, 100);
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        try (BackupCrypto.Writer out = BackupCrypto.encrypt(file, PASSWORD, FAST, CHUNK,
            sequence(0, 16), sequence(0xA0, 7))) {
            out.write(content[0]);
            out.write(content, 1, 0);
            out.write(content, 1, 40);
            out.flush();
            for (int i = 41; i < 100; i++) out.write(content[i]);
            out.finish();
        }
        assertArrayEquals(encrypt(content), file.toByteArray());
    }

    @Test
    public void normalSettings_andContentReadTwice() throws IOException {
        byte[] content = new byte[300_000];
        new Random(1).nextBytes(content);
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        try (BackupCrypto.Writer out = BackupCrypto.encrypt(file, PASSWORD)) {
            out.write(content);
            out.finish();
        }
        try (BackupCrypto.Verified backup = BackupCrypto.open(
            () -> new ByteArrayInputStream(file.toByteArray()), PASSWORD)) {
            assertArrayEquals(content, readAll(backup.content()));
            assertArrayEquals(content, readAll(backup.content()));
        }
    }

    @Test
    public void golden_opensForEver() throws IOException {
        assertArrayEquals(GOLDEN_CONTENT, decrypt(CredentialHasher.fromHex(GOLDEN), PASSWORD));
        assertArrayEquals("from before version 15", GOLDEN_CONTENT,
            decrypt(CredentialHasher.fromHex(EARLIER_GOLDEN), PASSWORD));
        assertEquals(GOLDEN, CredentialHasher.toHex(encrypt(GOLDEN_CONTENT)));
    }

    @Test
    public void headerLayout() throws IOException {
        byte[] file = encrypt(sequence(0, 5));
        assertTrue(BackupCrypto.isEncryptedBackup(file));
        assertEquals("KAKEIBAK", new String(file, 0, 8, StandardCharsets.US_ASCII));
        assertArrayEquals(new byte[] {1, 0, 1, 1}, Arrays.copyOfRange(file, 8, 12));
        assertEquals(FAST, ByteBuffer.wrap(file, 12, 4).getInt());
        assertEquals(CHUNK, ByteBuffer.wrap(file, 16, 4).getInt());
        assertArrayEquals(sequence(0, 16), Arrays.copyOfRange(file, 20, 36));
        assertArrayEquals(sequence(0xA0, 7), Arrays.copyOfRange(file, 36, 43));
    }

    @Test
    public void everyBackup_hasItsOwnSaltAndNonce() throws IOException {
        ByteArrayOutputStream a = new ByteArrayOutputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        BackupCrypto.encrypt(a, PASSWORD).close();
        BackupCrypto.encrypt(b, PASSWORD).close();
        assertFalse(Arrays.equals(Arrays.copyOfRange(a.toByteArray(), 20, 36),
            Arrays.copyOfRange(b.toByteArray(), 20, 36)));
        assertFalse(Arrays.equals(Arrays.copyOfRange(a.toByteArray(), 36, 43),
            Arrays.copyOfRange(b.toByteArray(), 36, 43)));
    }

    @Test
    public void passwords() throws IOException {
        byte[] content = sequence(0, 40);
        byte[] file = encrypt(content);
        assertRefused("other", BackupException.Reason.WRONG_PASSWORD, file,
            "correct horse batterY".toCharArray());
        assertRefused("empty", BackupException.Reason.WRONG_PASSWORD, file, new char[0]);
        assertThrows(IllegalArgumentException.class, () -> encrypt(content, new char[0], 0));

        char[] unicode = "pässwörd 🔒 密码".toCharArray();
        assertArrayEquals(content, decrypt(encrypt(content, unicode, 0), unicode));
        // The accent as part of the letter and as a character of its own
        assertArrayEquals(content, decrypt(encrypt(content, "Jos\u00e9".toCharArray(), 0),
            "Jose\u0301".toCharArray()));
        assertEquals("correct horse battery", new String(PASSWORD)); // not wiped for the caller
    }

    @Test
    public void everyChangedByte_isDetected() throws IOException {
        byte[] file = encrypt(sequence(0, 40));
        for (int i = 0; i < file.length; i++) {
            byte[] changed = file.clone();
            changed[i] ^= 0x01;
            // The iterations are changed in their lowest byte only, or the test would take hours.
            if (i >= 12 && i < 15) continue;
            assertThrows("byte " + i, BackupException.class, () -> decrypt(changed, PASSWORD));
        }
    }

    @Test
    public void swappedChunks_areDetected() throws IOException {
        List<byte[]> p = split(encrypt(sequence(0, 4 * CHUNK)));
        assertEquals(5, p.size());
        assertDamaged("1 and 2", join(p.get(0), p.get(2), p.get(1), p.get(3), p.get(4)));
        assertDamaged("2 and 3", join(p.get(0), p.get(1), p.get(3), p.get(2), p.get(4)));
        assertDamaged("last two", join(p.get(0), p.get(1), p.get(2), p.get(4), p.get(3)));
    }

    @Test
    public void missingChunks_areDetected() throws IOException {
        List<byte[]> p = split(encrypt(sequence(0, 3 * CHUNK)));
        assertDamaged("first", join(p.get(0), p.get(2), p.get(3)));
        assertDamaged("middle", join(p.get(0), p.get(1), p.get(3)));
        assertDamaged("last", join(p.get(0), p.get(1), p.get(2)));
        assertDamaged("all but the first", join(p.get(0), p.get(1)));
        assertDamaged("all but the last", join(p.get(0), p.get(3)));
        assertDamaged("all", p.get(0));
    }

    @Test
    public void repeatedAndAddedChunks_areDetected() throws IOException {
        List<byte[]> p = split(encrypt(sequence(0, 3 * CHUNK)));
        assertDamaged("first twice", join(p.get(0), p.get(1), p.get(1), p.get(2), p.get(3)));
        assertDamaged("last twice", join(p.get(0), p.get(1), p.get(2), p.get(3), p.get(3)));
        assertDamaged("one byte more", join(p.get(0), p.get(1), p.get(2), p.get(3), new byte[1]));
        assertDamaged("zeros", join(p.get(0), p.get(1), p.get(2), p.get(3), new byte[100]));
        byte[] whole = join(p.toArray(new byte[0][]));
        assertDamaged("two files", join(whole, whole));
    }

    @Test
    public void chunksOfAnotherBackup_areDetected() throws IOException {
        List<byte[]> mine = split(encrypt(sequence(0, 3 * CHUNK)));
        List<byte[]> other = split(encrypt(sequence(100, 3 * CHUNK), PASSWORD, 50));
        for (int i = 1; i <= 3; i++) {
            List<byte[]> mixed = new ArrayList<>(mine);
            mixed.set(i, other.get(i));
            assertDamaged("chunk " + i, join(mixed.toArray(new byte[0][])));
        }
        List<byte[]> otherHeader = new ArrayList<>(mine);
        otherHeader.set(0, other.get(0));
        assertDamaged("header", join(otherHeader.toArray(new byte[0][])));
    }

    @Test
    public void fileCutOffAnywhere_isRefused() throws IOException {
        byte[] file = encrypt(sequence(0, 40));
        for (int length = 0; length < file.length; length++) {
            assertRefused("length " + length, length < 8
                    ? BackupException.Reason.NOT_A_BACKUP : BackupException.Reason.DAMAGED,
                Arrays.copyOf(file, length), PASSWORD);
        }
    }

    @Test
    public void newerVersions_areNamedAsSuch() throws IOException {
        byte[] file = encrypt(sequence(0, 5));
        for (int position : new int[] {8, 9, 10, 11}) {
            byte[] newer = file.clone();
            newer[position] = 2;
            assertRefused("byte " + position, BackupException.Reason.UNSUPPORTED_VERSION, newer,
                PASSWORD);
        }
        byte[] shorter = Arrays.copyOf(file, 12);
        shorter[8] = 2;
        assertRefused("short", BackupException.Reason.UNSUPPORTED_VERSION, shorter, PASSWORD);
    }

    @Test
    public void absurdSizesInTheHeader_areRefusedAtOnce() throws IOException {
        byte[] file = encrypt(sequence(0, 5));
        for (int value : new int[] {0, -1, Integer.MAX_VALUE}) {
            byte[] iterations = file.clone();
            ByteBuffer.wrap(iterations).putInt(12, value);
            assertDamaged("iterations " + value, iterations);
            byte[] chunk = file.clone();
            ByteBuffer.wrap(chunk).putInt(16, value);
            assertDamaged("chunk size " + value, chunk);
        }
    }

    @Test
    public void otherFiles_areNotBackups() {
        for (String text : new String[] {"", "Id,Group", "KAKEIBAQ and more", "MEBACKUQ", "DDBACKUP"}) {
            byte[] file = text.getBytes(StandardCharsets.US_ASCII);
            assertFalse(BackupCrypto.isEncryptedBackup(file));
            assertRefused(text, BackupException.Reason.NOT_A_BACKUP, file, PASSWORD);
        }
    }

    @Test
    public void closingWithoutFinishing_leavesADamagedFile() throws IOException {
        for (int length : new int[] {0, 5, CHUNK, 40}) {
            ByteArrayOutputStream file = new ByteArrayOutputStream();
            BackupCrypto.Writer out = BackupCrypto.encrypt(file, PASSWORD, FAST, CHUNK,
                sequence(0, 16), sequence(0, 7));
            out.write(sequence(0, length));
            out.close(); // as try-with-resources does after an exception
            assertDamaged("length " + length, file.toByteArray());
            assertThrows(IOException.class, out::finish);
            assertThrows(IOException.class, () -> out.write(1));
        }
    }

    @Test
    public void fileChangedAfterTheCheck_isDetectedWhileReading() throws IOException {
        byte[] content = sequence(0, 3 * CHUNK);
        byte[] good = encrypt(content);
        byte[][] current = {good};
        try (BackupCrypto.Verified backup =
                 BackupCrypto.open(() -> new ByteArrayInputStream(current[0]), PASSWORD)) {
            current[0] = encrypt(content, PASSWORD, 50);
            assertThrows("another backup", BackupException.class, backup::content);

            current[0] = Arrays.copyOf(good, good.length - SEALED_CHUNK);
            InputStream cutOff = backup.content();
            assertEquals(CHUNK, cutOff.read(new byte[CHUNK]));
            assertThrows("cut off", BackupException.class, () -> readAll(cutOff));
            // And not "end of file" for a caller who tries again.
            assertThrows("again", BackupException.class, cutOff::read);

            current[0] = good;
            assertArrayEquals(content, readAll(backup.content()));
        }
    }

    @Test
    public void unreadableFile_isNotCalledDamaged() {
        IOException e = assertThrows(IOException.class, () -> BackupCrypto.open(() -> {
            throw new IOException("no permission");
        }, PASSWORD));
        assertFalse(e instanceof BackupException);
    }

    /** Neither side may collect more than about one chunk, however long the content is. */
    @Test
    public void memory_staysConstant() throws IOException {
        int chunks = 1_000;
        long[] written = {0};
        ByteArrayOutputStream file = new ByteArrayOutputStream() {
            @Override
            public synchronized void write(byte[] bytes, int offset, int length) {
                super.write(bytes, offset, length);
                written[0] += length;
            }
        };
        try (BackupCrypto.Writer out = BackupCrypto.encrypt(file, PASSWORD, FAST, CHUNK,
            sequence(0, 16), sequence(0, 7))) {
            for (int i = 1; i <= chunks; i++) {
                out.write(new byte[CHUNK]);
                assertTrue(written[0] >= BackupCrypto.HEADER_LENGTH + (i - 1L) * SEALED_CHUNK);
            }
            out.finish();
        }
        CountingSource source = new CountingSource(file.toByteArray());
        try (BackupCrypto.Verified backup = BackupCrypto.open(source, PASSWORD);
             InputStream content = backup.content()) {
            assertNotNull(source.current);
            for (int i = 1; i <= chunks; i++) {
                assertEquals(CHUNK, content.read(new byte[CHUNK]));
                assertTrue(source.current.count
                    <= BackupCrypto.HEADER_LENGTH + (long) i * SEALED_CHUNK + 1);
            }
            assertEquals(-1, content.read());
        }
        assertEquals(2, source.closed);
    }

    private static final class CountingSource implements BackupCrypto.Source {
        private final byte[] mFile;
        Counting current;
        int closed;

        CountingSource(byte[] file) {
            mFile = file;
        }

        @Override
        public InputStream open() {
            current = new Counting();
            return current;
        }

        private final class Counting extends ByteArrayInputStream {
            long count;

            Counting() {
                super(mFile);
            }

            @Override
            public synchronized int read(byte[] bytes, int offset, int length) {
                int read = super.read(bytes, offset, Math.min(length, 5)); // as slow files do
                if (read > 0) count += read;
                return read;
            }

            @Override
            public void close() {
                closed++;
            }
        }
    }
}
