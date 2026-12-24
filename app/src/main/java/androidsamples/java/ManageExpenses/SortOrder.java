package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** In which order a list shows its expenses, and choosing it. Saved state has the names. */
enum SortOrder {
    NEWEST_FIRST(R.string.newest_first),
    OLDEST_FIRST(R.string.oldest_first),
    /** By what they are worth in the currency of the app; the newest first of those that are equal. */
    LARGEST_FIRST(R.string.largest_first);

    private static final String KEY = "sort_order";

    @StringRes final int label;

    SortOrder(@StringRes int label) {
        this.label = label;
    }

    /** @param newestFirst as the database returns them; it stays as it is */
    @NonNull
    List<ExpenseItem> sort(@NonNull List<ExpenseItem> newestFirst) {
        if (this == NEWEST_FIRST) return newestFirst;
        List<ExpenseItem> sorted = new ArrayList<>(newestFirst);
        if (this == OLDEST_FIRST) Collections.reverse(sorted);
        else sorted.sort((a, b) -> Long.compare(b.expense.mainMinor, a.expense.mainMinor)); // stable
        return sorted;
    }

    static void ask(@NonNull Fragment screen, @NonNull SortOrder current) {
        String[] options = new String[values().length];
        for (SortOrder order : values()) options[order.ordinal()] = screen.getString(order.label);
        ChoiceDialog.ask(screen, KEY, screen.getString(R.string.sort), options, current.ordinal());
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    static void onChosen(@NonNull Fragment screen, @NonNull Consumer<SortOrder> action) {
        ChoiceDialog.onChosen(screen, KEY, index -> action.accept(values()[index]));
    }
}
