package androidsamples.java.ManageExpenses.ui.editor;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.fragment.DialogFragmentNavigator;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.SheetPartsBinding;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseAdapter;

/**
 * All parts of a split that are not in the trash, in whatever group, and what they come to. Opened by
 * the editor of one of them. A tap on another part opens it in an editor on top, so that nothing typed
 * in the one below is lost; closing that leads back to this sheet, which follows every change.
 */
public class PartsSheet extends BottomSheetDialogFragment {
    private static final String TAG = "parts";
    private static final String ARG_SPLIT = "split";
    private static final String ARG_EXPENSE = "expense";

    private SheetPartsBinding mBinding;

    /**
     * Does nothing if the sheet is open already, as after a double tap.
     *
     * @param splitId the {@link Expense#splitId} of the parts
     * @param expenseId the part that the user comes from
     */
    public static void show(@NonNull Fragment screen, @NonNull UUID splitId, @NonNull UUID expenseId) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return;
        Bundle args = new Bundle();
        args.putString(ARG_SPLIT, splitId.toString());
        args.putString(ARG_EXPENSE, expenseId.toString());
        PartsSheet sheet = new PartsSheet();
        sheet.setArguments(args);
        sheet.showNow(fragments, TAG);
    }

    /** What the parts come to: in their currency if all have the same one, else in that of the app. */
    @NonNull
    public static String describeSum(@NonNull Context context, @NonNull List<ExpenseItem> parts) {
        long sum = 0;
        long mainSum = 0;
        String currency = null;
        boolean isSame = true;
        for (ExpenseItem part : parts) {
            sum += part.expense.amountMinor;
            mainSum += part.expense.mainMinor;
            isSame &= currency == null || currency.equals(part.expense.currency);
            currency = part.expense.currency;
        }
        return isSame && currency != null ? Ui.formatAmount(context, sum, currency)
            : Ui.formatAmount(context, mainSum);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetPartsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        UUID expenseId = UUID.fromString(requireArguments().getString(ARG_EXPENSE));
        ExpenseAdapter adapter = new ExpenseAdapter(true, part -> {
            if (part.expense.id.equals(expenseId)) dismiss();
            else open(part.expense);
        });
        adapter.setThisExpense(expenseId);
        adapter.observeTags(getViewLifecycleOwner());
        mBinding.parts.setAdapter(adapter);
        ExpenseRepository.getInstance()
            .getParts(UUID.fromString(requireArguments().getString(ARG_SPLIT)))
            .observe(getViewLifecycleOwner(), parts -> {
                // The others were deleted meanwhile: what is left is an expense like any other.
                if (parts.size() < 2) {
                    dismiss();
                    return;
                }
                mBinding.sum.setText(describeSum(requireContext(), parts));
                Ui.showList(mBinding.parts, adapter, parts);
            });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void open(Expense part) {
        if (isBelowAnotherEditor()) return;
        Ui.navigate(this, NavGraphDirections.editExpense(part.groupId).setExpenseId(part.id));
    }

    /**
     * Whether a part has just been opened, by the first tap of a double tap. {@link Ui#navigate} cannot
     * tell, because what is in front is an editor, just like the screen of this sheet.
     */
    private boolean isBelowAnotherEditor() {
        NavBackStackEntry front =
            NavHostFragment.findNavController(this).getCurrentBackStackEntry();
        // The tag of a dialog is the id of its entry.
        return front != null && front.getDestination() instanceof DialogFragmentNavigator.Destination
            && !front.getId().equals(requireParentFragment().getTag());
    }
}
