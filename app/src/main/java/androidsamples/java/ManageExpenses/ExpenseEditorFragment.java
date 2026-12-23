package androidsamples.java.ManageExpenses;

import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.databinding.FragmentExpenseEditorBinding;
import androidsamples.java.ManageExpenses.databinding.ItemSuggestionBinding;

/** Adds, edits, duplicates or deletes an expense, in a sheet over the list. */
public class ExpenseEditorFragment extends EditorSheet {
    private static final String DATE_PICKER = "date_picker";
    private static final String GROUP_PICKER = "group_picker";
    private static final String CONFIRM_DELETE = "delete_expense";
    private static final int MAX_TITLE_LENGTH = 200;
    private static final String OPERATORS = "+-*/\u00D7\u00F7\u2212";

    private ExpenseEditorViewModel mViewModel;
    private FragmentExpenseEditorBinding mBinding;
    private LabelFields mLabelFields;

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
        prepareForErrors(mBinding.titleLayout);
        prepareForErrors(mBinding.amountLayout);
        mLabelFields = new LabelFields(this, mBinding.labels, mViewModel.labels(), () -> {});
        setUpAmount();
        setUpSuggestions();
        setUpDateAndGroup();
        if (savedInstanceState == null && opensKeyboard()) mBinding.title.requestFocus();

