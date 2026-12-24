package androidsamples.java.ManageExpenses;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.util.Arrays;
import java.util.List;

import androidsamples.java.ManageExpenses.databinding.CardInsightsMonthsBinding;

/** Recurring expenses against everything else, by month. */
final class FixedCard extends InsightsCard<FixedSpending> {
    private MonthCard mCard;
    private int[] mColours;
    private FixedSpending mSpending;

    FixedCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<FixedSpending> load(@NonNull InsightsData data) {
        return data.compute(() -> {
            SpendingHistory history = data.history.getValue();
            InsightsTime time = data.time.getValue();
            return history == null || time == null ? null : () -> FixedSpending.of(history, time);
        }, data.history, data.time);
    }

    @NonNull
    @Override
    View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        CardInsightsMonthsBinding card = CardInsightsMonthsBinding.inflate(inflater, parent, false);
        // No filter knows which expenses are recurring, so every tap opens all of a month.
        mCard = new MonthCard(card, R.string.insights_fixed, R.string.insights_fixed_chart,
            (month, part) -> {
                if (mSpending != null) mScreen.open(mSpending.time.during(month, SearchFilter.ALL));
            });
        mCard.keepRowsClosed();
        mCard.keepPlace(model(), InsightsSection.FIXED);
        card.explanation.setVisibility(View.VISIBLE);
        mColours = new int[] {
            MaterialColors.getColor(card.getRoot(), androidx.appcompat.R.attr.colorPrimary),
            MaterialColors.getColor(card.getRoot(), attr.colorTertiary)};
        return card.getRoot();
    }

    @Override
    void show(@NonNull FixedSpending spending) {
        mSpending = spending;
        mCard.showNothing(!spending.hasExpenses ? R.string.insights_no_expenses
            : spending.hasRecurring ? 0 : R.string.insights_fixed_none);
        List<Comparison.Part> parts = Arrays.asList(
            part(R.string.insights_fixed_part, spending.fixed),
            part(R.string.insights_flexible_part, spending.flexible));
        Comparison.setPercents(parts, spending.fixed.length);
        int[] percents = ChartMath.percents(new long[] {parts.get(0).total, parts.get(1).total});
        mCard.showStacks(spending.time, spending.all, parts, mColours, percents, false);
    }

    private Comparison.Part part(@StringRes int name, long[] amounts) {
        return new Comparison.Part(null, context().getString(name), null, null, amounts);
    }

    @Override
    boolean showsMonths() {
        return mCard.showsMonths();
    }

    @Override
    void showHint(boolean shown) {
        mCard.showHint(shown);
    }
}
