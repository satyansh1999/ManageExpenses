package androidsamples.java.ManageExpenses.ui.editor;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.logic.time.TripOffer;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;

/**
 * The expense of {@link QuickAddFragment}. The text fields keep what is typed; everything else that
 * must survive rotation and process death is in the {@link SavedStateHandle}.
 */
public class QuickAddViewModel extends ViewModel {
    /** Fixed from the start, so that saving twice adds one expense. */
    private static final String ID = "id";
    /** Null for the group of the month of the date. */
    private static final String GROUP = "group";
    /** Date and time as ISO text. */
    private static final String DATE = "date";
    private static final String DATE_BY_HAND = "date_by_hand";
    private static final String LABELS = "labels";
    private static final String CURRENCY = "currency";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final LabelChoice mLabels;
    private final CurrencyChoice mCurrency;

    final TitleSuggestions suggestions;
    /** The chosen group. Null for the group of the month, and if it has been deleted. */
    final LiveData<ExpenseGroup> group;
    /** To find a {@link TripOffer} in. Not to be observed while the app lock hides data. */
    final LiveData<List<ExpenseGroup>> groups = mRepository.getGroups();
    /** True while the expense is being saved, and once it has been: ignore further taps. */
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    /** The group that the expense was added to. */
    final MutableLiveData<ExpenseGroup> saved = new MutableLiveData<>();
    /** What has gone wrong, as a text to show; null if nothing has. */
    final MutableLiveData<Integer> error = new MutableLiveData<>();

    public QuickAddViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        suggestions = new TitleSuggestions(state);
        if (!state.contains(ID)) { // else after process death
            state.set(ID, UUID.randomUUID().toString());
            state.set(GROUP, null);
            state.set(DATE, now().toString());
        }
        Bundle labels = state.get(LABELS);
        mLabels = labels == null ? LabelChoice.forOne(null, null) : new LabelChoice(labels);
        state.setSavedStateProvider(LABELS, () -> mLabels.toBundle());
        mCurrency = new CurrencyChoice(state.get(CURRENCY));
        state.setSavedStateProvider(CURRENCY, () -> mCurrency.toBundle());
        group = Transformations.switchMap(state.<String>getLiveData(GROUP), id ->
            id == null ? new MutableLiveData<>(null) : mRepository.getGroup(UUID.fromString(id)));
    }

    private static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    @NonNull
    LabelChoice labels() {
        return mLabels;
    }

    @NonNull
    CurrencyChoice currency() {
        return mCurrency;
    }

    @NonNull
    LocalDateTime getDateTime() {
        String text = mState.get(DATE);
        return LocalDateTime.parse(text);
    }

    @NonNull
    YearMonth getMonth() {
        return YearMonth.from(getDateTime());
    }

    /** Changes the day and keeps the time, which decides the order within a day. */
    void setDate(@NonNull LocalDate date) {
        mState.set(DATE, date.atTime(getDateTime().toLocalTime()).toString());
        mState.set(DATE_BY_HAND, true);
    }

    private boolean isDateByHand() {
        return Boolean.TRUE.equals(mState.get(DATE_BY_HAND));
    }

    @Nullable
    UUID getGroupId() {
        String id = mState.get(GROUP);
        return id == null ? null : UUID.fromString(id);
    }

    void chooseGroup(@Nullable UUID id) {
        error.setValue(null);
        mState.set(GROUP, id == null ? null : id.toString());
        // The group of another month may have moved it.
        if (id == null && !isDateByHand()) mState.set(DATE, now().toString());
    }

    /** Moves the date into the month of the group, as long as the user has not chosen one. */
    void onGroupLoaded(@NonNull ExpenseGroup loaded) {
        if (loaded.month == null || loaded.month.equals(getMonth()) || isDateByHand()) return;
        mState.set(DATE, Months.dateForNewExpense(loaded, now()).toString());
    }

    /** The trip that the date lies in, to offer it. */
    @Nullable
    ExpenseGroup getTrip() {
        return TripOffer.find(groups.getValue(), getDateTime().toLocalDate(), getGroupId());
    }

    /** What the user has chosen; for {@link EditorSheet#content}. */
    @NonNull
    String choices() {
        return getGroupId() + " " + (isDateByHand() ? getDateTime() : "");
    }

    void onGroupGone() {
        chooseGroup(null);
        error.setValue(R.string.quick_add_group_gone);
    }

    /** The sheet may have been in the background since yesterday, with nothing typed. */
    void startAgain() {
        if (getGroupId() == null && !isDateByHand()) mState.set(DATE, now().toString());
    }

    boolean isBusy() {
        return Boolean.TRUE.equals(busy.getValue());
    }

    void save(@NonNull String title, long amountMinor) {
        UUID groupId = getGroupId();
        ExpenseGroup chosen = group.getValue();
        // A group that was just chosen is still being loaded, for a moment. It may move the date.
        boolean isLoading = groupId != null && (chosen == null || !chosen.id.equals(groupId));
        if (isBusy() || isLoading) return;
        busy.setValue(true);
        error.setValue(null);
        UUID id = UUID.fromString(mState.get(ID));
        // Without a group, the repository finds or adds the one of the month and ignores this id.
        Expense expense = mCurrency.applyTo(new Expense(id, groupId == null ? id : groupId, title,
            getDateTime(), amountMinor, mLabels.category(), mLabels.type()));
        if (groupId == null) {
            mRepository.addExpenseToMonth(expense, Collections.emptyList(), new Saving<>() {
                @Override
                public void onResult(ExpenseGroup result) {
                    saved.setValue(result);
                }
            });
        } else {
            mRepository.addExpense(expense, new Saving<>() {
                @Override
                public void onResult(Boolean added) {
                    if (added) {
                        saved.setValue(chosen);
                    } else {
                        busy.setValue(false);
                        onGroupGone();
                    }
                }
            });
        }
    }

    private abstract class Saving<T> implements ExpenseRepository.Callback<T> {
        @Override
        public void onError(@NonNull Exception e) {
            // Shown here, so the app need not tell it again the next time it is opened.
            mRepository.failureShown();
            busy.setValue(false);
            @StringRes int text = ExpenseRepository.describeFailure(e);
            error.setValue(text);
        }
    }
}
