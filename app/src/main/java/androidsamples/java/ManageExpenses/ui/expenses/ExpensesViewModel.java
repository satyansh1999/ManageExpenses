package androidsamples.java.ManageExpenses.ui.expenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.search.SearchFacts;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SearchResult;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.ui.common.Undo;

public class ExpensesViewModel extends ViewModel {
    private static final String ORDER = "order";
    private static final String FILTER = "filter";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final UUID mGroupId;
    private final LiveData<LocalDate> mToday = mRepository.today();
    private final LiveData<Rates> mRates = mRepository.getRates();
    private final LiveData<Tags> mTags = mRepository.getTags();

    /** Null once the group has been deleted. */
    final LiveData<ExpenseGroup> group;
    /**
     * Newest first. Emits them again when the day, a rate or a tag has changed, because then {@link
     * #shown} may have changed as well.
     */
    final LiveData<List<ExpenseItem>> expenses;
    /** All that are not in the trash. */
    final LiveData<List<ExpenseGroup>> groups;

    /** @param state survives rotation and process death; also holds the fragment's arguments */
    public ExpensesViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mGroupId = ExpensesFragmentArgs.fromSavedStateHandle(state).getGroupId();
        group = mRepository.getGroup(mGroupId);
        expenses = withFacts(mRepository.getExpenseItems(mGroupId));
        groups = mRepository.getGroups();
    }

    private LiveData<List<ExpenseItem>> withFacts(LiveData<List<ExpenseItem>> items) {
        MediatorLiveData<List<ExpenseItem>> all = new MediatorLiveData<>();
        Observer<Object> emit = changed -> {
            boolean complete = items.getValue() != null && mToday.getValue() != null
                && mRates.getValue() != null && mTags.getValue() != null;
            if (complete) all.setValue(items.getValue());
        };
        all.addSource(items, emit);
        all.addSource(mToday, emit);
        all.addSource(mRates, emit);
        all.addSource(mTags, emit);
        return all;
    }

    /** Which of the expenses are shown. */
    @NonNull
    SearchFilter getFilter() {
        SearchFilter filter = mState.get(FILTER);
        return filter == null ? SearchFilter.ALL : mRepository.withMergedTags(filter);
    }

    public void setFilter(@NonNull SearchFilter filter) {
        mState.set(FILTER, filter);
    }

    /** What the filter lets through, newest first. Null until the database has answered. */
    @Nullable
    SearchResult shown(@NonNull String mainCurrency) {
        List<ExpenseItem> all = expenses.getValue();
        return all == null ? null : SearchResult.of(getFilter(), all, mainCurrency,
            new SearchFacts(mToday.getValue(), mRates.getValue(), mTags.getValue()));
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
