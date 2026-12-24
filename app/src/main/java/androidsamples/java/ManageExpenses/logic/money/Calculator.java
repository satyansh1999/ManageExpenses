package androidsamples.java.ManageExpenses.logic.money;

import androidx.annotation.NonNull;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Works out what is typed in the amount field, such as "120+35*2". Knows + - * / ( ) and × ÷ with
 * the usual precedence, and a point as decimal separator. Pure Java.
 *
 * <p>A comma is taken for a decimal separator too, but only where it cannot be meant to separate
 * thousands: "12,5" and "12,50" are fine, "12,500" and "1,20,000" are not.
 *
 * <p>Keeps every value as an exact fraction and divides only at the end, so that 10/3*3 is 10.
 */
public final class Calculator {
    /** What became of the text. Only {@link #OK} has an amount. */
    public enum Status {
        OK,
        /** Nothing typed yet. */
        EMPTY,
        /** Fine so far but not complete, such as "12+" or "(3". */
        UNFINISHED,
        DIVISION_BY_ZERO,
        /** Beyond {@link Money#MAX_MINOR} on either side of zero. */
        TOO_LARGE,
        /** Not a number or sum. */
        INVALID
    }

    public static final class Result {
        @NonNull public final Status status;
        /** In hundredths, rounded half up. 0 unless the status is OK. */
        public final long amountMinor;
        /** True if the text is more than a plain number, so that showing the result is of use. */
        public final boolean isSum;

        private Result(Status status, long amountMinor, boolean isSum) {
            this.status = status;
            this.amountMinor = amountMinor;
            this.isSum = isSum;
        }
    }

    /** No real sum is longer. Keeps the work small while the user types. */
    private static final int MAX_LENGTH = 200;

    /** Stops the calculation with the status to report. */
    private static final class Stop extends Exception {
        final Status status;

        Stop(Status status) {
            this.status = status;
        }
    }

    private static final class Fraction {
        final BigDecimal top;
        final BigDecimal bottom;

        Fraction(BigDecimal top, BigDecimal bottom) {
            this.top = top;
            this.bottom = bottom;
        }
    }

    private final String mText;
    private int mPos;

    private Calculator(String text) {
        mText = text;
    }

    @NonNull
    public static Result evaluate(@NonNull String input) {
        StringBuilder text = new StringBuilder();
        boolean isSum = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\u00D7') c = '*';
            else if (c == '\u00F7') c = '/';
            else if (c == '\u2212') c = '-'; // the typographic minus
            // The sign of a plain negative number does not make it a sum.
            if ("+*/()".indexOf(c) >= 0 || (c == '-' && !text.toString().trim().isEmpty())) {
                isSum = true;
            }
            text.append(c);
        }
        if (text.toString().trim().isEmpty()) return new Result(Status.EMPTY, 0, false);
        if (text.length() > MAX_LENGTH) return new Result(Status.INVALID, 0, isSum);
        try {
            return new Result(Status.OK, new Calculator(text.toString()).calculate(), isSum);
        } catch (Stop stop) {
            return new Result(stop.status, 0, isSum);
        }
    }

    private long calculate() throws Stop {
        Fraction value = sum();
        if (peek() != 0) throw new Stop(Status.INVALID);
        BigDecimal minor = value.top.movePointRight(2).divide(value.bottom, 0, RoundingMode.HALF_UP);
        if (minor.abs().compareTo(BigDecimal.valueOf(Money.MAX_MINOR)) > 0) {
            throw new Stop(Status.TOO_LARGE);
        }
        return minor.longValueExact();
    }

    private Fraction sum() throws Stop {
        Fraction left = product();
        for (char c = peek(); c == '+' || c == '-'; c = peek()) {
            mPos++;
            Fraction right = product();
            BigDecimal a = left.top.multiply(right.bottom);
            BigDecimal b = right.top.multiply(left.bottom);
            left = new Fraction(c == '+' ? a.add(b) : a.subtract(b),
                left.bottom.multiply(right.bottom));
        }
        return left;
    }

    private Fraction product() throws Stop {
        Fraction left = signed();
        for (char c = peek(); c == '*' || c == '/'; c = peek()) {
            mPos++;
            Fraction right = signed();
            if (c == '*') {
                left = new Fraction(left.top.multiply(right.top), left.bottom.multiply(right.bottom));
            } else {
                if (right.top.signum() == 0) throw new Stop(Status.DIVISION_BY_ZERO);
                left = new Fraction(left.top.multiply(right.bottom), left.bottom.multiply(right.top));
            }
        }
        return left;
    }

    private Fraction signed() throws Stop {
        if (peek() != '-') return value();
        mPos++;
        Fraction value = value();
        return new Fraction(value.top.negate(), value.bottom);
    }

    private Fraction value() throws Stop {
        char c = peek();
        if (c == 0) throw new Stop(Status.UNFINISHED);
        if (c == '(') {
            mPos++;
            Fraction inside = sum();
            if (peek() == 0) throw new Stop(Status.UNFINISHED);
            if (peek() != ')') throw new Stop(Status.INVALID);
            mPos++;
            return inside;
        }
        int start = mPos;
        int digits = 0;
        int points = 0;
        int commas = 0;
        for (; mPos < mText.length(); mPos++) {
            char d = mText.charAt(mPos);
            if (d >= '0' && d <= '9') digits++;
            else if (d == '.') points++;
            else if (d == ',') commas++;
            else break;
        }
        if (points > 1) throw new Stop(Status.INVALID);
        if (digits == 0) {
            throw new Stop(points == 1 && peek() == 0 ? Status.UNFINISHED : Status.INVALID);
        }
        String number = mText.substring(start, mPos);
        if (commas > 0) {
            int decimals = number.length() - 1 - number.indexOf(',');
            if (decimals == 0 && peek() == 0) throw new Stop(Status.UNFINISHED);
            if (commas > 1 || points > 0 || decimals < 1 || decimals > 2
                || decimals == number.length() - 1) {
                throw new Stop(Status.INVALID);
            }
            number = number.replace(',', '.');
        }
        return new Fraction(new BigDecimal(number), BigDecimal.ONE);
    }

    /** The next character that is not a space, or 0 at the end. */
    private char peek() {
        while (mPos < mText.length() && Character.isWhitespace(mText.charAt(mPos))) mPos++;
        return mPos < mText.length() ? mText.charAt(mPos) : 0;
    }
}
