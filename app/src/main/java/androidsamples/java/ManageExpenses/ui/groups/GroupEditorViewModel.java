package androidsamples.java.ManageExpenses.ui.groups;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;

/**
 * The group being added or changed. The text field keeps the typed name; everything else that must
 * survive rotation and process death is in the {@link SavedStateHandle}.
 */
public class GroupEditorViewModel extends ViewModel {
    private static final String READY = "ready";
    private static final String IS_MONTH = "is_month";
    private static final String MONTH = "month";
    /** The year that the month picker shows, which need not be the one of the chosen month. */
    private static final String YEAR = "year";
    private static final String START = "start";
    private static final String END = "end";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    @Nullable private final UUID mGroupId;

    /** All groups; the editor starts with them, see {@link #start}. */
    final LiveData<List<ExpenseGroup>> groups = mRepository.getGroups();
    /** True while the group is being saved, and once it has been: ignore further taps. */
    final MutableLiveData<Boolean> saving = new MutableLiveData<>(false);
    /** What became of saving. The editor sets it back to null once handled. */
    final MutableLiveData<GroupResult> result = new MutableLiveData<>();

    public GroupEditorViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mGroupId = GroupEditorFragmentArgs.fromSavedStateHandle(state).getGroupId();
    }

    boolean isNew() {
        return mGroupId == null;
    }

    /** The group being changed, or null if it is a new one or has been deleted. */
    @Nullable
    ExpenseGroup stored() {
        List<ExpenseGroup> all = groups.getValue();
        if (all == null || isNew()) return null;
        for (ExpenseGroup group : all) if (group.id.equals(mGroupId)) return group;
        return null;
    }

    /** False until {@link #start}: from then on everything belongs to the user. */
    boolean isReady() {
        return mState.contains(READY);
    }

    /** Fills in what a new group is suggested to be, or what the group is. */
    void start(@NonNull YearMonth thisMonth) {
        ExpenseGroup group = stored();
        mState.set(READY, true);
        setMonthGroup(isNew() || (group != null && group.isMonth()));
        setMonth(suggestMonth(group, thisMonth));
        if (group == null) return;
        setStart(group.startDate);
        setEnd(group.endDate);
    }

    private YearMonth suggestMonth(@Nullable ExpenseGroup group, YearMonth thisMonth) {
        if (group != null) {
            if (group.month != null) return group.month;
            Set<YearMonth> taken = takenMonths();
            YearMonth named = Months.recognise(group.name);
            if (named != null && !taken.contains(named)) return named;
            YearMonth started = group.startDate == null ? null : YearMonth.from(group.startDate);
            if (started != null && !taken.contains(started)) return started;
        }
        List<ExpenseGroup> all = groups.getValue();
        return all == null ? thisMonth : Months.nextFree(thisMonth, all);
    }

    /**
     * The months of the other groups. An old version of the app may have had two groups for one
     * month; each of them can keep it.
     */
    @NonNull
    Set<YearMonth> takenMonths() {
        Set<YearMonth> months = new HashSet<>();
        List<ExpenseGroup> all = groups.getValue();
        if (all == null) return months;
        for (ExpenseGroup group : all) if (group.month != null) months.add(group.month);
        ExpenseGroup own = stored();
        if (own != null) months.remove(own.month);
        return months;
    }

    boolean isMonthGroup() {
        return !Boolean.FALSE.equals(mState.get(IS_MONTH));
    }

    void setMonthGroup(boolean isMonth) {
        mState.set(IS_MONTH, isMonth);
    }

    @Nullable
    YearMonth getMonth() {
        String text = mState.get(MONTH);
        return text == null ? null : YearMonth.parse(text);
    }

    void setMonth(@NonNull YearMonth month) {
        mState.set(MONTH, month.toString());
        setYear(month.getYear());
    }

    @Nullable
    Integer getYear() {
        return mState.get(YEAR);
    }

    void setYear(int year) {
        mState.set(YEAR, year);
    }

    @Nullable
    LocalDate getStart() {
        return date(START);
    }

    public void setStart(@Nullable LocalDate date) {
        mState.set(START, date == null ? null : date.toString());
    }

    @Nullable
    LocalDate getEnd() {
        return date(END);
    }

    public void setEnd(@Nullable LocalDate date) {
        mState.set(END, date == null ? null : date.toString());
    }

    @Nullable
    private LocalDate date(String key) {
        String text = mState.get(key);
        return text == null ? null : LocalDate.parse(text);
    }

    /** For {@link EditorSheet#content}. */
    @NonNull
    List<String> content(@NonNull String name) {
        // For a new group, a look at the other kind alone is nothing that could be lost.
        return Arrays.asList(isNew() ? "" : String.valueOf(isMonthGroup()),
            String.valueOf(getMonth()), name.trim(), String.valueOf(getStart()),
            String.valueOf(getEnd()));
    }

    /** @param name only used for a custom group */
    void save(@NonNull String name) {
        YearMonth month = getMonth();
        if (Boolean.TRUE.equals(saving.getValue()) || !isReady() || month == null) return;
        saving.setValue(true);
        ExpenseRepository.Callback<GroupResult> callback = new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(GroupResult saved) {
                if (!saved.isSaved()) saving.setValue(false);
                result.setValue(saved);
            }

            @Override
            public void onError(@NonNull Exception error) {
                saving.setValue(false);
            }
        };
        if (isMonthGroup()) {
            if (isNew()) mRepository.addMonthGroup(month, callback);
            else mRepository.changeToMonthGroup(mGroupId, month, callback);
        } else {
            if (isNew()) mRepository.addCustomGroup(name, getStart(), getEnd(), callback);
            else mRepository.changeToCustomGroup(mGroupId, name, getStart(), getEnd(), callback);
        }
    }
}
