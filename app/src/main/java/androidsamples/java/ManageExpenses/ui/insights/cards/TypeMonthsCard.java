package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import java.util.Collections;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.CardInsightsMonthsBinding;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;

/** All spending by month, divided into the types. */
final class TypeMonthsCard extends InsightsCard<Insights> {
    private MonthCard mCard;
    private Insights mInsights;

    TypeMonthsCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<Insights> load(@NonNull InsightsData data) {
        return data.insights(InsightsSection.TYPES);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        CardInsightsMonthsBinding card = CardInsightsMonthsBinding.inflate(inflater, parent, false);
        mCard = new MonthCard(card, R.string.insights_types, R.string.insights_types_chart,
            this::open);
        mCard.setWays(R.string.insights_amounts, R.string.insights_share,
            shares -> model().change(choice -> choice.shares = shares));
        mCard.keepChosen(model(), InsightsSection.TYPES);
        return card.getRoot();
    }

    @Override
    public void show(@NonNull Insights insights) {
        mInsights = insights;
        mCard.showWays(true, insights.choice.shares);
        mCard.showNothing(insights.hasExpensesInMonths ? 0 : R.string.insights_no_expenses);
        mCard.showStacks(insights.time, insights.all, insights.types, insights.typePercents,
            insights.choice.shares);
    }

    private void open(int month, int part) {
        if (mInsights == null) return;
        mScreen.open(mInsights.time.during(month, part < 0 ? SearchFilter.ALL
            : SearchFilter.ALL.withTypes(
                Collections.singleton(mInsights.types.get(part).filterId()))));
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
