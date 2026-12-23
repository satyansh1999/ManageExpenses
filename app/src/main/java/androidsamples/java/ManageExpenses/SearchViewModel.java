package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.List;
import java.util.Objects;

public class SearchViewModel extends ViewModel {
    /** Also the name of the argument of the screen, so that its value is what the filter starts as. */
    private static final String FILTER = "filter";

    private final MutableLiveData<SearchFilter> mFilter;

    final LiveData<SearchResult> result;
    final LiveData<List<ExpenseGroup>> groups;
    final LiveData<List<Category>> categories;
    final LiveData<List<SpendType>> types;

    /** @param state survives rotation and process death; also holds the fragment's arguments */
    public SearchViewModel(@NonNull SavedStateHandle state) {
        mFilter = state.getLiveData(FILTER);
        if (mFilter.getValue() == null) mFilter.setValue(SearchFilter.ALL);
        ExpenseRepository repository = ExpenseRepository.getInstance();
        result = repository.search(mFilter);
        groups = repository.getGroups();
        categories = repository.getCategories();
        types = repository.getTypes();
    }

    @NonNull
    LiveData<SearchFilter> filter() {
        return mFilter;
    }

    @NonNull
    SearchFilter getFilter() {
        return Objects.requireNonNull(mFilter.getValue());
    }

    void setFilter(@NonNull SearchFilter filter) {
        if (!filter.equals(getFilter())) mFilter.setValue(filter);
    }
}
