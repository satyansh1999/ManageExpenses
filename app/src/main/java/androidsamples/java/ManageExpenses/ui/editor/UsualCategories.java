package androidsamples.java.ManageExpenses.ui.editor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

/**
 * The categories that an editor offers without opening a list. Belongs to the sheet and looks them up
 * only once, so that they keep their places as long as it is open, also over a rotation.
 */
public class UsualCategories extends ViewModel {
    /** About as many as can be found at a glance. */
    static final int MAX = 6;

    private final MutableLiveData<Boolean> mLoaded = new MutableLiveData<>(false);
    /** Empty until they are known, and if no expense has a category yet. */
    private final List<UUID> mIds = new ArrayList<>();

    public UsualCategories() {
        ExpenseRepository.getInstance().loadUsualCategories(MAX, ids -> {
            mIds.addAll(ids);
            mLoaded.setValue(true);
        });
    }

    @NonNull
    LiveData<Boolean> loaded() {
        return mLoaded;
    }

    /**
     * All that have to be there, in their order. One that is chosen without being among them comes to
     * the front, and stays when something else is chosen.
     *
     * @param chosen null if there is none
     */
    @NonNull
    List<UUID> with(@Nullable UUID chosen) {
        if (chosen != null && !mIds.isEmpty() && !mIds.contains(chosen)) mIds.add(0, chosen);
        return Collections.unmodifiableList(mIds);
    }
}
