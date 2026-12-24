package androidsamples.java.ManageExpenses.lock;

import androidx.annotation.NonNull;

import java.util.Arrays;

/**
 * The digits typed so far. An array that is wiped after use, never a String, and never in saved
 * state.
 */
final class PinBuffer {
    private final char[] mDigits = new char[PinRules.MAX_LENGTH];
    private int mLength;
    /** Too many digits: remembered, so that a PIN followed by more digits does not unlock. */
    private boolean mOverflow;

    void append(char digit) {
        if (mLength < mDigits.length) {
            mDigits[mLength++] = digit;
        } else {
            mOverflow = true;
        }
    }

    void backspace() {
        if (mOverflow) {
            mOverflow = false;
        } else if (mLength > 0) {
            mDigits[--mLength] = '\0';
        }
    }

    /** One more than the maximum if there were too many digits. */
    int length() {
        return mLength + (mOverflow ? 1 : 0);
    }

    boolean isEmpty() {
        return length() == 0;
    }

    /**
     * Returns the digits and empties the buffer. The caller wipes the array. After too many digits
     * it ends with an x, which matches no PIN.
     */
    @NonNull
    char[] take() {
        char[] digits = Arrays.copyOf(mDigits, length());
        if (mOverflow) digits[mLength] = 'x';
        clear();
        return digits;
    }

    void clear() {
        Arrays.fill(mDigits, '\0');
        mLength = 0;
        mOverflow = false;
    }
}