        mBinding.bottom.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.bottom.buttons.save.setOnClickListener(v -> save());
        mBinding.duplicate.setOnClickListener(v -> {
            mViewModel.duplicate(LocalDateTime.now());
            showReady();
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
        mViewModel.expectTitle(expense.title);
        mBinding.title.setText(expense.title);
        mBinding.amount.setText(amount);
        mViewModel.onFieldsFilled(expense, amount);
        mLabelFields.show();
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
        mBinding.delete.setVisibility(isNew ? View.GONE : View.VISIBLE);

        boolean canType = mViewModel.canType();
        mBinding.title.setEnabled(canType);
        mBinding.amount.setEnabled(canType);
        mLabelFields.setEnabled(canType);
        mBinding.group.setEnabled(canType);
        mBinding.date.setEnabled(canType);
        boolean canSave = mViewModel.canSave();
        mBinding.bottom.buttons.save.setEnabled(canSave);
        mBinding.duplicate.setEnabled(canSave);
        mBinding.delete.setEnabled(canSave);
        showDate();
    }

    // Amount

    private void setUpAmount() {
        allowSums(mBinding.amount);
        // After a suggestion the whole amount is selected, so that a digit replaces it. An operator,
        // of the keys here or of the keyboard, goes on with it.
        mBinding.amount.setFilters(new InputFilter[] {(typed, start, end, text, from, to) ->
            from == 0 && to > 0 && to == text.length() && end - start == 1
                && OPERATORS.indexOf(typed.charAt(start)) >= 0
                ? text.toString() + typed.charAt(start) : null});
        onTextChanged(mBinding.amount, this::showResult);
        mBinding.amount.setOnFocusChangeListener((v, focused) ->
            mBinding.bottom.keys.setVisibility(focused ? View.VISIBLE : View.GONE));
        for (int i = 0; i < mBinding.bottom.keys.getChildCount(); i++) {
            Button key = (Button) mBinding.bottom.keys.getChildAt(i);
            key.setOnClickListener(v -> type(key.getText()));
        }
    }

    /** Shows what a sum comes to while it is typed. Errors wait until the user wants to save. */
    private void showResult(String text) {
        Calculator.Result result = Calculator.evaluate(text);
        if (!result.isSum) {
            mBinding.amountLayout.setHelperText(null);
        } else if (result.status == Calculator.Status.OK) {
            mBinding.amountLayout.setHelperText(getString(R.string.sum_result,
                Ui.formatAmount(requireContext(), result.amountMinor)));
        } else {
            // Keeps the line, so that the fields below do not jump with every other key.
            mBinding.amountLayout.setHelperText(" ");
        }
    }

    /** What a key of the keyboard would do. */
    private void type(CharSequence characters) {
        EditText field = mBinding.amount;
        int start = Math.max(0, Math.min(field.getSelectionStart(), field.getSelectionEnd()));
        int end = Math.max(0, Math.max(field.getSelectionStart(), field.getSelectionEnd()));
        int after = field.length() - end;
        field.getText().replace(start, end, characters);
        field.setSelection(field.length() - after);
    }

    // Suggestions

    private void setUpSuggestions() {
        onTextChanged(mBinding.title, text -> {
            if (mViewModel.canType()) mViewModel.onTitleChanged(text);
        });
        mBinding.title.setOnFocusChangeListener((v, focused) -> showSuggestions());
        mViewModel.getSuggestions().observe(getViewLifecycleOwner(), list -> showSuggestions());
        // For their icons.
        mLabelFields.setOnLoaded(this::showSuggestions);
    }

    private void showSuggestions() {
        List<TitleSuggestion> suggestions = mViewModel.getSuggestions().getValue();
        boolean show = suggestions != null && !suggestions.isEmpty() && mBinding.title.hasFocus();
        mBinding.suggestionsCard.setVisibility(show ? View.VISIBLE : View.GONE);
        mBinding.suggestions.removeAllViews();
        if (!show) return;
        for (TitleSuggestion suggestion : suggestions) {
            ItemSuggestionBinding row = ItemSuggestionBinding.inflate(
                getLayoutInflater(), mBinding.suggestions, true);
            Category category = mLabelFields.category(suggestion.categoryId);
            if (category == null) {
                row.suggestionIcon.showNotSet();
            } else {
                row.suggestionIcon.show(CategoryLook.Icon.of(category.icon),
                    CategoryLook.Colour.of(category.colour));
            }
            row.suggestionTitle.setText(suggestion.title);
            row.suggestionAmount.setText(Ui.formatAmount(requireContext(), suggestion.amountMinor));
            row.getRoot().setOnClickListener(v -> use(suggestion));
        }
    }

    private void use(TitleSuggestion suggestion) {
        mViewModel.expectTitle(suggestion.title);
        mBinding.title.setText(suggestion.title);
        mViewModel.labels().fill(suggestion.categoryId, suggestion.typeId);
        mLabelFields.show();
        if (textOf(mBinding.amount).isEmpty()) {
            mBinding.amount.setText(Money.format(suggestion.amountMinor));
            mBinding.amount.selectAll(); // to be replaced by the first digit, or kept
        }
        mBinding.amount.requestFocus();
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
        String title = textOf(mBinding.title);
        String amountText = textOf(mBinding.amount);
        String titleError = findTitleError(title);
        Long unchanged = mViewModel.getUnchangedAmount(amountText);
        Calculator.Result result = Calculator.evaluate(amountText);
        String amountError = unchanged != null ? null : findAmountError(result);
        // The title comes last, so that it gets the focus if both are wrong.
        if (amountError != null) showError(mBinding.amountLayout, amountError);
        if (titleError != null) showError(mBinding.titleLayout, titleError);
        if (amountError != null || titleError != null) return;
        mViewModel.save(title, unchanged != null ? unchanged : result.amountMinor);
    }

    @Nullable
    private String findTitleError(String title) {
        String filled = mViewModel.getFilledTitle();
        // Old versions of the app allowed any title. It can stay when something else is changed.
        if (filled != null && title.equals(filled.trim())) return null;
        if (title.isEmpty()) return getString(R.string.title_missing);
        if (title.length() <= MAX_TITLE_LENGTH) return null;
        return getResources().getQuantityString(
            R.plurals.title_too_long, MAX_TITLE_LENGTH, MAX_TITLE_LENGTH);
    }

    @Nullable
    private String findAmountError(Calculator.Result result) {
        return result.status == Calculator.Status.OK && result.amountMinor <= 0
            ? getString(R.string.amount_not_positive) : describeError(result);
    }

    private void confirmDelete() {
        String title = mViewModel.getFilledTitle();
        if (!mViewModel.canSave() || title == null) return;
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE, getString(R.string.delete_expense_title),
            getString(R.string.delete_expense_message,
                ExpenseAdapter.titleOf(requireContext(), title)),
            getString(R.string.delete));
    }

    private static String textOf(EditText field) {
        return Objects.requireNonNull(field.getText()).toString().trim();
    }

    private static void onTextChanged(EditText field, Consumer<String> action) {
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                action.accept(text.toString());
            }
        });
    }
}
