package io.github.satyanshs.kakei.logic.insights;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.ui.theme.ThemePrefs;

/**
 * What the sections of the tab Insights show. Kept in the settings of the app. Never change one that
 * is in use: {@link #with} makes a changed copy.
 */
public final class InsightsChoice {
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
    private static final String KEY_BIGGEST_WITHOUT_RECURRING = "insights_biggest_without_recurring";
    /** As text, like everything that is not on or off. */
    private static final String KEY_BIGGEST_COUNT = "insights_biggest_count";
    private static final String KEY_GRID_SPAN = "insights_grid_span";
    private static final String KEY_GRID_FROM = "insights_grid_from";
    private static final String KEY_GRID_UNTIL = "insights_grid_until";
    private static final String KEY_GRID_WITHOUT_RECURRING = "insights_grid_without_recurring";
    private static final String KEY_NO_SPEND_WITHOUT_RECURRING = "insights_no_spend_without_recurring";

    /** How many of the biggest expenses there can be. */
    public static final List<Integer> BIGGEST_COUNTS =
        Collections.unmodifiableList(Arrays.asList(5, 10, 20, 50));

    /** First and last day, both included. */
    public static final class Days {
        @NonNull public final LocalDate from;
        @NonNull public final LocalDate until;

        public Days(@NonNull LocalDate from, @NonNull LocalDate until) {
            this.from = from;
            this.until = until;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Days && from.equals(((Days) o).from)
                && until.equals(((Days) o).until);
        }

        @Override
        public int hashCode() {
            return 31 * from.hashCode() + until.hashCode();
        }
    }

    /** The time of the charts by month. The key is stored, so it must never change. */
    public enum Span {
        THREE_MONTHS("3_months", R.id.span_three_months),
        SIX_MONTHS("6_months", R.id.span_six_months),
        TWELVE_MONTHS("12_months", R.id.span_twelve_months),
        THIS_YEAR("this_year", R.id.span_this_year),
        DATES("dates", R.id.span_dates);

        private final String key;
        public final int chip;

        Span(String key, int chip) {
            this.key = key;
            this.chip = chip;
        }
    }

    /** The time of the sections by weekday, in the order of the choices. The key must never change. */
    public enum WeekSpan {
        FOUR_WEEKS("4_weeks", R.string.insights_last_4_weeks),
        THREE_MONTHS("3_months", R.string.insights_last_3_months),
        TWELVE_MONTHS("12_months", R.string.insights_last_12_months),
        THIS_YEAR("this_year", R.string.period_this_year),
        ALL("all", R.string.period_all),
        DATES("dates", R.string.period_between);

        private final String key;
        @StringRes public final int label;

        WeekSpan(String key, @StringRes int label) {
            this.key = key;
            this.label = label;
        }
    }

    @NonNull public Span span = Span.SIX_MONTHS;
    /** Only for {@link Span#DATES}, but remembered to start the calendar with. */
    @Nullable public Days dates;
    /**
     * Categories, among them possibly {@link SearchFilter#NOT_SET}. Those that have been deleted
     * can still be in here; {@link Insights#categories} leaves them out. Empty for the one with the largest total.
     */
    @NonNull public List<UUID> categories = Collections.emptyList();
    /** Whether several categories are added up. */
    public boolean combined;
    /** Whether the types are shown in percent. */
    public boolean shares;
    @NonNull public WeekSpan weekSpan = WeekSpan.THREE_MONTHS;
    /** As {@link #dates}, for {@link WeekSpan#DATES}. */
    @Nullable public Days weekDates;
    public boolean withoutRecurring;
    /** The time of the categories by weekday; {@link #weekSpan} is that of all spending. */
    @NonNull public WeekSpan gridSpan = WeekSpan.THREE_MONTHS;
    /** As {@link #dates}, for {@link WeekSpan#DATES} in {@link #gridSpan}. */
    @Nullable public Days gridDates;
    /**
     * Whether a section leaves out recurring expenses. At first it does in these three: the rent of
     * every month would fill the list, and a subscription would end every run of days.
     */
    public boolean biggestWithoutRecurring = true;
    public boolean gridWithoutRecurring = true;
    public boolean noSpendWithoutRecurring = true;

