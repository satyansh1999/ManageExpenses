package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCards;

/**
 * The sections of the tab Insights, in the order that they have until the user chooses another one.
 * {@link InsightsLayout} says which are shown, and {@link InsightsCards} makes their cards.
 */
public enum InsightsSection {
    MONTHS("months", R.id.months, R.string.insights_months,
        R.string.insights_months_about, true, true, true),
    CATEGORIES("categories", R.id.categories, R.string.insights_categories,
        R.string.insights_categories_about, true, true, true),
    TYPES("types", R.id.types, R.string.insights_types,
        R.string.insights_types_about, true, true, true),
    CALENDAR("calendar", R.id.calendar, R.string.insights_calendar,
        R.string.insights_calendar_about, false, false, true),
    WEEKDAYS("weekdays", R.id.weekdays, R.string.insights_weekdays,
        R.string.insights_weekdays_about, false, false, true),
    ESTIMATE("estimate", R.id.insights_estimate, R.string.insights_estimate,
        R.string.insights_estimate_about, false, false, false),
    YEAR_AGO("year_ago", R.id.insights_year_ago, R.string.insights_year_ago,
        R.string.insights_year_ago_about, true, true, false),
    SHARES("shares", R.id.insights_shares, R.string.insights_shares,
        R.string.insights_shares_about, true, false, false),
    CHANGES("changes", R.id.insights_changes, R.string.insights_changes,
        R.string.insights_changes_about, false, false, false),
    BIGGEST("biggest", R.id.insights_biggest, R.string.insights_biggest,
        R.string.insights_biggest_about, true, false, false),
    CATEGORY_WEEKDAYS("category_weekdays", R.id.insights_category_weekdays,
        R.string.insights_category_weekdays,
        R.string.insights_category_weekdays_about, false, false, false),
    NO_SPEND("no_spend", R.id.insights_no_spend, R.string.insights_no_spend,
        R.string.insights_no_spend_about, true, false, false),
    FIXED("fixed", R.id.insights_fixed, R.string.insights_fixed,
        R.string.insights_fixed_about, true, true, false),
    CURRENCIES("currencies", R.id.insights_currencies, R.string.insights_currencies,
        R.string.insights_currencies_about, true, false, false);

    /** Stored in the settings, so it must never change. */
    @NonNull public final String key;
    /** Of its card. */
    @IdRes public final int viewId;
    @StringRes public final int title;
    /** What it shows, in a few words. */
    @StringRes public final int description;
    /** Whether it follows the chips at the top. The others say their time themselves. */
    public final boolean sharedTime;
    /** Whether it can have a chart by month, in which moving the finger reads a month. */
    public final boolean monthChart;
    /** Whether it is shown until the user chooses the sections. */
    final boolean shownAtFirst;

    InsightsSection(@NonNull String key, @IdRes int viewId, @StringRes int title,
                    @StringRes int description, boolean sharedTime, boolean monthChart,
                    boolean shownAtFirst) {
        this.key = key;
        this.viewId = viewId;
        this.title = title;
        this.description = description;
        this.sharedTime = sharedTime;
        this.monthChart = monthChart;
        this.shownAtFirst = shownAtFirst;
    }

    /** @return null if this version does not know the key */
    @Nullable
    public static InsightsSection of(@Nullable String key) {
        for (InsightsSection section : values()) if (section.key.equals(key)) return section;
        return null;
    }
}
