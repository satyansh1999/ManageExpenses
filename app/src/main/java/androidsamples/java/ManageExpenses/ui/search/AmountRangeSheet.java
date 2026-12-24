package androidsamples.java.ManageExpenses.ui.search;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import java.util.Objects;
import java.util.function.BiConsumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.SheetAmountRangeBinding;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** Asks for the smallest and the largest amount to look for. */
public class AmountRangeSheet extends EditorSheet {
    private static final String TAG = "amount_range";
    private static final String MIN = "min";
    private static final String MAX = "max";

    private SheetAmountRangeBinding mBinding;

    /** @param min in hundredths, as {@code max}; null if there is none */
    static void show(@NonNull Fragment screen, @Nullable Long min, @Nullable Long max) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return; // double tap
        AmountRangeSheet sheet = new AmountRangeSheet();
        sheet.setArguments(bundle(min, max));
        sheet.showNow(fragments, TAG);
    }

    private static Bundle bundle(@Nullable Long min, @Nullable Long max) {
        Bundle bundle = new Bundle();
        if (min != null) bundle.putLong(MIN, min);
        if (max != null) bundle.putLong(MAX, max);
        return bundle;
    }

    /** Call from {@code onViewCreated}. The action receives null for an amount left empty. */
    static void onChosen(@NonNull Fragment screen, @NonNull BiConsumer<Long, Long> action) {
        screen.getChildFragmentManager().setFragmentResultListener(TAG,
            screen.getViewLifecycleOwner(),
            (key, result) -> action.accept(read(result, MIN), read(result, MAX)));
    }

    @Nullable
    private static Long read(Bundle bundle, String key) {
        return bundle.containsKey(key) ? Long.valueOf(bundle.getLong(key)) : null;
    }

    @Override
    protected boolean opensKeyboard() {
        return true;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetAmountRangeBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        String symbol = Currencies.symbol(requireContext(), AppCurrency.get(requireContext())) + " ";
        mBinding.minLayout.setPrefixText(symbol);
        mBinding.maxLayout.setPrefixText(symbol);
        prepareForErrors(mBinding.minLayout);
        prepareForErrors(mBinding.maxLayout);
        allowSums(mBinding.min);
        allowSums(mBinding.max);
        if (savedInstanceState == null) {
            show(mBinding.min, read(requireArguments(), MIN));
            show(mBinding.max, read(requireArguments(), MAX));
            mBinding.min.requestFocus();
        }
        mBinding.buttons.save.setText(R.string.filter_apply);
        mBinding.buttons.save.setOnClickListener(v -> apply());
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private static void show(EditText field, @Nullable Long amount) {
        field.setText(amount == null ? "" : Money.format(amount));
    }

    private void apply() {
        Calculator.Result minResult = evaluate(mBinding.min);
        Calculator.Result maxResult = evaluate(mBinding.max);
        Long min = amountOf(minResult);
        Long max = amountOf(maxResult);
        boolean wrong = false;
        // Backwards, so that the first field with an error gets the focus.
        if (isWrong(maxResult)) {
            showError(mBinding.maxLayout, Objects.requireNonNull(describeError(maxResult)));
            wrong = true;
        } else if (min != null && max != null && max < min) {
            showError(mBinding.maxLayout, getString(R.string.filter_amounts_wrong,
                Ui.formatAmount(requireContext(), min)));
            wrong = true;
        }
        if (isWrong(minResult)) {
            showError(mBinding.minLayout, Objects.requireNonNull(describeError(minResult)));
            wrong = true;
        }
        if (wrong) return;
        getParentFragmentManager().setFragmentResult(TAG, bundle(min, max));
        dismiss();
    }

    private static Calculator.Result evaluate(EditText field) {
        return Calculator.evaluate(field.getText().toString().trim());
    }

    /** An empty field is fine: it does not filter. */
    private static boolean isWrong(Calculator.Result result) {
        return result.status != Calculator.Status.OK && result.status != Calculator.Status.EMPTY;
    }

    @Nullable
    private static Long amountOf(Calculator.Result result) {
        return result.status == Calculator.Status.OK ? result.amountMinor : null;
    }
}
