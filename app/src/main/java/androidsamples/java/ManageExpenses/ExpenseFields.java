package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.content.res.Configuration;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.databinding.ItemSuggestionBinding;

/**
 * What all editors of an expense have in common: the title and its suggestions, the amount, in which
 * a sum can be typed, and category and type. Create it in {@code onViewCreated}. The layout must have
 * the views of view_expense_fields.xml and expense_editor_bottom.xml, and chips for category and type.
 */
final class ExpenseFields {
    private static final int MAX_TITLE_LENGTH = 200;
    /** In dp at the normal size of text. */
    private static final float MIN_WIDTH_FOR_ROWS = 300;
    private static final String OPERATORS = "+-*/\u00D7\u00F7\u2212";

    final LabelFields labels;
    final CurrencyFields currency;
    private final EditorSheet mScreen;
    private final LabelChoice mLabelChoice;
    private final TextInputLayout mTitleLayout;
    private final EditText mTitle;
    private final TextInputLayout mAmountLayout;
    private final EditText mAmount;
    private final View mSuggestionsCard;
    private final ViewGroup mSuggestionRows;
    /** Null once the amount has had the focus, or if that means nothing. */
    @Nullable private Runnable mOnAmountFocused;

    ExpenseFields(@NonNull EditorSheet screen, @NonNull View root, @NonNull LabelChoice labelChoice,
                  @NonNull CurrencyChoice currencyChoice) {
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
        labels = new LabelFields(screen, root.findViewById(R.id.category),
            root.findViewById(R.id.type), true, labelChoice, () -> {});
        currency = new CurrencyFields(screen, root, currencyChoice,
            () -> Calculator.evaluate(amount()), () -> showResult(amount()));
        setUpAmount(root.findViewById(R.id.keys), root.findViewById(R.id.add_buttons));
        if (isTextLarge()) {
            stack(root.findViewById(R.id.title_and_amount));
            LinearLayout buttons = root.findViewById(R.id.button_row);
            if (buttons != null) stack(buttons); // not on a phone on its side
        }
    }

    /** Whether two things next to each other would have too little room. */
    private boolean isTextLarge() {
        Configuration configuration = context().getResources().getConfiguration();
        return configuration.screenWidthDp / configuration.fontScale < MIN_WIDTH_FOR_ROWS;
    }

