package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.textfield.TextInputLayout;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.databinding.ItemSuggestionBinding;
import androidsamples.java.ManageExpenses.databinding.ViewLabelFieldsBinding;

/**
 * What all editors of an expense have in common: the title and its suggestions, the amount, in which
 * a sum can be typed, and category and type. Create it in {@code onViewCreated}. The layout must have
 * the views of view_expense_fields.xml and expense_editor_bottom.xml.
 */
final class ExpenseFields {
    private static final int MAX_TITLE_LENGTH = 200;
    /** What {@link Calculator} understands. */
    private static final String AMOUNT_CHARACTERS = "0123456789.,+-*/()\u00D7\u00F7\u2212 ";

    final LabelFields labels;
    private final EditorSheet mScreen;
    private final LabelChoice mLabelChoice;
    private final TextInputLayout mTitleLayout;
    private final EditText mTitle;
    private final TextInputLayout mAmountLayout;
    private final EditText mAmount;
    private final View mSuggestionsCard;
    private final ViewGroup mSuggestionRows;

    ExpenseFields(@NonNull EditorSheet screen, @NonNull View root, @NonNull LabelChoice labelChoice) {
        mScreen = screen;
        mLabelChoice = labelChoice;
        mTitleLayout = root.findViewById(R.id.title_layout);
        mTitle = root.findViewById(R.id.title);
        mAmountLayout = root.findViewById(R.id.amount_layout);
        mAmount = root.findViewById(R.id.amount);
        mSuggestionsCard = root.findViewById(R.id.suggestions_card);
        mSuggestionRows = root.findViewById(R.id.suggestions);
        EditorSheet.prepareForErrors(mTitleLayout);
        EditorSheet.prepareForErrors(mAmountLayout);
        labels = new LabelFields(screen,
            ViewLabelFieldsBinding.bind(root.findViewById(R.id.labels)), labelChoice, () -> {});
        setUpAmount(root.findViewById(R.id.keys));
    }

    private Context context() {
        return mTitle.getContext();
    }

    @NonNull
    String title() {
        return mTitle.getText().toString().trim();
    }

    @NonNull
    String amount() {
        return mAmount.getText().toString().trim();
    }

    void setEnabled(boolean enabled) {
        mTitle.setEnabled(enabled);
        mAmount.setEnabled(enabled);
        labels.setEnabled(enabled);
    }

    // Amount

