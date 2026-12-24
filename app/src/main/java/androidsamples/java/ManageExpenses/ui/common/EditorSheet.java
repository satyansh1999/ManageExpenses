package androidsamples.java.ManageExpenses.ui.common;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.ui.editor.PartsSheet;

/**
 * A sheet with text fields. The sheet pads itself for the keyboard, which is why the window must
 * stay on "adjust resize".
 *
 * <p>An editor can have Back ask before it throws changes away: override {@link #guardsChanges} and
 * {@link #content}, and call {@link #rememberContent} once the fields show what there was at first.
 */
public abstract class EditorSheet extends BottomSheetDialogFragment {
    /** What {@link Calculator} understands. */
    private static final String AMOUNT_CHARACTERS = "0123456789.,+-*/()\u00D7\u00F7\u2212 ";
    private static final String FOCUSED = "focused_field";
    private static final String SELECTION_START = "selection_start";
    private static final String SELECTION_END = "selection_end";
    private static final String CONTENT_AT_START = "content_at_start";
    private static final String DISCARD_CHANGES = "discard_changes";

    private int mFocused = View.NO_ID;
    /** In the field with the focus; the same if it is only the cursor. */
    private int mSelectionStart;
    private int mSelectionEnd;
    /** Whether the sheet is opened now, and not brought back after a rotation. */
    private boolean mIsOpening;
    /** Null as long as nothing has moved. */
    @Nullable private SheetGrowth mGrowth;
    /** Null until there is anything to compare with. */
    @Nullable private ArrayList<String> mContentAtStart;

    /**
     * Whether the sheet covers the whole screen, at its full width and with its background, however
     * little is in it. The layout gets all the room between the status bar and the keyboard.
     */
    protected boolean fillsScreen() {
        return false;
    }

    /** Whether the user will certainly type, so that the keyboard may open with the sheet. */
    protected abstract boolean opensKeyboard();

    /**
     * The button on the screen below that has opened the sheet, if it was a button: the sheet grows out
     * of it, and shrinks back into it when it closes. Asked for both. Null to come from below.
     */
    @Nullable
    protected View opener() {
        return null;
    }