    /** Puts the views of a row below each other. */
    private static void stack(LinearLayout row) {
        row.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < row.getChildCount(); i++) {
            LinearLayout.LayoutParams params =
                (LinearLayout.LayoutParams) row.getChildAt(i).getLayoutParams();
            params.width = LinearLayout.LayoutParams.MATCH_PARENT;
            params.weight = 0;
            params.topMargin = params.getMarginStart();
            params.setMarginStart(0);
        }
    }

    /** On a chip: "Today", or the date. */
    static void showDate(@NonNull MaterialButton chip, @NonNull LocalDateTime date) {
        Context context = chip.getContext();
        String text = Ui.formatDate(context, date);
        chip.setText(date.toLocalDate().equals(LocalDate.now())
            ? context.getString(R.string.today) : text);
        chip.setContentDescription(context.getString(R.string.expense_date, text));
    }

    static void showGroup(@NonNull MaterialButton chip, @NonNull String name) {
        chip.setText(name);
        chip.setContentDescription(chip.getContext().getString(R.string.group_field, name));
    }

    /** Offers a trip that the date lies in, or takes the offer away. */
    static void showTrip(@NonNull MaterialButton chip, @Nullable ExpenseGroup trip) {
        chip.setVisibility(trip == null ? View.GONE : View.VISIBLE);
        if (trip == null) return;
        chip.setText(trip.name);
        chip.setContentDescription(chip.getContext().getString(R.string.use_trip, trip.name));
    }

    private Context context() {
        return mTitle.getContext();
    }

    /** For {@link EditorSheet#content}. */
    @NonNull
    List<String> content() {
        return Arrays.asList(title(), amount(), String.valueOf(mLabelChoice.category()),
            String.valueOf(mLabelChoice.type()), currency.content());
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
        currency.setEnabled(enabled);
    }

    // Amount

    private void setUpAmount(ViewGroup keys, View addButtons) {
        boolean shareRow = keys.getParent() == addButtons.getParent();
        EditorSheet.allowSums(mAmount);
        // After a suggestion the whole amount is selected, so that a digit replaces it. An operator,
        // of the keys here or of the keyboard, goes on with it.
        mAmount.setFilters(new InputFilter[] {(typed, start, end, text, from, to) ->
            from == 0 && to > 0 && to == text.length() && end - start == 1
                && OPERATORS.indexOf(typed.charAt(start)) >= 0
                ? text.toString() + typed.charAt(start) : null});
        onTextChanged(mAmount, text -> {
            showResult(text);
            currency.showWorth();
        });
        mAmount.setOnFocusChangeListener((v, focused) -> {
            keys.setVisibility(focused ? View.VISIBLE : View.GONE);
            if (shareRow) addButtons.setVisibility(focused ? View.GONE : View.VISIBLE);
            if (!focused) {
                mAmount.setSelectAllOnFocus(false); // only the first time
            } else if (mOnAmountFocused != null) {
                mOnAmountFocused.run();
                mOnAmountFocused = null;
            }
        });
        for (int i = 0; i < keys.getChildCount(); i++) {
            Button key = (Button) keys.getChildAt(i);
            key.setOnClickListener(v -> type(key.getText()));
        }
    }

    /**
     * Selects the whole amount when it gets the focus for the first time: a digit then replaces it,
     * and an operator goes on with it. After that the cursor goes where the user taps.
     *
     * @param onFocused must make sure that this is not called again after a rotation, or the next
     *     digit would replace what has been typed since
     */
    void selectAmountOnFirstFocus(@NonNull Runnable onFocused) {
        mAmount.setSelectAllOnFocus(true);
        mOnAmountFocused = onFocused;
    }

    /** Shows what a sum comes to while it is typed. Errors wait until the user wants to save. */
    private void showResult(String text) {
        Calculator.Result result = Calculator.evaluate(text);
        if (!result.isSum) {
            mAmountLayout.setHelperText(null);
        } else if (result.status == Calculator.Status.OK) {
            mAmountLayout.setHelperText(context().getString(R.string.sum_result,
                Ui.formatAmount(context(), result.amountMinor, currency.currency())));
        } else {
            // Keeps the line, so that the fields below do not jump with every other key.
            mAmountLayout.setHelperText(" ");
        }
    }

    /** What a key of the keyboard would do. */
    private void type(CharSequence characters) {
        int start = Math.max(0, Math.min(mAmount.getSelectionStart(), mAmount.getSelectionEnd()));
        int end = Math.max(0, Math.max(mAmount.getSelectionStart(), mAmount.getSelectionEnd()));
        int after = mAmount.length() - end;
        mAmount.getText().replace(start, end, characters);
        mAmount.setSelection(mAmount.length() - after);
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
                row.suggestionIcon.showNotSet();
            } else {
                row.suggestionIcon.show(CategoryLook.Icon.of(category.icon),
                    CategoryLook.Colour.of(category.colour));
            }
            row.suggestionTitle.setText(suggestion.title);
            row.suggestionAmount.setText(
                Ui.formatAmount(context(), suggestion.amountMinor, suggestion.currency));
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
            currency.choose(suggestion.currency);
            mAmount.setText(Money.format(suggestion.amountMinor));
            mAmount.selectAll(); // to be replaced by the first digit, or kept
        }
        mAmount.requestFocus();
    }

    // Check

    /**
     * Shows what is wrong with the title, the amount and the rate. If nothing is, the currency is
     * settled as well.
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
        boolean rateIsRight = currency.check(
            allowedAmount != null ? allowedAmount : amountError == null ? result.amountMinor : null);
        // The title comes last, so that it gets the focus if several are wrong.
        if (amountError != null) EditorSheet.showError(mAmountLayout, amountError);
        if (titleError != null) EditorSheet.showError(mTitleLayout, titleError);
        if (amountError != null || titleError != null || !rateIsRight) return null;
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
        return result.status == Calculator.Status.OK && result.amountMinor == 0
            ? context().getString(R.string.amount_zero) : mScreen.describeError(result, currency.currency());
    }

    static void onTextChanged(EditText field, Consumer<String> action) {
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
