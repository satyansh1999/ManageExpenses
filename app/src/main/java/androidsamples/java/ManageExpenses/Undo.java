package androidsamples.java.ManageExpenses;

import android.content.res.Resources;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

/**
 * Tells what has been deleted and offers to take it back:
 * <pre>
 * Undo undo = Undo.of(this); // before the call: the screen may be gone when the result arrives
 * repository.deleteExpenses(ids, undo::offer);
 * </pre>
 * Belongs to the activity, so the message also comes when the deletion closes the screen, and is
 * still there after a rotation.
 */
public class Undo extends ViewModel {
    /** Long enough to read the message, notice the mistake and reach the button. */
    static final int MILLIS = 8_000;

    private static final class Offer {
        final UndoToken token;
        @Nullable final String groupName;
        final long until = SystemClock.elapsedRealtime() + MILLIS;

        Offer(UndoToken token, @Nullable String groupName) {
            this.token = token;
            this.groupName = groupName;
        }
    }

    /** Null once undone, or once the message has gone. */
    private final MutableLiveData<Offer> mOffer = new MutableLiveData<>();
    /** True for a moment if an undo could not bring back everything. */
    private final MutableLiveData<Boolean> mIncomplete = new MutableLiveData<>(false);

    @NonNull
    static Undo of(@NonNull Fragment screen) {
        return new ViewModelProvider(screen.requireActivity()).get(Undo.class);
    }

    /** Shows how much has been deleted, with the button Undo. Does nothing if it was nothing. */
    void offer(@NonNull UndoToken token) {
        if (!token.isEmpty()) mOffer.setValue(new Offer(token, null));
    }

    /** The same for a single group, by name. */
    void offer(@NonNull UndoToken token, @NonNull String groupName) {
        if (!token.isEmpty()) mOffer.setValue(new Offer(token, groupName));
    }

    /** Called once by the activity. */
    static void observe(@NonNull FragmentActivity activity) {
        Undo undo = new ViewModelProvider(activity).get(Undo.class);
        undo.mOffer.observe(activity, offer -> {
            long left = offer == null ? 0 : offer.until - SystemClock.elapsedRealtime();
            if (left <= 0) return; // a rotation long after the message had gone
            Ui.showMessage(activity, describe(activity.getResources(), offer), (int) left,
                R.string.undo, () -> undo.undo(offer), () -> {
                    if (undo.mOffer.getValue() == offer) undo.mOffer.setValue(null);
                });
        });
        undo.mIncomplete.observe(activity, incomplete -> {
            if (!incomplete) return;
            undo.mIncomplete.setValue(false);
            Ui.showMessage(activity, activity.getString(R.string.undo_incomplete));
        });
    }

    private void undo(Offer offer) {
        if (mOffer.getValue() != offer) return; // double tap
        mOffer.setValue(null);
        ExpenseRepository.getInstance().undo(
            offer.token, complete -> mIncomplete.setValue(!complete));
    }

    private static String describe(Resources resources, Offer offer) {
        if (offer.groupName != null) return resources.getString(R.string.group_deleted, offer.groupName);
        int groups = offer.token.groupCount();
        int count = groups > 0 ? groups : offer.token.expenseCount();
        String deleted = count == 0 ? "" : resources.getQuantityString(
            groups > 0 ? R.plurals.groups_deleted : R.plurals.expenses_deleted, count, count);
        int paused = offer.token.pausedRuleCount();
        if (paused == 0) return deleted;
        String text = resources.getQuantityString(R.plurals.rules_paused, paused, paused);
        return deleted.isEmpty() ? text : deleted + ". " + text;
    }
}
