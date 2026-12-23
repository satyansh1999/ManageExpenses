package androidsamples.java.ManageExpenses;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * The expense being added or edited. The typed title, amount and note are kept by their text
 * fields; everything else that must survive rotation and process death is in the {@link SavedStateHandle}.
 */
public class ExpenseEditorViewModel extends ViewModel {
    /** Why the editor should close. */
    enum Outcome { SAVED, DELETED, GONE }

    private static final int MAX_SUGGESTIONS = 5;

    /** Id of the expense in the database; missing for a new one. */
    private static final String STORED_ID = "stored_id";
    /** Fixed from the start, so that saving twice adds one expense. */
    private static final String NEW_ID = "new_id";
    private static final String IS_COPY = "is_copy";
    private static final String GROUP = "group";
    /** Date and time as ISO text. */
    private static final String DATE = "date";
    private static final String DATE_BY_HAND = "date_by_hand";
    /** The group whose month the date of a new expense was made for. */
    private static final String DATE_FOR_GROUP = "date_for_group";
    private static final String LABELS = "labels";
    private static final String PHOTOS = "photos";
    /** Whether the user has opened the field for the note. */
    private static final String NOTE_OPEN = "note_open";
    /** What the fields were filled with; missing until then. */
    private static final String FILLED_TITLE = "filled_title";
    private static final String FILLED_AMOUNT = "filled_amount";
    /** The title that has been answered with suggestions, or needs none. */
    private static final String ANSWERED_TITLE = "answered_title";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final MutableLiveData<Expense> mLoaded = new MutableLiveData<>();
    private final MutableLiveData<List<TitleSuggestion>> mSuggestions =
        new MutableLiveData<>(Collections.emptyList());
    private final LabelChoice mLabels;
    private final EditedPhotos mPhotos;
    /** True only while a change is on its way to the database. */
    private boolean mChanging;
    private boolean mClosed;

    /** The group that the expense is or will be in. Null if it has been deleted. */
    final LiveData<ExpenseGroup> group;
    /** True while a change is being saved, and once it has been: ignore further taps. */
    final MutableLiveData<Boolean> saving = new MutableLiveData<>(false);
    /** Set once there is no more to do here. */
    final MutableLiveData<Outcome> outcome = new MutableLiveData<>();

