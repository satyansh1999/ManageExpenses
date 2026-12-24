package androidsamples.java.ManageExpenses.ui.labels;

import android.app.Activity;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.PluralsRes;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.model.TagUses;
import androidsamples.java.ManageExpenses.data.repository.TagResult;
import androidsamples.java.ManageExpenses.databinding.FragmentLabelEditorBinding;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/**
 * Renames or deletes a tag, in a sheet over the list. With the name of another tag it offers to make
 * one of the two.
 */
public class TagEditorFragment extends EditorSheet {
    private static final String CONFIRM_MERGE = "merge_tag";
    private static final String CONFIRM_DELETE = "delete_tag";

    private TagEditorViewModel mViewModel;
    private FragmentLabelEditorBinding mBinding;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(TagEditorViewModel.class);
    }

    /** The user may have come to delete it. */
    @Override
    protected boolean opensKeyboard() {
        return false;
    }

    @Override
    protected boolean guardsChanges() {
        return true;
    }

    @NonNull
    @Override
    protected List<String> content() {
        return Collections.singletonList(typedName().trim());
    }

    @Override
    protected boolean isSaving() {
        return mViewModel.isBusy();
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentLabelEditorBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mBinding.heading.setText(R.string.tags_edit);
        mBinding.delete.setContentDescription(getString(R.string.tags_delete));
        for (View part : new View[] {mBinding.previewIcon, mBinding.previewDot,
            mBinding.usualTypePart, mBinding.colourLabel, mBinding.colours, mBinding.iconLabel,
            mBinding.icons}) {
            part.setVisibility(View.GONE); // a tag has only a name
        }
        prepareForErrors(mBinding.nameLayout);
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.buttons.save.setOnClickListener(v -> mViewModel.save(typedName()));
        mBinding.delete.setOnClickListener(v -> mViewModel.countForDeleting());
        ConfirmDialog.onConfirmed(this, CONFIRM_MERGE, mViewModel::merge);
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, mViewModel::delete);

        mViewModel.tags.observe(getViewLifecycleOwner(), tags -> onLoaded(mViewModel.storedTag()));
        mViewModel.busy.observe(getViewLifecycleOwner(), busy -> showReady());
        once(mViewModel.saved, this::onSaved);
        once(mViewModel.mergeUses, this::confirmMerge);
        once(mViewModel.deleteUses, this::confirmDelete);
        once(mViewModel.merged, this::onMerged);
        once(mViewModel.deleted, deleted -> dismiss());
    }

    /** Reacts to each value one time, also if the screen is created again. */
    private <T> void once(MutableLiveData<T> values, Consumer<T> action) {
        values.observe(getViewLifecycleOwner(), value -> {
            if (value == null) return;
            values.setValue(null);
            action.accept(value);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private String typedName() {
        return Objects.requireNonNull(mBinding.name.getText()).toString();
    }

    /** @param stored null if it has been deleted */
    private void onLoaded(@Nullable Tag stored) {
        if (stored == null) {
            if (!mViewModel.isBusy()) dismiss(); // else this sheet has deleted or merged it
        } else if (!mViewModel.isReady()) {
            mViewModel.onFieldFilled(stored);
            mBinding.name.setText(stored.name);
            rememberContent();
            showReady();
        }
    }

    /** The tag can be changed only once it is loaded. */
    private void showReady() {
        boolean ready = mViewModel.isReady() && !mViewModel.isBusy();
        mBinding.name.setEnabled(mViewModel.isReady()); // stays enabled, or it loses the focus
        mBinding.buttons.save.setEnabled(ready);
        mBinding.delete.setEnabled(ready);
    }

    private void onSaved(TagResult result) {
        switch (result.status) {
            case NAME_MISSING:
                showError(mBinding.nameLayout, getString(R.string.name_missing));
                break;
            case NAME_TOO_LONG:
                showError(mBinding.nameLayout,
                    plural(R.plurals.title_too_long, TagNames.MAX_LENGTH));
                break;
            case NAME_NOT_ALLOWED:
                showError(mBinding.nameLayout, getString(R.string.tags_not_allowed));
                break;
            default:
                dismiss();
        }
    }

    // Merging

    private void confirmMerge(TagUses uses) {
        String from = mViewModel.getStoredName();
        String into = mViewModel.getMergeIntoName();
        int all = uses.expenses + uses.inTrash;
        List<String> parts = new ArrayList<>();
        if (all == 0) {
            parts.add(getString(R.string.tags_merge_unused, from));
        } else {
            if (uses.inTrash == 0) {
                parts.add(plural(R.plurals.tags_merge_expenses, uses.expenses, from));
            } else if (uses.expenses == 0) {
                parts.add(plural(R.plurals.tags_merge_trash, uses.inTrash, from));
            } else {
                parts.add(plural(R.plurals.tags_merge_expenses_and_trash, uses.expenses,
                    uses.inTrash, from));
            }
            parts.add(getResources().getQuantityString(
                R.plurals.tags_merge_instead, all, into, from));
        }
        parts.add(getString(R.string.labels_cannot_undo));
        ConfirmDialog.ask(this, CONFIRM_MERGE, getString(R.string.tags_merge_title, from, into),
            String.join(" ", parts), getString(R.string.tags_merge));
    }

    private void onMerged(boolean merged) {
        if (!merged) return; // the other tag has been deleted, so its name can be saved now
        Activity activity = requireActivity();
        String message = getString(R.string.tags_merged,
            mViewModel.getStoredName(), mViewModel.getMergeIntoName());
        dismiss();
        Ui.showMessage(activity, message);
    }

    // Deleting

    private void confirmDelete(TagUses uses) {
        List<String> parts = new ArrayList<>();
        boolean isUnused = uses.expenses + uses.inTrash == 0;
        if (isUnused) {
            parts.add(getString(R.string.tags_delete_unused));
        } else if (uses.inTrash == 0) {
            parts.add(plural(R.plurals.tags_delete_expenses, uses.expenses));
        } else if (uses.expenses == 0) {
            parts.add(plural(R.plurals.tags_delete_trash, uses.inTrash));
        } else {
            parts.add(plural(R.plurals.tags_delete_expenses_and_trash, uses.expenses, uses.inTrash));
        }
        if (uses.recurring > 0) parts.add(plural(R.plurals.tags_delete_recurring, uses.recurring));
        if (uses.searches > 0) parts.add(plural(R.plurals.tags_delete_searches, uses.searches));
        if (!isUnused) parts.add(getString(R.string.tags_delete_keeps_expenses));
        parts.add(getString(R.string.labels_cannot_undo));
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE,
            getString(R.string.labels_delete_title, mViewModel.getStoredName()),
            String.join(" ", parts), getString(R.string.delete));
    }

    /** @param others what follows the count in the text */
    private String plural(@PluralsRes int text, int count, Object... others) {
        Object[] arguments = new Object[others.length + 1];
        arguments[0] = count;
        System.arraycopy(others, 0, arguments, 1, others.length);
        return getResources().getQuantityString(text, count, arguments);
    }
}
