package androidsamples.java.ManageExpenses;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The currency of an amount while the user chooses it, and the rate that belongs to it. The field for
 * the rate starts with the one the expense has, or else with the latest one. As long as the user
 * leaves it like that, saving changes nothing about the rate.
 */
final class CurrencyChoice {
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
    /** What the app has put in the field for the rate, and for which two currencies. */
    @Nullable private String mFilled;
    @Nullable private String mFilledFor;

    /** Set by {@link #settle}, just before saving. */
    private String mSettledCurrency = Rates.RUPEE;
    @Nullable private String mSettledRate;
    @Nullable private String mSettledMain;

    CurrencyChoice(@Nullable Bundle saved) {
        if (saved == null) return;
        mCurrency = saved.getString(CURRENCY);
        mOwnCurrency = saved.getString(OWN_CURRENCY);
        mOwnRate = saved.getString(OWN_RATE);
        mOwnRateCurrency = saved.getString(OWN_RATE_CURRENCY);
        mFilled = saved.getString(FILLED);
        mFilledFor = saved.getString(FILLED_FOR);
    }

    @NonNull
    Bundle toBundle() {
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
    void set(@NonNull Expense expense) {
        mCurrency = expense.currency;
        mOwnCurrency = expense.currency;
        mOwnRate = expense.rate;
        mOwnRateCurrency = expense.rateCurrency;
    }

    void choose(@NonNull String currency) {
        mCurrency = currency;
    }

    /** For a copy, which gets the latest rate. */
    void forgetOwnRate() {
        mOwnCurrency = null;
        mOwnRate = null;
        mOwnRateCurrency = null;
    }

    @NonNull
    String currency(@NonNull Rates rates) {
        return mCurrency == null ? rates.main : mCurrency;
    }

    /**
     * What to put in the field for the rate now.
     *
     * @param typed what is in it
     * @return null to leave it alone, because it is the user's or up to date
     */
    @Nullable
    String fill(@NonNull Rates rates, @NonNull String typed) {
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
    String chosen() {
        return mCurrency;
    }

    /** @param typed the text in the field for the rate, which the app may have filled */
    boolean isRateByHand(@NonNull String typed) {
        return mFilled != null && !typed.equals(mFilled);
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
    String settledCurrency() {
        return mSettledCurrency;
    }

    /** Null if the user has left the rate as it was. */
    @Nullable
    String settledRate() {
        return mSettledRate;
    }
}
