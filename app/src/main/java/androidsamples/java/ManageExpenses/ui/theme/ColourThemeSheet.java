package androidsamples.java.ManageExpenses.ui.theme;

import android.app.Dialog;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import androidsamples.java.ManageExpenses.databinding.ItemColourThemeBinding;
import androidsamples.java.ManageExpenses.databinding.SheetColourThemeBinding;

/** Lets the user choose a colour theme, with a preview of each. */
public class ColourThemeSheet extends BottomSheetDialogFragment {
    private static final String TAG = "colour_theme";

    public static void show(@NonNull Fragment screen) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return; // double tap
        new ColourThemeSheet().showNow(fragments, TAG);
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
        SheetColourThemeBinding binding =
            SheetColourThemeBinding.inflate(inflater, container, false);
        ColourTheme current = ThemePrefs.colourTheme(requireContext());
        for (ColourTheme theme : ColourTheme.available(Build.VERSION.SDK_INT)) {
            ItemColourThemeBinding row =
                ItemColourThemeBinding.inflate(inflater, binding.themes, true);
            row.swatch.setColours(ThemePrefs.themed(requireContext(), theme));
            row.name.setText(theme.label);
            row.hint.setText(theme.hint);
            row.radio.setChecked(theme == current);
            readAsRadioButton(row.getRoot(), theme == current);
            row.getRoot().setOnClickListener(v -> choose(theme));
        }
        return binding.getRoot();
    }

    /** TalkBack then reads the row as one thing, for example "Nord, Cool arctic blues, checked". */
    private static void readAsRadioButton(View row, boolean checked) {
        ViewCompat.setAccessibilityDelegate(row, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(
                @NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(RadioButton.class.getName());
                info.setCheckable(true);
                info.setChecked(checked);
            }
        });
    }

    private void choose(ColourTheme theme) {
        FragmentActivity activity = requireActivity();
        boolean changed = theme != ThemePrefs.colourTheme(activity);
        dismiss();
        if (!changed) return;
        ThemePrefs.setColourTheme(activity, theme);
        // Later, when the sheet is gone. Otherwise the new activity would show it again.
        activity.getWindow().getDecorView().post(activity::recreate);
    }
}
