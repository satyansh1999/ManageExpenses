package androidsamples.java.ManageExpenses.ui.groups;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Which total the first screen shows above the groups, if any. It is about the dates of the
 * expenses, whatever group they are in. Kept in the settings of the app.
 */
public final class HomeTotal {
    public static final String KEY = "home_total";
    public static final String KEY_FROM = "home_total_from";

    /** In the order of the choices. The key is stored in the settings, so it must never change. */
    public enum Kind {
        THIS_MONTH("this_month", Period.THIS_MONTH, R.string.period_this_month,
            R.string.home_total_this_month),
        LAST_MONTH("last_month", Period.LAST_MONTH, R.string.period_last_month,
            R.string.home_total_last_month),
        THIS_YEAR("this_year", Period.THIS_YEAR, R.string.period_this_year,
            R.string.home_total_this_year),
        SINCE("since", null, R.string.period_from_date, R.string.home_total_since),
        ALL("all", null, R.string.period_all, R.string.home_total_all),
        OFF("off", null, R.string.home_total_off, 0);

        private final String key;
        @Nullable private final Period period;
        /** Of the choice. */
        @StringRes final int name;
        /** Above the amount. */
        @StringRes private final int title;

        Kind(String key, @Nullable Period period, @StringRes int name, @StringRes int title) {
            this.key = key;
            this.period = period;
            this.name = name;
            this.title = title;
        }
    }

    @NonNull final Kind kind;
    /** The first day; only for {@link Kind#SINCE}. */
    @Nullable private final LocalDate mSince;

    private HomeTotal(Kind kind, @Nullable LocalDate since) {
        this.kind = kind;
        mSince = since;
    }

    @NonNull
    public static HomeTotal of(@NonNull Kind kind) {
        if (kind == Kind.SINCE) throw new IllegalArgumentException("Needs a date");
        return new HomeTotal(kind, null);
    }

    @NonNull
    public static HomeTotal since(@NonNull LocalDate date) {
        return new HomeTotal(Kind.SINCE, date);
    }

    /** This month, until the user has chosen something else. */
    @NonNull
    public static HomeTotal get(@NonNull Context context) {
        HomeTotal total = parse(
            prefs(context).getString(KEY, null), prefs(context).getString(KEY_FROM, null));
        return total == null ? of(Kind.THIS_MONTH) : total;
    }

    /**
     * @param key the stored value of {@link #KEY}
     * @param from that of {@link #KEY_FROM}, which counts only for {@link Kind#SINCE}
     * @return null if there is none, or if it is damaged
     */
    @Nullable
    public static HomeTotal parse(@Nullable String key, @Nullable String from) {
        for (Kind kind : Kind.values()) {
            if (!kind.key.equals(key)) continue;
            if (kind != Kind.SINCE) return of(kind);
            try {
                return from == null ? null : since(LocalDate.parse(from));
            } catch (DateTimeParseException e) {
                return null;
            }
        }
        return null;
    }

    /** What is stored, by key. */
    @NonNull
    public Map<String, Object> values() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(KEY, kind.key);
        if (mSince != null) values.put(KEY_FROM, mSince.toString());
        return values;
    }

    public void save(@NonNull Context context) {
        SharedPreferences.Editor editor = prefs(context).edit();
        values().forEach((key, value) -> editor.putString(key, (String) value));
        editor.apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }

    /** Null if there is no first day. */
    @Nullable
    LocalDate from(@NonNull LocalDate today) {
        return kind.period != null ? kind.period.firstDay(today) : mSince;
    }

    /** Null if there is no last day. */
    @Nullable
    LocalDate until(@NonNull LocalDate today) {
        return kind.period != null ? kind.period.lastDay(today) : null;
    }

    /** The expenses that it is the total of. */
    @NonNull
    public SearchFilter filter(@NonNull LocalDate today) {
        return SearchFilter.ALL.withDates(from(today), until(today));
    }

    @Nullable
    public LocalDate sinceDate() {
        return mSince;
    }

    /** For the settings, for example "This month" or "From Feb 1, 2026". */
    @NonNull
    public String describe(@NonNull Context context) {
        return mSince == null ? context.getString(kind.name)
            : context.getString(R.string.from_date, Ui.formatShortDate(context, mSince));
    }

    /** For above the amount, for example "Total this month". Not for {@link Kind#OFF}. */
    @NonNull
    public String title(@NonNull Context context) {
        return mSince == null ? context.getString(kind.title)
            : context.getString(kind.title, Ui.formatShortDate(context, mSince));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof HomeTotal && kind == ((HomeTotal) o).kind
            && Objects.equals(mSince, ((HomeTotal) o).mSince);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, mSince);
    }
}
