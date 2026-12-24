package androidsamples.java.ManageExpenses.ui.backup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.List;

import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

public class ImportRowsViewModel extends ViewModel {
    /** Id of the row that the open question is about. */
    private static final String TO_DISMISS = "to_dismiss";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;

    /** In the order of the file. */
    final LiveData<List<ImportRow>> rows = mRepository.getImportRows();

    public ImportRowsViewModel(@NonNull SavedStateHandle state) {
        mState = state;
    }

    void setToDismiss(@NonNull ImportRow row) {
        mState.set(TO_DISMISS, row.id);
    }

    /** Removes the row that {@link #setToDismiss} was given. */
    void dismiss() {
        Long id = mState.get(TO_DISMISS);
        if (id == null || rows.getValue() == null) return;
        for (ImportRow row : rows.getValue()) {
            if (row.id == id) mRepository.dismissImportRow(row, done -> {});
        }
    }

    void dismissAll() {
        mRepository.dismissAllImportRows(count -> {});
    }
}
