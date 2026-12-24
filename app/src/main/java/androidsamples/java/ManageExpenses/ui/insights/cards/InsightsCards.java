package androidsamples.java.ManageExpenses.ui.insights.cards;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;

/** Which class shows which section of the tab Insights. The only place that knows them all. */
public final class InsightsCards {
    private InsightsCards() {}

    /** @return a card for exactly the numbers that {@link #load} emits for this section */
    @NonNull
    public static InsightsCard<?> create(@NonNull InsightsSection section, @NonNull InsightsFragment screen) {
        switch (section) {
            case MONTHS: return new MonthsCard(screen);
            case CATEGORIES: return new CategoryMonthsCard(screen);
            case TYPES: return new TypeMonthsCard(screen);
            case CALENDAR: return new CalendarCard(screen);
            case WEEKDAYS: return new WeekdaysCard(screen);
            case ESTIMATE: return new EstimateCard(screen);
            case YEAR_AGO: return new YearAgoCard(screen);
            case SHARES: return new SharesCard(screen);
            case CHANGES: return new ChangesCard(screen);
            case BIGGEST: return new BiggestCard(screen);
            case CATEGORY_WEEKDAYS: return new CategoryWeekdaysCard(screen);
            case NO_SPEND: return new NoSpendCard(screen);
            case FIXED: return new FixedCard(screen);
            case CURRENCIES: return new CurrenciesCard(screen);
            default: throw new AssertionError(section);
        }
    }

    /** The numbers of a section. Nothing is read or worked out until somebody observes them. */
    @NonNull
    public static LiveData<?> load(@NonNull InsightsSection section, @NonNull InsightsData data) {
        switch (section) {
            case MONTHS: return MonthsCard.load(data);
            case CATEGORIES: return CategoryMonthsCard.load(data);
            case TYPES: return TypeMonthsCard.load(data);
            case CALENDAR: return CalendarCard.load(data);
            case WEEKDAYS: return WeekdaysCard.load(data);
            case ESTIMATE: return EstimateCard.load(data);
            case YEAR_AGO: return YearAgoCard.load(data);
            case SHARES: return SharesCard.load(data);
            case CHANGES: return ChangesCard.load(data);
            case BIGGEST: return BiggestCard.load(data);
            case CATEGORY_WEEKDAYS: return CategoryWeekdaysCard.load(data);
            case NO_SPEND: return NoSpendCard.load(data);
            case FIXED: return FixedCard.load(data);
            case CURRENCIES: return CurrenciesCard.load(data);
            default: throw new AssertionError(section);
        }
    }
}
