package androidsamples.java.ManageExpenses.ui.expenses;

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

import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.LabelChange;
import androidsamples.java.ManageExpenses.databinding.SheetLabelsBinding;
import androidsamples.java.ManageExpenses.ui.editor.LabelChoice;
import androidsamples.java.ManageExpenses.ui.editor.LabelFields;

/** Asks for the category, the type or both of several expenses. Either can stay as it is. */
public class LabelsSheet extends BottomSheetDialogFragment {
    private static final String ARG_KEY = "key";
    private static final String ARG_COUNT = "count";
    private static final String ARG_TYPES_ARE_SET = "types_are_set";
    private static final String CHOICE = "choice";

    private LabelChoice mChoice;

    /**
     * @param key names the question; pass the same one to {@link #onChosen}
     * @param count number of expenses, to tell the user
     * @param typesAreSet whether any of them has a type; see {@link LabelChoice#forSeveral}
     */
    static void show(@NonNull Fragment screen, @NonNull String key, int count, boolean typesAreSet) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(key) != null) return; // double tap
        Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        args.putInt(ARG_COUNT, count);
        args.putBoolean(ARG_TYPES_ARE_SET, typesAreSet);
        LabelsSheet sheet = new LabelsSheet();
        sheet.setArguments(args);
        sheet.showNow(fragments, key);
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    static void onChosen(@NonNull Fragment screen, @NonNull String key,
                         @NonNull Consumer<LabelChange> action) {
        screen.getChildFragmentManager().setFragmentResultListener(key,
            screen.getViewLifecycleOwner(),
            (requestKey, result) -> action.accept(new LabelChoice(result).toChange()));
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle saved = savedInstanceState == null ? null : savedInstanceState.getBundle(CHOICE);
        mChoice = saved != null ? new LabelChoice(saved)
            : LabelChoice.forSeveral(requireArguments().getBoolean(ARG_TYPES_ARE_SET));
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBundle(CHOICE, mChoice.toBundle());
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
        return SheetLabelsBinding.inflate(inflater, container, false).getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        SheetLabelsBinding binding = SheetLabelsBinding.bind(view);
        int count = requireArguments().getInt(ARG_COUNT);
        binding.hint.setText(
            getResources().getQuantityString(R.plurals.set_labels_hint, count, count));
        Runnable showWhetherItChangesAnything =
            () -> binding.buttons.save.setEnabled(!mChoice.toChange().isNone());
        new LabelFields(this, binding.labels.category, binding.labels.type, false, mChoice,
             showWhetherItChangesAnything);
        showWhetherItChangesAnything.run();
        binding.buttons.cancel.setOnClickListener(v -> dismiss());
        binding.buttons.save.setOnClickListener(v -> {
            v.setEnabled(false); // double tap
            getParentFragmentManager().setFragmentResult(
                requireArguments().getString(ARG_KEY, ""), mChoice.toBundle());
            dismiss();
        });
    }
}
