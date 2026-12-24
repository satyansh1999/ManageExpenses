package androidsamples.java.ManageExpenses.testing;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.test.core.app.ApplicationProvider;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.logic.insights.FixedSpending;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.InsightsTime;
import androidsamples.java.ManageExpenses.logic.insights.MonthEstimate;
import androidsamples.java.ManageExpenses.logic.insights.Spending;
import androidsamples.java.ManageExpenses.logic.insights.SpendingHistory;
import androidsamples.java.ManageExpenses.logic.insights.YearAgo;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCard;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCards;

/**
 * The sections Month-end estimate, Year against year and Fixed or flexible with chosen numbers and a
 * chosen day, so that their tests give the same on every day.
 */
public final class MonthSections {
    final List<Spending> spending = new ArrayList<>();
    final List<RecurringRule> rules = new ArrayList<>();
    Rates rates = Rates.NEW_APP.with("USD", "84.5");
    public LocalDate today = LocalDate.of(2026, 4, 10);

    public void add(@NonNull String date, long amount, boolean recurring) {
        spending.add(new Spending(
            LocalDate.parse(date).atTime(12, 0), amount, null, null, recurring));
    }

    public void add(@NonNull String date, long amount) {
        add(date, amount, false);
    }

    public void addRule(long amount, @NonNull String currency, @NonNull String start) {
        rules.add(RecurringRule.create("Rule", amount, null, null, null, null,
            RecurringRule.Unit.MONTH, 1, LocalDate.parse(start), null).withCurrency(currency));
    }

    /** That of 2.1 in the specification. */
    @NonNull
    public static MonthSections estimateExample() {
        MonthSections sections = new MonthSections();
        sections.add("2025-01-05", 100);
        sections.add("2026-04-01", 2_000_000, true);
        sections.add("2026-04-02", 145_000);
        sections.add("2026-04-04", 150_000);
        sections.add("2026-04-07", 145_000);
        sections.add("2026-04-09", 140_000);
        sections.add("2026-04-10", 20_000);
        sections.add("2026-04-20", 150_000);
        sections.addRule(2_000_000, "INR", "2026-01-01");
        sections.addRule(64_900, "INR", "2026-01-15");
        sections.addRule(1_000, "USD", "2026-01-25");
        return sections;
    }

    /** That of 2.2. Half of each month is recurring, but nothing of November and December. */
    @NonNull
    public static MonthSections yearAgoExample() {
        MonthSections sections = new MonthSections();
        sections.add("2025-01-05", 2_500_000);
        sections.add("2025-02-10", 2_800_000);
        sections.add("2025-03-31", 4_000_000);
        sections.add("2025-04-10", 700_000);
        sections.add("2025-04-11", 2_400_000);
        sections.add("2025-11-03", 2_100_000);
        sections.add("2025-12-25", 2_600_000);
        for (int month = 1; month <= 4; month++) {
            long half = new long[] {1_500_000, 1_400_000, 1_750_000, 600_000}[month - 1];
            sections.add("2026-0" + month + "-01", half, true);
            sections.add("2026-0" + month + "-08", half);
        }
        return sections;
    }

    /** That of 2.8, for this year. */
    @NonNull
    public static MonthSections fixedExample() {
        MonthSections sections = new MonthSections();
        long[] flexible = {800_000, 600_000, 1_300_000, -200_000};
        for (int month = 1; month <= 4; month++) {
            sections.add("2026-0" + month + "-01", 2_200_000, true);
            sections.add("2026-0" + month + "-05", flexible[month - 1]);
        }
        return sections;
    }

    public static void thisYear(@NonNull InsightsChoice choice) {
        choice.span = InsightsChoice.Span.THIS_YEAR;
    }

    @NonNull
    public static Consumer<InsightsChoice> dates(@NonNull String from, @NonNull String until) {
        return choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates =
                new InsightsChoice.Days(LocalDate.parse(from), LocalDate.parse(until));
        };
    }

    private Object numbers(InsightsSection section, Consumer<InsightsChoice> change) {
        SpendingHistory history = new SpendingHistory(spending);
        InsightsTime time = InsightsTime.of(new InsightsChoice().with(change), today);
        switch (section) {
            case ESTIMATE:
                return MonthEstimate.of(history, rules, Collections.emptyList(), rates, today);
            case YEAR_AGO: return YearAgo.of(history, time);
            case FIXED: return FixedSpending.of(history, time);
            default: throw new AssertionError(section);
        }
    }

    /** Opens the tab Insights without any section. The app needs an expense. */
    @NonNull
    public static MainActivity openEmptyTab() {
        InsightsLayout.parse("").save(ApplicationProvider.getApplicationContext());
        MainActivity activity = Screens.open();
        Ui.openTab(Screens.screen(activity), R.id.nav_insights, null);
        Screens.waitUntil(() -> activity.findViewById(R.id.column) != null
            && ((InsightsFragment) Screens.screen(activity)).model().hasExpenses.getValue() != null);
        activity.findViewById(R.id.charts).setVisibility(View.VISIBLE);
        return activity;
    }

    /** Adds a card at the end of the open tab. */
    @NonNull
    public View show(@NonNull MainActivity activity, @NonNull InsightsSection section,
                     @NonNull Consumer<InsightsChoice> change) {
        InsightsFragment screen = (InsightsFragment) Screens.screen(activity);
        // InsightsCards gives a section and its card the same type.
        @SuppressWarnings("unchecked") InsightsCard<Object> card =
            (InsightsCard<Object>) InsightsCards.create(section, screen);
        ViewGroup column = activity.findViewById(R.id.column);
        View view = card.inflate(activity.getLayoutInflater(), column);
        view.setId(section.viewId);
        column.addView(view);
        card.show(numbers(section, change));
        Screens.settle();
        return view;
    }
}
