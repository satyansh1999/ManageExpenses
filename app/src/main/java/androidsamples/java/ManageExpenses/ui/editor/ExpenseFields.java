package androidsamples.java.ManageExpenses.ui.editor;

import android.content.Context;
import android.content.res.Configuration;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.TitleSuggestion;
import androidsamples.java.ManageExpenses.databinding.ItemSuggestionBinding;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.money.ExpenseCheck;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/**
 * What all editors of an expense have in common: the amount, in which a sum can be typed, the
 * category, the title and its suggestions, and the type. Create it in {@code onViewCreated}. The
 * layout must have the views of view_expense_fields.xml and expense_editor_bottom.xml, and a chip for
 * the type.
 *
 * <p>A screen with several expenses needs only one of these, for the one that is open: {@link #show}
 * changes to another. With one for each, every pick in a list would reach all of them.
 */
public final class ExpenseFields {
    /** In dp at the normal size of text. */
    private static final float MIN_WIDTH_FOR_ROWS = 300;
    private static final String OPERATORS = "+-*/\u00D7\u00F7\u2212";

    public final LabelFields labels;
    public final CurrencyFields currency;
    private final EditorSheet mScreen;
    private LabelChoice mLabelChoice;
    private final TextInputLayout mTitleLayout;
    private final EditText mTitle;
    private final TextInputLayout mAmountLayout;
    private final EditText mAmount;
    private final View mRateLayout;
    private final EditText mRate;
    private final View mSuggestionsCard;
    private final ViewGroup mSuggestionRows;
    /** Null once the amount has had the focus, or if that means nothing. */
    @Nullable private Runnable mOnAmountFocused;
    /** Null if there are none. */
    @Nullable private TitleSuggestions mSuggestions;
    private boolean mIsPart;
    private Runnable mOnLabelPicked = () -> {};

    public ExpenseFields(@NonNull EditorSheet screen, @NonNull View root, @NonNull LabelChoice labelChoice,
                         @NonNull CurrencyChoice currencyChoice) {
        this(screen, root, root.findViewById(R.id.keys), root.findViewById(R.id.add_buttons),
            labelChoice, currencyChoice);
        LinearLayout buttons = root.findViewById(R.id.button_row);
        if (buttons != null && isTextLarge(context())) stack(buttons); // not on a phone on its side
    }

    /**
     * For keys that are not in the same view as the fields.
     *
     * @param root has the views of view_expense_fields.xml, and the chips
     * @param keys the keys for sums, which are there while the amount has the cursor
     * @param besideKeys gives way to the keys if it is in the same row; null if there is nothing
     */
    public ExpenseFields(@NonNull EditorSheet screen, @NonNull View root, @NonNull ViewGroup keys,
                         @Nullable View besideKeys, @NonNull LabelChoice labelChoice,
                         @NonNull CurrencyChoice currencyChoice) {
        mScreen = screen;
        mLabelChoice = labelChoice;
        mTitleLayout = root.findViewById(R.id.title_layout);
        mTitle = root.findViewById(R.id.title);
        mAmountLayout = root.findViewById(R.id.amount_layout);
        mAmount = root.findViewById(R.id.amount);
        mRateLayout = root.findViewById(R.id.rate_layout);
        mRate = root.findViewById(R.id.rate);
        mSuggestionsCard = root.findViewById(R.id.suggestions_card);
        mSuggestionRows = root.findViewById(R.id.suggestions);
        EditorSheet.prepareForErrors(mTitleLayout);
        EditorSheet.prepareForErrors(mAmountLayout);
        labels = new LabelFields(screen, root.findViewById(R.id.category),
            root.findViewById(R.id.type), true, labelChoice, () -> mOnLabelPicked.run());
        labels.offerUsual(screen, root);
        currency = new CurrencyFields(screen, root, currencyChoice,
            () -> Calculator.evaluate(amount()), () -> showResult(amount()));
        setUpAmount(keys, besideKeys);
        setUpKeyboard();
        if (isTextLarge(context())) {
            TextViewCompat.setTextAppearance(
                mAmount, R.style.TextAppearance_ManageExpenses_Amount_Medium);
        }
    }

    /**
     * From now on the fields are for a part of a bill. The bill has the currency and the rate, so
     * there are none here, and a suggestion does not bring an amount. The {@link CurrencyChoice} is
     * that of the bill, and only read. Call this once, before anything is shown.
     */
    public void useForParts() {
        mIsPart = true;
        currency.hide();
    }

    /**
     * Changes to another expense. The fields then show what is given here, without errors and
     * suggestions, and what the user picks goes to these choices. The focus stays where it is.
     *
     * <p>If none is open any more, pass new choices and empty texts: a rate that changes meanwhile
     * would otherwise still reach the choice of the one that was open.
     *
     * @param rate the text for the rate; ignored for a part of a bill
     */
    public void show(@NonNull LabelChoice labelChoice, @NonNull CurrencyChoice currencyChoice,
                     @NonNull String title, @NonNull String amount, @NonNull String rate) {
        mLabelChoice = labelChoice;
        mOnAmountFocused = null;
        mAmount.setSelectAllOnFocus(false);
        if (mSuggestions != null) mSuggestions.expectTitle(title);
        put(mTitleLayout, title);
        put(mAmountLayout, amount);
        showStart(mTitle);
        showStart(mAmount);
        labels.show(labelChoice);
        currency.show(currencyChoice, rate);
    }

    /**
     * @param listener runs whenever the user has picked a category or a type from the list, or a
     *     suggestion that may have brought them
     */
    public void setOnLabelPicked(@NonNull Runnable listener) {
        mOnLabelPicked = listener;
    }

