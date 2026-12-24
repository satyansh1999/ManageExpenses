package androidsamples.java.ManageExpenses.data.backup;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Encrypts the password of the automatic backup for storing it. An interface, because the Android
 * Keystore exists only on a phone.
 */
public interface PasswordBox {
    @NonNull
    String seal(@NonNull char[] password) throws GeneralSecurityException;

    /** @throws GeneralSecurityException if the key is gone or the text was changed */
    @NonNull
    char[] open(@NonNull String sealed) throws GeneralSecurityException;

    /** Makes everything that was sealed unreadable. Never throws. */
    void destroy();

    /**
     * With a key that never leaves the Android Keystore. It needs no unlocking by the user, because
     * the backup also runs in the background.
     */
    final class Keystore implements PasswordBox {
        private static final String PROVIDER = "AndroidKeyStore";
        private static final String ALIAS = "auto_backup_password";
        private static final String CIPHER = "AES/GCM/NoPadding";
        private static final int NONCE_LENGTH = 12;

        @NonNull
        @Override
        public String seal(@NonNull char[] password) throws GeneralSecurityException {
            ByteBuffer encoded = StandardCharsets.UTF_8.encode(CharBuffer.wrap(password));
            byte[] plain = new byte[encoded.remaining()];
            encoded.get(plain);
            Arrays.fill(encoded.array(), (byte) 0);
            try {
                try {
                    return seal(plain);
                } catch (GeneralSecurityException | RuntimeException e) {
                    // The key may be damaged. Whatever it sealed is being replaced now anyway.
                    destroy();
                    return seal(plain);
                }
            } catch (RuntimeException e) {
                throw new GeneralSecurityException(e); // some phones throw these for a bad key
            } finally {
                Arrays.fill(plain, (byte) 0);
            }
        }

        private static String seal(byte[] plain) throws GeneralSecurityException {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, key(true));
            byte[] secret = cipher.doFinal(plain);
            byte[] nonce = cipher.getIV(); // chosen by the Keystore, which allows no other
            byte[] all = Arrays.copyOf(nonce, nonce.length + secret.length);
            System.arraycopy(secret, 0, all, nonce.length, secret.length);
            return Base64.encodeToString(all, Base64.NO_WRAP);
        }

        @NonNull
        @Override
        public char[] open(@NonNull String sealed) throws GeneralSecurityException {
            try {
                byte[] all = Base64.decode(sealed, Base64.NO_WRAP);
                Cipher cipher = Cipher.getInstance(CIPHER);
                cipher.init(Cipher.DECRYPT_MODE, key(false),
                    new GCMParameterSpec(128, all, 0, NONCE_LENGTH));
                byte[] plain = cipher.doFinal(all, NONCE_LENGTH, all.length - NONCE_LENGTH);
                CharBuffer decoded = StandardCharsets.UTF_8.decode(ByteBuffer.wrap(plain));
                Arrays.fill(plain, (byte) 0);
                char[] password = new char[decoded.remaining()];
                decoded.get(password);
                Arrays.fill(decoded.array(), '\0');
                return password;
            } catch (RuntimeException e) {
                throw new GeneralSecurityException(e);
            }
        }

        @Override
        public void destroy() {
            try {
                keyStore().deleteEntry(ALIAS);
            } catch (GeneralSecurityException | RuntimeException e) {
                // The sealed text is deleted as well, so the key alone is of no use.
            }
        }

        private static KeyStore keyStore() throws GeneralSecurityException {
            KeyStore store = KeyStore.getInstance(PROVIDER);
            try {
                store.load(null);
            } catch (IOException e) {
                throw new GeneralSecurityException(e);
            }
            return store;
        }

        private static Key key(boolean create) throws GeneralSecurityException {
            Key key = keyStore().getKey(ALIAS, null);
            if (key != null) return key;
            if (!create) throw new GeneralSecurityException("The key is gone");
            KeyGenerator generator =
                KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER);
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
            return generator.generateKey();
        }
    }
}
