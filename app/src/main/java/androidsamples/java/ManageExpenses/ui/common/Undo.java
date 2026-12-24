package androidsamples.java.ManageExpenses.ui.common;

import android.content.res.Resources;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.function.Function;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RowsRequest;
import androidsamples.java.ManageExpenses.data.repository.RowsResult;
import androidsamples.java.ManageExpenses.data.repository.RowsUndo;
import androidsamples.java.ManageExpenses.data.repository.TagsChanged;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.ui.editor.PartsSheet;

/**
 * Tells what has been deleted, or added by {@link ExpenseRepository#saveRows}, or changed by {@link
 * ExpenseRepository#changeTags}, and offers to take it back:
 * <pre>
 * Undo undo = Undo.of(this); // before the call: the screen may be gone when the result arrives
 * repository.deleteExpenses(ids, undo::offer);
 * </pre>
 * Belongs to the activity, so the message also comes when the change closes the screen, and is
 * still there after a rotation. If a sheet is still open after the change, as {@link PartsSheet} is
 * when one of the parts was deleted, the message comes in that sheet, and moves on when it closes.
 */
public class Undo extends ViewModel {
    /** Long enough to read the message, notice the mistake and reach the button. */
    public static final int MILLIS = 8_000;

    private static final class Offer {
        /** What has been done. */
        final Function<Resources, String> text;
        final Runnable undo;
        final long until = SystemClock.elapsedRealtime() + MILLIS;
        /**
         * Whether a sheet stayed open after the change; null until the message has come. Sheets that
         * the user opens later do not count: there the message would be in the way.
         */
        @Nullable Boolean inSheet;
        /** Not null if it is about single expenses in the trash. */
        @Nullable UndoToken expenses;

        Offer(Function<Resources, String> text, Runnable undo) {
            this.text = text;
            this.undo = undo;
        }
    }

    /** Null once undone, or once the message has gone. */
    private final MutableLiveData<Offer> mOffer = new MutableLiveData<>();
    /** For a moment what there is to say about an undo, else null. */
    private final MutableLiveData<Function<Resources, String>> mAnswer = new MutableLiveData<>();
    /** Whether the last undo was in a sheet, where its answer belongs too. */
    private boolean mAnswerInSheet;

    @NonNull
    public static Undo of(@NonNull Fragment screen) {
        return new ViewModelProvider(screen.requireActivity()).get(Undo.class);
    }

    /**
     * Shows how much has been deleted, with the button Undo. Does nothing if it was nothing. While
     * the message about other expenses is still there, the new one is about them all: swiping away
     * several rows must not leave only the last of them with a way back.
     */
    public void offer(@NonNull UndoToken token) {
        Offer before = mOffer.getValue();
        boolean addsUp = token.hasOnlyExpenses() && before != null && before.expenses != null
            && before.until > SystemClock.elapsedRealtime();
        UndoToken all = addsUp ? before.expenses.and(token) : token;
        offer(all, resources -> describe(resources, all));
        if (all.hasOnlyExpenses()) mOffer.getValue().expenses = all;
    }

    /** The same for a single group, by name. */
    public void offer(@NonNull UndoToken token, @NonNull String groupName) {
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
    public void offer(@NonNull RowsUndo undo, boolean isSplit) {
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

    /**
     * Shows for how many expenses the tags have changed, with the button Undo, and how many are as
     * before because they would have too many. If none has changed, there is no button.
     */
    public void offer(@NonNull TagsChanged changed) {
        if (changed.count() == 0) {
            mAnswerInSheet = false;
            mAnswer.setValue(resources -> describe(resources, changed));
            return;
        }
        mOffer.setValue(new Offer(resources -> describe(resources, changed),
            // Expenses that are gone by then need no tags, so there is nothing to say about them.
            () -> ExpenseRepository.getInstance().undoTags(changed, complete -> {})));
    }

    private static String describe(Resources resources, TagsChanged changed) {
        int count = changed.count();
        String text = count == 0 ? resources.getString(R.string.tags_nothing_changed)
            : resources.getQuantityString(R.plurals.tags_changed, count, count);
        return changed.full == 0 ? text : text + " " + resources.getQuantityString(
            R.plurals.tags_left_full, changed.full, changed.full, TagNames.MAX_PER_EXPENSE);
    }

    /** Called once by the activity. */
    public static void observe(@NonNull FragmentActivity activity) {
        Undo undo = new ViewModelProvider(activity).get(Undo.class);
        undo.mOffer.observe(activity, offer -> undo.show(activity, offer));
        undo.mAnswer.observe(activity, answer -> {
            if (answer == null) return;
            undo.mAnswer.setValue(null);
            Ui.showMessage(activity, answer.apply(activity.getResources()),
                () -> undo.mAnswerInSheet ? EditorSheet.staysInFront(activity) : null);
        });
    }

    private void show(FragmentActivity activity, @Nullable Offer offer) {
        long left = offer == null ? 0 : offer.until - SystemClock.elapsedRealtime();
        if (left <= 0) return; // a rotation long after the message had gone
        Ui.showMessage(activity, offer.text.apply(activity.getResources()), (int) left,
            R.string.undo, () -> undo(offer), () -> {
                if (mOffer.getValue() == offer) mOffer.setValue(null);
            }, () -> {
                BottomSheetDialogFragment sheet = EditorSheet.staysInFront(activity);
                if (offer.inSheet == null) offer.inSheet = sheet != null;
                return offer.inSheet ? sheet : null;
            }, () -> {
                // For the rest of the time in what is below, unless it is over, undone or replaced.
                if (mOffer.getValue() == offer) show(activity, offer);
            });
    }

    private void undo(Offer offer) {
        if (mOffer.getValue() != offer) return; // double tap
        mOffer.setValue(null);
        mAnswerInSheet = Boolean.TRUE.equals(offer.inSheet);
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