    private void setUpAmount(ViewGroup keys) {
        // The usual listener of a number field would drop the characters of a sum.
        mAmount.setKeyListener(DigitsKeyListener.getInstance(AMOUNT_CHARACTERS));
        // Still the number keyboard; "signed" adds the minus on most of them.
        mAmount.setRawInputType(InputType.TYPE_CLASS_NUMBER
            | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        onTextChanged(mAmount, this::showResult);
        mAmount.setOnFocusChangeListener((v, focused) ->
            keys.setVisibility(focused ? View.VISIBLE : View.GONE));
        for (int i = 0; i < keys.getChildCount(); i++) {
            Button key = (Button) keys.getChildAt(i);
            key.setOnClickListener(v -> type(key.getText()));
        }
    }

    /** Shows what a sum comes to while it is typed. Errors wait until the user wants to save. */
    private void showResult(String text) {
        Calculator.Result result = Calculator.evaluate(text);
        if (!result.isSum) {
            mAmountLayout.setHelperText(null);
        } else if (result.status == Calculator.Status.OK) {
            mAmountLayout.setHelperText(context().getString(R.string.sum_result,
                Ui.formatAmount(context(), result.amountMinor)));
        } else {
            // Keeps the line, so that the fields below do not jump with every other key.
            mAmountLayout.setHelperText(" ");
        }
    }

    /** What a key of the keyboard would do. */
    private void type(CharSequence characters) {
        int start = Math.max(0, Math.min(mAmount.getSelectionStart(), mAmount.getSelectionEnd()));
        int end = Math.max(0, Math.max(mAmount.getSelectionStart(), mAmount.getSelectionEnd()));
        mAmount.getText().replace(start, end, characters);
    }

    // Suggestions

    /** @param canType whether the user is typing, and not the app filling the fields */
    void suggestTitles(@NonNull TitleSuggestions suggestions, @NonNull BooleanSupplier canType) {
        onTextChanged(mTitle, text -> {
            if (canType.getAsBoolean()) suggestions.onTitleChanged(text);
        });
        mTitle.setOnFocusChangeListener((v, focused) -> showSuggestions(suggestions));
        suggestions.found().observe(
            mScreen.getViewLifecycleOwner(), list -> showSuggestions(suggestions));
        // For their icons.
        labels.setOnLoaded(() -> showSuggestions(suggestions));
    }

    private void showSuggestions(TitleSuggestions suggestions) {
        List<TitleSuggestion> list = suggestions.found().getValue();
        boolean show = list != null && !list.isEmpty() && mTitle.hasFocus();
        mSuggestionsCard.setVisibility(show ? View.VISIBLE : View.GONE);
        mSuggestionRows.removeAllViews();
        if (!show) return;
        for (TitleSuggestion suggestion : list) {
            ItemSuggestionBinding row = ItemSuggestionBinding.inflate(
                mScreen.getLayoutInflater(), mSuggestionRows, true);
            Category category = labels.category(suggestion.categoryId);
            if (category == null) {
                row.icon.showNotSet();
            } else {
                row.icon.show(CategoryLook.Icon.of(category.icon),
                    CategoryLook.Colour.of(category.colour));
            }
            row.title.setText(suggestion.title);
            row.amount.setText(Ui.formatAmount(context(), suggestion.amountMinor));
            row.getRoot().setOnClickListener(v -> {
                suggestions.expectTitle(suggestion.title);
                use(suggestion);
            });
        }
    }

    private void use(TitleSuggestion suggestion) {
        mTitle.setText(suggestion.title);
        mLabelChoice.fill(suggestion.categoryId, suggestion.typeId);
        labels.show();
        if (amount().isEmpty()) {
            mAmount.setText(Money.format(suggestion.amountMinor));
            mAmount.selectAll(); // to be replaced by the first digit, or kept
        }
        mAmount.requestFocus();
    }

    // Check

    /**
     * Shows what is wrong with the title and the amount.
     *
     * @param allowedTitle a title that is right in any case, or null
     * @param allowedAmount the amount that belongs to the text in the field whatever it is, or null
     * @return the amount, or null if something is wrong
     */
    @Nullable
    Long check(@Nullable String allowedTitle, @Nullable Long allowedAmount) {
        String titleError = findTitleError(allowedTitle);
        Calculator.Result result = Calculator.evaluate(amount());
        String amountError = allowedAmount != null ? null : findAmountError(result);
        // The title comes last, so that it gets the focus if both are wrong.
        if (amountError != null) EditorSheet.showError(mAmountLayout, amountError);
        if (titleError != null) EditorSheet.showError(mTitleLayout, titleError);
        if (amountError != null || titleError != null) return null;
        return allowedAmount != null ? allowedAmount : result.amountMinor;
    }

    @Nullable
    private String findTitleError(@Nullable String allowed) {
        String title = title();
        if (allowed != null && title.equals(allowed.trim())) return null;
        if (title.isEmpty()) return context().getString(R.string.title_missing);
        if (title.length() <= MAX_TITLE_LENGTH) return null;
        return context().getResources().getQuantityString(
            R.plurals.title_too_long, MAX_TITLE_LENGTH, MAX_TITLE_LENGTH);
    }

    @Nullable
    private String findAmountError(Calculator.Result result) {
        switch (result.status) {
            case OK:
                return result.amountMinor > 0 ? null
                    : context().getString(R.string.amount_not_positive);
            case EMPTY:
                return context().getString(R.string.amount_missing);
            case UNFINISHED:
                return context().getString(R.string.amount_unfinished);
            case DIVISION_BY_ZERO:
                return context().getString(R.string.amount_division_by_zero);
            case TOO_LARGE:
                return context().getString(R.string.amount_too_large,
                    Ui.formatAmount(context(), Money.MAX_MINOR));
            default:
                return context().getString(R.string.amount_invalid);
        }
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
