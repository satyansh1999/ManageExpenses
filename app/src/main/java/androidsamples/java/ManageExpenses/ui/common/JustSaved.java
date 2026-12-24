package androidsamples.java.ManageExpenses.ui.common;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;

/**
 * Which new expenses an editor has just saved, for the screen below it, which shows where they went.
 * Belongs to the activity, and forgets them as soon as a screen has shown them.
 */
public class JustSaved extends ViewModel {
    private final MutableLiveData<Set<UUID>> mIds = new MutableLiveData<>(Collections.emptySet());

    @NonNull
    public static JustSaved of(@NonNull Fragment screen) {
        return new ViewModelProvider(screen.requireActivity()).get(JustSaved.class);
    }

    /** Called once they are in the database, not for a change of an expense that was there before. */
    public void tell(@NonNull Set<UUID> expenses) {
        mIds.setValue(Set.copyOf(expenses));
    }

    /** Empty if there is nothing to show. */
    @NonNull
    public LiveData<Set<UUID>> ids() {
        return mIds;
    }

    /** They have been shown. */
    public void forget() {
        if (!mIds.getValue().isEmpty()) mIds.setValue(Collections.emptySet());
    }
}
