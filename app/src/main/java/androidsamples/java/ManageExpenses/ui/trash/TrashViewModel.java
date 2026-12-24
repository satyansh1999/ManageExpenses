package androidsamples.java.ManageExpenses.ui.trash;

import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RestoreResult;

public class TrashViewModel extends ViewModel {
    /** What was restored and what became of it. */
    static final class Restored {
        final TrashItem item;
        final RestoreResult result;

        Restored(TrashItem item, RestoreResult result) {
            this.item = item;
            this.result = result;
        }
    }

    /** The id, as text, of what the open question is about. */
    private static final String TO_DELETE = "to_delete";
    /**
     * After an item has gone, the next one moves to its place. For this many milliseconds a tap there
     * is taken for the second one of a double tap.
     */
    private static final long PAUSE = 500;

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private long mLastTap = -PAUSE;

    /** Latest deletion first. */
    final LiveData<List<TrashItem>> trash = mRepository.getTrash();
    /** Set back to null once the user has been told. */
    final MutableLiveData<Restored> restored = new MutableLiveData<>();

    public TrashViewModel(@NonNull SavedStateHandle state) {
        mState = state;
    }

    void restore(@NonNull TrashItem item) {
        long now = SystemClock.uptimeMillis();
        if (now - mLastTap < PAUSE) return;
        mLastTap = now;
        mRepository.restore(item, result -> {
            // If it was not there any more, an earlier tap has restored it and said so.
            if (result.restored) restored.setValue(new Restored(item, result));
        });
    }

    void setToDelete(@NonNull TrashItem item) {
        mState.set(TO_DELETE, item.id.toString());
    }

    /** Deletes for good what {@link #setToDelete} was given. */
    void deleteForGood() {
        TrashItem item = find(mState.get(TO_DELETE));
        if (item != null) mRepository.deleteForGood(item, deleted -> {});
    }

    @Nullable
    private TrashItem find(@Nullable String id) {
        List<TrashItem> items = trash.getValue();
        if (id == null || items == null) return null;
        for (TrashItem item : items) if (item.id.equals(UUID.fromString(id))) return item;
        return null;
    }

    void empty() {
        mRepository.emptyTrash(done -> {});
    }
}
