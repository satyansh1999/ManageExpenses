package androidsamples.java.ManageExpenses.ui.search;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SearchResult;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;

public class SearchViewModel extends ViewModel {
    /** Also the name of the argument of the screen, so that its value is what the filter starts as. */
    private static final String FILTER = "filter";
    private static final String ORDER = "order";
    /** The id of the saved search that is open. */
    private static final String OPEN = "open";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final MutableLiveData<SearchFilter> mFilter;
    private final MediatorLiveData<List<SavedSearch>> mSaved = new MediatorLiveData<>();
    /** The open one as it was opened or stored last, until the list has it as well. */
    @Nullable private SavedSearch mNewest;

    public final LiveData<SearchResult> result;

    /** @param state survives rotation and process death; also holds the fragment's arguments */
    public SearchViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mFilter = state.getLiveData(FILTER);
        if (mFilter.getValue() == null) mFilter.setValue(SearchFilter.ALL);
        result = mRepository.search(filterNow());
        mSaved.addSource(mRepository.getSavedSearches(), this::onSavedSearches);
    }

    /** What {@link #getFilter} returns, also after a merge of tags. */
    private LiveData<SearchFilter> filterNow() {
        MediatorLiveData<SearchFilter> now = new MediatorLiveData<>();
        Observer<Object> emit = changed -> {
            if (!getFilter().equals(now.getValue())) now.setValue(getFilter());
        };
        now.addSource(mFilter, emit);
        now.addSource(mRepository.getTags(), emit);
        return now;
    }

    /** Emits when the user has changed it. Use {@link #getFilter} for its value. */
    @NonNull
    LiveData<SearchFilter> filter() {
        return mFilter;
    }

    @NonNull
    public SearchFilter getFilter() {
        return mRepository.withMergedTags(Objects.requireNonNull(mFilter.getValue()));
    }

    @NonNull
    SortOrder getOrder() {
        String name = mState.get(ORDER);
        return name == null ? SortOrder.NEWEST_FIRST : SortOrder.valueOf(name);
    }

    void setOrder(@NonNull SortOrder order) {
        mState.set(ORDER, order.name());
    }

    /** A saved search is not open any more once nothing is searched. */
    public void setFilter(@NonNull SearchFilter filter) {
        if (filter.isEmpty()) close();
        if (!filter.equals(getFilter())) mFilter.setValue(filter);
    }

    // Saved searches

    /** All of them, in their order. */
    @NonNull
    LiveData<List<SavedSearch>> saved() {
        return mSaved;
    }

    private void onSavedSearches(List<SavedSearch> all) {
        UUID open = openId();
        if (open != null) {
            boolean isThere = false;
            for (SavedSearch search : all) isThere |= search.id.equals(open);
            if (isThere) mNewest = null;
            else if (mNewest == null) close(); // it was deleted; what it has found stays
        }
        mSaved.setValue(all);
    }

    @Nullable
    private UUID openId() {
        String id = mState.get(OPEN);
        return id == null ? null : UUID.fromString(id);
    }

    /** The saved search that is open, as it is stored. Null also until the list is known. */
    @Nullable
    SavedSearch getOpen() {
        UUID open = openId();
        if (open == null || mNewest != null) return mNewest;
        List<SavedSearch> all = mSaved.getValue();
        if (all != null) for (SavedSearch search : all) if (search.id.equals(open)) return search;
        return null;
    }

    /** Searches for what it says instead of the present text, filters and order. */
    void open(@NonNull SavedSearch search) {
        SearchContent content = SearchContent.read(search.content);
        setOrder(content.order);
        setOpen(search);
        setFilter(content.filter);
    }

    /** What is searched now has been saved as this one. */
    void setOpen(@NonNull SavedSearch search) {
        List<SavedSearch> all = mSaved.getValue();
        mNewest = all != null && all.contains(search) ? null : search;
        mState.set(OPEN, search.id.toString());
    }

    void close() {
        mNewest = null;
        mState.set(OPEN, null);
    }

    /**
     * Whether the open one searches for something else than the screen does now. A new day is no change.
     *
     * @param currency that of the app
     */
    boolean isChanged(@NonNull String currency) {
        SavedSearch open = getOpen();
        if (open == null) return false;
        SearchContent stored = SearchContent.read(open.content);
        // The list may still have it as it was before a merge.
        SearchFilter filter = mRepository.withMergedTags(stored.filter);
        return stored.order != getOrder()
            || !normal(filter, currency).equals(normal(getFilter(), currency));
    }

    /** What is searched now, as it should be saved. */
    @NonNull
    SearchFilter toSave(@NonNull String currency) {
        return normal(getFilter(), currency);
    }

    /** The same for all filters that mean the same, and with a currency for its amounts. */
    private static SearchFilter normal(SearchFilter filter, String currency) {
        SearchFilter normal = filter.withText(filter.text().trim());
        return normal.amountCurrency() != null ? normal
            : normal.withAmounts(normal.minAmount(), normal.maxAmount(), currency);
    }
}
