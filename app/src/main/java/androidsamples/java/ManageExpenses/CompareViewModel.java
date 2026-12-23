package androidsamples.java.ManageExpenses;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.SavedStateHandle;

import java.util.List;
import java.util.UUID;

public class CompareViewModel extends AndroidViewModel {
    private static final String DAY = "day";

    private final SavedStateHandle mState;
    private final LiveData<List<ExpenseGroup>> mGroups;
    private final MediatorLiveData<List<UUID>> mChosen = new MediatorLiveData<>();
    @NonNull private CompareChoice.View mView;

    /** Has fewer than two groups if there are not enough. */
    final LiveData<Comparison> comparison;

    public CompareViewModel(@NonNull Application application, @NonNull SavedStateHandle state) {
        super(application);
        mState = state;
        mView = CompareChoice.view(application);
        ExpenseRepository repository = ExpenseRepository.getInstance();
        mGroups = repository.getGroups();
        mChosen.addSource(mGroups, groups -> choose());
        comparison = repository.compare(mChosen);
    }

    private void choose() {
        List<ExpenseGroup> groups = mGroups.getValue();
        if (groups == null) return; // follows when they are loaded
        List<UUID> chosen =
            CompareChoice.resolve(CompareChoice.groups(getApplication()), groups);
        if (!chosen.equals(mChosen.getValue())) mChosen.setValue(chosen);
    }

    void setGroups(@NonNull List<UUID> ids) {
        CompareChoice.setGroups(getApplication(), ids);
        choose();
    }

    /** What the user wants to see. {@link CompareChoice.View#DAYS} is not possible for all groups. */
    @NonNull
    CompareChoice.View getView() {
        return mView;
    }

    /** What to show for these groups. */
    @NonNull
    static CompareChoice.View possible(@NonNull CompareChoice.View wanted,
                                       @NonNull Comparison comparison) {
        return wanted == CompareChoice.View.DAYS && !comparison.isAllMonths()
            ? CompareChoice.View.TOTALS : wanted;
    }

    void setView(@NonNull CompareChoice.View view) {
        mView = view;
        CompareChoice.setView(getApplication(), view);
    }

    /** The day that the user touched in the chart by day, or null for the end of the month. */
    @Nullable
    Integer getDay() {
        return mState.get(DAY);
    }

    void setDay(@Nullable Integer day) {
        mState.set(DAY, day);
    }
}
