package androidsamples.java.ManageExpenses.ui.common;

import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.function.IntConsumer;

import androidsamples.java.ManageExpenses.R;

/** Lets the user choose one of a few options. A fragment, so that it survives a rotation. */
public class ChoiceDialog extends DialogFragment {
    private static final String ARG_KEY = "key";
    private static final String ARG_TITLE = "title";
    private static final String ARG_OPTIONS = "options";
    private static final String ARG_CURRENT = "current";
    private static final String RESULT_INDEX = "index";

    /** @param key names the question; pass the same one to {@link #onChosen} */
    public static void ask(@NonNull Fragment screen, @NonNull String key, @NonNull String title,
                           @NonNull String[] options, int current) {
        show(screen, key, title, options, current);
    }

    /** As {@link #ask}, for things to do instead of values: without a mark at the current one. */
    public static void askWhatToDo(@NonNull Fragment screen, @NonNull String key, @NonNull String title,
                                   @NonNull String[] options) {
        show(screen, key, title, options, null);
    }

    private static void show(Fragment screen, String key, String title, String[] options,
                             @Nullable Integer current) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(key) != null) return; // double tap
        Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        args.putString(ARG_TITLE, title);
        args.putStringArray(ARG_OPTIONS, options);
        if (current != null) args.putInt(ARG_CURRENT, current);
        ChoiceDialog dialog = new ChoiceDialog();
        dialog.setArguments(args);
        dialog.showNow(fragments, key);
    }

    /**
     * Call from {@code onViewCreated}, so that it is set again after a rotation.
     *
     * @param action receives the index of the option
     */
    public static void onChosen(@NonNull Fragment screen, @NonNull String key,
                                @NonNull IntConsumer action) {
        screen.getChildFragmentManager().setFragmentResultListener(key,
            screen.getViewLifecycleOwner(),
            (requestKey, result) -> action.accept(result.getInt(RESULT_INDEX)));
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Bundle args = requireArguments();
        String[] options = args.getStringArray(ARG_OPTIONS);
        DialogInterface.OnClickListener onChosen = (dialog, which) -> {
            dismiss();
            Bundle result = new Bundle();
            result.putInt(RESULT_INDEX, which);
            getParentFragmentManager().setFragmentResult(args.getString(ARG_KEY), result);
        };
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
            .setTitle(args.getString(ARG_TITLE))
            .setNegativeButton(R.string.cancel, null);
        if (args.containsKey(ARG_CURRENT)) {
            builder.setSingleChoiceItems(options, args.getInt(ARG_CURRENT), onChosen);
        } else {
            builder.setItems(options, onChosen);
        }
        return builder.create();
    }
}
