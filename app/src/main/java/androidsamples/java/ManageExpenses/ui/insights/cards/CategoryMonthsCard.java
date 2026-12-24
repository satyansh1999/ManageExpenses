package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.CardInsightsMonthsBinding;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.common.PickerSheet;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;

/** One or several categories by month. */
final class CategoryMonthsCard extends InsightsCard<Insights> {
    private static final String CATEGORIES = "insights_categories";

    private CardInsightsMonthsBinding mBinding;
    private MonthCard mCard;
    private Insights mInsights;

    CategoryMonthsCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<Insights> load(@NonNull InsightsData data) {
        return data.insights(InsightsSection.CATEGORIES);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mBinding = CardInsightsMonthsBinding.inflate(inflater, parent, false);
        mCard = new MonthCard(mBinding, R.string.insights_categories,
            R.string.insights_categories_chart, this::open);
        mCard.setWays(R.string.insights_separate, R.string.insights_combined,
            combined -> model().change(choice -> choice.combined = combined));
        mBinding.choose.setVisibility(View.VISIBLE);
        mBinding.choose.setOnClickListener(v -> choose());
        mBinding.choose.setOnCloseIconClickListener(v -> choose());
        PickerSheet.onPicked(mScreen, CATEGORIES, picked -> {
            List<UUID> ids = new ArrayList<>(picked.ids);
            if (picked.notSet) ids.add(SearchFilter.NOT_SET);
            model().change(choice -> choice.categories = ids);
        });
        mCard.keepChosen(model(), InsightsSection.CATEGORIES);
        return mBinding.getRoot();
    }

    private void choose() {
        if (mInsights == null) return;
        PickerSheet.Request request = PickerSheet.categories(CATEGORIES).withNotSet()
            .several(1, Insights.MAX_CATEGORIES);
        List<UUID> chosen = new ArrayList<>();
        for (Comparison.Part part : mInsights.categories) {
            if (part.id == null) request.selectedNotSet();
            else chosen.add(part.id);
        }
        request.selected(chosen).show(mScreen);
    }

    @Override
    public void show(@NonNull Insights insights) {
        mInsights = insights;
        List<Comparison.Part> parts = insights.categories;
        boolean several = parts.size() > 1;
        String name;
        if (parts.isEmpty()) name = context().getString(R.string.category);
        else if (several) {
            name = context().getResources().getQuantityString(
                R.plurals.filter_categories, parts.size(), parts.size());
        } else {
            name = parts.get(0).name == null
                ? context().getString(R.string.not_set) : parts.get(0).name;
        }
        showChip(mBinding.choose, context().getString(R.string.category), name);
        mCard.showWays(several, insights.choice.combined);
        mCard.showNothing(insights.hasExpensesInMonths ? 0 : R.string.insights_no_expenses);
        if (several && !insights.choice.combined) {
            mCard.showLines(insights.time, insights.chosenCategories, parts);
        } else {
            mCard.showBars(insights.time, insights.chosenCategories, insights.averagedMonths,
                parts.size() == 1 ? parts.get(0) : null, parts);
        }
    }

    private void open(int month, int part) {
        if (mInsights == null) return;
        Set<UUID> ids = new HashSet<>();
        for (int i = 0; i < mInsights.categories.size(); i++) {
            if (part < 0 || part == i) ids.add(mInsights.categories.get(i).filterId());
        }
        mScreen.open(mInsights.time.during(month, SearchFilter.ALL.withCategories(ids)));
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
