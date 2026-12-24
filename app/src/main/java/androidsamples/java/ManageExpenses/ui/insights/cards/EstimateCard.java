package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.content.res.Resources;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.databinding.CardInsightsEstimateBinding;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.MonthEstimate;
import androidsamples.java.ManageExpenses.logic.insights.SpendingHistory;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.charts.HeatmapView;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;

/** What this month will probably cost. */
final class EstimateCard extends InsightsCard<MonthEstimate> {
    /** Shades of {@link HeatmapView#colourOf} for the four parts: the paler, the less certain. */
    private static final int[] LEVELS = {5, 4, 3, 1};

    private CardInsightsEstimateBinding mCard;
    private final List<InsightsLine> mLines = new ArrayList<>();

    EstimateCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<MonthEstimate> load(@NonNull InsightsData data) {
        return data.compute(() -> {
            SpendingHistory history = data.history.getValue();
            List<RecurringRule> rules = data.rules.getValue();
            List<RecurringOccurrence> recorded = data.occurrencesAfterToday.getValue();
            Rates rates = data.rates.getValue();
            LocalDate today = data.today.getValue();
            return history == null || rules == null || recorded == null || rates == null
                || today == null ? null
                : () -> MonthEstimate.of(history, rules, recorded, rates, today);
        }, data.history, data.rules, data.occurrencesAfterToday, data.rates, data.today);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsEstimateBinding.inflate(inflater, parent, false);
        return mCard.getRoot();
    }

    @Override
    public void show(@NonNull MonthEstimate estimate) {
        Context context = context();
        Resources resources = context.getResources();
        mCard.month.setText(Ui.formatMonth(estimate.month));
        int visibility = estimate.hasEstimate ? View.VISIBLE : View.GONE;
        mCard.estimate.setVisibility(visibility);
        mCard.estimate.setAmount(estimate.total);
        mCard.estimate.setContentDescription(context.getString(R.string.compare_group_bar,
            context.getString(R.string.insights_estimate_total),
            Ui.formatAmount(context, estimate.total)));
        mCard.bar.setVisibility(visibility);
        int[] colours = new int[LEVELS.length];
        for (int i = 0; i < colours.length; i++) {
            colours[i] = HeatmapView.colourOf(mCard.getRoot(), LEVELS[i]);
        }
        long[] parts = {estimate.spent, estimate.entered, estimate.due, estimate.pace};
        mCard.bar.showPieces(parts, colours);

        String[] names = {
            context.getString(R.string.insights_estimate_spent),
            context.getString(R.string.insights_estimate_entered),
            context.getString(R.string.insights_estimate_due),
            resources.getQuantityString(R.plurals.insights_estimate_pace, estimate.daysLeft,
                estimate.daysLeft)};
        LocalDate today = estimate.today;
        Runnable[] opens = {
            () -> open(estimate.month.atDay(1), today),
            () -> open(today.plusDays(1), estimate.month.atEndOfMonth()), null, null};
        List<Integer> shown = new ArrayList<>();
        for (int i = 0; i < parts.length; i++) if (i == 0 || parts[i] != 0) shown.add(i);
        InsightsLine.setCount(mCard.lines, mLines, shown.size());
        for (int i = 0; i < shown.size(); i++) {
            int part = shown.get(i);
            InsightsLine line = mLines.get(i);
            line.showTexts(names[part], Ui.formatAmount(context, parts[part]), null);
            line.showSwatch(colours[part]);
            line.setOnOpen(opens[part]);
        }

        // On the last day there are no more days for a pace.
        mCard.pace.setVisibility(estimate.hasEstimate && estimate.daysLeft == 0
            ? View.GONE : View.VISIBLE);
        if (estimate.hasEstimate) {
            mCard.pace.setText(context.getString(R.string.insights_estimate_pace_so_far,
                Ui.formatAmount(context, estimate.perDay)));
        } else if (estimate.startsOn != null) {
            mCard.pace.setText(context.getString(R.string.insights_estimate_starts,
                Ui.formatDayAndMonth(context, estimate.startsOn.atTime(12, 0))));
        } else {
            mCard.pace.setText(R.string.insights_estimate_too_few_days);
        }
        mCard.leftOut.setVisibility(estimate.leftOut == 0 ? View.GONE : View.VISIBLE);
        mCard.leftOut.setText(resources.getQuantityString(R.plurals.insights_estimate_left_out,
            estimate.leftOut, estimate.leftOut));
    }

    private void open(LocalDate from, LocalDate until) {
        mScreen.open(SearchFilter.ALL.withDates(from, until));
    }
}