    /** Replaces the text of a field, and with it the error that belonged to the old one. */
    public static void put(@NonNull TextInputLayout layout, @NonNull String text) {
        EditText field = Objects.requireNonNull(layout.getEditText());
        field.setText(text);
        field.setSelection(field.length());
        layout.setError(null);
    }

    /** Of a text that is longer than its field. While it is being typed, the end is there. */
    private static void showStart(EditText field) {
        // After the field itself has scrolled to its cursor, which stays where it is.
        OneShotPreDrawListener.add(field, () -> {
            if (!field.hasFocus()) field.bringPointIntoView(0);
        });
    }

    /** Whether two things next to each other would have too little room. */
    public static boolean isTextLarge(@NonNull Context context) {
        Configuration configuration = context.getResources().getConfiguration();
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
    public static void showDate(@NonNull MaterialButton chip, @NonNull LocalDateTime date) {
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
    public List<String> content() {
        return Arrays.asList(title(), amount(), String.valueOf(mLabelChoice.category()),
            String.valueOf(mLabelChoice.type()), currency.content());
    }

    @NonNull
    public String title() {
        return mTitle.getText().toString().trim();
    }

    @NonNull
    String amount() {
        return mAmount.getText().toString().trim();
    }

    public void setEnabled(boolean enabled) {
        mTitle.setEnabled(enabled);
        mAmount.setEnabled(enabled);
        labels.setEnabled(enabled);
        currency.setEnabled(enabled);
    }

    // Amount

    private void setUpAmount(ViewGroup keys, @Nullable View besideKeys) {
        boolean shareRow = besideKeys != null && keys.getParent() == besideKeys.getParent();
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
            if (shareRow) besideKeys.setVisibility(focused ? View.GONE : View.VISIBLE);
            if (!focused) {
                mAmount.setSelectAllOnFocus(false); // only the first time
                showStart(mAmount);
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
     * and an operator goes on with it. After that the cursor goes where the user taps. If it has the
     * focus already, for example from the row before, this is the first time.
     *
     * @param onFocused must make sure that this is not called again after a rotation, or the next
     *     digit would replace what has been typed since
     */
    public void selectAmountOnFirstFocus(@NonNull Runnable onFocused) {
        if (mAmount.hasFocus()) {
            mAmount.selectAll();
            onFocused.run();
            return;
        }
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

    // From the keyboard

    /**
     * "Next" goes from the amount to the title, and to the rate if there is one. With nextFocusForward
     * the Tab key would pass over the categories as well.
     */
    private void setUpKeyboard() {
        mAmount.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_NEXT) return false;
            if (mRateLayout.getVisibility() == View.VISIBLE) {
                moveTo(mRate);
                mRate.selectAll(); // or a new rate would be typed in front of the old one
            } else {
                moveTo(mTitle);
            }
            return true;
        });
        mRate.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_NEXT) return false;
            moveTo(mTitle);
            return true;
        });
    }

    private void moveTo(EditText field) {
        field.requestFocus();
        // A keyboard is there already, but Android does not always bring the one for the new field.
        context().getSystemService(InputMethodManager.class).showSoftInput(field, 0);
    }

    // Suggestions

    /** @param canType whether the user is typing, and not the app filling the fields */
    public void suggestTitles(@NonNull TitleSuggestions suggestions, @NonNull BooleanSupplier canType) {
        mSuggestions = suggestions;
        onTextChanged(mTitle, text -> {
            if (canType.getAsBoolean()) suggestions.onTitleChanged(text);
        });
        mTitle.setOnFocusChangeListener((v, focused) -> {
            showSuggestions(suggestions);
            if (!focused) showStart(mTitle);
        });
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
        mOnLabelPicked.run();
        if (!amount().isEmpty()) { // what has been typed counts, also if it is a sum
            mTitle.setSelection(mTitle.length());
            return;
        }
        if (!mIsPart) {
            currency.choose(suggestion.currency);
            mAmount.setText(Money.format(suggestion.amountMinor));
            mAmount.selectAll(); // to be replaced by the first digit, or kept
        }
        mAmount.requestFocus();
    }

    // Check

    /**
     * Shows what is wrong with the amount, the rate and the title. If nothing is, the currency is
     * settled as well.
     *
     * @param allowedTitle a title that is right in any case, or null
     * @param allowedAmount the amount that belongs to the text in the field whatever it is, or null
     * @return the amount, or null if something is wrong
     */
    @Nullable
    public Long check(@Nullable String allowedTitle, @Nullable Long allowedAmount) {
        ExpenseCheck check = ExpenseCheck.of(
            title(), allowedTitle, amount(), allowedAmount, currency.neededRate());
        // From the last to the first, so that the first one that is wrong gets the focus.
        if (check.title != ExpenseCheck.Title.RIGHT) {
            EditorSheet.showError(mTitleLayout, check.title == ExpenseCheck.Title.MISSING
                ? context().getString(R.string.title_missing)
                : context().getResources().getQuantityString(R.plurals.title_too_long,
                    ExpenseCheck.MAX_TITLE_LENGTH, ExpenseCheck.MAX_TITLE_LENGTH));
        }
        currency.showError(check.rate);
        if (check.amount != ExpenseCheck.Amount.RIGHT) {
            EditorSheet.showError(mAmountLayout, describe(check));
        }
        return check.isRight() && currency.settle() ? check.amountMinor : null;
    }

    /** What is wrong with the amount. */
    private String describe(ExpenseCheck check) {
        return check.amount == ExpenseCheck.Amount.ZERO ? context().getString(R.string.amount_zero)
            : mScreen.describeError(check.result, currency.currency());
    }

    public static void onTextChanged(EditText field, Consumer<String> action) {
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
