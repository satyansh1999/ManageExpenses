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
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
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

    /** Id of the expense in the database; missing for a new one. */
    private static final String STORED_ID = "stored_id";
    /** Fixed from the start, so that saving twice adds one expense. */
    private static final String NEW_ID = "new_id";
    private static final String IS_COPY = "is_copy";
    /** Null for the group of the month of the date. */
    private static final String GROUP = "group";
    /** Date and time as ISO text. */
    private static final String DATE = "date";
    private static final String DATE_BY_HAND = "date_by_hand";
    /** The group whose month the date of a new expense was made for. */
    private static final String DATE_FOR_GROUP = "date_for_group";
    private static final String LABELS = "labels";
    private static final String CURRENCY = "currency";
    private static final String PHOTOS = "photos";
    /** Whether the user has opened the field for the note. */
    private static final String NOTE_OPEN = "note_open";
    /** Whether the amount has had the focus, and with it the cursor. */
    private static final String AMOUNT_FOCUSED = "amount_focused";
    /** What the fields were filled with; missing until then. */
    private static final String FILLED_TITLE = "filled_title";
    private static final String FILLED_AMOUNT = "filled_amount";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final boolean mWithoutGroup;
    private final MutableLiveData<Expense> mLoaded = new MutableLiveData<>();
    private final LabelChoice mLabels;
    private final CurrencyChoice mCurrency;
    private final EditedPhotos mPhotos;
    /** True only while a change is on its way to the database. */
    private boolean mChanging;
    private boolean mClosed;

    final TitleSuggestions suggestions;
    /**
     * The group that the expense is or will be in. Null if it has been deleted, and for the group of
     * the month.
     */
    final LiveData<ExpenseGroup> group;
    /** To find a {@link TripOffer} in. */
    final LiveData<List<ExpenseGroup>> groups = mRepository.getGroups();
    /** Whether the group that the user had chosen has been deleted and given way to the month. */
    final MutableLiveData<Boolean> groupGone = new MutableLiveData<>(false);
    /** True while a change is being saved, and once it has been: ignore further taps. */
    final MutableLiveData<Boolean> saving = new MutableLiveData<>(false);
    /** Set once there is no more to do here. */
    final MutableLiveData<Outcome> outcome = new MutableLiveData<>();
    /** Where a new expense went, if the editor was opened without a group. */
    @Nullable private ExpenseGroup mSavedTo;

    public ExpenseEditorViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        suggestions = new TitleSuggestions(state);
        ExpenseEditorFragmentArgs args = ExpenseEditorFragmentArgs.fromSavedStateHandle(state);
        mWithoutGroup = args.getGroupId() == null && args.getExpenseId() == null
            && args.getCopyOf() == null;
        boolean restored = state.contains(NEW_ID); // after process death
        if (!restored) {
            state.set(NEW_ID, UUID.randomUUID().toString());
            state.set(GROUP, args.getGroupId() == null ? null : args.getGroupId().toString());
            if (mWithoutGroup) state.set(DATE, now().toString());
            state.set(IS_COPY, args.getCopyOf() != null);
            if (args.getExpenseId() != null) state.set(STORED_ID, args.getExpenseId().toString());
        }
        Bundle labels = state.get(LABELS);
        mLabels = labels == null ? LabelChoice.forOne(null, null) : new LabelChoice(labels);
        state.setSavedStateProvider(LABELS, () -> mLabels.toBundle());
        mCurrency = new CurrencyChoice(state.get(CURRENCY));
        state.setSavedStateProvider(CURRENCY, () -> mCurrency.toBundle());
        Bundle photos = state.get(PHOTOS);
        PhotoStore store = mRepository.photos();
        mPhotos = photos == null ? new EditedPhotos(store) : new EditedPhotos(store, photos);
        state.setSavedStateProvider(PHOTOS, () -> mPhotos.toBundle());
        if (!mPhotos.isLoaded()) loadPhotos(args);
        group = Transformations.switchMap(state.<String>getLiveData(GROUP), id ->
            id == null ? new MutableLiveData<>(null) : mRepository.getGroup(UUID.fromString(id)));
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

    private static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS); // as the database stores it
    }

    /**
     * Whether this is a new expense that was not added to a certain group. It goes to the group of the
     * month of its date, which need not exist yet, until the user chooses one.
     */
    boolean startedWithoutGroup() {
        return mWithoutGroup;
    }

    boolean isNew() {
        return !mState.contains(STORED_ID);
    }

    /** Only for an expense that is not {@link #isNew}. */
    @NonNull
    UUID getStoredId() {
        return UUID.fromString(mState.get(STORED_ID));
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
        return canType() && getDateTime() != null && !isSaving() && !mPhotos.isAdding()
            && isGroupSettled();
    }

    /** Not while a group that was just chosen is loaded: it may move the date. */
    private boolean isGroupSettled() {
        if (!mWithoutGroup) return getGroupId() != null;
        ExpenseGroup loaded = group.getValue();
        return getGroupId() == null || (loaded != null && loaded.id.equals(getGroupId()));
    }

    boolean isSaving() {
        return Boolean.TRUE.equals(saving.getValue());
    }

    /** Whether photos may be added or removed. */
    boolean canChangePhotos() {
        return canType() && mPhotos.isLoaded() && !isSaving();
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
        mCurrency.set(expense);
        if (isCopy()) mCurrency.forgetOwnRate();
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
     * and imports let through amounts that the app does not accept as input, such as zero; they
     * must not keep the user from changing the category.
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
    CurrencyChoice currency() {
        return mCurrency;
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

    /** @param id null for the group of the month, if the editor {@link #startedWithoutGroup} */
    void setGroup(@Nullable UUID id) {
        if (id == null && !mWithoutGroup) return;
        groupGone.setValue(false);
        if (id == null && !Boolean.TRUE.equals(mState.get(DATE_BY_HAND))) {
            // The group of another month may have moved it.
            mState.remove(DATE_FOR_GROUP);
            mState.set(DATE, now().toString());
        }
        mState.set(GROUP, id == null ? null : id.toString());
    }

    /** Chooses the group that was offered for the date, which therefore stays as it is. */
    void chooseTrip(@NonNull ExpenseGroup trip) {
        mState.set(DATE_FOR_GROUP, trip.id.toString());
        setGroup(trip.id);
    }

    /** The group that the user had chosen has been deleted. What is typed must not go with it. */
    void onGroupGone() {
        setGroup(null);
        groupGone.setValue(true);
    }

    /** Null for the group of the month of the date. */
    @Nullable
    UUID getGroupId() {
        String id = mState.get(GROUP);
        return id == null ? null : UUID.fromString(id);
    }

    /** The month whose group the expense goes to if no group is chosen. */
    @NonNull
    YearMonth getMonth() {
        LocalDateTime date = getDateTime();
        return YearMonth.from(date == null ? now() : date);
    }

    /** The trip that the date lies in, to offer it. */
    @Nullable
    ExpenseGroup getTrip() {
        LocalDateTime date = getDateTime();
        return !mWithoutGroup || date == null ? null
            : TripOffer.find(groups.getValue(), date.toLocalDate(), getGroupId());
    }

    /** Whether the whole amount should be selected when the user goes there. */
    boolean selectsAmount() {
        return !isNew() && !mState.contains(AMOUNT_FOCUSED);
    }

    void onAmountFocused() {
        mState.set(AMOUNT_FOCUSED, true);
    }

    /** The user's part of {@link EditorSheet#content}, without what is typed. */
    @NonNull
    List<String> choices() {
        // The date of a new expense follows its group until the user chooses one.
        boolean ownDate = !isNew() || Boolean.TRUE.equals(mState.get(DATE_BY_HAND));
        return Arrays.asList(String.valueOf(getGroupId()),
            ownDate ? String.valueOf(getDateTime()) : "", mPhotos.changes());
    }

    /** Turns the editor of an expense into one for a copy of it, with everything typed so far. */
    void duplicate(@NonNull LocalDateTime now) {
        ExpenseGroup current = group.getValue();
        if (isNew() || !canSave() || current == null) return;
        mState.remove(STORED_ID);
        mState.set(IS_COPY, true);
        mPhotos.turnIntoCopy();
        mCurrency.forgetOwnRate();
        mState.remove(DATE_BY_HAND);
        mState.remove(DATE_FOR_GROUP);
        onGroupLoaded(current, now);
    }

    void save(@NonNull String title, long amountMinor, @NonNull String note) {
        if (!canSave()) return;
        startChange();
        UUID id = UUID.fromString(mState.get(isNew() ? NEW_ID : STORED_ID));
        UUID groupId = getGroupId();
        // Without a group, the repository finds or adds the one of the month and ignores this id.
        Expense expense = mCurrency.applyTo(new Expense(id, groupId == null ? id : groupId, title,
            getDateTime(), amountMinor, mLabels.category(), mLabels.type()).withNote(note));
        if (groupId == null) {
            mRepository.addExpenseToMonth(expense, mPhotos.idsToSave(), closing(month -> {
                mSavedTo = month;
                return Outcome.SAVED;
            }));
            return;
        }
        ExpenseGroup chosen = group.getValue();
        ExpenseRepository.Callback<Boolean> callback = closing(saved -> {
            if (saved && mWithoutGroup) mSavedTo = chosen;
            if (saved || !mWithoutGroup) return saved ? Outcome.SAVED : Outcome.GONE;
            onGroupGone();
            return null;
        });
        if (isNew()) mRepository.addExpense(expense, mPhotos.idsToSave(), callback);
        else if (mPhotos.isLoaded()) {
            mRepository.updateExpense(expense, mPhotos.idsToSave(), callback);
        } else mRepository.updateExpense(expense, callback); // keeps the photos, whatever they are
    }

    /** Null unless the user should be told where the expense went. */
    @Nullable
    ExpenseGroup getSavedTo() {
        return mSavedTo;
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
        /** Null to stay open. */
        @Nullable
        Outcome of(T result);
    }

    /** The editor closes only when the change has been made; after a failure the user can try again. */
    private <T> ExpenseRepository.Callback<T> closing(ToOutcome<T> toOutcome) {
        return new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(T result) {
                onChanged();
                Outcome reached = toOutcome.of(result);
                if (reached == null) saving.setValue(false);
                else outcome.setValue(reached);
            }

            @Override
            public void onError(@NonNull Exception error) {
                onChanged();
                saving.setValue(false);
            }
        };
    }
}
