package androidsamples.java.ManageExpenses.ui.expenses;

import android.app.Activity;
import android.content.res.Resources;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.TtsSpan;
import android.view.Menu;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ActionMode;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.LabelChange;
import androidsamples.java.ManageExpenses.data.repository.TagChange;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.PickerSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.common.Undo;

/**
 * Lets the user select expenses in a list and change them together: category and type, tags, move,
 * delete with Undo, and duplicate if it is only one. A long press on a row starts it, and a bar with the
 * actions covers the toolbar. Survives rotation and process death.
 *
 * <p>Any screen with an {@link ExpenseAdapter} can have it. In {@code onViewCreated}, before the
 * first {@code submitList}:
 * <pre>
 * mAdapter = new ExpenseAdapter(true, item -&gt; Ui.navigate(this,
 *     NavGraphDirections.editExpense(item.expense.groupId).setExpenseId(item.expense.id)));
 * mBinding.list.setAdapter(mAdapter);
 * mSelection = ExpenseSelection.attach(this, mAdapter);
 * mSelection.setOnModeChanged(active -&gt; mBinding.add.setVisibility(active ? GONE : VISIBLE)); // optional
 * </pre>
 *
 * <p>Only what the list shows can be selected: expenses that leave the list, for example because
 * the filter has changed, are no longer selected. So do not submit an empty list just because a new
 * one is still being loaded. While rows are selected, taps on them do not open them.
 *
 * <p>The screen must be a destination of the navigation graph. Its child fragments get tags that
 * start with "selection_".
 */
public final class ExpenseSelection implements DefaultLifecycleObserver {
    private static final String LABELS = "selection_labels";
    private static final String TAGS = "selection_tags";
    private static final String MOVE = "selection_move";
    private static final String DELETE = "selection_delete";

    private final Fragment mScreen;
    private final ExpenseAdapter mAdapter;
    private final State mState;
    private Consumer<Boolean> mOnModeChanged = active -> {};
    @Nullable private ActionMode mBar;
    /** True while the bar goes away only because the screen does. */
    private boolean mLeaving;

    /** The selection itself, which outlives the views. */
    public static final class State extends ViewModel {
        private static final String IDS = "selected";
        /** Android stops an app that saves about 1 MB. A selection this large does not survive that. */
        private static final int MAX_SAVED = 5_000;

        private final MutableLiveData<Set<UUID>> mIds = new MutableLiveData<>();
        /** A change is being saved: a second tap must not start another one. */
        private boolean mBusy;

        public State(@NonNull SavedStateHandle handle) {
            Set<UUID> ids = new HashSet<>();
            Bundle saved = handle.get(IDS);
            long[] halves = saved == null ? null : saved.getLongArray(IDS);
            for (int i = 0; halves != null && i < halves.length; i += 2) {
                ids.add(new UUID(halves[i], halves[i + 1]));
            }
            mIds.setValue(ids);
            handle.setSavedStateProvider(IDS, this::save);
        }

        private Bundle save() {
            Set<UUID> ids = ids();
            Bundle bundle = new Bundle();
            if (ids.size() > MAX_SAVED) return bundle;
            long[] halves = new long[ids.size() * 2]; // a tenth of the size of the ids as text
            int i = 0;
            for (UUID id : ids) {
                halves[i++] = id.getMostSignificantBits();
                halves[i++] = id.getLeastSignificantBits();
            }
            bundle.putLongArray(IDS, halves);
            return bundle;
        }

        @NonNull
        Set<UUID> ids() {
            Set<UUID> ids = mIds.getValue();
            return ids == null ? Collections.emptySet() : ids;
        }

        LiveData<Set<UUID>> observable() {
            return mIds;
        }

        public void set(@NonNull Set<UUID> ids) {
            if (!ids.equals(ids())) mIds.setValue(ids);
        }

        /** Ends the selection once a change is saved, and keeps it if the change failed. */
        private <T> ExpenseRepository.Callback<T> endingWith(Consumer<T> then) {
            mBusy = true;
            return new ExpenseRepository.Callback<>() {
                @Override
                public void onResult(T result) {
                    mBusy = false;
                    set(Collections.emptySet());
                    then.accept(result);
                }

                @Override
                public void onError(@NonNull Exception error) {
                    mBusy = false;
                }
            };
        }
    }

    private ExpenseSelection(Fragment screen, ExpenseAdapter adapter) {
        mScreen = screen;
        mAdapter = adapter;
        mState = new ViewModelProvider(screen).get(State.class);
    }

