package androidsamples.java.ManageExpenses.ui.rows;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.SheetBillBinding;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.money.ExpenseCheck;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyFields;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseFields;

/**
 * Asks for the total of a bill that is not saved yet, its currency and its rate. Changes nothing by
 * itself: the screen gets what was typed, once it is right.
 */
public class BillSheet extends EditorSheet {
    private static final String TAG = "bill";
    private static final String AMOUNT = "amount";
    private static final String RATE = "rate";
    private static final String CURRENCY = "currency";

    interface OnSaved {
        /**
         * @param amount as typed, maybe a sum. {@link Calculator} can work it out, and it is not zero
         * @param rate the text in the field for the rate, for example for {@link CurrencyChoice#fill}
         */
        void onSaved(@NonNull String amount, @NonNull String rate, @NonNull CurrencyChoice currency);
    }

    private SheetBillBinding mBinding;
    private CurrencyChoice mChoice;
    private CurrencyFields mCurrency;

    /** @param amount and the following as {@link OnSaved} gave them, or as they are at first */
    static void show(@NonNull Fragment screen, @NonNull String amount, @NonNull String rate,
                     @NonNull CurrencyChoice currency) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return; // double tap
        BillSheet sheet = new BillSheet();
        sheet.setArguments(toBundle(amount, rate, currency));
        sheet.showNow(fragments, TAG);
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    static void onSaved(@NonNull Fragment screen, @NonNull OnSaved listener) {
        screen.getChildFragmentManager().setFragmentResultListener(TAG,
            screen.getViewLifecycleOwner(), (key, result) -> listener.onSaved(
                result.getString(AMOUNT, ""), result.getString(RATE, ""),
                new CurrencyChoice(result.getBundle(CURRENCY))));
    }

    private static Bundle toBundle(String amount, String rate, CurrencyChoice currency) {
        Bundle bundle = new Bundle();
        bundle.putString(AMOUNT, amount);
        bundle.putString(RATE, rate);
        bundle.putBundle(CURRENCY, currency.toBundle());
        return bundle;
    }

    @Override
    protected boolean opensKeyboard() {
        return true;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetBillBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle start = requireArguments();
        keepFocusVisible(mBinding.fields);
        prepareForErrors(mBinding.amountLayout);
        allowSums(mBinding.amount);
        if (savedInstanceState == null) {
            mBinding.amount.setText(start.getString(AMOUNT));
            mBinding.rate.setText(start.getString(RATE));
            mBinding.amount.selectAll();
            mBinding.amount.requestFocus();
        }
        mChoice = new CurrencyChoice(
            (savedInstanceState == null ? start : savedInstanceState).getBundle(CURRENCY));
        mCurrency = new CurrencyFields(
            this, view, mChoice, () -> Calculator.evaluate(amount()), this::showResult);
        ExpenseFields.onTextChanged(mBinding.amount, text -> {
            showResult();
            mCurrency.showWorth();
        });
        showResult();
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.buttons.save.setOnClickListener(v -> save());
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mChoice != null) outState.putBundle(CURRENCY, mChoice.toBundle());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private String amount() {
        return Objects.requireNonNull(mBinding.amount.getText()).toString().trim();
    }

    /** As in {@link ExpenseFields}. */
    private void showResult() {
        Calculator.Result result = Calculator.evaluate(amount());
        mBinding.amountLayout.setHelperText(!result.isSum ? null
            : result.status != Calculator.Status.OK ? " " : getString(R.string.sum_result,
                Ui.formatAmount(requireContext(), result.amountMinor, code())));
    }

    /** The constructor of the fields shows a result before there are any fields. */
    private String code() {
        return mCurrency == null ? AppCurrency.get(requireContext()) : mCurrency.currency();
    }

    private void save() {
        ExpenseCheck check =
            ExpenseCheck.of("", "", amount(), null, mCurrency.neededRate());
        mCurrency.showError(check.rate);
        if (check.amount != ExpenseCheck.Amount.RIGHT) {
            showError(mBinding.amountLayout, check.amount == ExpenseCheck.Amount.ZERO
                ? getString(R.string.amount_zero)
                : Objects.requireNonNull(describeError(check.result, code())));
        }
        if (!check.isRight() || !mCurrency.settle()) return; // false until the rates are known
        getParentFragmentManager().setFragmentResult(TAG, toBundle(amount(),
            Objects.requireNonNull(mBinding.rate.getText()).toString().trim(), mChoice));
        dismiss();
    }
}
