package androidsamples.java.ManageExpenses.ui.common;

import android.app.Dialog;
import android.os.Bundle;
import android.text.Layout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.view.OneShotPreDrawListener;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import androidsamples.java.ManageExpenses.R;

/** Asks before doing something. A fragment, so that the question survives a rotation. */
public class ConfirmDialog extends DialogFragment {
    private static final String ARG_KEY = "key";
    private static final String ARG_TITLE = "title";
    private static final String ARG_MESSAGE = "message";
    private static final String ARG_ACTION = "action";
    private static final String ARG_CANCEL = "cancel";
    private static final String ARG_DELETES = "deletes";
    private static final int MAX_TITLE_LINES = 6;

    /**
     * @param key names the question; pass the same one to {@link #onConfirmed}
     * @param message null if the title says it all
     * @param action label of the button that confirms
     */
    public static void ask(@NonNull Fragment screen, @NonNull String key, @NonNull String title,
                           @Nullable String message, @NonNull String action) {
        show(screen, key, title, message, action, R.string.cancel, false);
    }

    /** Asks whether to close an editor in which something has been changed. */
    public static void askToDiscard(@NonNull Fragment screen, @NonNull String key) {
        show(screen, key, screen.getString(R.string.discard_changes), null,
            screen.getString(R.string.discard), R.string.keep_editing, false);
    }

    /** The same, saying what would be lost. */
    public static void askToDiscard(@NonNull Fragment screen, @NonNull String key, @NonNull String title,
                                    @Nullable String message) {
        show(screen, key, title, message, screen.getString(R.string.discard), R.string.keep_editing,
            false);
    }

    /** As {@link #ask}, with the button in red. */
    public static void askToDelete(@NonNull Fragment screen, @NonNull String key, @NonNull String title,
                                   @NonNull String message, @NonNull String action) {
        show(screen, key, title, message, action, R.string.cancel, true);
    }

    private static void show(Fragment screen, String key, String title, @Nullable String message,
                             String action, @StringRes int cancel, boolean deletes) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(key) != null) return; // double tap
        Bundle args = new Bundle();
        args.putString(ARG_KEY, key);
        args.putString(ARG_TITLE, title);
        args.putString(ARG_MESSAGE, message);
        args.putString(ARG_ACTION, action);
        args.putInt(ARG_CANCEL, cancel);
        args.putBoolean(ARG_DELETES, deletes);
        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setArguments(args);
        dialog.showNow(fragments, key);
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    public static void onConfirmed(@NonNull Fragment screen, @NonNull String key,
                                   @NonNull Runnable action) {
        screen.getChildFragmentManager().setFragmentResultListener(
            key, screen.getViewLifecycleOwner(), (requestKey, result) -> action.run());
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Bundle args = requireArguments();
        int theme = args.getBoolean(ARG_DELETES)
            ? R.style.ThemeOverlay_ManageExpenses_Dialog_Delete : 0; // 0: the usual one
        return new MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(args.getString(ARG_TITLE))
            .setMessage(args.getString(ARG_MESSAGE))
            .setNegativeButton(args.getInt(ARG_CANCEL, R.string.cancel), null)
            .setPositiveButton(args.getString(ARG_ACTION), (dialog, which) ->
                getParentFragmentManager().setFragmentResult(args.getString(ARG_KEY), Bundle.EMPTY))
            .create();
    }

    @Override
    public void onStart() {
        super.onStart();
        TextView title = requireDialog().findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) OneShotPreDrawListener.add(title, () -> showWhole(title));
    }

    /** Two lines are too few for a long name in a large font, and the name is what matters. */
    private static void showWhole(TextView title) {
        Layout lines = title.getLayout();
        if (lines != null && lines.getEllipsisCount(lines.getLineCount() - 1) > 0) {
            title.setMaxLines(MAX_TITLE_LINES);
        }
    }
}