    /** Call from {@code onViewCreated}; see the example above. */
    @NonNull
    public static ExpenseSelection attach(@NonNull Fragment screen, @NonNull ExpenseAdapter adapter) {
        ExpenseSelection selection = new ExpenseSelection(screen, adapter);
        adapter.setSelection(selection);
        LifecycleOwner view = screen.getViewLifecycleOwner();
        view.getLifecycle().addObserver(selection);
        LabelsSheet.onChosen(screen, LABELS, selection::setLabels);
        TagsSheet.onChosen(screen, TAGS, selection::changeTags);
        PickerSheet.onPicked(screen, MOVE, selection::move);
        ConfirmDialog.onConfirmed(screen, DELETE, selection::delete);
        selection.mState.observable().observe(view, ids -> selection.show());
        return selection;
    }

    /** @param listener is called with true when the selection starts and with false when it ends */
    public void setOnModeChanged(@NonNull Consumer<Boolean> listener) {
        mOnModeChanged = listener;
    }

    /** Whether anything is selected. */
    boolean isActive() {
        return !mState.ids().isEmpty();
    }

    boolean isSelected(@NonNull UUID expenseId) {
        return mState.ids().contains(expenseId);
    }

    /** Selects exactly these expenses, for example all without a category. */
    void select(@NonNull Collection<UUID> expenseIds) {
        mState.set(new HashSet<>(expenseIds));
    }

    /** Ends the selection. */
    void clear() {
        mState.set(Collections.emptySet());
    }

    void toggle(@NonNull UUID expenseId) {
        Set<UUID> ids = new HashSet<>(mState.ids());
        if (!ids.remove(expenseId)) ids.add(expenseId);
        mState.set(ids);
    }

    void onListChanged(@NonNull List<ExpenseItem> items) {
        if (!isActive()) return;
        Set<UUID> remaining = new HashSet<>();
        for (ExpenseItem item : items) {
            if (isSelected(item.expense.id)) remaining.add(item.expense.id);
        }
        mState.set(remaining);
    }

    private List<ExpenseItem> selectedItems() {
        List<ExpenseItem> selected = new ArrayList<>();
        for (ExpenseItem item : mAdapter.getCurrentList()) {
            if (isSelected(item.expense.id)) selected.add(item);
        }
        return selected;
    }

    private void show() {
        if (isActive() && mBar == null) {
            mBar = ((AppCompatActivity) mScreen.requireActivity()).startSupportActionMode(new Bar());
            mOnModeChanged.accept(true);
        } else if (isActive()) {
            mBar.invalidate();
        } else if (mBar != null) {
            mBar.finish();
        }
        mAdapter.onSelectionChanged();
    }

    /** The bar belongs to the activity, so it has to go when the user opens another tab. */
    @Override
    public void onDestroy(@NonNull LifecycleOwner view) {
        mLeaving = true;
        if (mBar != null) mBar.finish();
    }

    private final class Bar implements ActionMode.Callback {
        @Override
        public boolean onCreateActionMode(ActionMode bar, Menu menu) {
            bar.getMenuInflater().inflate(R.menu.selection, menu);
            return true;
        }

        @Override
        public boolean onPrepareActionMode(ActionMode bar, Menu menu) {
            int count = mState.ids().size();
            // On a narrow phone there is no room for more than the number beside the buttons.
            SpannableString title = new SpannableString(NumberFormat.getInstance().format(count));
            title.setSpan(new TtsSpan.TextBuilder(plural(R.plurals.selected, count)).build(),
                0, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            bar.setTitle(title);
            menu.findItem(R.id.selection_duplicate).setVisible(count == 1);
            return true;
        }

        @Override
        public boolean onActionItemClicked(ActionMode bar, MenuItem item) {
            int action = item.getItemId();
            if (action == R.id.selection_labels) askForLabels();
            else if (action == R.id.selection_all) selectAll();
            else if (action == R.id.selection_delete) askToDelete();
            else if (action == R.id.selection_tags) TagsSheet.show(mScreen, TAGS);
            else if (action == R.id.selection_move) askWhereToMove();
            else if (action == R.id.selection_duplicate) duplicate();
            else return false;
            return true;
        }

        @Override
        public void onDestroyActionMode(ActionMode bar) {
            mBar = null;
            if (mLeaving) return;
            clear();
            mOnModeChanged.accept(false);
        }
    }

