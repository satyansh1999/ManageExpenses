package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.datepicker.MaterialDatePicker;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;

import androidsamples.java.ManageExpenses.databinding.FragmentExpenseEditorBinding;

/** Adds or edits an expense, in a sheet over the list. */
public class ExpenseEditorFragment extends EditorSheet {
    private static final String DATE_PICKER = "date_picker";
    private static final String CONFIRM_DELETE = "delete_expense";
    private static final int MAX_TITLE_LENGTH = 200;

    private ExpenseEditorViewModel mViewModel;
    private FragmentExpenseEditorBinding mBinding;
    /** Set when the sheet starts to close, after which a second tap must not do anything. */
    private boolean mClosing;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(ExpenseEditorViewModel.class);
    }

    @Override
    boolean opensKeyboard() {
        return mViewModel.isNew();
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
        boolean isNew = mViewModel.isNew();
        mBinding.heading.setText(isNew ? R.string.new_expense : R.string.edit_expense);
        mBinding.delete.setVisibility(isNew ? View.GONE : View.VISIBLE);
        if (isNew && savedInstanceState == null) mBinding.title.requestFocus();
        prepareForErrors(mBinding.titleLayout);
        prepareForErrors(mBinding.amountLayout);
        showReady();

        mViewModel.getLoaded().observe(getViewLifecycleOwner(), expense -> {
            if (expense == null) {
                dismiss();
            } else if (!mViewModel.isReady()) {
                mBinding.title.setText(expense.title);
                mBinding.amount.setText(Money.format(expense.amountMinor));
                mViewModel.onFieldsFilled(expense);
                showReady();
            }
        });

        mBinding.date.setOnClickListener(v -> pickDate());
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.buttons.save.setOnClickListener(v -> save());
        mBinding.delete.setOnClickListener(v -> confirmDelete());
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, () -> {
            mClosing = true;
            mViewModel.delete();
            dismiss();
        });

        // The picker itself survives a rotation, but it forgets its listener.
        MaterialDatePicker<Long> picker = findDatePicker();
        if (picker != null) listenTo(picker);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    /** An existing expense can be changed only once it is loaded. */
    private void showReady() {
        boolean ready = mViewModel.isReady();
        mBinding.title.setEnabled(ready);
        mBinding.amount.setEnabled(ready);
        mBinding.date.setEnabled(ready);
        mBinding.buttons.save.setEnabled(ready);
        mBinding.delete.setEnabled(ready);
        showDate();
    }

    private void showDate() {
        LocalDateTime date = mViewModel.getDateTime();
        if (date == null) return;
        String text = Ui.formatDate(requireContext(), date);
        mBinding.date.setText(text);
        mBinding.date.setContentDescription(getString(R.string.expense_date, text));
    }

    private void pickDate() {
        LocalDateTime date = mViewModel.getDateTime();
        if (date == null || findDatePicker() != null) return; // the latter on a double tap
        // The picker counts in UTC, whatever the time zone of the phone.
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
            .setSelection(date.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            .build();
        listenTo(picker);
        picker.showNow(getChildFragmentManager(), DATE_PICKER);
    }

    @Nullable
    @SuppressWarnings("unchecked") // only pickDate uses this tag
    private MaterialDatePicker<Long> findDatePicker() {
        return (MaterialDatePicker<Long>)
            getChildFragmentManager().findFragmentByTag(DATE_PICKER);
    }

    private void listenTo(MaterialDatePicker<Long> picker) {
        picker.addOnPositiveButtonClickListener(millis -> {
            mViewModel.setDate(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate());
            showDate();
        });
    }

    private void save() {
        if (mClosing || !mViewModel.isReady()) return;
        String title = Objects.requireNonNull(mBinding.title.getText()).toString().trim();
        String amountText = Objects.requireNonNull(mBinding.amount.getText()).toString().trim();
        Long amount = Money.parse(amountText);

        String titleError = null;
        if (title.isEmpty()) {
            titleError = getString(R.string.title_missing);
        } else if (title.length() > MAX_TITLE_LENGTH) {
            titleError = getResources().getQuantityString(
                R.plurals.title_too_long, MAX_TITLE_LENGTH, MAX_TITLE_LENGTH);
        }
        String amountError = null;
        if (amountText.isEmpty()) {
            amountError = getString(R.string.amount_missing);
        } else if (amount == null) {
            amountError = getString(R.string.amount_unreadable, 
                Ui.formatAmount(requireContext(), Money.MAX_MINOR));
        } else if (amount <= 0) {
            amountError = getString(R.string.amount_not_positive);
        }
        // The title comes last, so that it gets the focus if both are wrong.
        if (amountError != null) showError(mBinding.amountLayout, amountError);
        if (titleError != null) showError(mBinding.titleLayout, titleError);
        if (amountError != null || titleError != null) return;

        mClosing = true;
        mViewModel.save(title, amount);
        dismiss();
    }

    private void confirmDelete() {
        String title = mViewModel.getStoredTitle();
        if (mClosing || title == null) return;
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE, getString(R.string.delete_expense_title),
            getString(R.string.delete_expense_message,
                ExpenseAdapter.titleOf(requireContext(), title)),
            getString(R.string.delete));
    }
}
