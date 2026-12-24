package androidsamples.java.ManageExpenses.ui.backup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import androidsamples.java.ManageExpenses.data.model.GroupSummary;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Money;

/**
 * The unreadable row being corrected. The text fields keep what was typed; everything else that must
 * survive rotation and process death is in the {@link SavedStateHandle}.
 */
public class ImportRowEditorViewModel extends ViewModel {
    /** How a group is marked in a file, in place of a title. */
    private static final String GROUP_MARK = "_";
    /** Date and time as ISO text; missing as long as none is chosen. */
    private static final String DATE = "date";
    private static final String READY = "ready";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final long mRowId;

    final LiveData<List<ImportRow>> rows = mRepository.getImportRows();
    /** To choose from, in the order of the groups screen. */
    final LiveData<List<GroupSummary>> groups = mRepository.getGroupSummaries();
    /** True while the expense is being added, during which the buttons must do nothing. */
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    /** False if the row was no longer on the list. */
    final MutableLiveData<Boolean> added = new MutableLiveData<>();

    public ImportRowEditorViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mRowId = ImportRowEditorFragmentArgs.fromSavedStateHandle(state).getRowId();
    }

    /** Null if it is not loaded yet or no longer on the list. */
    @Nullable
    ImportRow row() {
        if (rows.getValue() == null) return null;
        for (ImportRow row : rows.getValue()) if (row.id == mRowId) return row;
        return null;
    }

    /** False until the row has been loaded and put in the fields. */
    boolean isReady() {
        return mState.contains(READY);
    }

    /** From now on the fields belong to the user and must not be filled again. */
    void onFieldsFilled(@NonNull ImportRow row) {
        LocalDateTime date = row.readDate();
        if (date != null) mState.set(DATE, date.toString());
        mState.set(READY, true);
    }

    static boolean isGroup(@NonNull ImportRow row) {
        return GROUP_MARK.equals(row.title);
    }

    /** The title in the file. A row that stands for a group has none that an expense could have. */
    @Nullable
    static String titleOf(@NonNull ImportRow row) {
        return row.title == null || isGroup(row) ? null : row.title.trim();
    }

    /** The amount in the file if it can be read; as the import does, beyond what can be typed. */
    @Nullable
    static Long amountOf(@NonNull ImportRow row) {
        return row.amountText == null || isGroup(row) ? null
            : Money.parse(row.amountText, Money.MAX_STORED_MINOR);
    }

    /** Null as long as none is chosen. */
    @Nullable
    LocalDateTime getDateTime() {
        String text = mState.get(DATE);
        return text == null ? null : LocalDateTime.parse(text);
    }

    /** Keeps the time of the file. Without one it is midnight, as for all imported dates. */
    void setDate(@NonNull LocalDate date) {
        LocalDateTime old = getDateTime();
        mState.set(DATE,
            (old == null ? date.atStartOfDay() : date.atTime(old.toLocalTime())).toString());
    }

    boolean isBusy() {
        return Boolean.TRUE.equals(busy.getValue());
    }

    void add(@NonNull String title, long amountMinor, @NonNull String group) {
        ImportRow row = row();
        LocalDateTime date = getDateTime();
        if (isBusy() || row == null || date == null) return;
        busy.setValue(true); // and stays true, because the sheet closes
        mRepository.addImportRow(row, group, title, date, amountMinor,
            new ExpenseRepository.Callback<>() {
                @Override
                public void onResult(Boolean result) {
                    added.setValue(result);
                }

                @Override
                public void onError(@NonNull Exception error) {
                    busy.setValue(false);
                }
            });
    }
}