    /** One of {@link #BIGGEST_COUNTS}. */
    public int biggestCount = 10;

    public InsightsChoice() {}

    @NonNull
    public InsightsChoice with(@NonNull Consumer<InsightsChoice> change) {
        InsightsChoice copy = new InsightsChoice();
        copy.span = span;
        copy.dates = dates;
        copy.categories = categories;
        copy.combined = combined;
        copy.shares = shares;
        copy.weekSpan = weekSpan;
        copy.weekDates = weekDates;
        copy.withoutRecurring = withoutRecurring;
        copy.gridSpan = gridSpan;
        copy.gridDates = gridDates;
        copy.biggestWithoutRecurring = biggestWithoutRecurring;
        copy.biggestCount = biggestCount;
        copy.gridWithoutRecurring = gridWithoutRecurring;
        copy.noSpendWithoutRecurring = noSpendWithoutRecurring;
        change.accept(copy);
        return copy;
    }

    /** The days of the charts by month. The current month counts as a whole. */
    @NonNull
    public Days days(@NonNull LocalDate today) {
        YearMonth month = YearMonth.from(today);
        switch (span) {
            case DATES:
                if (dates != null) return dates;
                // fall through
            case SIX_MONTHS:
                return new Days(month.minusMonths(5).atDay(1), month.atEndOfMonth());
            case THREE_MONTHS:
                return new Days(month.minusMonths(2).atDay(1), month.atEndOfMonth());
            case TWELVE_MONTHS:
                return new Days(month.minusMonths(11).atDay(1), month.atEndOfMonth());
            default:
                return new Days(today.withDayOfYear(1), month.atEndOfMonth());
        }
    }

    /**
     * The days of a section by weekday, as they were chosen: the first can be before the first
     * expense, and the last in the future.
     *
     * @param dates for {@link WeekSpan#DATES}
     */
    @NonNull
    static Days daysOf(@NonNull WeekSpan span, @Nullable Days dates, @NonNull LocalDate today) {
        switch (span) {
            case FOUR_WEEKS: return new Days(today.minusDays(27), today);
            case TWELVE_MONTHS: return new Days(today.minusMonths(12).plusDays(1), today);
            case THIS_YEAR: return new Days(today.withDayOfYear(1), today);
            case ALL: return new Days(LocalDate.MIN, today);
            case DATES:
                if (dates != null) return dates;
                // fall through
            default: return new Days(today.minusMonths(3).plusDays(1), today);
        }
    }

    // Settings

    /**
     * Never fails. What is missing, damaged or of another type is as at first.
     *
     * @param values by the keys of the settings, among them possibly others; see {@link #values}
     */
    @NonNull
    public static InsightsChoice of(@NonNull Map<String, ?> values) {
        InsightsChoice choice = new InsightsChoice();
        choice.dates = days(values, KEY_FROM, KEY_UNTIL);
        String key = text(values, KEY_SPAN);
        for (Span span : Span.values()) if (span.key.equals(key)) choice.span = span;
        if (choice.dates == null && choice.span == Span.DATES) choice.span = Span.SIX_MONTHS;
        choice.weekDates = days(values, KEY_WEEK_FROM, KEY_WEEK_UNTIL);
        choice.weekSpan = weekSpan(values, KEY_WEEK_SPAN, choice.weekDates);
        choice.gridDates = days(values, KEY_GRID_FROM, KEY_GRID_UNTIL);
        choice.gridSpan = weekSpan(values, KEY_GRID_SPAN, choice.gridDates);
        List<UUID> categories = CompareChoice.read(text(values, KEY_CATEGORIES));
        if (categories != null) choice.categories = categories;
        choice.combined = isOn(values, KEY_COMBINED, false);
        choice.shares = isOn(values, KEY_SHARES, false);
        choice.withoutRecurring = isOn(values, KEY_WITHOUT_RECURRING, false);
        choice.biggestWithoutRecurring = isOn(values, KEY_BIGGEST_WITHOUT_RECURRING, true);
        String count = text(values, KEY_BIGGEST_COUNT);
        for (int each : BIGGEST_COUNTS) {
            if (String.valueOf(each).equals(count)) choice.biggestCount = each;
        }
        choice.gridWithoutRecurring = isOn(values, KEY_GRID_WITHOUT_RECURRING, true);
        choice.noSpendWithoutRecurring = isOn(values, KEY_NO_SPEND_WITHOUT_RECURRING, true);
        return choice;
    }

