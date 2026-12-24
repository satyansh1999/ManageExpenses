package androidsamples.java.ManageExpenses.logic.money;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import androidsamples.java.ManageExpenses.data.model.CurrencyRate;
import androidsamples.java.ManageExpenses.data.model.Expense;

/**
 * The currency of the app, and what one unit of every other currency in use is worth in it. All of
 * this comes from the user: the app never asks the internet for a rate. Immutable, and without
 * Android dependencies.
 *
 * <p>Rates are kept as plain decimal text such as "84.5", because a double could not hold them
 * exactly.
 */
public final class Rates {
    /** The currency of a new app, and of everything from before v8. */
    public static final String RUPEE = "INR";

    /** Beyond these, a rate is a typing mistake. */
    static final BigDecimal MIN = new BigDecimal("0.000000001");
    static final BigDecimal MAX = new BigDecimal("1000000000");
    /** Digits of a rate that the app has calculated. More than any amount has. */
    private static final MathContext PRECISION = new MathContext(16, RoundingMode.HALF_UP);
    /** Digits to show of such a rate. */
    private static final MathContext READABLE = new MathContext(6, RoundingMode.HALF_UP);

    /** A new app: rupees, and nothing else yet. */
    public static final Rates NEW_APP = new Rates(RUPEE, new TreeMap<>());

    /** The code of the currency of the app, such as "INR". */
    @NonNull public final String main;
    /** By code, without {@link #main}. */
    private final Map<String, BigDecimal> mRates;

    private Rates(String main, Map<String, BigDecimal> rates) {
        this.main = main;
        mRates = rates;
    }

    /** @param rows the table; empty stands for {@link #NEW_APP} */
    @NonNull
    public static Rates of(@NonNull Collection<CurrencyRate> rows) {
        String main = RUPEE;
        Map<String, BigDecimal> rates = new TreeMap<>();
        for (CurrencyRate row : rows) {
            if (row.isMain) main = row.code;
            else rates.put(row.code, new BigDecimal(row.rate));
        }
        rates.remove(main);
        return new Rates(main, rates);
    }

    /** The rows of the table: the main currency first, then the others by code. */
    @NonNull
    public List<CurrencyRate> toRows() {
        List<CurrencyRate> rows = new ArrayList<>();
        rows.add(new CurrencyRate(main, "1", true));
        for (Map.Entry<String, BigDecimal> rate : mRates.entrySet()) {
            rows.add(new CurrencyRate(rate.getKey(), text(rate.getValue()), false));
        }
        return rows;
    }

    /** The codes of all currencies that have a rate: the main one first, then the others by code. */
    @NonNull
    public List<String> codes() {
        List<String> codes = new ArrayList<>();
        codes.add(main);
        codes.addAll(mRates.keySet());
        return codes;
    }

    /** What one unit is worth now, or null if the user has never said it. */
    @Nullable
    public String of(@NonNull String currency) {
        if (currency.equals(main)) return "1";
        BigDecimal rate = mRates.get(currency);
        return rate == null ? null : text(rate);
    }

    /**
     * What one unit was worth for an expense, in the main currency.
     *
     * @param rate the rate of the expense itself, or null
     * @param rateCurrency the currency that this rate leads to: the main one at that time
     * @return null if there is no way from one currency to the other
     */
    @Nullable
    private BigDecimal rateOf(String currency, @Nullable String rate, @Nullable String rateCurrency) {
        if (currency.equals(main)) return BigDecimal.ONE;
        if (rate != null && rateCurrency != null) {
            BigDecimal own = new BigDecimal(rate);
            if (rateCurrency.equals(main)) return own;
            BigDecimal rest = mRates.get(rateCurrency);
            if (rest != null) return own.multiply(rest);
        }
        return mRates.get(currency);
    }

    /** As above, as text to show and to change; at most six digits if it had to be calculated. */
    @Nullable
    public String rateFor(@NonNull String currency, @Nullable String rate,
                          @Nullable String rateCurrency) {
        if (rate != null && main.equals(rateCurrency) && !currency.equals(main)) return rate;
        BigDecimal value = rateOf(currency, rate, rateCurrency);
        return value == null ? null : readable(value);
    }

    /** Converts an amount to the main currency; null if there is no rate. Never fails. */
    @Nullable
    public Long convert(long minor, @NonNull String currency, @Nullable String rate,
                        @Nullable String rateCurrency) {
        if (currency.equals(main)) return minor;
        BigDecimal value = rateOf(currency, rate, rateCurrency);
        return value == null ? null : multiply(minor, value);
    }

    /** Rounded half up, and kept within what the database can add up. */
    private static long multiply(long minor, BigDecimal rate) {
        BigDecimal product =
            BigDecimal.valueOf(minor).multiply(rate).setScale(0, RoundingMode.HALF_UP);
        BigDecimal limit = BigDecimal.valueOf(Money.MAX_STORED_MINOR);
        return product.min(limit).max(limit.negate()).longValue();
    }

    /**
     * What an amount is worth at a rate that the user is typing.
     *
     * @param rate from {@link #parse}
     * @return null if it is more than {@link Money#MAX_MINOR}
     */
    @Nullable
    public static Long convert(long minor, @NonNull String rate) {
        long value = multiply(minor, new BigDecimal(rate));
        return value > Money.MAX_MINOR || value < -Money.MAX_MINOR ? null : value;
    }

    // Changing

