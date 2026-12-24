package androidsamples.java.ManageExpenses.logic.money;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * What is wrong with the title, the amount and the rate that somebody has typed for an expense. The
 * same for fields on the screen and for a row that is closed. Immutable, and without Android.
 */
public final class ExpenseCheck {
    public static final int MAX_TITLE_LENGTH = 200;

    public enum Title { RIGHT, MISSING, TOO_LONG }

    public enum Amount {
        RIGHT,
        /** Nothing, or nothing that is an amount: {@link #result} says which. */
        MISSING,
        ZERO
    }

    public enum Rate {
        /** Also if none is needed. */
        RIGHT,
        MISSING,
        INVALID,
        /** The amount is worth more than {@link Money#MAX_MINOR}. */
        WORTH_TOO_LARGE
    }

    @NonNull public final Title title;
    @NonNull public final Amount amount;
    @NonNull public final Rate rate;
    /** What the text of the amount comes to. */
    @NonNull public final Calculator.Result result;
    /** The amount to save, or null if it is wrong. */
    @Nullable public final Long amountMinor;

    private ExpenseCheck(String title, @Nullable String allowedTitle, String amount,
                         @Nullable Long allowedAmount, @Nullable String rate) {
        this.title = checkTitle(title.trim(), allowedTitle);
        result = Calculator.evaluate(amount);
        this.amount = allowedAmount != null ? Amount.RIGHT
            : result.status != Calculator.Status.OK ? Amount.MISSING
            : result.amountMinor == 0 ? Amount.ZERO : Amount.RIGHT;
        amountMinor = allowedAmount != null ? allowedAmount
            : this.amount == Amount.RIGHT ? Long.valueOf(result.amountMinor) : null;
        this.rate = rate == null ? Rate.RIGHT : checkRate(rate.trim(), amountMinor);
    }

    /** @param rate what is typed as the rate, or null for an amount that needs none */
    @NonNull
    public static ExpenseCheck of(@NonNull String title, @NonNull String amount, @Nullable String rate) {
        return new ExpenseCheck(title, null, amount, null, rate);
    }

    /**
     * As above, for an expense from an old version of the app, which allowed more.
     *
     * @param allowedTitle a title that is right in any case, or null
     * @param allowedAmount the amount that belongs to the text whatever it is, or null
     */
    @NonNull
    public static ExpenseCheck of(@NonNull String title, @Nullable String allowedTitle,
                                  @NonNull String amount, @Nullable Long allowedAmount,
                                  @Nullable String rate) {
        return new ExpenseCheck(title, allowedTitle, amount, allowedAmount, rate);
    }

    public boolean isRight() {
        return title == Title.RIGHT && amount == Amount.RIGHT && rate == Rate.RIGHT;
    }

    private static Title checkTitle(String title, @Nullable String allowed) {
        if (allowed != null && title.equals(allowed.trim())) return Title.RIGHT;
        if (title.isEmpty()) return Title.MISSING;
        return title.length() <= MAX_TITLE_LENGTH ? Title.RIGHT : Title.TOO_LONG;
    }

    private static Rate checkRate(String typed, @Nullable Long amountMinor) {
        if (typed.isEmpty()) return Rate.MISSING;
        String rate = Rates.parseTyped(typed);
        if (rate == null) return Rate.INVALID;
        return amountMinor != null && Rates.convert(amountMinor, rate) == null
            ? Rate.WORTH_TOO_LARGE : Rate.RIGHT;
    }
}
