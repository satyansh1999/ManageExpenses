package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.Objects;

public class SearchViewModel extends ViewModel {
    /** Also the name of the argument of the screen, so that its value is what the filter starts as. */
    private static final String FILTER = "filter";
    private static final String ORDER = "order";

    private final SavedStateHandle mState;
    private final MutableLiveData<SearchFilter> mFilter;

    final LiveData<SearchResult> result;

    /** @param state survives rotation and process death; also holds the fragment's arguments */
    public SearchViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mFilter = state.getLiveData(FILTER);
        if (mFilter.getValue() == null) mFilter.setValue(SearchFilter.ALL);
        result = ExpenseRepository.getInstance().search(mFilter);
    }

    @NonNull
    LiveData<SearchFilter> filter() {
        return mFilter;
    }

    @NonNull
    SearchFilter getFilter() {
        return Objects.requireNonNull(mFilter.getValue());
    }

    @NonNull
    SortOrder getOrder() {
        String name = mState.get(ORDER);
        return name == null ? SortOrder.NEWEST_FIRST : SortOrder.valueOf(name);
    }

    void setOrder(@NonNull SortOrder order) {
        mState.set(ORDER, order.name());
    }

    void setFilter(@NonNull SearchFilter filter) {
        if (!filter.equals(getFilter())) mFilter.setValue(filter);
    }
}
