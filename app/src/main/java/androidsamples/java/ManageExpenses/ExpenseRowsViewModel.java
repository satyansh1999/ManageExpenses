package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The expenses that are being added together. All that is typed is in the {@link RowsDraft}, which
 * survives a rotation here and the end of the process in the {@link SavedStateHandle}. It is written
 * there only when Android asks for it, not with every key.
 */
public class ExpenseRowsViewModel extends ViewModel {
    private static final String GROUP = "group";
    private static final String DRAFT = "draft";
    /** From the tap on Save until the answer, so that a restored screen can ask how it went. */
    private static final String SAVING = "saving";
    /** The row that the camera or the photo picker was opened for. */
    private static final String ASKED_FOR_PHOTO = "asked_for_photo";

    /** A message inside the screen, which a rotation would otherwise take away. */
    static final class Message {
        /** The number of the row that was removed and can come back; 0 for the other message. */
        final int removed;
        /** How many rows kept Save from saving. */
        final int incomplete;
        private final long mUntil = SystemClock.elapsedRealtime() + Undo.MILLIS;

        private Message(int removed, int incomplete) {
            this.removed = removed;
            this.incomplete = incomplete;
        }

        /** How long it still has to be there; not positive if its time is over. */
        int millisLeft() {
            return (int) (mUntil - SystemClock.elapsedRealtime());
        }
    }

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private boolean mGroupGone;
    /** Whether the process may have ended between saving and hearing of it. */
    private boolean mMustAsk;
    /** True only while the repository is working for this screen. */
    private boolean mChanging;
    private boolean mClosed;

    final RowsDraft draft;
    final TitleSuggestions suggestions;
    /** Null if it has been deleted. */
    final LiveData<ExpenseGroup> group;
    final LiveData<Rates> rates = mRepository.getRates();
    final LiveData<List<Category>> categories = mRepository.getCategories();
    final LiveData<List<SpendType>> types = mRepository.getTypes();
    /** True while the rows are being saved, and once they have been. */
    final MutableLiveData<Boolean> saving;
    /** True once the screen has nothing more to do. */
    final MutableLiveData<Boolean> saved = new MutableLiveData<>(false);
    /** Null for none. */
    final MutableLiveData<Message> message = new MutableLiveData<>();