    /** Everything as it is stored, by key: texts and booleans. Dates are only there if chosen. */
    @NonNull
    public Map<String, Object> values() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(KEY_SPAN, span.key);
        put(values, KEY_FROM, KEY_UNTIL, dates);
        values.put(KEY_CATEGORIES, CompareChoice.write(categories));
        values.put(KEY_COMBINED, combined);
        values.put(KEY_SHARES, shares);
        values.put(KEY_WEEK_SPAN, weekSpan.key);
        put(values, KEY_WEEK_FROM, KEY_WEEK_UNTIL, weekDates);
        values.put(KEY_WITHOUT_RECURRING, withoutRecurring);
        values.put(KEY_BIGGEST_WITHOUT_RECURRING, biggestWithoutRecurring);
        values.put(KEY_BIGGEST_COUNT, String.valueOf(biggestCount));
        values.put(KEY_GRID_SPAN, gridSpan.key);
        put(values, KEY_GRID_FROM, KEY_GRID_UNTIL, gridDates);
        values.put(KEY_GRID_WITHOUT_RECURRING, gridWithoutRecurring);
        values.put(KEY_NO_SPEND_WITHOUT_RECURRING, noSpendWithoutRecurring);
        return values;
    }

    @NonNull
    public static InsightsChoice load(@NonNull Context context) {
        return of(prefs(context).getAll());
    }

    public void save(@NonNull Context context) {
        SharedPreferences.Editor editor = prefs(context).edit();
        for (Map.Entry<String, Object> value : values().entrySet()) {
            if (value.getValue() instanceof Boolean) {
                editor.putBoolean(value.getKey(), (Boolean) value.getValue());
            } else {
                editor.putString(value.getKey(), (String) value.getValue());
            }
        }
        editor.apply();
    }

    private static void put(Map<String, Object> values, String from, String until,
                            @Nullable Days days) {
        if (days == null) return;
        values.put(from, days.from.toString());
        values.put(until, days.until.toString());
    }

    private static boolean isOn(Map<String, ?> values, String key, boolean atFirst) {
        Object value = values.get(key);
        return value instanceof Boolean ? (Boolean) value : atFirst;
    }

    @Nullable
    private static String text(Map<String, ?> values, String key) {
        Object value = values.get(key);
        return value instanceof String ? (String) value : null;
    }

    /** @param dates those that belong to it, without which {@link WeekSpan#DATES} means nothing */
    private static WeekSpan weekSpan(Map<String, ?> values, String key, @Nullable Days dates) {
        String chosen = text(values, key);
        for (WeekSpan span : WeekSpan.values()) {
            if (span.key.equals(chosen) && (span != WeekSpan.DATES || dates != null)) return span;
        }
        return WeekSpan.THREE_MONTHS;
    }

    /** Null if there are none, or if they are damaged. */
    @Nullable
    private static Days days(Map<String, ?> values, String from, String until) {
        String first = text(values, from);
        String last = text(values, until);
        if (first == null || last == null) return null;
        try {
            Days days = new Days(LocalDate.parse(first), LocalDate.parse(last));
            return days.until.isBefore(days.from) ? null : days;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }

    /** Whether both would be stored in the same way. */
    @Override
    public boolean equals(Object o) {
        return o instanceof InsightsChoice && values().equals(((InsightsChoice) o).values());
    }

    @Override
    public int hashCode() {
        return values().hashCode();
    }
}
