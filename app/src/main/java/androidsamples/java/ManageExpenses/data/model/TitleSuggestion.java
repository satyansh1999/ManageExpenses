package androidsamples.java.ManageExpenses.data.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.logic.text.Texts;

/** A title that was used before, with what the most recent expense of that title had. */
public final class TitleSuggestion {
    @NonNull public final String title;
    public final long amountMinor;
    @NonNull public final String currency;
    @Nullable public final UUID categoryId;
    @Nullable public final UUID typeId;

    private TitleSuggestion(Expense expense) {
        title = expense.title;
        amountMinor = expense.amountMinor;
        currency = expense.currency;
        categoryId = expense.categoryId;
        typeId = expense.typeId;
    }

    /**
     * Finds titles that contain what was typed, ignoring case and accents, most recent first. Titles
     * that differ only in case or accents count as one.
     *
     * @param newestFirst all expenses that are not in the trash
     * @return empty if nothing has been typed
     */
    @NonNull
    public static List<TitleSuggestion> find(@NonNull List<Expense> newestFirst, @NonNull String typed,
                                             int limit) {
        List<TitleSuggestion> found = new ArrayList<>();
        String key = Texts.searchKey(typed);
        if (key.isEmpty()) return found;
        Set<String> seen = new HashSet<>();
        for (Expense expense : newestFirst) {
            if (found.size() >= limit) break;
            String titleKey = Texts.searchKey(expense.title);
            if (titleKey.contains(key) && seen.add(titleKey)) found.add(new TitleSuggestion(expense));
        }
        return found;
    }

    /** What an AutoCompleteTextView puts in its field when this is chosen. */
    @NonNull
    @Override
    public String toString() {
        return title;
    }
}
