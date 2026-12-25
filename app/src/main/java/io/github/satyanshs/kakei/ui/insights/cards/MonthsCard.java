package io.github.satyanshs.kakei.ui.insights.cards;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import java.util.Collections;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.databinding.CardInsightsMonthsBinding;
import io.github.satyanshs.kakei.logic.insights.Insights;
import io.github.satyanshs.kakei.logic.insights.InsightsData;
import io.github.satyanshs.kakei.logic.insights.InsightsSection;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.ui.insights.InsightsFragment;

/** All spending by month. */
final class MonthsCard extends InsightsCard<Insights> {
    private MonthCard mCard;
    private Insights mInsights;

    MonthsCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<Insights> load(@NonNull InsightsData data) {
        return data.insights(InsightsSection.MONTHS);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        CardInsightsMonthsBinding card = CardInsightsMonthsBinding.inflate(inflater, parent, false);
        mCard = new MonthCard(card, R.string.insights_months, R.string.insights_months_chart,
            (month, part) -> {
                if (mInsights != null) mScreen.open(mInsights.time.during(month, SearchFilter.ALL));
            });
        mCard.keepChosen(model(), InsightsSection.MONTHS);
        return card.getRoot();
    }

    @Override
    public void show(@NonNull Insights insights) {
        mInsights = insights;
        mCard.showNothing(insights.hasExpensesInMonths ? 0 : R.string.insights_no_expenses);
        mCard.showBars(insights.time, insights.all, insights.averagedMonths, null,
            Collections.emptyList());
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
