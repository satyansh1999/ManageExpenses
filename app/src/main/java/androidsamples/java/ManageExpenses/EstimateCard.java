package androidsamples.java.ManageExpenses;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import androidsamples.java.ManageExpenses.databinding.CardInsightsEstimateBinding;

/** What this month will probably cost. */
final class EstimateCard extends InsightsCard<InsightsTime> {
    private CardInsightsEstimateBinding mCard;

    EstimateCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<InsightsTime> load(@NonNull InsightsData data) {
        return data.time;
    }

    @NonNull
    @Override
    View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsEstimateBinding.inflate(inflater, parent, false);
        return mCard.getRoot();
    }

    @Override
    void show(@NonNull InsightsTime numbers) {}
}
