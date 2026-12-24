package androidsamples.java.ManageExpenses.ui.editor;

import android.content.Context;
import android.text.method.DigitsKeyListener;
import android.view.View;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.textfield.TextInputLayout;

import java.util.function.Supplier;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.money.ExpenseCheck;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.PickerSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/**
 * The currency of an amount: its sign at the start of the field for the amount, which opens the list
 * of currencies, and the field for the rate, which is only there for a foreign one.
 */
public final class CurrencyFields {
    private static final String PICKER = "currency_picker";

    private final EditorSheet mScreen;
    private CurrencyChoice mChoice;
    private final TextInputLayout mAmountLayout;
    private final TextInputLayout mRateLayout;
    private final EditText mRate;
    private final Supplier<Calculator.Result> mAmount;
    private final Runnable mOnChanged;
    /** Null until the database has answered. */
    @Nullable private Rates mRates;
    /** Whether the currency and the rate are those of a bill, which are chosen elsewhere. */
    private boolean mIsHidden;

    /**
     * @param amount what is typed as the amount
     * @param onChanged is called when there is another currency
     */
    public CurrencyFields(@NonNull EditorSheet screen, @NonNull View root, @NonNull CurrencyChoice choice,
                          @NonNull Supplier<Calculator.Result> amount, @NonNull Runnable onChanged) {
        mScreen = screen;
        mChoice = choice;
        mAmount = amount;
        mOnChanged = onChanged;
        mAmountLayout = root.findViewById(R.id.amount_layout);
        mRateLayout = root.findViewById(R.id.rate_layout);
        mRate = root.findViewById(R.id.rate);
        EditorSheet.prepareForErrors(mRateLayout);
        prepareRateField(mRate);
        ExpenseFields.onTextChanged(mRate, text -> showWorth());
        showSymbol(AppCurrency.get(context()));
        mAmountLayout.setStartIconOnClickListener(v -> {
            if (mRates != null) {
                PickerSheet.currencies(PICKER).selectedCurrency(mChoice.currency(mRates)).show(screen);
            }
        });
        PickerSheet.onPicked(screen, PICKER, picked -> {
            if (picked.codes.isEmpty()) return;
            mChoice.choose(picked.codes.get(0));
            show();
            if (mRateLayout.getVisibility() == View.VISIBLE && mRate.length() == 0) {
                mRate.requestFocus();
            }
        });
        ExpenseRepository.getInstance().getRates().observe(screen.getViewLifecycleOwner(), rates -> {
            mRates = rates;
            show();
        });
    }

    /** Lets the user type a positive number, with a point or a comma. */
    public static void prepareRateField(@NonNull EditText field) {
        field.setKeyListener(DigitsKeyListener.getInstance("0123456789.,"));
    }

    private Context context() {
        return mRate.getContext();
    }

    void setEnabled(boolean enabled) {
        mRate.setEnabled(enabled);
        View icon = mAmountLayout.findViewById(com.google.android.material.R.id.text_input_start_icon);
        icon.setEnabled(enabled);
    }

    /** The code of the chosen currency. */
    @NonNull
    public String currency() {
        return mRates == null ? AppCurrency.get(context()) : mChoice.currency(mRates);
    }

    /** Takes over the currency of an earlier expense. */
    void choose(@NonNull String currency) {
        mChoice.choose(currency);
        show();
    }

    /** From now on neither the currency nor the rate is shown here; see {@link ExpenseFields}. */
    void hide() {
        mIsHidden = true;
        mAmountLayout.setStartIconDrawable(null);
        mRateLayout.setVisibility(View.GONE);
    }

    /**
     * Changes to the currency of another expense.
     *
     * @param rate the text for the field, as it was left; empty if it has never been shown
     */
    public void show(@NonNull CurrencyChoice choice, @NonNull String rate) {
        mChoice = choice;
        // First, because the choice compares it with what it has filled in.
        if (!mIsHidden) ExpenseFields.put(mRateLayout, rate);
        show();
    }

    /** Shows what has been chosen. Call this when something else has changed the choice. */
    public void show() {
        if (mRates == null) return;
        if (mIsHidden) {
            mOnChanged.run();
            return;
        }
        String currency = currency();
        showSymbol(currency);
        boolean foreign = !currency.equals(mRates.main);
        mRateLayout.setVisibility(foreign ? View.VISIBLE : View.GONE);
        if (foreign) {
            mRateLayout.setHint(context().getString(R.string.rate_field, currency, mRates.main));
            String text = mChoice.fill(mRates, typedRate());
            if (text != null) {
                mRate.setText(text);
                mRateLayout.setError(null);
            }
        }
        mOnChanged.run();
        showWorth();
    }

    private void showSymbol(String currency) {
        Context context = context();
        mAmountLayout.setStartIconDrawable(
            new SymbolDrawable(context, Currencies.symbol(context, currency)));
        mAmountLayout.setStartIconContentDescription(context.getString(
            R.string.currency_button, Currencies.name(context, currency)));
    }

    /** What the user has chosen and typed, without what the app has filled in. */
    @NonNull
    String content() {
        if (mIsHidden) return "";
        String chosen = mChoice.chosen();
        String currency = chosen == null || chosen.equals(AppCurrency.get(context())) ? "" : chosen;
        return mRateLayout.getVisibility() == View.VISIBLE && mChoice.isRateByHand(typedRate())
            ? currency + " " + typedRate() : currency;
    }

    private String typedRate() {
        return mRate.getText().toString().trim();
    }

    /** Below the rate: what the amount is worth in the currency of the app. */
    public void showWorth() {
        if (mRates == null || mRateLayout.getVisibility() != View.VISIBLE) return;
        Calculator.Result amount = mAmount.get();
        String rate = Rates.parseTyped(typedRate());
        Long worth = rate == null || amount.status != Calculator.Status.OK
            ? null : Rates.convert(amount.amountMinor, rate);
        mRateLayout.setHelperText(worth == null ? context().getString(R.string.rate_helper)
            : context().getString(R.string.sum_result, Ui.formatAmount(context(), worth)));
    }

    /** What is typed as the rate; null if there is no field for it. */
    @Nullable
    public String neededRate() {
        return mIsHidden || mRates == null || currency().equals(mRates.main) ? null : typedRate();
    }

    public void showError(@NonNull ExpenseCheck.Rate problem) {
        switch (problem) {
            case MISSING:
                showError(context().getString(R.string.rate_needed));
                break;
            case INVALID:
                showError(context().getString(R.string.rate_invalid));
                break;
            case WORTH_TOO_LARGE:
                showError(context().getString(R.string.amount_too_large,
                    Ui.formatAmount(context(), Money.MAX_MINOR)));
                break;
            default:
        }
    }

    private void showError(String error) {
        EditorSheet.showError(mRateLayout, error);
    }

    /**
     * Prepares the choice for saving, once nothing is wrong. Leaves the choice of a bill alone.
     *
     * @return false if the database has not answered yet
     */
    public boolean settle() {
        if (mIsHidden) return true;
        if (mRates == null) return false;
        mChoice.settle(mRates, typedRate());
        return true;
    }
}
