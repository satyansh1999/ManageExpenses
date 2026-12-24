package androidsamples.java.ManageExpenses.ui.editor;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;

import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.data.model.TitleSuggestion;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

/** Finds earlier titles while one is typed. Belongs to a view model; {@link ExpenseFields} shows them. */
public final class TitleSuggestions {
    private static final int MAX = 5;
    /** The title that has been answered with suggestions, or needs none. */
    private static final String ANSWERED_TITLE = "answered_title";

    private final SavedStateHandle mState;
    private final MutableLiveData<List<TitleSuggestion>> mFound =
        new MutableLiveData<>(Collections.emptyList());

    public TitleSuggestions(@NonNull SavedStateHandle state) {
        mState = state;
    }

    /** Earlier titles that match what is typed. */
    @NonNull
    LiveData<List<TitleSuggestion>> found() {
        return mFound;
    }

    /** Also called when a rotation restores the field, which must not bring back old suggestions. */
    void onTitleChanged(@NonNull String title) {
        if (title.equals(mState.get(ANSWERED_TITLE))) return;
        mState.set(ANSWERED_TITLE, title);
        ExpenseRepository.getInstance().suggestTitles(title, MAX, found -> {
            if (title.equals(mState.get(ANSWERED_TITLE))) mFound.setValue(found);
        });
    }

    /** Call this before putting a title in the field that needs no suggestions. */
    void expectTitle(@NonNull String title) {
        mState.set(ANSWERED_TITLE, title);
        mFound.setValue(Collections.emptyList());
    }
}
