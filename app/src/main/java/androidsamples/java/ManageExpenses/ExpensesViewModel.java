package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.List;
import java.util.UUID;

public class ExpensesViewModel extends ViewModel {
    private static final String NEWEST_FIRST = "newest_first";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final UUID mGroupId;

    /** Null once the group has been deleted. */
    final LiveData<ExpenseGroup> group;
    /** Newest first. */
    final LiveData<List<ExpenseItem>> expenses;

    /** @param state survives rotation and process death; also holds the fragment's arguments */
    public ExpensesViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mGroupId = ExpensesFragmentArgs.fromSavedStateHandle(state).getGroupId();
        group = mRepository.getGroup(mGroupId);
        expenses = mRepository.getExpenseItems(mGroupId);
    }

    boolean isNewestFirst() {
        return !Boolean.FALSE.equals(mState.get(NEWEST_FIRST));
    }

    void reverseOrder() {
        mState.set(NEWEST_FIRST, !isNewestFirst());
    }

    /** @param undo of the activity, because this screen closes before the result arrives */
    void deleteGroup(@NonNull String name, @NonNull Undo undo) {
        mRepository.deleteGroup(mGroupId, token -> undo.offer(token, name));
    }
}
