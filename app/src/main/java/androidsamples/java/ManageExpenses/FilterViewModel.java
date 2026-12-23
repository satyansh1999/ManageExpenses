package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** The filter as the user changes it in {@link FilterSheet}, before it is used. */
public class FilterViewModel extends ViewModel {
    private final SavedStateHandle mState;

    final LiveData<List<ExpenseGroup>> groups;
    final LiveData<List<Category>> categories;
    final LiveData<List<SpendType>> types;

    /** @param state also holds the argument of the sheet, which has the same name */
    public FilterViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        ExpenseRepository repository = ExpenseRepository.getInstance();
        groups = repository.getGroups();
        categories = repository.getCategories();
        types = repository.getTypes();
    }

    /** The amounts in it are those from the start; the text fields have the current ones. */
    @NonNull
    SearchFilter get() {
        return Objects.requireNonNull(mState.get(FilterSheet.FILTER));
    }

    void set(@NonNull SearchFilter filter) {
        mState.set(FilterSheet.FILTER, filter);
    }

    void toggle(@NonNull Set<UUID> chosen, @NonNull UUID id, boolean add,
                @NonNull Function<Set<UUID>, SearchFilter> with) {
        Set<UUID> changed = new HashSet<>(chosen);
        if (add) changed.add(id);
        else changed.remove(id);
        set(with.apply(changed));
    }
}
