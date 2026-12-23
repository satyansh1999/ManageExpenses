package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Converts between amounts as text and the whole hundredths that the database stores. */
public final class Money {
    /** Largest amount the app accepts, in hundredths: 999,999,999.99. */
    public static final long MAX_MINOR = 99_999_999_999L;

    private Money() {}

    /**
     * Reads a plain decimal number such as "12.5" or "-3".
     *
     * @return the amount in hundredths, rounded half up, or null if the text is not a number or is
     *     beyond {@link #MAX_MINOR}
     */
    @Nullable
    public static Long parse(@NonNull String text) {
        try {
            // Checked before scaling, so that "1e999999999" cannot use up the memory.
            BigDecimal value = new BigDecimal(text.trim());
            if (value.signum() != 0 && value.precision() - (long) value.scale() > 12) return null;
            long minor = value.setScale(2, RoundingMode.HALF_UP).unscaledValue().longValueExact();
            return Math.abs(minor) <= MAX_MINOR ? minor : null;
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    /** Formats hundredths with a point and two decimals and no grouping: 1250 becomes "12.50". */
    @NonNull
    public static String format(long minor) {
        return BigDecimal.valueOf(minor, 2).toPlainString();
    }
}
