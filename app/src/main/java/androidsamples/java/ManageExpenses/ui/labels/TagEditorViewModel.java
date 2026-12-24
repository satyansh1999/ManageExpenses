package androidsamples.java.ManageExpenses.ui.labels;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.model.TagUses;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.TagResult;
import androidsamples.java.ManageExpenses.logic.tags.Tags;

/**
 * The tag being renamed, merged or deleted. The text field keeps the typed name; what else must
 * survive rotation and process death is in the {@link SavedStateHandle}.
 */
public class TagEditorViewModel extends ViewModel {
    /** Name in the database; set once it has been put in the field. */
    private static final String STORED_NAME = "stored_name";
    /** The id, as text, and the name of the tag that this one may become a part of. */
    private static final String MERGE_INTO = "merge_into";
    private static final String MERGE_INTO_NAME = "merge_into_name";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final UUID mId;

    final LiveData<Tags> tags = mRepository.getTags();

    /** True while something is written or counted, during which the buttons must do nothing. */
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    // Set back to null once the screen has reacted.
    /** What became of the new name. For NAME_TAKEN there is {@link #mergeUses} instead. */
    final MutableLiveData<TagResult> saved = new MutableLiveData<>();
    /** What uses the tag, to ask before it is merged into another. */
    final MutableLiveData<TagUses> mergeUses = new MutableLiveData<>();
    /** What uses the tag, to ask before it is deleted. */
    final MutableLiveData<TagUses> deleteUses = new MutableLiveData<>();
    /** Whether the tag is a part of the other one now; false if either had been deleted. */
    final MutableLiveData<Boolean> merged = new MutableLiveData<>();
    final MutableLiveData<Boolean> deleted = new MutableLiveData<>();

    public TagEditorViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mId = TagEditorFragmentArgs.fromSavedStateHandle(state).getTagId();
    }

    /** False until the tag has been loaded and its name put in the field. */
    boolean isReady() {
        return mState.contains(STORED_NAME);
    }

    /** The tag, or null if it has been deleted or is not loaded yet. */
    @Nullable
    Tag storedTag() {
        Tags all = tags.getValue();
        return all == null ? null : all.byId(mId);
    }

    /** From now on the field belongs to the user and must not be filled again. */
    void onFieldFilled(@NonNull Tag tag) {
        mState.set(STORED_NAME, tag.name);
    }

    @NonNull
    String getStoredName() {
        String name = mState.get(STORED_NAME);
        return name == null ? "" : name;
    }

    /** Only while {@link #mergeUses} or {@link #merged} is handled. */
    @NonNull
    String getMergeIntoName() {
        String name = mState.get(MERGE_INTO_NAME);
        return name == null ? "" : name;
    }

    /** {@link #saved} gets the answer, or {@link #mergeUses} if another tag has this name. */
    void save(@NonNull String name) {
        if (isBusy()) return;
        busy.setValue(true);
        mRepository.renameTag(mId, name, whenDone(result -> {
            if (result.status == TagResult.Status.NAME_TAKEN && result.tag != null) {
                mState.set(MERGE_INTO, result.tag.id.toString());
                mState.set(MERGE_INTO_NAME, result.tag.name);
                busy.setValue(false);
                count(mergeUses);
                return;
            }
            // Once saved, the sheet closes, and a second tap must not save again.
            busy.setValue(result.isSaved());
            saved.setValue(result);
        }));
    }

    /** {@link #deleteUses} gets the answer. */
    void countForDeleting() {
        count(deleteUses);
    }

    private void count(MutableLiveData<TagUses> answer) {
        if (isBusy()) return;
        busy.setValue(true);
        mRepository.countTag(mId, whenDone(uses -> {
            busy.setValue(false);
            answer.setValue(uses);
        }));
    }

    void merge() {
        String into = mState.get(MERGE_INTO);
        if (isBusy() || into == null) return;
        busy.setValue(true);
        mRepository.mergeTags(mId, UUID.fromString(into), whenDone(done -> {
            busy.setValue(done);
            merged.setValue(done);
        }));
    }

    void delete() {
        if (isBusy()) return;
        busy.setValue(true);
        mRepository.deleteTag(mId, whenDone(done -> deleted.setValue(true)));
    }

    boolean isBusy() {
        return Boolean.TRUE.equals(busy.getValue());
    }

    /** After a failure, of which the app tells the user, the sheet can be used again. */
    private <T> ExpenseRepository.Callback<T> whenDone(Consumer<T> action) {
        return new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(T result) {
                action.accept(result);
            }

            @Override
            public void onError(@NonNull Exception error) {
                busy.setValue(false);
            }
        };
    }
}
