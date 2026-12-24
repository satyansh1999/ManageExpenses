package androidsamples.java.ManageExpenses;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import androidsamples.java.ManageExpenses.databinding.CardInsightsBiggestBinding;

/** The largest single expenses. */
final class BiggestCard extends InsightsCard<InsightsTime> {
    private CardInsightsBiggestBinding mCard;

    BiggestCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<InsightsTime> load(@NonNull InsightsData data) {
        return data.time;
    }

    @NonNull
    @Override
    View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsBiggestBinding.inflate(inflater, parent, false);
        return mCard.getRoot();
    }

    @Override
    void show(@NonNull InsightsTime numbers) {}
}
