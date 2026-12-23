package androidsamples.java.ManageExpenses;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

/**
 * A running export or import. Belongs to the activity: the result then arrives after a rotation, and
 * also when the user has left the settings in the meantime. {@link TransferMessages} shows it.
 */
public class TransferViewModel extends ViewModel {
    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();

    /** True while an export or import runs. */
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    /** Set back to null once the result has been shown. */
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
}
