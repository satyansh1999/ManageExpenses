package androidsamples.java.ManageExpenses.ui.search;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.databinding.ViewSavedSearchBinding;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;

/** A {@link SavedSearch} with what its rows say about it. */
final class SavedSearchText {
    @NonNull final SavedSearch search;
    /** What it finds. */
    @NonNull private final String mFinds;
    /** Whether something that it looks for was deleted. */
    private final boolean mIsIncomplete;

    private SavedSearchText(SavedSearch search, FilterTexts texts) {
        this.search = search;
        SearchContent content = SearchContent.read(search.content);
        mFinds = texts.describe(content);
        mIsIncomplete = texts.isIncomplete(content);
    }

    @NonNull
    static List<SavedSearchText> of(@NonNull List<SavedSearch> searches, @NonNull FilterTexts texts) {
        List<SavedSearchText> all = new ArrayList<>(searches.size());
        for (SavedSearch search : searches) all.add(new SavedSearchText(search, texts));
        return all;
    }

    void show(@NonNull ViewSavedSearchBinding view) {
        view.name.setText(search.name);
        view.finds.setText(mFinds);
        view.warning.setVisibility(mIsIncomplete ? View.VISIBLE : View.GONE);
    }

    /** What it finds, for a screen reader, which does not see the sign for a warning. */
    @NonNull
    String spoken(@NonNull Context context) {
        return mIsIncomplete
            ? context.getString(R.string.saved_search_incomplete) + " " + mFinds : mFinds;
    }

    /** Whether a row with this looks the same. */
    boolean looksLike(@NonNull SavedSearchText other) {
        return search.name.equals(other.search.name) && mFinds.equals(other.mFinds)
            && mIsIncomplete == other.mIsIncomplete;
    }
}
