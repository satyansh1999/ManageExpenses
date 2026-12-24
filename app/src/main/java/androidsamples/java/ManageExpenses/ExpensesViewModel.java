package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.List;
import java.util.UUID;

public class ExpensesViewModel extends ViewModel {
    private static final String ORDER = "order";
    private static final String FILTER = "filter";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final UUID mGroupId;

    /** Null once the group has been deleted. */
    final LiveData<ExpenseGroup> group;
    /** Newest first. */
    final LiveData<List<ExpenseItem>> expenses;
    /** All that are not in the trash. */
    final LiveData<List<ExpenseGroup>> groups;

    /** @param state survives rotation and process death; also holds the fragment's arguments */
    public ExpensesViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mGroupId = ExpensesFragmentArgs.fromSavedStateHandle(state).getGroupId();
        group = mRepository.getGroup(mGroupId);
        expenses = mRepository.getExpenseItems(mGroupId);
        groups = mRepository.getGroups();
    }

    /** Which of the expenses are shown. */
    @NonNull
    SearchFilter getFilter() {
        SearchFilter filter = mState.get(FILTER);
        return filter == null ? SearchFilter.ALL : filter;
    }

    void setFilter(@NonNull SearchFilter filter) {
        mState.set(FILTER, filter);
    }

    /** What the filter lets through, newest first. Null until the database has answered. */
    @Nullable
    SearchResult shown(@NonNull String mainCurrency) {
        List<ExpenseItem> all = expenses.getValue();
        return all == null ? null : SearchResult.of(getFilter(), all, mainCurrency);
    }

    @NonNull
    SortOrder getOrder() {
        String name = mState.get(ORDER);
        return name == null ? SortOrder.NEWEST_FIRST : SortOrder.valueOf(name);
    }

    void setOrder(@NonNull SortOrder order) {
        mState.set(ORDER, order.name());
    }

    /** @param undo of the activity, because this screen closes before the result arrives */
    void deleteGroup(@NonNull String name, @NonNull Undo undo) {
        mRepository.deleteGroup(mGroupId, token -> undo.offer(token, name));
    }
}
