package androidsamples.java.ManageExpenses.lock;

import androidx.annotation.NonNull;

/**
 * What a new PIN must look like. Only the digits 1 to 6, because the black lock screen has six
 * hidden zones. Five digits give 7,776 combinations; what makes guessing slow are the waits of
 * {@link LockoutPolicy}.
 */
final class PinRules {
    static final int MIN_LENGTH = 5;
    static final int MAX_LENGTH = 12;

    enum Problem { OK, TOO_SHORT, TOO_LONG, INVALID_DIGIT, ALL_SAME, SEQUENCE }

    private PinRules() {}

    @NonNull
    static Problem check(@NonNull char[] pin) {
        for (char c : pin) {
            if (c < '1' || c > '6') return Problem.INVALID_DIGIT;
        }
        if (pin.length < MIN_LENGTH) return Problem.TOO_SHORT;
        if (pin.length > MAX_LENGTH) return Problem.TOO_LONG;

        boolean allSame = true;
        boolean ascending = true;
        boolean descending = true;
        for (int i = 1; i < pin.length; i++) {
            int step = pin[i] - pin[i - 1];
            if (step != 0) allSame = false;
            if (step != 1) ascending = false;
            if (step != -1) descending = false;
        }
        if (allSame) return Problem.ALL_SAME;
        if (ascending || descending) return Problem.SEQUENCE;
        return Problem.OK;
    }
}
