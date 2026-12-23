package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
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
    private ExpenseFields mFields;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(ExpenseEditorViewModel.class);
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
        mFields = new ExpenseFields(this, view, mViewModel.labels());
        mFields.suggestTitles(mViewModel.suggestions, mViewModel::canType);
        setUpDateAndGroup();
        if (savedInstanceState == null && opensKeyboard()) mBinding.title.requestFocus();

        mBinding.bottom.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.bottom.buttons.save.setOnClickListener(v -> save());
        mBinding.duplicate.setOnClickListener(v -> {
            mViewModel.duplicate(LocalDateTime.now());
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
        mBinding.title.setText(expense.title);
        mBinding.amount.setText(amount);
        mViewModel.onFieldsFilled(expense, amount);
        mFields.labels.show();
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
        mBinding.copyHint.setVisibility(mViewModel.isCopy() ? View.VISIBLE : View.GONE);
        mBinding.duplicate.setVisibility(isNew ? View.GONE : View.VISIBLE);
        mBinding.repeat.setVisibility(isNew ? View.GONE : View.VISIBLE);
        mBinding.delete.setVisibility(isNew ? View.GONE : View.VISIBLE);

        boolean canType = mViewModel.canType();
        mFields.setEnabled(canType);
        mBinding.group.setEnabled(canType);
        mBinding.date.setEnabled(canType);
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
        mBinding.date.setOnClickListener(v -> {
            LocalDateTime date = mViewModel.getDateTime();
            if (date != null) datePicker.show(date.toLocalDate());
        });
        PickerSheet.onPicked(this, GROUP_PICKER, picked -> {
            if (picked.id() != null) mViewModel.setGroup(picked.id());
        });
        mBinding.group.setOnClickListener(v -> PickerSheet.groups(GROUP_PICKER)
            .selected(mViewModel.getGroupId()).show(this));
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            if (group == null) {
                close(ExpenseEditorViewModel.Outcome.GONE);
                return;
            }
            mBinding.group.setText(getString(R.string.group_field, group.name));
            mViewModel.onGroupLoaded(group, LocalDateTime.now());
            showReady();
        });
    }

    private void showDate() {
        LocalDateTime date = mViewModel.getDateTime();
        if (date == null) return;
        String text = Ui.formatDate(requireContext(), date);
        mBinding.date.setText(text);
        mBinding.date.setContentDescription(getString(R.string.expense_date, text));
    }

    // Save and delete

    private void save() {
        if (!mViewModel.canSave()) return;
        // Old versions of the app allowed any title. It can stay when something else is changed.
        Long amount = mFields.check(mViewModel.getFilledTitle(),
            mViewModel.getUnchangedAmount(mFields.amount()));
        if (amount != null) mViewModel.save(mFields.title(), amount);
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
