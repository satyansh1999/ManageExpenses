package androidsamples.java.ManageExpenses;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import androidsamples.java.ManageExpenses.databinding.CardInsightsChangesBinding;

/** Categories that went up or down most in the last full month. */
final class ChangesCard extends InsightsCard<InsightsTime> {
    private CardInsightsChangesBinding mCard;

    ChangesCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<InsightsTime> load(@NonNull InsightsData data) {
        return data.time;
    }

    @NonNull
    @Override
    View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsChangesBinding.inflate(inflater, parent, false);
        return mCard.getRoot();
    }

    @Override
    void show(@NonNull InsightsTime numbers) {}
}
