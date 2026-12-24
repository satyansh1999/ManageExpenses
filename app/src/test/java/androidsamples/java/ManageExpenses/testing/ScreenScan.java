package androidsamples.java.ManageExpenses.testing;

import static org.junit.Assert.assertEquals;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.text.Layout;
import android.util.SparseIntArray;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import java.util.List;
import java.util.TreeSet;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.lock.PinPadView;

/**
 * Measures what is drawn: touch targets of 48dp, a text or description for everything that can be
 * tapped, and text with a contrast of 4.5:1 against the pixels around it.
 */
public final class ScreenScan {
    private final TreeSet<String> mProblems = new TreeSet<>();
    private FragmentActivity mActivity;
    private String mTheme;
    private List<String> mMayBeCutOff = List.of();

    /** @param theme what the next screens look like, for the report */
    public void setTheme(@NonNull String theme) {
        mTheme = theme;
    }

    /** For texts that are known to end with "…". */
    public void ignoreCutOff(@NonNull String... texts) {
        mMayBeCutOff = List.of(texts);
    }

    public void assertNoProblems() {
        assertEquals("", String.join("\n", mProblems));
    }

    /** Scans the activity, or the dialog or sheet on top of it. */
    public void scan(@NonNull FragmentActivity activity, @NonNull String name) {
        mActivity = activity;
        Screens.settle();
        View top = topDialog(activity.getSupportFragmentManager().getFragments());
        View window = top != null ? top : activity.getWindow().getDecorView();
        if (top == null) Screens.showBars(activity, 0);
        Bitmap bitmap = Bitmap.createBitmap(
            window.getWidth(), window.getHeight(), Bitmap.Config.ARGB_8888);
        window.draw(new Canvas(bitmap));
        scan(name, window, bitmap);
        bitmap.recycle();
    }

    private static View topDialog(List<Fragment> fragments) {
        View top = null;
        for (Fragment fragment : fragments) {
            if (fragment instanceof DialogFragment && ((DialogFragment) fragment).getDialog() != null
                && ((DialogFragment) fragment).getDialog().isShowing()) {
                top = ((DialogFragment) fragment).getDialog().getWindow().getDecorView();
            }
            View inside = topDialog(fragment.getChildFragmentManager().getFragments());
            if (inside != null) top = inside;
        }
        return top;
    }

    private void scan(String name, View view, Bitmap bitmap) {
        if (view.getVisibility() != View.VISIBLE) return;
        Rect visible = new Rect();
        boolean seen = view.getGlobalVisibleRect(visible);
        if (seen && view.isClickable() && view.isEnabled()
            && !(view instanceof PinPadView) // its keys are 48dp or larger
            && view.getId() != com.google.android.material.R.id.touch_outside
            && view.getId() != com.google.android.material.R.id.design_bottom_sheet) {
            float dp = view.getResources().getDisplayMetrics().density;
            if (view.getHeight() < 48 * dp - 1 || view.getWidth() < 48 * dp - 1) {
                mProblems.add("small: " + nameOf(view) + " " + Math.round(view.getWidth() / dp)
                    + "x" + Math.round(view.getHeight() / dp) + " on " + name);
            }
            if (!hasText(view)) mProblems.add("no description: " + nameOf(view) + " on " + name);
        }
        if (seen && view instanceof TextView && view.isEnabled()) checkText(name, (TextView) view,
            visible, bitmap);
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            scan(name, ((ViewGroup) view).getChildAt(i), bitmap);
        }
    }

    private void checkText(String name, TextView view, Rect visible, Bitmap bitmap) {
        CharSequence text = view.getText();
        if (text.length() == 0 || view.getAlpha() < 1) return;
        Layout layout = view.getLayout();
        if (!(view instanceof EditText) && !mMayBeCutOff.contains(text.toString())
            && layout != null && layout.getLineCount() > 0
            && layout.getEllipsisCount(layout.getLineCount() - 1) > 0) {
            mProblems.add("cut off: “" + text + "” " + nameOf(view) + " on " + name
                + (mTheme.startsWith("font") ? " " + mTheme : ""));
        }
        if (visible.height() < view.getHeight() || visible.width() < view.getWidth()) return;
        // What lies under the + button or a message can be scrolled away or comes back.
        for (int id : new int[] {R.id.add, com.google.android.material.R.id.snackbar_text}) {
            View above = view.getRootView().findViewById(id); // a sheet has messages of its own
            if (above == null) above = mActivity.findViewById(id);
            if (above != null && id != R.id.add) above = (View) above.getParent().getParent(); // all of it
            Rect covered = new Rect();
            if (above != null && above != view && above.getGlobalVisibleRect(covered)
                && Rect.intersects(covered, visible)) return;
        }
        SparseIntArray colours = new SparseIntArray();
        int background = 0;
        for (int x = Math.max(0, visible.left); x < Math.min(bitmap.getWidth(), visible.right); x += 3) {
            for (int y = Math.max(0, visible.top);
                y < Math.min(bitmap.getHeight(), visible.bottom); y += 3) {
                int pixel = bitmap.getPixel(x, y);
                colours.put(pixel, colours.get(pixel) + 1);
                if (colours.get(pixel) > colours.get(background)) background = pixel;
            }
        }
        ColorStateList list = view.getTextColors();
        int colour = list.getColorForState(view.getDrawableState(), list.getDefaultColor());
        if (Color.alpha(background) < 255) return;
        double contrast = ColorUtils.calculateContrast(
            ColorUtils.compositeColors(colour, background), background);
        if (contrast < 4.5) {
            mProblems.add(String.format(java.util.Locale.ROOT, "contrast %.2f: “%s” %s on %s, %s",
                contrast, text, nameOf(view), name, mTheme));
        }
    }

    private static boolean hasText(View view) {
        if (view.getVisibility() != View.VISIBLE) return false;
        if (view.getContentDescription() != null && view.getContentDescription().length() > 0) {
            return true;
        }
        if (view instanceof TextView && (((TextView) view).getText().length() > 0
            || view instanceof EditText)) return true;
        if (!(view instanceof ViewGroup)) return false;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            if (hasText(((ViewGroup) view).getChildAt(i))) return true;
        }
        return false;
    }

    private static String nameOf(View view) {
        String id = view.getId() == View.NO_ID ? "" : view.getId() >>> 24 == 0 ? ""
            : view.getResources().getResourceEntryName(view.getId());
        return view.getClass().getSimpleName() + "#" + id;
    }
}
