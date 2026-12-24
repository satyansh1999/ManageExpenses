package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;

import java.time.LocalDateTime;

import androidsamples.java.ManageExpenses.databinding.FragmentExpenseEditorBinding;

/** Adds, edits, duplicates or deletes an expense, in a sheet over the list. */
public class ExpenseEditorFragment extends EditorSheet {
    private static final String DATE_PICKER = "date_picker";
    private static final String GROUP_PICKER = "group_picker";
    private static final String CONFIRM_DELETE = "delete_expense";

    private ExpenseEditorViewModel mViewModel;
    private FragmentExpenseEditorBinding mBinding;
    private PhotoSources mPhotoSources;
    private ExpenseFields mFields;
    private NotePhotoFields mNotePhotoFields;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(ExpenseEditorViewModel.class);
        mPhotoSources = new PhotoSources(this, mViewModel.photos());
    }

    @Override
    public void onResume() {
        super.onResume();
        mPhotoSources.onBackInFront();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        // Not when Android closes the activity only to build it again later, maybe while the camera
        // is open. That is why this is not in onCleared of the view model.
        if (isRemoving() || requireActivity().isFinishing()) mViewModel.onClosed();
    }

    @Override
    boolean opensKeyboard() {
        return mViewModel.isNew() && !mViewModel.isCopy();
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentExpenseEditorBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        keepFocusVisible(mBinding.fields);
        mFields = new ExpenseFields(this, view, mViewModel.labels(), mViewModel.currency());
        mFields.suggestTitles(mViewModel.suggestions, mViewModel::canType);
        mNotePhotoFields =
            new NotePhotoFields(this, mBinding.extras, mBinding.bottom, mViewModel, mPhotoSources,
                this::showReady);
        setUpDateAndGroup();
        if (savedInstanceState == null && opensKeyboard()) mBinding.expense.title.requestFocus();

        mBinding.bottom.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.bottom.buttons.save.setOnClickListener(v -> save());
        mBinding.duplicate.setOnClickListener(v -> {
            mViewModel.duplicate(LocalDateTime.now());
            mFields.currency.show();
            showReady();
        });
        mBinding.repeat.setOnClickListener(v -> {
            if (mViewModel.canSave()) RecurringEditorFragment.repeat(this, mViewModel.getStoredId());
        });
        mBinding.delete.setOnClickListener(v -> confirmDelete());
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, () -> mViewModel.delete(Undo.of(this)));

        mViewModel.getLoaded().observe(getViewLifecycleOwner(), expense -> {
            if (expense == null) close(ExpenseEditorViewModel.Outcome.GONE);
            else if (mViewModel.needsFilling()) fill(expense);
        });
        mViewModel.saving.observe(getViewLifecycleOwner(), saving -> showReady());
        mViewModel.outcome.observe(getViewLifecycleOwner(), this::close);
        showReady();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void fill(Expense expense) {
        String amount = Money.format(expense.amountMinor);
        mViewModel.suggestions.expectTitle(expense.title);
        mBinding.expense.title.setText(expense.title);
        mBinding.expense.amount.setText(amount);
        mBinding.extras.note.setText(expense.note);
        mViewModel.onFieldsFilled(expense, amount);
        mFields.labels.show();
        mFields.currency.show();
        showReady();
    }

    private void close(ExpenseEditorViewModel.Outcome outcome) {
        if (outcome == ExpenseEditorViewModel.Outcome.GONE) {
            Ui.showMessage(requireActivity(), getString(R.string.expense_gone));
        }
        dismiss();
    }

    /** Shows what kind of editor this is, and what can be used by now. */
    private void showReady() {
        boolean isNew = mViewModel.isNew();
        mBinding.heading.setText(mViewModel.isCopy() ? R.string.duplicate_expense
            : isNew ? R.string.new_expense : R.string.edit_expense);
        boolean isPlain = isNew && !mViewModel.isCopy();
        mBinding.headingRow.setVisibility(isPlain ? View.GONE : View.VISIBLE);
        ViewCompat.setAccessibilityPaneTitle(mBinding.getRoot(), mBinding.heading.getText());
        mBinding.copyHint.setVisibility(mViewModel.isCopy() ? View.VISIBLE : View.GONE);
        if (mViewModel.photos().originalHasPhotos()) {
            String hint = getString(R.string.copy_hint) + " " + getString(R.string.copy_without_photos);
            // Once, or TalkBack would say it again and again.
            if (!hint.contentEquals(mBinding.copyHint.getText())) mBinding.copyHint.setText(hint);
        }
        mBinding.duplicate.setVisibility(isNew ? View.GONE : View.VISIBLE);
        mBinding.repeat.setVisibility(isNew ? View.GONE : View.VISIBLE);
        mBinding.delete.setVisibility(isNew ? View.GONE : View.VISIBLE);

        boolean canType = mViewModel.canType();
        mFields.setEnabled(canType);
        mBinding.chips.group.setEnabled(canType);
        mBinding.chips.date.setEnabled(canType);
        mNotePhotoFields.show();
        boolean canSave = mViewModel.canSave();
        mBinding.bottom.buttons.save.setEnabled(canSave);
        mBinding.duplicate.setEnabled(canSave);
        mBinding.repeat.setEnabled(canSave);
        mBinding.delete.setEnabled(canSave);
        showDate();
    }

    // Date and group

    private void setUpDateAndGroup() {
        DatePicker datePicker = new DatePicker(this, DATE_PICKER, date -> {
            mViewModel.setDate(date);
            showDate();
        });
        mBinding.chips.date.setOnClickListener(v -> {
            LocalDateTime date = mViewModel.getDateTime();
            if (date != null) datePicker.show(date.toLocalDate());
        });
        PickerSheet.onPicked(this, GROUP_PICKER, picked -> {
            if (picked.id() != null) mViewModel.setGroup(picked.id());
        });
        mBinding.chips.group.setOnClickListener(v -> PickerSheet.groups(GROUP_PICKER)
            .selected(mViewModel.getGroupId()).show(this));
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            if (group == null) {
                close(ExpenseEditorViewModel.Outcome.GONE);
                return;
            }
            ExpenseFields.showGroup(mBinding.chips.group, group.name);
            mViewModel.onGroupLoaded(group, LocalDateTime.now());
            showReady();
        });
    }

    private void showDate() {
        LocalDateTime date = mViewModel.getDateTime();
        if (date != null) ExpenseFields.showDate(mBinding.chips.date, date);
    }

    // Save and delete

    private void save() {
        if (!mViewModel.canSave()) return;
        // Old versions of the app allowed any title. It can stay when something else is changed.
        Long amount = mFields.check(mViewModel.getFilledTitle(),
            mViewModel.getUnchangedAmount(mFields.amount()));
        if (amount == null) return;
        mViewModel.save(mFields.title(), amount, mBinding.extras.note.getText().toString());
    }

    private void confirmDelete() {
        String title = mViewModel.getFilledTitle();
        if (!mViewModel.canSave() || title == null) return;
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE, getString(R.string.delete_expense_title),
            getString(R.string.delete_expense_message,
                ExpenseAdapter.titleOf(requireContext(), title)),
            getString(R.string.delete));
    }
}
