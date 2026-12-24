package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.text.method.DigitsKeyListener;
import android.view.View;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.textfield.TextInputLayout;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * The currency of an amount: its sign at the start of the field for the amount, which opens the list
 * of currencies, and the field for the rate, which is only there for a foreign one.
 */
final class CurrencyFields {
    private static final String PICKER = "currency_picker";

    private final EditorSheet mScreen;
    private final CurrencyChoice mChoice;
    private final TextInputLayout mAmountLayout;
    private final TextInputLayout mRateLayout;
    private final EditText mRate;
    private final Supplier<Calculator.Result> mAmount;
    private final Runnable mOnChanged;
    /** Null until the database has answered. */
    @Nullable private Rates mRates;

    /**
     * @param amount what is typed as the amount
     * @param onChanged is called when there is another currency
     */
    CurrencyFields(@NonNull EditorSheet screen, @NonNull View root, @NonNull CurrencyChoice choice,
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
            choice.choose(picked.codes.get(0));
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
    static void prepareRateField(@NonNull EditText field) {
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
    String currency() {
        return mRates == null ? AppCurrency.get(context()) : mChoice.currency(mRates);
    }

    /** Takes over the currency of an earlier expense. */
    void choose(@NonNull String currency) {
        mChoice.choose(currency);
        show();
    }

    /** Shows what has been chosen. Call this when something else has changed the choice. */
    void show() {
        if (mRates == null) return;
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
        String chosen = mChoice.chosen();
        String currency = chosen == null || chosen.equals(AppCurrency.get(context())) ? "" : chosen;
        return mRateLayout.getVisibility() == View.VISIBLE && mChoice.isRateByHand(typedRate())
            ? currency + " " + typedRate() : currency;
    }

    private String typedRate() {
        return mRate.getText().toString().trim();
    }

    /** Below the rate: what the amount is worth in the currency of the app. */
    void showWorth() {
        if (mRates == null || mRateLayout.getVisibility() != View.VISIBLE) return;
        Calculator.Result amount = mAmount.get();
        String rate = Rates.parseTyped(typedRate());
        Long worth = rate == null || amount.status != Calculator.Status.OK
            ? null : Rates.convert(amount.amountMinor, rate);
        mRateLayout.setHelperText(worth == null ? context().getString(R.string.rate_helper)
            : context().getString(R.string.sum_result, Ui.formatAmount(context(), worth)));
    }

    /**
     * Shows what is wrong with the rate, or prepares the choice for saving.
     *
     * @param amountMinor null if it is wrong
     * @return whether it can be saved
     */
    boolean check(@Nullable Long amountMinor) {
        if (mRates == null) return false;
        if (!currency().equals(mRates.main)) {
            String rate = Rates.parseTyped(typedRate());
            if (rate == null) {
                EditorSheet.showError(mRateLayout, context().getString(typedRate().isEmpty()
                    ? R.string.rate_needed : R.string.rate_invalid));
                return false;
            }
            if (amountMinor != null && Rates.convert(amountMinor, rate) == null) {
                EditorSheet.showError(mRateLayout, context().getString(R.string.amount_too_large,
                    Ui.formatAmount(context(), Money.MAX_MINOR)));
                return false;
            }
        }
        mChoice.settle(Objects.requireNonNull(mRates), typedRate());
        return true;
    }
}
