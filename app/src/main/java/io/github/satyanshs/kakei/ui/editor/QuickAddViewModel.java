package io.github.satyanshs.kakei.ui.editor;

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
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.data.repository.PhotoStore;
import io.github.satyanshs.kakei.logic.time.Months;
import io.github.satyanshs.kakei.logic.time.TripOffer;
import io.github.satyanshs.kakei.ui.common.EditorSheet;
import io.github.satyanshs.kakei.ui.photos.EditedPhotos;

/**
 * The expense of {@link QuickAddFragment}. The text fields keep what is typed; everything else that
 * must survive rotation and process death is in the {@link SavedStateHandle}.
 */
public class QuickAddViewModel extends ViewModel implements FlexibleField.Content {
    /** Fixed from the start, so that saving twice adds one expense. */
    private static final String ID = "id";
    /** Null for the group of the month of the date. */
    private static final String GROUP = "group";
    /** Date and time as ISO text. */
    private static final String DATE = "date";
    private static final String DATE_BY_HAND = "date_by_hand";
    private static final String LABELS = "labels";
    private static final String CURRENCY = "currency";
    private static final String TAGS = "tags";
    private static final String PHOTOS = "photos";
    /** Whether the user has opened the field for the note. */
    private static final String NOTE_OPEN = "note_open";
    /** Null if the user has not chosen it. */
    private static final String FLEXIBLE = "flexible";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final LabelChoice mLabels;
    private final CurrencyChoice mCurrency;
    private final EditedTags mTags;
    private final EditedPhotos mPhotos;
    /** Unlike {@link #busy}, only until the answer is there. */
    private boolean mIsSaving;
    private boolean mClosed;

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
        mTags = new EditedTags(state.get(TAGS));
        state.setSavedStateProvider(TAGS, () -> mTags.toBundle());
        Bundle photos = state.get(PHOTOS);
        PhotoStore store = mRepository.photos();
        mPhotos = photos == null ? new EditedPhotos(store) : new EditedPhotos(store, photos);
        state.setSavedStateProvider(PHOTOS, () -> mPhotos.toBundle());
        if (!mPhotos.isLoaded()) mPhotos.start(List.of());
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
    EditedTags tags() {
        return mTags;
    }

    @NonNull
    EditedPhotos photos() {
        return mPhotos;
    }

    /** What the user has said about the expense being flexible, or null. */
    @Nullable
    @Override
    public Boolean flexibleByHand() {
        return mState.get(FLEXIBLE);
    }

    @Override
    public void setFlexibleByHand(@Nullable Boolean flexible) {
        mState.set(FLEXIBLE, flexible);
    }

    @Override
    public boolean isRecurring() {
        return false;
    }

    boolean isNoteOpen() {
        return Boolean.TRUE.equals(mState.get(NOTE_OPEN));
    }

    void openNote() {
        mState.set(NOTE_OPEN, true);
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
    List<String> choices() {
        return List.of(String.valueOf(getGroupId()), isDateByHand() ? getDateTime().toString() : "",
            mPhotos.changes(), mTags.content(), String.valueOf(flexibleByHand()));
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

    /** Whether nothing is on its way, neither the expense nor a photo for it. */
    boolean canSave() {
        return !isBusy() && !mPhotos.isAdding();
    }

    void save(@NonNull String title, long amountMinor, @NonNull String note) {
        UUID groupId = getGroupId();
        ExpenseGroup chosen = group.getValue();
        // A group that was just chosen is still being loaded, for a moment. It may move the date.
        boolean isLoading = groupId != null && (chosen == null || !chosen.id.equals(groupId));
        if (!canSave() || isLoading) return;
        mIsSaving = true;
        busy.setValue(true);
        error.setValue(null);
        UUID id = UUID.fromString(mState.get(ID));
        // Without a group, the repository finds or adds the one of the month and ignores this id.
        Expense expense = mCurrency.applyTo(new Expense(id, groupId == null ? id : groupId, title,
            getDateTime(), amountMinor, mLabels.category(), mLabels.type()).withNote(note)
            .withFlexible(flexibleByHand()));
        if (groupId == null) {
            mRepository.addExpenseToMonth(expense, mPhotos.idsToSave(), mTags.inputs(), new Saving<>() {
                @Override
                public void onResult(ExpenseGroup result) {
                    onAnswer();
                    saved.setValue(result);
                }
            });
        } else {
            mRepository.addExpense(expense, mPhotos.idsToSave(), mTags.inputs(), new Saving<>() {
                @Override
                public void onResult(Boolean added) {
                    onAnswer();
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

    /**
     * The sheet has closed for good. Photos that no expense has are deleted, but not while one is being
     * saved: then it is not certain yet whether they are needed.
     */
    void onClosed() {
        mClosed = true;
        if (!mIsSaving) mPhotos.discardNew();
    }

    private void onAnswer() {
        mIsSaving = false;
        if (mClosed) mPhotos.discardNew();
    }

    private abstract class Saving<T> implements ExpenseRepository.Callback<T> {
        @Override
        public void onError(@NonNull Exception e) {
            // Shown here, so the app need not tell it again the next time it is opened.
            mRepository.failureShown();
            onAnswer();
            busy.setValue(false);
            @StringRes int text = ExpenseRepository.describeFailure(e);
            error.setValue(text);
        }
    }
}