    public ExpenseRowsViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        suggestions = new TitleSuggestions(state);
        ExpenseRowsFragmentArgs args = ExpenseRowsFragmentArgs.fromSavedStateHandle(state);
        if (!state.contains(GROUP)) state.set(GROUP, args.getGroupId().toString());
        draft = new RowsDraft(mRepository.photos(), state.<Bundle>get(DRAFT));
        state.setSavedStateProvider(DRAFT, draft::toBundle);
        mMustAsk = Boolean.TRUE.equals(state.get(SAVING));
        saving = new MutableLiveData<>(mMustAsk);
        group = Transformations.switchMap(state.<String>getLiveData(GROUP),
            id -> mRepository.getGroup(UUID.fromString(id)));
    }

    // The group

    /** @param loaded null if it has been deleted. What is typed must not go with it */
    void onGroup(@Nullable ExpenseGroup loaded, @NonNull LocalDateTime now) {
        mGroupGone = loaded == null;
        if (loaded != null) draft.start(Months.dateForNewExpense(loaded, now));
    }

    boolean isGroupGone() {
        return mGroupGone;
    }

    /** All rows go there from now on, and keep their dates. */
    void setGroup(@NonNull UUID id) {
        mGroupGone = false; // or its observer says so again
        mState.set(GROUP, id.toString());
    }

    @NonNull
    UUID getGroupId() {
        return UUID.fromString(mState.get(GROUP));
    }

    private boolean isGroupLoaded() {
        ExpenseGroup loaded = group.getValue();
        return !mGroupGone && loaded != null && loaded.id.equals(getGroupId());
    }

    // The rows

    /** Removes a row and offers to bring it back, if there was anything in it. */
    void remove(@NonNull RowsDraft.Row row) {
        int number = draft.numberOf(row);
        LocalDateTime now = LocalDateTime.now();
        ExpenseGroup loaded = group.getValue();
        LocalDateTime start = loaded != null ? Months.dateForNewExpense(loaded, now)
            : row.date() != null ? row.date() : now.withNano(0);
        if (draft.remove(row, start)) message.setValue(new Message(number, 0));
    }

    /** Opens a new row at the end, or the last one if that is still empty. */
    void add() {
        draft.add();
        Message shown = message.getValue();
        // There is no place left for the row that it would bring back.
        if (draft.isFull() && shown != null && shown.removed > 0) message.setValue(null);
    }

    /** The message has gone, or its button was tapped. */
    void onMessageGone(@NonNull Message gone) {
        if (message.getValue() != gone) return;
        message.setValue(null);
        draft.forgetRemoved(); // does nothing if it has just come back
    }

    /** Call this before the camera or the photo picker opens for a row. */
    void onAddPhoto(@NonNull RowsDraft.Row row) {
        mState.set(ASKED_FOR_PHOTO, row.id.toString());
    }

    /** The photos of the row that has asked for a picture, whichever is open by now. */
    @NonNull
    EditedPhotos askedPhotos() {
        String id = mState.get(ASKED_FOR_PHOTO);
        RowsDraft.Row row = id == null ? null : draft.find(UUID.fromString(id));
        if (row != null) return row.photos;
        // The row is gone for good, which takes a second window. This one lets go of the picture.
        EditedPhotos nowhere = new EditedPhotos(mRepository.photos());
        nowhere.setReserved(PhotoStore.MAX_PER_EXPENSE);
        return nowhere;
    }

    // Saving

    boolean isSaving() {
        return Boolean.TRUE.equals(saving.getValue());
    }

    /** Whether there is everything it takes to save, apart from what the user has to correct. */
    boolean canSave() {
        return !isSaving() && draft.count() > 0 && !draft.isAddingPhotos() && draft.rates() != null
            && isGroupLoaded();
    }

    /**
     * Saves all rows that are not empty, or none.
     *
     * @param undo of the activity, which shows the message once the screen has closed
     * @return the first row that is not right, which is why nothing is saved; else null
     */
    @Nullable
    RowsDraft.Row save(@NonNull Undo undo) {
        if (!canSave()) return null;
        draft.forgetRemoved();
        List<RowsDraft.Row> incomplete = draft.markIncomplete();
        if (!incomplete.isEmpty()) {
            message.setValue(new Message(0, incomplete.size()));
            return incomplete.get(0);
        }
        message.setValue(null);
        RowsRequest request = draft.toRequest(getGroupId());
        startChange();
        mRepository.saveRows(request, new Answer(undo, request.isSplit));
        return null;
    }

    /** @param undo as in {@link #save} */
    void onRates(@NonNull Rates loaded, @NonNull Undo undo) {
        draft.setRates(loaded);
        if (!mMustAsk) return;
        mMustAsk = false;
        RowsRequest request = draft.toRequest(getGroupId());
        startChange();
        mRepository.findSavedRows(request, new Answer(undo, request.isSplit));
    }

    private void startChange() {
        mChanging = true;
        mState.set(SAVING, true);
        saving.setValue(true);
    }

    /** What the repository has done. */
    private final class Answer implements ExpenseRepository.Callback<RowsResult> {
        private final Undo mUndo;
        private final boolean mIsSplit;

        Answer(Undo undo, boolean isSplit) {
            mUndo = undo;
            mIsSplit = isSplit;
        }

        @Override
        public void onResult(@Nullable RowsResult result) {
            mChanging = false;
            if (result != null && result.isSaved()) {
                mUndo.offer(result.undo, mIsSplit);
                if (mClosed) draft.discardPhotos();
                saved.setValue(true);
                return;
            }
            if (result != null && result.status == RowsResult.Status.GROUP_GONE) mGroupGone = true;
            goOn();
        }

        /** The activity says why; see {@link ExpenseRepository#getFailure}. */
        @Override
        public void onError(@NonNull Exception error) {
            mChanging = false;
            goOn();
        }

        private void goOn() {
            if (mClosed) draft.discardPhotos();
            mState.set(SAVING, false);
            saving.setValue(false);
        }
    }

    /**
     * The user has left the screen, in whatever way. Photos that no expense has are deleted. Not
     * while they are being saved: then it is not certain yet whether they are needed.
     */
    void onClosed() {
        mClosed = true;
        if (!mChanging) draft.discardPhotos();
    }
}
