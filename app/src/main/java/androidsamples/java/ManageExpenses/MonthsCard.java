package androidsamples.java.ManageExpenses;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import java.util.Collections;

import androidsamples.java.ManageExpenses.databinding.CardInsightsMonthsBinding;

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
    View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        CardInsightsMonthsBinding card = CardInsightsMonthsBinding.inflate(inflater, parent, false);
        mCard = new MonthCard(card, R.string.insights_months, R.string.insights_months_chart,
            (month, part) -> {
                if (mInsights != null) mScreen.open(mInsights.time.during(month, SearchFilter.ALL));
            });
        mCard.keepPlace(model(), InsightsSection.MONTHS);
        return card.getRoot();
    }

    @Override
    void show(@NonNull Insights insights) {
        mInsights = insights;
        mCard.showNothing(insights.hasExpensesInMonths ? 0 : R.string.insights_no_expenses);
        mCard.showBars(insights.time, insights.all, insights.averagedMonths, null,
            Collections.emptyList());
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