    /** The + of the screen below, or null, for {@link #opener}. */
    @Nullable
    protected final View addButton() {
        return requireActivity().findViewById(R.id.add);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        // A stray tap beside the sheet or a drag must not throw away what was typed.
        dialog.setCanceledOnTouchOutside(false);
        dialog.getBehavior().setDraggable(false);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        if (fillsScreen()) dialog.getBehavior().setMaxWidth(-1); // no limit
        if (guardsChanges()) {
            dialog.getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    onBack();
                }
            });
        }
        if (savedInstanceState == null) {
            mIsOpening = true;
            Objects.requireNonNull(dialog.getWindow()).setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | (opensKeyboard()
                    ? WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    : WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN));
        }
        return dialog;
    }

    /** Only now the dialog has its view. */
    private void fillScreen() {
        View sheet = requireDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet);
        ViewGroup.LayoutParams size = sheet.getLayoutParams();
        size.height = ViewGroup.LayoutParams.MATCH_PARENT;
        sheet.setLayoutParams(size);
        ViewCompat.setBackgroundTintList(sheet, ColorStateList.valueOf(
            MaterialColors.getColor(sheet, com.google.android.material.R.attr.colorSurface)));
    }

    // The dialog is hidden before its state is saved, and hiding takes the focus away. Without this
    // the field would not have it any more after a rotation or a visit to another app.

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            mFocused = savedInstanceState.getInt(FOCUSED, View.NO_ID);
            mSelectionStart = savedInstanceState.getInt(SELECTION_START, -1);
            mSelectionEnd = savedInstanceState.getInt(SELECTION_END, -1);
            mContentAtStart = savedInstanceState.getStringArrayList(CONTENT_AT_START);
        }
        if (!guardsChanges()) return;
        // Else the sheet would close by itself on the gesture of Android 13 and on "dismiss" of
        // TalkBack, without asking.
        setCancelable(false);
        getChildFragmentManager().setFragmentResultListener(
            DISCARD_CHANGES, this, (key, result) -> dismiss());
    }

    // Back

    /** Whether Back asks before it closes a sheet in which something has been changed. */
    protected boolean guardsChanges() {
        return false;
    }

    /**
     * All that the user can type and choose, as it is now. What changes by itself, such as a date that
     * follows the group, must be left out until the user has touched it.
     */
    @NonNull
    protected List<String> content() {
        return Collections.emptyList();
    }

    /** Whether a change is on its way to the database, after which the sheet closes by itself. */
    protected boolean isSaving() {
        return false;
    }

    /** From now on, anything else in {@link #content} is a change of the user. */
    protected final void rememberContent() {
        mContentAtStart = new ArrayList<>(content());
    }

    public final boolean isChanged() {
        return mContentAtStart != null && !mContentAtStart.equals(content());
    }

    /** What Back does. For a sheet with a button of its own that does the same. */
    public final void onBack() {
        if (isSaving()) return; // if that fails, what is typed must still be there
        if (isChanged()) askToDiscard(DISCARD_CHANGES);
        else dismiss();
    }

    /**
     * Asks whether to throw the changes away. Override it to say more exactly what would be lost.
     *
     * @param key for the {@link ConfirmDialog}; the sheet closes if the user agrees
     */
    protected void askToDiscard(@NonNull String key) {
        ConfirmDialog.askToDiscard(this, key);
    }

    /** Every way to close the sheet for good comes here, but not a rotation. */
    @Override
    public void dismiss() {
        // Not for a picture that nobody would see, such as below the lock screen.
        View opener = isResumed() && isOpen(this) ? opener() : null;
        if (opener != null) {
            if (mGrowth == null) mGrowth = new SheetGrowth((BottomSheetDialog) requireDialog());
            mGrowth.shrink(opener);
        }
        super.dismiss();
    }

    // Focus

    @Override
    public void onStart() {
        View opener = mIsOpening ? opener() : null;
        mIsOpening = false;
        if (opener != null) {
            mGrowth = new SheetGrowth((BottomSheetDialog) requireDialog());
            mGrowth.grow(opener, requireView());
        }
        super.onStart();
        if (fillsScreen()) fillScreen();
        View field = mFocused == View.NO_ID ? null : requireView().findViewById(mFocused);
        if (field != null) field.requestFocus();
        if (field instanceof EditText && mSelectionStart >= 0 && mSelectionEnd >= 0) {
            int length = ((EditText) field).length();
            ((EditText) field).setSelection(
                Math.min(mSelectionStart, length), Math.min(mSelectionEnd, length));
        }
        mFocused = View.NO_ID;
    }

    @Override
    public void onStop() {
        rememberFocus();
        super.onStop();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // Old versions of Android save before they stop. Newer ones have stopped and hidden the
        // dialog by now, and while a physical keyboard is used the first field then has the focus.
        if (mFocused == View.NO_ID) rememberFocus();
        outState.putInt(FOCUSED, mFocused);
        outState.putInt(SELECTION_START, mSelectionStart);
        outState.putInt(SELECTION_END, mSelectionEnd);
        outState.putStringArrayList(CONTENT_AT_START, mContentAtStart);
    }

    private void rememberFocus() {
        View focused = getView() == null ? null : getView().findFocus();
        if (focused == null) return;
        mFocused = focused.getId();
        boolean isField = focused instanceof EditText;
        mSelectionStart = isField ? ((EditText) focused).getSelectionStart() : -1;
        mSelectionEnd = isField ? ((EditText) focused).getSelectionEnd() : -1;
    }

    /**
     * Makes an error below the field scroll into view, which matters when the keyboard leaves little
     * room, and disappear as soon as the text changes.
     */
    public static void prepareForErrors(@NonNull TextInputLayout field) {
        // Repeated after every layout: the field gets its extra line only some frames after setError,
        // and in between it scrolls itself back to the cursor.
        field.addOnLayoutChangeListener((v, left, top, right, bottom,
                                         oldLeft, oldTop, oldRight, oldBottom) -> {
            if (field.getError() != null && field.hasFocus()) {
                field.post(() -> scrollToEnd(field));
            }
        });
        Objects.requireNonNull(field.getEditText()).addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                // Before the first layout it is a rotation that gives the text back, and the error too.
                if (field.isLaidOut()) field.setError(null);
            }
        });
    }

    /** The sheet that the user sees, or null. A question or picker may lie on top of it. */
    @Nullable
    protected static EditorSheet inFront(@NonNull FragmentActivity activity) {
        return inFront(activity.getSupportFragmentManager());
    }

    @Nullable
    private static EditorSheet inFront(FragmentManager fragments) {
        EditorSheet found = null;
        for (Fragment fragment : fragments.getFragments()) {
            if (!fragment.isAdded() || fragment.getView() == null) continue;
            if (fragment instanceof EditorSheet) found = (EditorSheet) fragment;
            EditorSheet inside = inFront(fragment.getChildFragmentManager());
            if (inside != null) found = inside;
        }
        return found;
    }

    /**
     * The editor or {@link PartsSheet} that covers the screen, or null. Leaves out one that is just
     * closing, unlike {@link #inFront}.
     */
    @Nullable
    protected static BottomSheetDialogFragment staysInFront(@NonNull FragmentActivity activity) {
        return staysInFront(activity.getSupportFragmentManager());
    }

    @Nullable
    private static BottomSheetDialogFragment staysInFront(FragmentManager fragments) {
        BottomSheetDialogFragment found = null;
        for (Fragment fragment : fragments.getFragments()) {
            if (!fragment.isAdded()) continue;
            if ((fragment instanceof EditorSheet || fragment instanceof PartsSheet)
                    && isOpen((BottomSheetDialogFragment) fragment)) {
                found = (BottomSheetDialogFragment) fragment;
            }
            BottomSheetDialogFragment inside = staysInFront(fragment.getChildFragmentManager());
            if (inside != null) found = inside;
        }
        return found;
    }

    /**
     * Whether the sheet has its window, also while the app is in the background. "Dismiss" takes the
     * window away at once, the fragment only later.
     */
    protected static boolean isOpen(@NonNull BottomSheetDialogFragment sheet) {
        return sheet.getView() != null && sheet.getView().getRootView().getParent() != null;
    }

    /** Lets the user type what {@link Calculator} understands, with the number keyboard. */
    public static void allowSums(@NonNull EditText field) {
        // The usual listener of a number field would drop a comma and the characters of a sum.
        field.setKeyListener(DigitsKeyListener.getInstance(AMOUNT_CHARACTERS));
        // "Signed" adds the minus on most keyboards.
        field.setRawInputType(InputType.TYPE_CLASS_NUMBER
            | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
    }

    /** Why this is not an amount, or null if it is one. */
    @Nullable
    public final String describeError(@NonNull Calculator.Result result) {
        return describeError(result, AppCurrency.get(requireContext()));
    }

    /** @param currency of the amount */
    @Nullable
    public final String describeError(@NonNull Calculator.Result result, @NonNull String currency) {
        switch (result.status) {
            case OK:
                return null;
            case EMPTY:
                return getString(R.string.amount_missing);
            case UNFINISHED:
                return getString(R.string.amount_unfinished);
            case DIVISION_BY_ZERO:
                return getString(R.string.amount_division_by_zero);
            case TOO_LARGE:
                return getString(R.string.amount_too_large,
                    Ui.formatAmount(requireContext(), Money.MAX_MINOR, currency));
            default:
                return getString(R.string.amount_invalid);
        }
    }

    /** Scrolls to the field with the cursor when the keyboard takes away room. */
    public static void keepFocusVisible(@NonNull View scrollView) {
        scrollView.addOnLayoutChangeListener((v, left, top, right, bottom,
                                              oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top < oldBottom - oldTop) {
                v.post(() -> {
                    View field = v.findFocus();
                    if (field == null) return;
                    Rect needed = new Rect(0, 0, field.getWidth(), field.getHeight());
                    // Of a long note at least the line with the cursor.
                    if (field.getHeight() > v.getHeight()) field.getFocusedRect(needed);
                    field.requestRectangleOnScreen(needed);
                });
            }
        });
    }

    public static void showError(@NonNull TextInputLayout field, @NonNull String error) {
        field.setError(error);
        field.requestFocus();
        scrollToEnd(field); // for when the error was there already
    }

    /** For anything but a text field: shows the error in a text with the style FieldError. */
    public static void showError(@NonNull TextView view, @Nullable String error) {
        view.setText(error);
        view.setVisibility(error == null ? View.GONE : View.VISIBLE);
        // Once it has its place.
        if (error != null) view.post(() -> scrollToEnd(view));
    }

    /** Puts the cursor in a field that has just appeared, and opens the keyboard. */
    public final void showKeyboard(@NonNull EditText field) {
        field.requestFocus();
        keyboard(field).show(WindowInsetsCompat.Type.ime());
    }

    protected final void hideKeyboard() {
        keyboard(requireView()).hide(WindowInsetsCompat.Type.ime());
    }

    /** Whether it takes room from the sheet now. One that floats does not. */
    protected final boolean isKeyboardOpen() {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(requireView());
        return insets != null && insets.getInsets(WindowInsetsCompat.Type.ime()).bottom > 0;
    }

    private WindowInsetsControllerCompat keyboard(View view) {
        return WindowCompat.getInsetsController(
            Objects.requireNonNull(requireDialog().getWindow()), view);
    }

    private static void scrollToEnd(View field) {
        field.requestRectangleOnScreen(
            new Rect(0, field.getHeight() - 1, field.getWidth(), field.getHeight()));
    }
}
