package androidsamples.java.ManageExpenses.ui.rows;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Objects;

import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.money.ExpenseCheck;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;

/**
 * The bill that the rows of a {@link RowsDraft} divide: its total, its currency and its rate, which no
 * row has of its own. For an expense that is saved already all three are fixed; for a new one they are
 * what the user has typed so far, right or not.
 */
public final class BillDraft {
    private static final String ORIGINAL = "original";
    private static final String AMOUNT = "amount";
    private static final String RATE = "rate";
    private static final String CURRENCY = "currency";

    /** The expense that is split, as it was when the split began; null for a new one. */
    @Nullable final StoredExpense original;
    /** The texts of {@link BillSheet}. */
    @NonNull private String mAmount;
    @NonNull private String mRate;
    @NonNull private CurrencyChoice mCurrency;

    /** Of an expense that is saved. */
    BillDraft(@NonNull StoredExpense original) {
        this.original = original;
        mAmount = Money.format(original.expense.amountMinor);
        mRate = "";
        mCurrency = new CurrencyChoice(null);
        mCurrency.set(original.expense);
    }

    /** Of a new one, which may have no amount yet. */
    BillDraft(@NonNull String amount, @NonNull String rate, @NonNull CurrencyChoice currency) {
        original = null;
        mAmount = amount;
        mRate = rate;
        mCurrency = currency;
    }

    /** @param saved from {@link #toBundle} */
    BillDraft(@NonNull Bundle saved) {
        original = StoredExpense.fromBundle(saved.getBundle(ORIGINAL));
        mAmount = Objects.requireNonNull(saved.getString(AMOUNT));
        mRate = Objects.requireNonNull(saved.getString(RATE));
        mCurrency = new CurrencyChoice(saved.getBundle(CURRENCY));
    }

    @NonNull
    Bundle toBundle() {
        Bundle bundle = new Bundle();
        bundle.putBundle(ORIGINAL, original == null ? null : original.toBundle());
        bundle.putString(AMOUNT, mAmount);
        bundle.putString(RATE, mRate);
        bundle.putBundle(CURRENCY, mCurrency.toBundle());
        return bundle;
    }

    boolean isFixed() {
        return original != null;
    }

    /** Only for a new expense. The rows stay as they are. */
    void change(@NonNull String amount, @NonNull String rate, @NonNull CurrencyChoice currency) {
        if (isFixed()) return;
        mAmount = amount;
        mRate = rate;
        mCurrency = currency;
    }

    /** Follows a new rate as the field in the editor does: not if the user has typed one. */
    void onRates(@NonNull Rates rates) {
        if (mCurrency.currency(rates).equals(rates.main)) return;
        String rate = mCurrency.fill(rates, rate());
        if (rate != null) mRate = rate;
    }

    @NonNull
    String amount() {
        return mAmount;
    }

    /** What the field for the rate says; it means nothing in the currency of the app. */
    @NonNull
    String rate() {
        return mRate.trim();
    }

    @NonNull
    CurrencyChoice currency() {
        return mCurrency;
    }

    /** In hundredths; 0 as long as it is not known. */
    public long totalMinor() {
        return original != null ? original.expense.amountMinor
            : Calculator.evaluate(mAmount).amountMinor;
    }

    /** What is typed as the rate, or null if none is needed. */
    @Nullable
    String neededRate(@NonNull Rates rates) {
        return mCurrency.currency(rates).equals(rates.main) ? null : rate();
    }

    /** Whether the expenses can be saved with it: there is a total, and the rate if it needs one. */
    boolean isRight(@NonNull Rates rates) {
        return isFixed()
            || ExpenseCheck.of("", "", mAmount, null, neededRate(rates)).isRight();
    }
}