    private void selectAll() {
        List<UUID> all = new ArrayList<>();
        for (ExpenseItem item : mAdapter.getCurrentList()) all.add(item.expense.id);
        select(all);
    }

    private void askForLabels() {
        boolean typesAreSet = false;
        for (ExpenseItem item : selectedItems()) typesAreSet |= item.expense.typeId != null;
        LabelsSheet.show(mScreen, LABELS, mState.ids().size(), typesAreSet);
    }

    private void setLabels(LabelChange change) {
        if (mState.mBusy || !isActive() || change.isNone()) return;
        ExpenseRepository.getInstance().setLabels(mState.ids(), change,
            mState.endingWith(count -> tell(plural(R.plurals.expenses_changed, count))));
    }

    private void changeTags(TagChange change) {
        if (mState.mBusy || !isActive()) return;
        Undo undo = Undo.of(mScreen);
        ExpenseRepository.getInstance().changeTags(
            mState.ids(), change, mState.endingWith(undo::offer));
    }

    private void askWhereToMove() {
        Set<UUID> groups = new HashSet<>();
        for (ExpenseItem item : selectedItems()) groups.add(item.expense.groupId);
        PickerSheet.Request request = PickerSheet.groups(MOVE)
            .title(plural(R.plurals.move_to, mState.ids().size()));
        // Moving them to the group they are all in would do nothing.
        if (groups.size() == 1) request.without(groups.iterator().next());
        request.show(mScreen);
    }

    private void move(PickerSheet.Picked group) {
        UUID target = group.id();
        if (mState.mBusy || !isActive() || target == null) return;
        int count = mState.ids().size();
        ExpenseRepository.getInstance().moveExpenses(mState.ids(), target, mState.endingWith(
            moved -> tell(moved ? plural(R.plurals.expenses_moved, count, group.names.get(0))
                : string(R.string.group_gone))));
    }

    private void askToDelete() {
        Map<UUID, Integer> selectedParts = new HashMap<>();
        for (ExpenseItem item : selectedItems()) {
            if (item.isSplit) selectedParts.merge(item.expense.splitId, 1, Integer::sum);
        }
        if (selectedParts.isEmpty()) {
            askToDelete(false);
            return;
        }
        // The other parts may be in another group, or hidden by a filter.
        Set<UUID> asked = mState.ids();
        ExpenseRepository.getInstance().countParts(selectedParts.keySet(), counts -> {
            // In the meantime the user may have left, or selected something else.
            if (!mScreen.isAdded() || mScreen.isStateSaved() || !asked.equals(mState.ids())) return;
            boolean othersStay = false;
            for (Map.Entry<UUID, Integer> selected : selectedParts.entrySet()) {
                Integer all = counts.get(selected.getKey());
                othersStay |= all != null && all > selected.getValue();
            }
            askToDelete(othersStay);
        });
    }

    /** @param othersStay whether a split has parts that are not selected */
    private void askToDelete(boolean othersStay) {
        int count = mState.ids().size();
        String message = mScreen.getResources().getQuantityString(
            R.plurals.delete_expenses_message, count, TrashItem.DAYS_KEPT);
        ConfirmDialog.askToDelete(mScreen, DELETE, plural(R.plurals.delete_expenses_title, count),
            othersStay ? message + " " + string(R.string.parts_others_stay) : message,
            string(R.string.delete));
    }

    private void delete() {
        if (mState.mBusy || !isActive()) return;
        Undo undo = Undo.of(mScreen);
        ExpenseRepository.getInstance().deleteExpenses(
            mState.ids(), mState.endingWith(undo::offer));
    }

    private void duplicate() {
        List<ExpenseItem> items = selectedItems();
        if (items.size() != 1) return;
        Expense expense = items.get(0).expense;
        clear();
        Ui.navigate(mScreen,
            NavGraphDirections.editExpense(expense.groupId).setCopyOf(expense.id));
    }

    /** Empty if the screen has been left; nobody then waits for the message. */
    private String string(int text) {
        return mScreen.isAdded() ? mScreen.getString(text) : "";
    }

    private String plural(int plural, int count, Object... more) {
        if (!mScreen.isAdded()) return "";
        Resources resources = mScreen.getResources();
        Object[] all = new Object[more.length + 1];
        all[0] = count;
        System.arraycopy(more, 0, all, 1, more.length);
        return resources.getQuantityString(plural, count, all);
    }

    private void tell(String message) {
        Activity activity = mScreen.getActivity();
        if (activity != null && !message.isEmpty()) Ui.showMessage(activity, message);
    }
}
