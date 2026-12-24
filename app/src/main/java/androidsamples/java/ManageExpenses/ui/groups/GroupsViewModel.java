package androidsamples.java.ManageExpenses.ui.groups;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.GroupSummary;
import androidsamples.java.ManageExpenses.data.model.PeriodTotal;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.ui.common.Undo;

public class GroupsViewModel extends ViewModel {
    /** The group that the user is asked about. */
    private static final String GROUP_TO_DELETE = "group_to_delete";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    /** First and last day of the total; each may be null. */
    private final MutableLiveData<List<LocalDate>> mDays = new MutableLiveData<>();

    /** The months, latest first, then the custom groups. */
    final LiveData<List<GroupSummary>> groups = mRepository.getGroupSummaries();
    /** The total of the days set last. */
    final LiveData<PeriodTotal> total = Transformations.switchMap(mDays,
        days -> mRepository.getTotalBetween(days.get(0), days.get(1)));

    public GroupsViewModel(@NonNull SavedStateHandle state) {
        mState = state;
    }

    /** Both included; either may be null. */
    void setDays(@Nullable LocalDate from, @Nullable LocalDate until) {
        List<LocalDate> days = Arrays.asList(from, until);
        if (!days.equals(mDays.getValue())) mDays.setValue(days);
    }

    /** Null if it no longer exists. */
    @Nullable
    GroupSummary find(@NonNull UUID id) {
        List<GroupSummary> all = groups.getValue();
        if (all == null) return null;
        for (GroupSummary summary : all) if (summary.group.id.equals(id)) return summary;
        return null;
    }

    @Nullable
    GroupSummary groupToDelete() {
        UUID id = mState.get(GROUP_TO_DELETE);
        return id == null ? null : find(id);
    }

    void setGroupToDelete(@NonNull UUID id) {
        mState.set(GROUP_TO_DELETE, id);
    }

    void delete(@NonNull ExpenseGroup group, @NonNull Undo undo) {
        mRepository.deleteGroup(group.id, token -> undo.offer(token, group.name));
    }
}
