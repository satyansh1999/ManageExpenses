package androidsamples.java.ManageExpenses.testing;

import androidx.annotation.NonNull;

import java.security.GeneralSecurityException;

import androidsamples.java.ManageExpenses.data.backup.PasswordBox;

/** In place of the Android Keystore. Turns the text around instead of encrypting it. */
public final class FakePasswordBox implements PasswordBox {
    /** The key is gone. */
    public boolean lost;
    /** Nothing can be stored. */
    public boolean refuses;

    @NonNull
    @Override
    public String seal(@NonNull char[] password) throws GeneralSecurityException {
        if (refuses) throw new GeneralSecurityException();
        lost = false;
        return new StringBuilder(new String(password)).reverse().toString();
    }

    @NonNull
    @Override
    public char[] open(@NonNull String sealed) throws GeneralSecurityException {
        if (lost) throw new GeneralSecurityException();
        return new StringBuilder(sealed).reverse().toString().toCharArray();
    }

    @Override
    public void destroy() {
        lost = true;
    }
}
