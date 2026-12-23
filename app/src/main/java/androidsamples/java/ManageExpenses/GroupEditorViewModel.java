package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.UUID;

/** Receives the answer of the database even if the phone is rotated in the meantime. */
public class GroupEditorViewModel extends ViewModel {
    private boolean mSaving;

    /** True: saved. False: the name is taken. The editor sets it back to null once handled. */
    final MutableLiveData<Boolean> saved = new MutableLiveData<>();

    /** @param groupId the group to rename, or null to create one */
    void save(@Nullable UUID groupId, @NonNull String name) {
        if (mSaving) return; // double tap
        mSaving = true;
        ExpenseRepository repository = ExpenseRepository.getInstance();
        ExpenseRepository.Callback<GroupResult> callback = new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(GroupResult result) {
                mSaving = result.isSaved(); // the editor is closing: ignore further taps
                saved.setValue(result.isSaved());
            }

            @Override
            public void onError(@NonNull Exception error) {
                mSaving = false;
            }
        };
        if (groupId == null) {
            repository.addCustomGroup(name, null, null, callback);
        } else {
            repository.changeToCustomGroup(groupId, name, null, null, callback);
        }
    }
}
