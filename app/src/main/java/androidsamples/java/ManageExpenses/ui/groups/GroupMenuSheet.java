package androidsamples.java.ManageExpenses.ui.groups;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.UUID;
import java.util.function.BiConsumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.databinding.SheetGroupMenuBinding;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.ui.common.PickerSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** What can be done with a group: after a long press on it, and in the toolbar of its screen. */
public class GroupMenuSheet extends BottomSheetDialogFragment {
    private static final String TAG = "group_menu";
    private static final String GROUP_ID = "group_id";
    private static final String ARG_NAME = "name";
    private static final String RESULT_ACTION = "action";
    private static final String CHOOSE_COMPARED = "compare_with";

    public enum Action { EDIT, COMPARE, DELETE }

    public static void show(@NonNull Fragment screen, @NonNull ExpenseGroup group) {
        show(screen, group.id, group.name);
    }

    public static void show(@NonNull Fragment screen, @NonNull UUID id, @NonNull String name) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return;
        Bundle args = new Bundle();
        args.putString(GROUP_ID, id.toString());
        args.putString(ARG_NAME, name);
        GroupMenuSheet sheet = new GroupMenuSheet();
        sheet.setArguments(args);
        sheet.showNow(fragments, TAG);
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    public static void onChosen(@NonNull Fragment screen, @NonNull BiConsumer<Action, UUID> action) {
        screen.getChildFragmentManager().setFragmentResultListener(TAG,
            screen.getViewLifecycleOwner(), (key, result) -> action.accept(
                Action.valueOf(result.getString(RESULT_ACTION)),
                UUID.fromString(result.getString(GROUP_ID))));
    }

    /** Asks what to compare the group with; see {@link #openComparison}. */
    public static void askToCompare(@NonNull Fragment screen, @NonNull UUID id) {
        PickerSheet.groups(CHOOSE_COMPARED).title(screen.getString(R.string.compare_choose_groups))
            .several(Comparison.MIN_GROUPS, Comparison.MAX_GROUPS).selected(id).show(screen);
    }

    /** Opens the comparison when the groups are chosen. Call from {@code onViewCreated}. */
    public static void openComparison(@NonNull Fragment screen) {
        PickerSheet.onPicked(screen, CHOOSE_COMPARED, picked -> {
            CompareChoice.setGroups(screen.requireContext(), picked.ids);
            Ui.openTab(screen, R.id.nav_compare, Bundle.EMPTY);
        });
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
        SheetGroupMenuBinding binding = SheetGroupMenuBinding.inflate(inflater, container, false);
        binding.heading.setText(requireArguments().getString(ARG_NAME));
        binding.editGroup.setOnClickListener(v -> choose(Action.EDIT));
        binding.compareGroup.setOnClickListener(v -> choose(Action.COMPARE));
        binding.deleteGroup.setOnClickListener(v -> choose(Action.DELETE));
        return binding.getRoot();
    }

    private void choose(Action action) {
        dismiss(); // first: what comes next may be another sheet
        Bundle result = new Bundle();
        result.putString(RESULT_ACTION, action.name());
        result.putString(GROUP_ID, requireArguments().getString(GROUP_ID));
        getParentFragmentManager().setFragmentResult(TAG, result);
    }
}
