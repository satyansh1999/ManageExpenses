package androidsamples.java.ManageExpenses.logic.money;

import android.icu.text.NumberFormat;
import android.icu.util.Currency;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** Converts between amounts as text and the whole hundredths that the database stores. */
public final class Money {
    /** Largest amount the app accepts, in hundredths: 999,999,999.99. */
    public static final long MAX_MINOR = 99_999_999_999L;

    /**
     * Largest amount the database holds, about 92 billion. v1 to v3 had no limit, so the migration
     * and the import let through more than the app accepts as input. A million such amounts can
     * still be added up in a long.
     */
    public static final long MAX_STORED_MINOR = Long.MAX_VALUE / 1_000_000;

    private Money() {}

    /**
     * Reads a plain decimal number such as "12.5" or "-3".
     *
     * @return the amount in hundredths, rounded half up, or null if the text is not a number or is
     *     beyond {@link #MAX_MINOR}
     */
    @Nullable
    public static Long parse(@NonNull String text) {
        return parse(text, MAX_MINOR);
    }

    /** As {@link #parse(String)}, for amounts up to {@code maxMinor} on either side of zero. */
    @Nullable
    public static Long parse(@NonNull String text, long maxMinor) {
        try {
            BigDecimal value = new BigDecimal(text.trim());
            // Checked before scaling, so that "1e999999999" or "1e-999999999" cannot use up the
            // memory. The value has this many digits before the point (negative: zeros after it).
            long digits = value.precision() - (long) value.scale();
            if (value.signum() == 0 || digits < -2) return 0L;
            if (digits > 19) return null;
            // Not unscaledValue().longValueExact(): BigInteger has that method only since API 31.
            long minor = value.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
            return minor <= maxMinor && minor >= -maxMinor ? minor : null;
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    /**
     * Formats hundredths for the user to read, with the sign of the currency and the separators of
     * the language: 100001408548 rupees become "\u20B91,00,00,14,085.48" in India. {@link #parse} does
     * not read this back.
     *
     * @param currency a code such as "INR"
     */
    @NonNull
    public static String display(long minor, @NonNull Locale locale, @NonNull String currency) {
        // The one of ICU: java.text does not know groups of two digits on every Android version.
        NumberFormat format = NumberFormat.getCurrencyInstance(locale);
        Currency unit = Currency.getInstance(currency);
        format.setCurrency(unit);
        // Two decimals, also for those that have three. None for a currency without small change,
        // such as the yen, unless a conversion or a sum has left some.
        int decimals = unit.getDefaultFractionDigits() == 0 && minor % 100 == 0 ? 0 : 2;
        format.setMinimumFractionDigits(decimals);
        format.setMaximumFractionDigits(decimals);
        return format.format(BigDecimal.valueOf(minor, 2));
    }

    /**
     * Formats hundredths for CSV files and for the amount field, with a point, two decimals and no
     * grouping: 1250 becomes "12.50". See {@link #display} for amounts to read.
     */
    @NonNull
    public static String format(long minor) {
        return BigDecimal.valueOf(minor, 2).toPlainString();
    }
}
