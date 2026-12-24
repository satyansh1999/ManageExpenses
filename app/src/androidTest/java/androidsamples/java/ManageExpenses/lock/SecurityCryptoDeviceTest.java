package androidsamples.java.ManageExpenses.lock;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import javax.crypto.KeyGenerator;

import androidsamples.java.ManageExpenses.data.backup.BackupCrypto;
import androidsamples.java.ManageExpenses.data.backup.BackupException;
import androidsamples.java.ManageExpenses.data.backup.PasswordBox;

/**
 * The cryptography of a real Android, which is another implementation than that of the JVM tests
 * and may differ in details, such as the exception for a chunk that is too short.
 */
@RunWith(AndroidJUnit4.class)
public class SecurityCryptoDeviceTest {
    /** The same file as in BackupCryptoTest. */
    private static final byte[] GOLDEN = CredentialHasher.fromHex(
        "4d454241434b555001000101000003e800000010000102030405060708090a0b0c0d0e0fa0a1a2a3"
        + "a4a5a61d8e3f4cd5be90dca172f6ac61ebae8345a607e17eeb8e215d6c90b9ef24ad775b0aa427ad"
        + "f484b24d60bffd88bec5e4267965c553ebd13fc4e10ad671217977b156fb33844ce23a2f");
    private static final char[] PASSWORD = "correct horse battery".toCharArray();

    private static byte[] decrypt(byte[] file) throws IOException {
        try (BackupCrypto.Verified backup =
                 BackupCrypto.open(() -> new ByteArrayInputStream(file), PASSWORD);
             InputStream content = backup.content()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (int b; (b = content.read()) >= 0; ) out.write(b);
            return out.toByteArray();
        }
    }

    @Test
    public void pbkdf2_matchesRfc6070() {
        assertEquals("4b007901b765489abead49d926f721d065a429c1",
            CredentialHasher.toHex(CredentialHasher.pbkdf2("password".toCharArray(),
                "salt".getBytes(StandardCharsets.US_ASCII), 4096, 20)));
    }

    @Test
    public void goldenBackup_opens() throws IOException {
        assertArrayEquals("Rent 1200, Food 43.50 ☃".getBytes(StandardCharsets.UTF_8),
            decrypt(GOLDEN));
    }

    @Test
    public void normalBackup_roundTrip() throws IOException {
        byte[] content = new byte[200_000];
        Arrays.fill(content, (byte) 7);
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        try (BackupCrypto.Writer out = BackupCrypto.encrypt(file, PASSWORD)) {
            out.write(content);
            out.finish();
        }
        assertArrayEquals(content, decrypt(file.toByteArray()));
    }

    @Test
    public void everyCutOffOrChangedFile_isRefused() {
        for (int i = BackupCrypto.HEADER_LENGTH; i < GOLDEN.length; i++) {
            byte[] shorter = Arrays.copyOf(GOLDEN, i);
            assertThrows("cut at " + i, BackupException.class, () -> decrypt(shorter));
            byte[] changed = GOLDEN.clone();
            changed[i] ^= 1;
            assertThrows("byte " + i, BackupException.class, () -> decrypt(changed));
        }
    }

    @Test
    public void passwordBox_opensOnlyWithItsKey() throws GeneralSecurityException {
        PasswordBox box = new PasswordBox.Keystore();
        String sealed = box.seal(PASSWORD);
        assertArrayEquals(PASSWORD, box.open(sealed));
        assertArrayEquals(PASSWORD, new PasswordBox.Keystore().open(sealed));
        box.destroy();
        assertThrows(GeneralSecurityException.class, () -> box.open(sealed));
    }

    @Test
    public void passwordBox_replacesAKeyThatCannotBeUsed() throws GeneralSecurityException {
        PasswordBox box = new PasswordBox.Keystore();
        box.destroy();
        KeyGenerator other =
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        other.init(new KeyGenParameterSpec.Builder("auto_backup_password",
            KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
            .build());
        other.generateKey();
        assertArrayEquals(PASSWORD, box.open(box.seal(PASSWORD)));
        box.destroy();
    }
}
