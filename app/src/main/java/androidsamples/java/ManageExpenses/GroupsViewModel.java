package androidsamples.java.ManageExpenses;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

/** Holds a running export or import, so that its result is not lost when the phone is rotated. */
public class GroupsViewModel extends ViewModel {
    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();

    final LiveData<List<ExpenseGroup>> groups = mRepository.getGroups();
    /** True while an export or import runs. */
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    /** The screen sets these back to null once it has shown the result. */
    final MutableLiveData<ExpenseRepository.TransferResult> exported = new MutableLiveData<>();
    final MutableLiveData<ExpenseRepository.TransferResult> imported = new MutableLiveData<>();

    void exportCsv(@NonNull Uri file) {
        busy.setValue(true);
        mRepository.exportCsv(file, result -> {
            busy.setValue(false);
            exported.setValue(result);
        });
    }

    void importCsv(@NonNull Uri file) {
        busy.setValue(true);
        mRepository.importCsv(file, result -> {
            busy.setValue(false);
            imported.setValue(result);
        });
    }

    void deleteAll() {
        mRepository.deleteAll(undo -> {});
    }
}
