package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * What the charts of the tab Insights show. Kept in the settings of the app. Never change one that
 * is in use: {@link #with} makes a changed copy.
 */
final class InsightsChoice {
    private static final String KEY_SPAN = "insights_span";
    private static final String KEY_FROM = "insights_from";
    private static final String KEY_UNTIL = "insights_until";
    private static final String KEY_CATEGORIES = "insights_categories";
    private static final String KEY_COMBINED = "insights_combined";
    private static final String KEY_SHARES = "insights_shares";
    private static final String KEY_WEEK_SPAN = "insights_week_span";
    private static final String KEY_WEEK_FROM = "insights_week_from";
    private static final String KEY_WEEK_UNTIL = "insights_week_until";
    private static final String KEY_WITHOUT_RECURRING = "insights_without_recurring";

    /** First and last day, both included. */
    static final class Days {
        @NonNull final LocalDate from;
        @NonNull final LocalDate until;

        Days(@NonNull LocalDate from, @NonNull LocalDate until) {
            this.from = from;
            this.until = until;
        }
    }

    /** The time of the charts by month. The key is stored, so it must never change. */
    enum Span {
        SIX_MONTHS("6_months", R.id.span_six_months),
        TWELVE_MONTHS("12_months", R.id.span_twelve_months),
        THIS_YEAR("this_year", R.id.span_this_year),
        DATES("dates", R.id.span_dates);

        private final String key;
        final int chip;

        Span(String key, int chip) {
            this.key = key;
            this.chip = chip;
        }
    }

    /** The time of the chart by weekday, in the order of the choices. The key must never change. */
    enum WeekSpan {
        FOUR_WEEKS("4_weeks", R.string.insights_last_4_weeks),
        THREE_MONTHS("3_months", R.string.insights_last_3_months),
        TWELVE_MONTHS("12_months", R.string.insights_last_12_months),
        THIS_YEAR("this_year", R.string.period_this_year),
        ALL("all", R.string.period_all),
        DATES("dates", R.string.period_between);

        private final String key;
        @StringRes final int label;

        WeekSpan(String key, @StringRes int label) {
            this.key = key;
            this.label = label;
        }
    }

    @NonNull Span span = Span.SIX_MONTHS;
    /** Only for {@link Span#DATES}, but remembered to start the calendar with. */
    @Nullable Days dates;
    /**
     * Categories, among them possibly {@link SearchFilter#NOT_SET}. Those that have been deleted
     * can still be in here; {@link Insights#categories} leaves them out. Empty for the one with the largest total.
     */
    @NonNull List<UUID> categories = Collections.emptyList();
    /** Whether several categories are added up. */
    boolean combined;
    /** Whether the types are shown in percent. */
    boolean shares;
    @NonNull WeekSpan weekSpan = WeekSpan.THREE_MONTHS;
    /** As {@link #dates}, for {@link WeekSpan#DATES}. */
    @Nullable Days weekDates;
    boolean withoutRecurring;

    InsightsChoice() {}

    @NonNull
    InsightsChoice with(@NonNull Consumer<InsightsChoice> change) {
        InsightsChoice copy = new InsightsChoice();
        copy.span = span;
        copy.dates = dates;
        copy.categories = categories;
        copy.combined = combined;
        copy.shares = shares;
        copy.weekSpan = weekSpan;
        copy.weekDates = weekDates;
        copy.withoutRecurring = withoutRecurring;
        change.accept(copy);
        return copy;
    }

    /** The days of the charts by month. The current month counts as a whole. */
    @NonNull
    Days days(@NonNull LocalDate today) {
        YearMonth month = YearMonth.from(today);
        switch (span) {
            case DATES:
                if (dates != null) return dates;
                // fall through
            case SIX_MONTHS:
                return new Days(month.minusMonths(5).atDay(1), month.atEndOfMonth());
            case TWELVE_MONTHS:
                return new Days(month.minusMonths(11).atDay(1), month.atEndOfMonth());
            default:
                return new Days(today.withDayOfYear(1), month.atEndOfMonth());
        }
    }

    /**
     * The days of the chart by weekday, as they were chosen: the first can be before the first
     * expense, and the last in the future.
     */
    @NonNull
    Days weekDays(@NonNull LocalDate today) {
        switch (weekSpan) {
            case FOUR_WEEKS: return new Days(today.minusDays(27), today);
            case TWELVE_MONTHS: return new Days(today.minusMonths(12).plusDays(1), today);
            case THIS_YEAR: return new Days(today.withDayOfYear(1), today);
            case ALL: return new Days(LocalDate.MIN, today);
            case DATES:
                if (weekDates != null) return weekDates;
                // fall through
            default: return new Days(today.minusMonths(3).plusDays(1), today);
        }
    }

    // Settings

    @NonNull
    static InsightsChoice load(@NonNull Context context) {
        SharedPreferences prefs = prefs(context);
        InsightsChoice choice = new InsightsChoice();
        choice.dates = days(prefs, KEY_FROM, KEY_UNTIL);
        choice.weekDates = days(prefs, KEY_WEEK_FROM, KEY_WEEK_UNTIL);
        String key = prefs.getString(KEY_SPAN, null);
        for (Span span : Span.values()) if (span.key.equals(key)) choice.span = span;
        if (choice.dates == null && choice.span == Span.DATES) choice.span = Span.SIX_MONTHS;
        String weekKey = prefs.getString(KEY_WEEK_SPAN, null);
        for (WeekSpan span : WeekSpan.values()) if (span.key.equals(weekKey)) choice.weekSpan = span;
        if (choice.weekDates == null && choice.weekSpan == WeekSpan.DATES) {
            choice.weekSpan = WeekSpan.THREE_MONTHS;
        }
        List<UUID> categories = CompareChoice.read(prefs.getString(KEY_CATEGORIES, null));
        if (categories != null) choice.categories = categories;
        choice.combined = prefs.getBoolean(KEY_COMBINED, false);
        choice.shares = prefs.getBoolean(KEY_SHARES, false);
        choice.withoutRecurring = prefs.getBoolean(KEY_WITHOUT_RECURRING, false);
        return choice;
    }

    void save(@NonNull Context context) {
        SharedPreferences.Editor editor = prefs(context).edit()
            .putString(KEY_SPAN, span.key)
            .putString(KEY_CATEGORIES, CompareChoice.write(categories))
            .putBoolean(KEY_COMBINED, combined)
            .putBoolean(KEY_SHARES, shares)
            .putString(KEY_WEEK_SPAN, weekSpan.key)
            .putBoolean(KEY_WITHOUT_RECURRING, withoutRecurring);
        put(editor, KEY_FROM, KEY_UNTIL, dates);
        put(editor, KEY_WEEK_FROM, KEY_WEEK_UNTIL, weekDates);
        editor.apply();
    }

    private static void put(SharedPreferences.Editor editor, String from, String until,
                            @Nullable Days days) {
        if (days == null) return;
        editor.putString(from, days.from.toString()).putString(until, days.until.toString());
    }

    /** Null if there are none, or if they are damaged. */
    @Nullable
    private static Days days(SharedPreferences prefs, String from, String until) {
        try {
            Days days = new Days(LocalDate.parse(prefs.getString(from, "")),
                LocalDate.parse(prefs.getString(until, "")));
            return days.until.isBefore(days.from) ? null : days;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }
}
