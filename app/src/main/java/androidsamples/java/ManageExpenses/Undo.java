package androidsamples.java.ManageExpenses;

import android.content.res.Resources;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.util.function.Function;

/**
 * Tells what has been deleted, or added by {@link ExpenseRepository#saveRows}, and offers to take it
 * back:
 * <pre>
 * Undo undo = Undo.of(this); // before the call: the screen may be gone when the result arrives
 * repository.deleteExpenses(ids, undo::offer);
 * </pre>
 * Belongs to the activity, so the message also comes when the change closes the screen, and is
 * still there after a rotation.
 */
public class Undo extends ViewModel {
    /** Long enough to read the message, notice the mistake and reach the button. */
    static final int MILLIS = 8_000;

    private static final class Offer {
        /** What has been done. */
        final Function<Resources, String> text;
        final Runnable undo;
        final long until = SystemClock.elapsedRealtime() + MILLIS;

        Offer(Function<Resources, String> text, Runnable undo) {
            this.text = text;
            this.undo = undo;
        }
    }

    /** Null once undone, or once the message has gone. */
    private final MutableLiveData<Offer> mOffer = new MutableLiveData<>();
    /** For a moment what there is to say about an undo, else null. */
    private final MutableLiveData<Function<Resources, String>> mAnswer = new MutableLiveData<>();

    @NonNull
    static Undo of(@NonNull Fragment screen) {
        return new ViewModelProvider(screen.requireActivity()).get(Undo.class);
    }

    /** Shows how much has been deleted, with the button Undo. Does nothing if it was nothing. */
    void offer(@NonNull UndoToken token) {
        offer(token, resources -> describe(resources, token));
    }

    /** The same for a single group, by name. */
    void offer(@NonNull UndoToken token, @NonNull String groupName) {
        offer(token, resources -> resources.getString(R.string.group_deleted, groupName));
    }

    private void offer(UndoToken token, Function<Resources, String> text) {
        if (token.isEmpty()) return;
        mOffer.setValue(new Offer(text, () -> ExpenseRepository.getInstance().undo(token, complete -> {
            if (!complete) mAnswer.setValue(resources -> resources.getString(R.string.undo_incomplete));
        })));
    }

    /**
     * Shows how many expenses have been added, or into how many parts one was split, with the button
     * Undo. Says afterwards what the undo has done.
     *
     * @param undo from {@link RowsResult#undo}
     * @param isSplit as in the {@link RowsRequest}
     */
    void offer(@NonNull RowsUndo undo, boolean isSplit) {
        int added = undo.addedIds.size();
        boolean hadOriginal = undo.before != null;
        int count = hadOriginal ? added + 1 : added;
        mOffer.setValue(new Offer(
            // A new expense that was not divided after all is an ordinary one.
            resources -> isSplit && count > 1 ? resources.getString(R.string.split_saved, count)
                : resources.getQuantityString(R.plurals.rule_expenses_added, count, count),
            () -> ExpenseRepository.getInstance().undoRows(undo, done -> mAnswer.setValue(
                resources -> !done ? resources.getString(R.string.split_not_undone)
                    : hadOriginal ? resources.getString(R.string.split_undone)
                    : resources.getQuantityString(R.plurals.rows_undone, added, added)))));
    }

    /** Called once by the activity. */
    static void observe(@NonNull FragmentActivity activity) {
        Undo undo = new ViewModelProvider(activity).get(Undo.class);
        undo.mOffer.observe(activity, offer -> {
            long left = offer == null ? 0 : offer.until - SystemClock.elapsedRealtime();
            if (left <= 0) return; // a rotation long after the message had gone
            Ui.showMessage(activity, offer.text.apply(activity.getResources()), (int) left,
                R.string.undo, () -> undo.undo(offer), () -> {
                    if (undo.mOffer.getValue() == offer) undo.mOffer.setValue(null);
                });
        });
        undo.mAnswer.observe(activity, answer -> {
            if (answer == null) return;
            undo.mAnswer.setValue(null);
            Ui.showMessage(activity, answer.apply(activity.getResources()));
        });
    }

    private void undo(Offer offer) {
        if (mOffer.getValue() != offer) return; // double tap
        mOffer.setValue(null);
        offer.undo.run();
    }

    private static String describe(Resources resources, UndoToken token) {
        int groups = token.groupCount();
        int count = groups > 0 ? groups : token.expenseCount();
        String deleted = count == 0 ? "" : resources.getQuantityString(
            groups > 0 ? R.plurals.groups_deleted : R.plurals.expenses_deleted, count, count);
        int paused = token.pausedRuleCount();
        if (paused == 0) return deleted;
        String text = resources.getQuantityString(R.plurals.rules_paused, paused, paused);
        return deleted.isEmpty() ? text : deleted + ". " + text;
    }
}
