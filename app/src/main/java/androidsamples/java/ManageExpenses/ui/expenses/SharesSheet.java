package androidsamples.java.ManageExpenses.ui.expenses;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.databinding.ItemShareBinding;
import androidsamples.java.ManageExpenses.databinding.SheetSharesBinding;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.insights.GroupShares;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.compare.CompareAdapter;
import androidsamples.java.ManageExpenses.ui.motion.MovingRows;

/**
 * What the expenses in the list of a screen were spent on, by category and by type. Opened by a
 * {@link SharesBar}. A tap on a row chooses it.
 */
public class SharesSheet extends BottomSheetDialogFragment {
    private static final String TAG = "shares";
    private static final String RESULT_IS_TYPE = "is_type";
    private static final String RESULT_ID = "id";

    /** The screen that opens this sheet. */
    public interface Source {
        /** @param onShown receives the expenses that the filters let through, at once if loaded */
        void observeShown(@NonNull LifecycleOwner owner,
                          @NonNull Consumer<List<ExpenseItem>> onShown);
    }

    private SheetSharesBinding mBinding;
    private MovingRows<ItemShareBinding> mCategories;
    private MovingRows<ItemShareBinding> mTypes;

    static <F extends Fragment & Source> void show(@NonNull F screen) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) == null) new SharesSheet().showNow(fragments, TAG);
    }

    /**
     * Call from {@code onViewCreated}, so that it is set again after a rotation.
     *
     * @param onCategory receives a {@link Comparison.Part#filterId}
     * @param onType the same for a type
     */
    static void onChosen(@NonNull Fragment screen, @NonNull Consumer<UUID> onCategory,
                         @NonNull Consumer<UUID> onType) {
        screen.getChildFragmentManager().setFragmentResultListener(TAG,
            screen.getViewLifecycleOwner(), (key, result) ->
                (result.getBoolean(RESULT_IS_TYPE) ? onType : onCategory).accept(
                    UUID.fromString(result.getString(RESULT_ID))));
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
        mBinding = SheetSharesBinding.inflate(inflater, container, false);
        mCategories = new MovingRows<>(mBinding.categories, row -> new View[] {row.getRoot()});
        mTypes = new MovingRows<>(mBinding.types, row -> new View[] {row.getRoot()});
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        ((Source) requireParentFragment()).observeShown(
            getViewLifecycleOwner(), items -> show(GroupShares.of(items)));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
        mCategories = null;
        mTypes = null;
    }

    private void show(GroupShares shares) {
        boolean belowZero = showRows(mCategories, shares.categories, false);
        belowZero |= showRows(mTypes, shares.types, true);
        // For those who do not use types it would only say "Not set".
        boolean hasTypes = !shares.types.isEmpty() && shares.types.get(0).id != null;
        mBinding.typesHeading.setVisibility(hasTypes ? View.VISIBLE : View.GONE);
        mBinding.types.setVisibility(hasTypes ? View.VISIBLE : View.GONE);
        mBinding.belowZero.setVisibility(belowZero ? View.VISIBLE : View.GONE);
    }

    /** @return whether any of them is below zero and therefore has no share */
    private boolean showRows(MovingRows<ItemShareBinding> rows, List<Comparison.Part> parts,
                             boolean areTypes) {
        Context context = requireContext();
        List<UUID> keys = new ArrayList<>();
        for (Comparison.Part part : parts) keys.add(part.filterId());
        ViewGroup parent = areTypes ? mBinding.types : mBinding.categories;
        List<ItemShareBinding> shown = rows.show(keys, joins ->
            ItemShareBinding.inflate(getLayoutInflater(), parent, true));
        boolean belowZero = false;
        for (int i = 0; i < shown.size(); i++) {
            Comparison.Part part = parts.get(i);
            ItemShareBinding row = shown.get(i);
            if (part.id == null) {
                row.icon.showNotSet();
            } else if (areTypes) {
                row.icon.showType(CategoryLook.Colour.of(part.colour));
            } else {
                row.icon.show(CategoryLook.Icon.of(part.icon), CategoryLook.Colour.of(part.colour));
            }
            String name = CompareAdapter.nameOf(context, part);
            row.name.setText(part.total < 0 ? name
                : context.getString(R.string.compare_share, name, part.percents[0]));
            row.amount.setText(Ui.formatAmount(context, part.total));
            belowZero |= part.total < 0;
            row.getRoot().setOnClickListener(v -> choose(part.filterId(), areTypes));
            ViewCompat.replaceAccessibilityAction(row.getRoot(),
                AccessibilityActionCompat.ACTION_CLICK, getString(R.string.show_expenses), null);
        }
        return belowZero;
    }

    private void choose(UUID id, boolean isType) {
        dismiss();
        Bundle result = new Bundle();
        result.putBoolean(RESULT_IS_TYPE, isType);
        result.putString(RESULT_ID, id.toString());
        getParentFragmentManager().setFragmentResult(TAG, result);
    }
}
