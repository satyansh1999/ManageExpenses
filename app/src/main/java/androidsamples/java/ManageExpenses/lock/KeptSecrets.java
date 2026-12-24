package androidsamples.java.ManageExpenses.lock;

import android.widget.EditText;

import androidx.annotation.NonNull;

import java.util.Arrays;

/**
 * Carries passwords and answers over a rotation. Their fields must not save themselves, because
 * saved state can be written to the storage. This belongs into a view model, holds the texts only
 * while the screen is built again, and wipes them then.
 */
public final class KeptSecrets {
    private char[][] mTexts = {};
    private int mFocused = -1;

    /** Call from {@code onStop}, and only while the activity is changing configurations. */
    public void keep(@NonNull EditText... fields) {
        wipe();
        mTexts = new char[fields.length][];
        for (int i = 0; i < fields.length; i++) {
            mTexts[i] = QuestionForm.chars(fields[i]);
            if (fields[i].isFocused()) mFocused = i;
        }
    }

    /** Call with the same fields, once nothing else sets their text any more. */
    public void giveBack(@NonNull EditText... fields) {
        for (int i = 0; i < mTexts.length; i++) {
            if (mTexts[i].length == 0) continue;
            fields[i].setText(mTexts[i], 0, mTexts[i].length);
            fields[i].setSelection(mTexts[i].length);
        }
        if (mFocused >= 0) fields[mFocused].requestFocus();
        wipe();
    }

    /** Call from {@code onCleared} too, for a screen that is not built again after all. */
    public void wipe() {
        for (char[] text : mTexts) Arrays.fill(text, '\0');
        mTexts = new char[0][];
        mFocused = -1;
    }
}
