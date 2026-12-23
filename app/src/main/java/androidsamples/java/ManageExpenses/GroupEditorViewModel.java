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
        ExpenseRepository.Callback<Boolean> callback = success -> {
            mSaving = success; // once saved, the editor is closing: ignore further taps
            saved.setValue(success);
        };
        if (groupId == null) {
            repository.addGroup(name, callback);
        } else {
            repository.renameGroup(groupId, name, callback);
        }
    }
}
