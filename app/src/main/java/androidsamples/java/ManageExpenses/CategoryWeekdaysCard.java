package androidsamples.java.ManageExpenses;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import androidsamples.java.ManageExpenses.databinding.CardInsightsCategoryWeekdaysBinding;

/** What is spent on average in each category on each day of the week. */
final class CategoryWeekdaysCard extends InsightsCard<InsightsTime> {
    private CardInsightsCategoryWeekdaysBinding mCard;

    CategoryWeekdaysCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<InsightsTime> load(@NonNull InsightsData data) {
        return data.time;
    }

    @NonNull
    @Override
    View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsCategoryWeekdaysBinding.inflate(inflater, parent, false);
        return mCard.getRoot();
    }

    @Override
    void show(@NonNull InsightsTime numbers) {}
}