    /** @param rate from {@link #parse} or {@link #of(String)}; ignored for the main currency */
    @NonNull
    public Rates with(@NonNull String currency, @NonNull String rate) {
        if (currency.equals(main)) return this;
        Map<String, BigDecimal> rates = new TreeMap<>(mRates);
        rates.put(currency, new BigDecimal(rate));
        return new Rates(main, rates);
    }

    /**
     * The same rates, seen from another main currency.
     *
     * @param rate what one unit of the new main currency is worth in the present one
     */
    @NonNull
    public Rates withMain(@NonNull String newMain, @NonNull String rate) {
        if (newMain.equals(main)) return this;
        BigDecimal value = new BigDecimal(rate);
        Map<String, BigDecimal> rates = new TreeMap<>();
        for (Map.Entry<String, BigDecimal> old : mRates.entrySet()) {
            rates.put(old.getKey(), within(old.getValue().divide(value, PRECISION)));
        }
        rates.put(main, within(BigDecimal.ONE.divide(value, PRECISION)));
        rates.remove(newMain);
        return new Rates(newMain, rates);
    }

    /**
     * Adds the currencies that only another app knows, for restoring its backup. The rates of this one
     * stay.
     *
     * @return this if nothing connects the two
     */
    @NonNull
    public Rates completedBy(@NonNull Rates other) {
        Rates seenFromHere = other;
        if (!other.main.equals(main)) {
            String rate = other.of(main);
            String inverse = of(other.main);
            if (inverse != null) {
                // This app knows the other main currency: its own rate is the one to go by.
                Map<String, BigDecimal> rates = new TreeMap<>();
                for (Map.Entry<String, BigDecimal> old : other.mRates.entrySet()) {
                    rates.put(old.getKey(), within(
                        old.getValue().multiply(new BigDecimal(inverse)).round(PRECISION)));
                }
                seenFromHere = new Rates(main, rates);
            } else if (rate != null) {
                seenFromHere = other.withMain(main, rate);
            } else {
                return this;
            }
        }
        Map<String, BigDecimal> rates = new TreeMap<>(seenFromHere.mRates);
        rates.putAll(mRates);
        rates.remove(main);
        return new Rates(main, rates);
    }

    /**
     * Learns a rate from an expense of an imported file, if this app does not know the currency yet.
     * Works in both directions.
     */
    @NonNull
    public Rates learnFrom(@NonNull String currency, @NonNull String rate, @NonNull String rateCurrency) {
        BigDecimal value = new BigDecimal(rate);
        if (currency.equals(main)) {
            if (of(rateCurrency) != null) return this;
            return with(rateCurrency, text(within(BigDecimal.ONE.divide(value, PRECISION))));
        }
        if (of(currency) != null) return this;
        String rest = of(rateCurrency);
        if (rest == null) return this;
        return with(currency, text(within(value.multiply(new BigDecimal(rest)).round(PRECISION))));
    }

    /** Makes sure that the currency of an expense is among these, which the database relies on. */
    @NonNull
    public Rates knowing(@NonNull Expense expense) {
        if (of(expense.currency) != null) return this;
        BigDecimal rate = rateOf(expense.currency, expense.rate, expense.rateCurrency);
        return rate == null ? this : with(expense.currency, text(within(rate.round(PRECISION))));
    }

    // Text

    /** Reads what somebody typed; null if it is no rate, or one that cannot be right. */
    @Nullable
    public static String parse(@NonNull String text) {
        try {
            BigDecimal rate = new BigDecimal(text.trim());
            // Before anything else, because of "1e999999999".
            if (rate.signum() <= 0 || Math.abs((long) rate.precision() - rate.scale()) > 12) return null;
            rate = rate.round(PRECISION);
            return rate.compareTo(MIN) < 0 || rate.compareTo(MAX) > 0 ? null : text(rate);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * As {@link #parse}, for a text from the keyboard, which may have a comma for the point. A comma
     * that may be meant to separate thousands, as in "1,200", is no rate.
     */
    @Nullable
    public static String parseTyped(@NonNull String text) {
        String typed = text.trim();
        int comma = typed.indexOf(',');
        if (comma < 0) return parse(typed);
        int decimals = typed.length() - comma - 1;
        boolean isPoint = typed.indexOf('.') < 0 && typed.indexOf(',', comma + 1) < 0
            && decimals > 0 && (decimals != 3 || typed.startsWith("0,"));
        return isPoint ? parse(typed.replace(',', '.')) : null;
    }

    private static BigDecimal within(BigDecimal rate) {
        return rate.max(MIN).min(MAX);
    }

    @NonNull
    private static String readable(BigDecimal rate) {
        return text(rate.round(READABLE));
    }

    /** As {@link #of(String)}, at most six digits. */
    @Nullable
    public String readable(@NonNull String currency) {
        String rate = of(currency);
        return rate == null ? null : readable(new BigDecimal(rate));
    }

    private static String text(BigDecimal rate) {
        return rate.stripTrailingZeros().toPlainString();
    }

    /** Whether a text can be the code of a currency. Says nothing about whether it exists. */
    public static boolean isCode(@NonNull String text) {
        return text.matches("[A-Z]{3}");
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Rates && toRows().equals(((Rates) o).toRows());
    }

    @Override
    public int hashCode() {
        return toRows().hashCode();
    }

    /** There is no way to say what an amount is worth in the main currency. */
    public static final class MissingException extends Exception {
        /** The currency whose rate the user has to enter. */
        @NonNull public final String currency;

        public MissingException(@NonNull String currency) {
            super("No rate for a currency");
            this.currency = currency;
        }
    }
}
