package io.github.satyanshs.kakei.ui.insights.cards;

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

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.databinding.CardInsightsMonthsBinding;
import io.github.satyanshs.kakei.logic.insights.ChartMath;
import io.github.satyanshs.kakei.logic.insights.Comparison;
import io.github.satyanshs.kakei.logic.insights.FixedSpending;
import io.github.satyanshs.kakei.logic.insights.InsightsData;
import io.github.satyanshs.kakei.logic.insights.InsightsSection;
import io.github.satyanshs.kakei.logic.insights.InsightsTime;
import io.github.satyanshs.kakei.logic.insights.SpendingHistory;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.ui.insights.InsightsFragment;

/** Fixed against flexible spending, by month. */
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
            List<Category> categories = data.categories.getValue();
            List<SpendType> types = data.types.getValue();
            return history == null || time == null || categories == null || types == null ? null
                : () -> FixedSpending.of(history, time, categories, types);
        }, data.history, data.time, data.categories, data.types);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        CardInsightsMonthsBinding card = CardInsightsMonthsBinding.inflate(inflater, parent, false);
        // No filter knows which expenses are flexible, so the button opens all of a month.
        mCard = new MonthCard(card, R.string.insights_fixed, R.string.insights_fixed_chart,
            (month, part) -> {
                if (mSpending != null) mScreen.open(mSpending.time.during(month, SearchFilter.ALL));
            });
        mCard.openAllParts();
        mCard.keepChosen(model(), InsightsSection.FIXED);
        card.explanation.setVisibility(View.VISIBLE);
        mColours = new int[] {
            MaterialColors.getColor(card.getRoot(), androidx.appcompat.R.attr.colorPrimary),
            MaterialColors.getColor(card.getRoot(), attr.colorTertiary)};
        return card.getRoot();
    }

    @Override
    public void show(@NonNull FixedSpending spending) {
        mSpending = spending;
        mCard.showNothing(!spending.hasExpenses ? R.string.insights_no_expenses
            : spending.hasFixed ? 0 : R.string.insights_fixed_none);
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
    public boolean showsMonths() {
        return mCard.showsMonths();
    }

    @Override
    public void showHint(boolean shown) {
        mCard.showHint(shown);
    }
}
