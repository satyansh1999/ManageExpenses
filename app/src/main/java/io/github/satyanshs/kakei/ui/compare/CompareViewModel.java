package io.github.satyanshs.kakei.ui.compare;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.Transformations;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.logic.insights.CompareChoice;
import io.github.satyanshs.kakei.logic.insights.Comparison;
import io.github.satyanshs.kakei.logic.search.SearchFilter;

public class CompareViewModel extends AndroidViewModel {
    private static final String DAY = "day";
    private static final String FILTER = "filter";
    private static final String CHOSEN_GROUPS = "chosen_groups";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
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
        mGroups = mRepository.getGroups();
        mChosen.addSource(mGroups, groups -> choose());
        // As long as the screen is open: the next time, the chart is about everything again.
        MutableLiveData<SearchFilter> filter = state.getLiveData(FILTER, SearchFilter.ALL);
        comparison = mRepository.compare(
            mChosen, Transformations.map(filter, mRepository::withMergedTags));
    }

    private void choose() {
        List<ExpenseGroup> groups = mGroups.getValue();
        if (groups == null) return; // follows when they are loaded
        List<UUID> chosen = CompareChoice.current(getApplication(), groups, LocalDate.now());
        if (!chosen.equals(mChosen.getValue())) mChosen.setValue(chosen);
    }

    /**
     * Call when the screen shows again: another day may have begun, or other groups or another view
     * been chosen elsewhere or restored from a backup.
     */
    void refresh() {
        mView = CompareChoice.view(getApplication());
        choose();
    }

    /** Remembers what the user picked. A rule that gives the same groups stays. */
    void setGroups(@NonNull List<UUID> ids) {
        List<UUID> compared = mChosen.getValue();
        if (CompareChoice.rule(getApplication()) != null && compared != null
            && new HashSet<>(compared).equals(new HashSet<>(ids))) {
            return;
        }
        CompareChoice.setGroups(getApplication(), ids);
        choose();
    }

    void setRule(@NonNull CompareChoice.Rule rule) {
        CompareChoice.setRule(getApplication(), rule);
        choose();
    }

    /** Whether there are enough months for it. */
    boolean isPossible(@NonNull CompareChoice.Rule rule) {
        List<ExpenseGroup> groups = mGroups.getValue();
        return groups != null
            && rule.choose(groups, LocalDate.now()).size() >= Comparison.MIN_GROUPS;
    }

    /** What the user wants to see. {@link CompareChoice.View#DAYS} is not possible for all groups. */
    @NonNull
    public CompareChoice.View getView() {
        return mView;
    }

    /** What to show for these groups. */
    @NonNull
    public static CompareChoice.View possible(@NonNull CompareChoice.View wanted,
                                              @NonNull Comparison comparison) {
        return wanted == CompareChoice.View.DAYS && !comparison.isAllMonths()
            ? CompareChoice.View.TOTALS : wanted;
    }

    void setView(@NonNull CompareChoice.View view) {
        mView = view;
        CompareChoice.setView(getApplication(), view);
    }

    /** Which expenses the chart by day is about: categories, types and tags. */
    @NonNull
    SearchFilter getFilter() {
        SearchFilter filter = mState.get(FILTER);
        return filter == null ? SearchFilter.ALL : mRepository.withMergedTags(filter);
    }

    void setFilter(@NonNull SearchFilter filter) {
        mState.set(FILTER, filter);
    }

    /** The day that the user touched in the chart by day, or null for the end of the month. */
    @Nullable
    Integer getDay() {
        return mState.get(DAY);
    }

    void setDay(@Nullable Integer day) {
        mState.set(DAY, day);
    }

    /**
     * The group whose bar the user has chosen in a card. It may have gone since.
     *
     * @param category of the card; null for that with the totals
     */
    @Nullable
    UUID getChosenGroup(@Nullable UUID category) {
        HashMap<UUID, UUID> chosen = mState.get(CHOSEN_GROUPS);
        return chosen == null ? null : chosen.get(category);
    }

    /** @param group null for none */
    void setChosenGroup(@Nullable UUID category, @Nullable UUID group) {
        HashMap<UUID, UUID> before = mState.get(CHOSEN_GROUPS);
        HashMap<UUID, UUID> chosen = before == null ? new HashMap<>() : new HashMap<>(before);
        if (group == null) chosen.remove(category);
        else chosen.put(category, group);
        mState.set(CHOSEN_GROUPS, chosen);
    }
}
