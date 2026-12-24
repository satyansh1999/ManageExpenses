package androidsamples.java.ManageExpenses.ui.settings;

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
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.SheetRateBinding;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyFields;

/** Asks what one unit of a currency is worth: to keep the rate, or to make it the app's currency. */
public class RateSheet extends EditorSheet {
    private static final String TAG = "rate";
    private static final String ARG_CURRENCY = "currency";
    private static final String ARG_MAIN = "main";
    private static final String ARG_RATE = "rate";
    private static final String ARG_CHANGES_MAIN = "changes_main";

    private SheetRateBinding mBinding;

    /**
     * @param changesMain whether the currency becomes that of the app; else only its rate is saved
     */
    static void show(@NonNull Fragment screen, @NonNull Rates rates, @NonNull String currency,
                     boolean changesMain) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return; // double tap
        Bundle args = new Bundle();
        args.putString(ARG_CURRENCY, currency);
        args.putString(ARG_MAIN, rates.main);
        args.putString(ARG_RATE, rates.readable(currency));
        args.putBoolean(ARG_CHANGES_MAIN, changesMain);
        RateSheet sheet = new RateSheet();
        sheet.setArguments(args);
        sheet.showNow(fragments, TAG);
    }

    @Override
    protected boolean opensKeyboard() {
        return true;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetRateBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle args = requireArguments();
        String currency = args.getString(ARG_CURRENCY, "");
        String main = args.getString(ARG_MAIN, "");
        boolean changesMain = args.getBoolean(ARG_CHANGES_MAIN);
        String name = Currencies.name(requireContext(), currency);
        mBinding.heading.setText(name);
        mBinding.hint.setText(getString(
            changesMain ? R.string.currency_change_hint : R.string.rate_change_hint, name));
        mBinding.rateLayout.setHint(getString(R.string.rate_field, currency, main));
        prepareForErrors(mBinding.rateLayout);
        CurrencyFields.prepareRateField(mBinding.rate);
        if (savedInstanceState == null) {
            mBinding.rate.setText(args.getString(ARG_RATE));
            mBinding.rate.selectAll();
            mBinding.rate.requestFocus();
        }
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.buttons.save.setOnClickListener(v -> save(currency, changesMain));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void save(String currency, boolean changesMain) {
        String text = Objects.requireNonNull(mBinding.rate.getText()).toString();
        String rate = Rates.parseTyped(text);
        if (rate == null) {
            showError(mBinding.rateLayout, getString(
                text.trim().isEmpty() ? R.string.rate_needed : R.string.rate_invalid));
            return;
        }
        mBinding.buttons.save.setEnabled(false);
        ExpenseRepository.Callback<Boolean> callback = new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(Boolean done) {
                if (isAdded()) dismissAllowingStateLoss();
            }

            @Override
            public void onError(@NonNull Exception error) {
                if (mBinding != null) mBinding.buttons.save.setEnabled(true);
            }
        };
        ExpenseRepository repository = ExpenseRepository.getInstance();
        if (changesMain) {
            // The digits that the field does not show must not get lost if the user has kept it.
            repository.changeCurrency(currency,
                text.equals(requireArguments().getString(ARG_RATE)) ? null : rate, callback);
        } else {
            repository.saveRate(currency, rate, callback);
        }
    }
}