    public ExpenseEditorViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        ExpenseEditorFragmentArgs args = ExpenseEditorFragmentArgs.fromSavedStateHandle(state);
        boolean restored = state.contains(NEW_ID); // after process death
        if (!restored) {
            state.set(NEW_ID, UUID.randomUUID().toString());
            state.set(GROUP, args.getGroupId().toString());
            state.set(IS_COPY, args.getCopyOf() != null);
            if (args.getExpenseId() != null) state.set(STORED_ID, args.getExpenseId().toString());
        }
        Bundle labels = state.get(LABELS);
        mLabels = labels == null ? LabelChoice.forOne(null, null) : new LabelChoice(labels);
        state.setSavedStateProvider(LABELS, () -> mLabels.toBundle());
        Bundle photos = state.get(PHOTOS);
        PhotoStore store = mRepository.photos();
        mPhotos = photos == null ? new EditedPhotos(store) : new EditedPhotos(store, photos);
        state.setSavedStateProvider(PHOTOS, () -> mPhotos.toBundle());
        if (!mPhotos.isLoaded()) loadPhotos(args);
        group = Transformations.switchMap(state.<String>getLiveData(GROUP),
            id -> mRepository.getGroup(UUID.fromString(id)));
        if (isFilled()) return;
        if (args.getCopyOf() != null) mRepository.loadDuplicate(args.getCopyOf(), mLoaded::setValue);
        else if (!isNew()) mRepository.loadExpense(args.getExpenseId(), mLoaded::setValue);
    }

    private void loadPhotos(ExpenseEditorFragmentArgs args) {
        UUID id = args.getCopyOf() != null ? args.getCopyOf() : args.getExpenseId();
        if (id == null) {
            mPhotos.start(Collections.emptyList());
            return;
        }
        mRepository.loadPhotoIds(id, ids -> {
            // The user may have tapped "Duplicate" meanwhile.
            if (isNew()) mPhotos.startCopy(ids);
            else mPhotos.start(ids);
        });
    }

    boolean isNew() {
        return !mState.contains(STORED_ID);
    }

    /** Whether this is a duplicate that has not been saved yet. */
    boolean isCopy() {
        return Boolean.TRUE.equals(mState.get(IS_COPY));
    }

    private boolean isFilled() {
        return mState.contains(FILLED_TITLE);
    }

    /** Whether the user may type. An existing expense has to be put in the fields first. */
    boolean canType() {
        return isFilled() || (isNew() && !isCopy());
    }

    /** Whether there is everything it takes to save, apart from what the user types. */
    boolean canSave() {
        return canType() && getDateTime() != null && !Boolean.TRUE.equals(saving.getValue())
            && !mPhotos.isAdding();
    }

    /** Whether photos may be added or removed. */
    boolean canChangePhotos() {
        return canType() && mPhotos.isLoaded() && !Boolean.TRUE.equals(saving.getValue());
    }

    /** The expense to put in the fields, or null if it no longer exists. */
    @NonNull
    LiveData<Expense> getLoaded() {
        return mLoaded;
    }

    /**
     * From now on the fields belong to the user and must not be filled again.
     *
     * @param amount as it was put in the field
     */
    void onFieldsFilled(@NonNull Expense expense, @NonNull String amount) {
        mState.set(FILLED_TITLE, expense.title);
        mState.set(FILLED_AMOUNT, new String[] {amount, String.valueOf(expense.amountMinor)});
        mState.set(GROUP, expense.groupId.toString());
        mState.set(DATE_FOR_GROUP, expense.groupId.toString());
        mState.set(DATE, expense.date.toString());
        mLabels.set(expense.categoryId, expense.typeId);
        if (expense.hasNote()) openNote();
    }

    boolean needsFilling() {
        return !canType();
    }

    /** The title in the database, or of the original of a copy; null for an empty new expense. */
    @Nullable
    String getFilledTitle() {
        return mState.get(FILLED_TITLE);
    }

    /**
     * The amount that belongs to the text in the field, if the user has not changed it. Old versions
     * and imports let through amounts that the app does not accept as input, such as negative ones;
     * they must not keep the user from changing the category.
     */
    @Nullable
    Long getUnchangedAmount(@NonNull String text) {
        String[] filled = mState.get(FILLED_AMOUNT);
        return filled != null && filled[0].equals(text) ? Long.valueOf(filled[1]) : null;
    }

    @NonNull
    LabelChoice labels() {
        return mLabels;
    }

    @NonNull
    EditedPhotos photos() {
        return mPhotos;
    }

    boolean isNoteOpen() {
        return Boolean.TRUE.equals(mState.get(NOTE_OPEN));
    }

    void openNote() {
        mState.set(NOTE_OPEN, true);
    }

    /** Null until the group of a new expense is known. */
    @Nullable
    LocalDateTime getDateTime() {
        String text = mState.get(DATE);
        return text == null ? null : LocalDateTime.parse(text);
    }

    /** Changes the day and keeps the time, which decides the order within a day. */
    void setDate(@NonNull LocalDate date) {
        LocalDateTime old = getDateTime();
        if (old == null) return;
        mState.set(DATE, date.atTime(old.toLocalTime()).toString());
        mState.set(DATE_BY_HAND, true);
    }

    /** Gives a new expense a date that suits its group, as long as the user has not chosen one. */
    void onGroupLoaded(@NonNull ExpenseGroup loaded, @NonNull LocalDateTime now) {
        String id = loaded.id.toString();
        if (!isNew() || !canType() || Boolean.TRUE.equals(mState.get(DATE_BY_HAND))
            || id.equals(mState.get(DATE_FOR_GROUP))) {
            return;
        }
        mState.set(DATE_FOR_GROUP, id);
        mState.set(DATE, Months.dateForNewExpense(loaded, now).toString());
    }

    void setGroup(@NonNull UUID id) {
        mState.set(GROUP, id.toString());
    }

    @NonNull
    UUID getGroupId() {
        String id = mState.get(GROUP);
        return UUID.fromString(id);
    }

    /** Turns the editor of an expense into one for a copy of it, with everything typed so far. */
    void duplicate(@NonNull LocalDateTime now) {
        ExpenseGroup current = group.getValue();
        if (isNew() || !canSave() || current == null) return;
        mState.remove(STORED_ID);
        mState.set(IS_COPY, true);
        mPhotos.turnIntoCopy();
        mState.remove(DATE_BY_HAND);
        mState.remove(DATE_FOR_GROUP);
        onGroupLoaded(current, now);
    }

    void save(@NonNull String title, long amountMinor, @NonNull String note) {
        if (!canSave()) return;
        startChange();
        UUID id = UUID.fromString(mState.get(isNew() ? NEW_ID : STORED_ID));
        Expense expense = new Expense(id, getGroupId(), title, getDateTime(), amountMinor,
            mLabels.category(), mLabels.type()).withNote(note);
        ExpenseRepository.Callback<Boolean> callback =
            closing(saved -> saved ? Outcome.SAVED : Outcome.GONE);
        if (isNew()) mRepository.addExpense(expense, mPhotos.idsToSave(), callback);
        else if (mPhotos.isLoaded()) {
            mRepository.updateExpense(expense, mPhotos.idsToSave(), callback);
        } else mRepository.updateExpense(expense, callback); // keeps the photos, whatever they are
    }

    /** @param undo of the activity, which shows the message once the editor has closed */
    void delete(@NonNull Undo undo) {
        if (isNew() || !canSave()) return;
        startChange();
        mRepository.deleteExpenses(
            Collections.singletonList(UUID.fromString(mState.get(STORED_ID))), closing(token -> {
                undo.offer(token);
                return token.isEmpty() ? Outcome.GONE : Outcome.DELETED;
            }));
    }

    private void startChange() {
        mChanging = true;
        saving.setValue(true);
    }

    private void onChanged() {
        mChanging = false;
        if (mClosed) mPhotos.discardNew();
    }

    /**
     * The user has left the editor, in whatever way. Photos that were not saved are deleted. Not
     * while they are being saved: then it is not certain yet whether they are needed.
     */
    void onClosed() {
        mClosed = true;
        if (!mChanging) mPhotos.discardNew();
    }

    private interface ToOutcome<T> {
        Outcome of(T result);
    }

    /** The editor closes only when the change has been made; after a failure the user can try again. */
    private <T> ExpenseRepository.Callback<T> closing(ToOutcome<T> toOutcome) {
        return new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(T result) {
                onChanged();
                outcome.setValue(toOutcome.of(result));
            }

            @Override
            public void onError(@NonNull Exception error) {
                onChanged();
                saving.setValue(false);
            }
        };
    }

    // Suggestions

    /** Earlier titles that match what is typed. */
    @NonNull
    LiveData<List<TitleSuggestion>> getSuggestions() {
        return mSuggestions;
    }

    /** Also called when a rotation restores the field, which must not bring back old suggestions. */
    void onTitleChanged(@NonNull String title) {
        if (title.equals(mState.get(ANSWERED_TITLE))) return;
        mState.set(ANSWERED_TITLE, title);
        mRepository.suggestTitles(title, MAX_SUGGESTIONS, found -> {
            if (title.equals(mState.get(ANSWERED_TITLE))) mSuggestions.setValue(found);
        });
    }

    /** Call this before putting a title in the field that needs no suggestions. */
    void expectTitle(@NonNull String title) {
        mState.set(ANSWERED_TITLE, title);
        mSuggestions.setValue(Collections.emptyList());
    }
}
