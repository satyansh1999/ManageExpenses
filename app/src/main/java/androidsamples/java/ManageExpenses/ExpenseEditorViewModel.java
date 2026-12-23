package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;

/**
 * The expense being added or edited. The typed title and amount are kept by their text fields;
 * everything else that must survive rotation and process death is in the {@link SavedStateHandle}.
 */
public class ExpenseEditorViewModel extends ViewModel {
    /** Date and time as ISO text. */
    private static final String DATE = "date";
    /** Title in the database; set once the expense has been put in the fields. */
    private static final String STORED_TITLE = "stored_title";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    private final ExpenseEditorFragmentArgs mArgs;
    private final MutableLiveData<Expense> mLoaded = new MutableLiveData<>();

    public ExpenseEditorViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        mArgs = ExpenseEditorFragmentArgs.fromSavedStateHandle(state);
        if (isReady()) return; // restored after process death
        if (mArgs.getCopyOf() != null) {
            mRepository.loadDuplicate(mArgs.getCopyOf(), mLoaded::setValue);
        } else if (isNew()) {
            setDateTime(LocalDateTime.now());
        } else {
            mRepository.loadExpense(mArgs.getExpenseId(), mLoaded::setValue);
        }
    }

    boolean isNew() {
        return mArgs.getExpenseId() == null;
    }

    /** False until an existing expense has been loaded and put in the fields. */
    boolean isReady() {
        return mState.contains(DATE);
    }

    /** The expense to put in the fields, or null if it no longer exists. */
    @NonNull
    LiveData<Expense> getLoaded() {
        return mLoaded;
    }

    /** From now on the fields belong to the user and must not be filled again. */
    void onFieldsFilled(@NonNull Expense expense) {
        mState.set(STORED_TITLE, expense.title);
        setDateTime(expense.date);
    }

    @Nullable
    String getStoredTitle() {
        return mState.get(STORED_TITLE);
    }

    /** Null while {@link #isReady} is false. */
    @Nullable
    LocalDateTime getDateTime() {
        String text = mState.get(DATE);
        return text == null ? null : LocalDateTime.parse(text);
    }

    /** Changes the day and keeps the time, which decides the order within a day. */
    void setDate(@NonNull LocalDate date) {
        LocalDateTime old = getDateTime();
        if (old != null) setDateTime(date.atTime(old.toLocalTime()));
    }

    private void setDateTime(LocalDateTime date) {
        mState.set(DATE, date.toString());
    }

    void save(@NonNull String title, long amountMinor) {
        LocalDateTime date = getDateTime();
        if (date == null) return;
        if (isNew()) {
            mRepository.addExpense(new Expense(
                UUID.randomUUID(), mArgs.getGroupId(), title, date, amountMinor), saved -> {});
        } else {
            // Loaded again for its category and type, which this screen does not show.
            mRepository.loadExpense(mArgs.getExpenseId(), old -> {
                if (old == null) return;
                mRepository.updateExpense(new Expense(old.id, old.groupId, title, date, amountMinor,
                    old.categoryId, old.typeId), saved -> {});
            });
        }
    }

    void delete() {
        if (!isNew()) {
            mRepository.deleteExpenses(
                Collections.singletonList(mArgs.getExpenseId()), undo -> {});
        }
    }
}
