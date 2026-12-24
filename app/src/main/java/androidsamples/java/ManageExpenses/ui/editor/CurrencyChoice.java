package androidsamples.java.ManageExpenses.ui.editor;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Objects;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.logic.money.ExpenseCheck;
import androidsamples.java.ManageExpenses.logic.money.Rates;

/**
 * The currency of an amount while the user chooses it, and the rate that belongs to it. The field for
 * the rate starts with the one the expense has, or else with the latest one. As long as the user
 * leaves it like that, saving changes nothing about the rate.
 */
public final class CurrencyChoice {
    private static final String CURRENCY = "currency";
    private static final String OWN_CURRENCY = "own_currency";
    private static final String OWN_RATE = "own_rate";
    private static final String OWN_RATE_CURRENCY = "own_rate_currency";
    private static final String FILLED = "filled";
    private static final String FILLED_FOR = "filled_for";

    /** Null for the currency of the app. */
    @Nullable private String mCurrency;
    /** What the expense had when the editor was opened. */
    @Nullable private String mOwnCurrency;
    @Nullable private String mOwnRate;
    @Nullable private String mOwnRateCurrency;
    /**
     * What the app has put in the field for the rate, and for which two currencies. Only the first is
     * null if the user has typed the rate in the row that this was copied from.
     */
    @Nullable private String mFilled;
    @Nullable private String mFilledFor;

    /** Set by {@link #settle}, just before saving. */
    private String mSettledCurrency = Rates.RUPEE;
    @Nullable private String mSettledRate;
    @Nullable private String mSettledMain;

    public CurrencyChoice(@Nullable Bundle saved) {
        if (saved == null) return;
        mCurrency = saved.getString(CURRENCY);
        mOwnCurrency = saved.getString(OWN_CURRENCY);
        mOwnRate = saved.getString(OWN_RATE);
        mOwnRateCurrency = saved.getString(OWN_RATE_CURRENCY);
        mFilled = saved.getString(FILLED);
        mFilledFor = saved.getString(FILLED_FOR);
    }

    @NonNull
    public Bundle toBundle() {
        Bundle bundle = new Bundle();
        bundle.putString(CURRENCY, mCurrency);
        bundle.putString(OWN_CURRENCY, mOwnCurrency);
        bundle.putString(OWN_RATE, mOwnRate);
        bundle.putString(OWN_RATE_CURRENCY, mOwnRateCurrency);
        bundle.putString(FILLED, mFilled);
        bundle.putString(FILLED_FOR, mFilledFor);
        return bundle;
    }

    /** Starts with what an expense has. */
    public void set(@NonNull Expense expense) {
        mCurrency = expense.currency;
        mOwnCurrency = expense.currency;
        mOwnRate = expense.rate;
        mOwnRateCurrency = expense.rateCurrency;
    }

    /**
     * For the next row, which starts with the same currency and the same text for the rate.
     *
     * @param typed the text in the field for the rate, which the app may have filled. If it is the
     *     user's, it counts as typed in the new row too
     */
    @NonNull
    public CurrencyChoice copyForNextRow(@NonNull String typed) {
        CurrencyChoice copy = new CurrencyChoice(null);
        copy.mCurrency = mCurrency;
        // A rate of a currency chosen earlier is out of sight, and must not come back in the new row.
        if (isFilledForCurrency()) {
            copy.mFilled = isRateByHand(typed) ? null : mFilled;
            copy.mFilledFor = mFilledFor;
        }
        return copy;
    }

    public void choose(@NonNull String currency) {
        mCurrency = currency;
    }

    /** For a copy, which gets the latest rate. */
    void forgetOwnRate() {
        mOwnCurrency = null;
        mOwnRate = null;
        mOwnRateCurrency = null;
    }

    @NonNull
    public String currency(@NonNull Rates rates) {
        return mCurrency == null ? rates.main : mCurrency;
    }

    /**
     * What to put in the field for the rate now.
     *
     * @param typed what is in it
     * @return null to leave it alone, because it is the user's or up to date
     */
    @Nullable
    public String fill(@NonNull Rates rates, @NonNull String typed) {
        String currency = currency(rates);
        String pair = currency + "/" + rates.main;
        boolean samePair = pair.equals(mFilledFor);
        if (samePair && !typed.equals(mFilled)) return null;
        String rate = currency.equals(mOwnCurrency)
            ? rates.rateFor(currency, mOwnRate, mOwnRateCurrency) : rates.readable(currency);
        String text = rate == null ? "" : rate;
        if (samePair && text.equals(mFilled)) return null;
        mFilled = text;
        mFilledFor = pair;
        return text;
    }

    /** Null for the currency of the app, unless it has been chosen by hand. */
    @Nullable
    public String chosen() {
        return mCurrency;
    }

    /**
     * Whether the rate is the user's. Never for the currency of the app.
     *
     * @param typed the text in the field for the rate, which the app may have filled
     */
    public boolean isRateByHand(@NonNull String typed) {
        return isFilledForCurrency() && !typed.equals(mFilled);
    }

    private boolean isFilledForCurrency() {
        return mFilledFor != null && mFilledFor.startsWith(mCurrency + "/");
    }

    /**
     * The rate to save a row with, which is the one that its field shows. Unlike {@link #settle}, it
     * never leaves the choice to the moment of saving, when another row may have brought a new rate.
     *
     * @param typed the text in the field for the rate, which must be right; see {@link ExpenseCheck}
     * @return null only for the currency of the app
     */
    @Nullable
    public String rateForRow(@NonNull Rates rates, @NonNull String typed) {
        String currency = currency(rates);
        if (currency.equals(rates.main)) return null;
        // The field shows only six digits of a rate that the app has calculated.
        if (!isRateByHand(typed) && typed.equals(rates.readable(currency))) return rates.of(currency);
        return Objects.requireNonNull(Rates.parseTyped(typed), "Not a rate");
    }

    /** @param typed the text in the field for the rate; ignored for the currency of the app */
    void settle(@NonNull Rates rates, @NonNull String typed) {
        mSettledCurrency = currency(rates);
        mSettledMain = rates.main;
        mSettledRate = mSettledCurrency.equals(rates.main) || typed.equals(mFilled)
            ? null : Rates.parseTyped(typed);
    }

    /** As {@link #settle} left it. A rate of null leaves the choice to {@link Expense#settled}. */
    @NonNull
    Expense applyTo(@NonNull Expense expense) {
        return expense.withCurrency(mSettledCurrency, mSettledRate, mSettledMain);
    }

    @NonNull
    public String settledCurrency() {
        return mSettledCurrency;
    }

    /** Null if the user has left the rate as it was. */
    @Nullable
    public String settledRate() {
        return mSettledRate;
    }
}
