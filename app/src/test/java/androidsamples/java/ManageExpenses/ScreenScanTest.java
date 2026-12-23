package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.net.Uri;
import android.text.Layout;
import android.util.SparseIntArray;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Opens all screens and measures what is drawn: touch targets of 48dp, a text or description for
 * everything that can be tapped, and text with a contrast of 4.5:1 against the pixels around it.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenScanTest {
    @Rule public final Screens screens = new Screens();

    private final TreeSet<String> mProblems = new TreeSet<>();
    private MainActivity mActivity;
    private String mTheme;

    @Before
    public void fillApp() {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        for (int month = 1; month <= 3; month++) {
            YearMonth ym = YearMonth.of(2025, month);
            UUID group = Await.<GroupResult>result(d -> repository.addMonthGroup(ym, d)).group.id;
            for (int i = 0; i < 6; i++) {
                Category category = i == 5 ? null : BuiltInLabels.CATEGORIES.get(i * 2);
                Expense expense = new Expense(UUID.randomUUID(), group, "Expense " + i,
                    LocalDate.of(2025, month, i + 1).atTime(12, 0), 1_000L * (i + month),
                    category == null ? null : category.id,
                    i == 4 ? null : BuiltInLabels.TYPES.get(i % 3).id);
                Await.<Boolean>result(d -> repository.addExpense(expense, d));
            }
        }
        UUID old = Screens.addGroup("Old");
        Await.<UndoToken>result(d -> repository.deleteGroup(old, d));
    }

    @Test
    public void navy() throws Exception {
        lightAndDark(ColourTheme.NAVY);
    }

    @Test
    public void indigo() throws Exception {
        lightAndDark(ColourTheme.INDIGO);
    }

    @Test
    public void nord() throws Exception {
        lightAndDark(ColourTheme.NORD);
    }

    @Test
    public void solarized() throws Exception {
        lightAndDark(ColourTheme.SOLARIZED);
    }

    @Test
    public void gruvbox() throws Exception {
        lightAndDark(ColourTheme.GRUVBOX);
    }

    @Test
    public void catppuccin() throws Exception {
        lightAndDark(ColourTheme.CATPPUCCIN);
    }

    @Test
    public void rosePine() throws Exception {
        lightAndDark(ColourTheme.ROSE_PINE);
    }

    @Test
    public void dracula() throws Exception {
        lightAndDark(ColourTheme.DRACULA);
    }

    /** Wallpaper is left out: its colours are the phone's. */
    private void lightAndDark(ColourTheme theme) throws Exception {
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(theme, mode);
            mTheme = theme + " " + mode;
            allScreens();
        }
        assertEquals("", String.join("\n", mProblems));
    }

    @Test
    public void overflowButton_isWideEnough() {
        mActivity = Screens.open();
        row("Mar 2025").performClick();
        waitForRow("Expense 1");
        row("Expense 1").performLongClick();
        Screens.settle();
        View button = overflowIn(mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar));
        float dp = button.getResources().getDisplayMetrics().density;
        assertEquals(48, button.getWidth() / dp, 0.5);
    }

    private static View overflowIn(View view) {
        if (view.getClass().getSimpleName().equals("OverflowMenuButton")) return view;
        if (!(view instanceof ViewGroup)) return null;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            View found = overflowIn(((ViewGroup) view).getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    @Test
    public void largeFont_andLandscape() throws Exception {
        for (String size : new String[] {Screens.PHONE, Screens.LANDSCAPE}) {
            RuntimeEnvironment.setQualifiers(size);
            RuntimeEnvironment.setFontScale(2);
            mTheme = "font 2 " + size;
            allScreens();
        }
        assertEquals("", String.join("\n", mProblems));
    }

    private void allScreens() throws Exception {
        mActivity = Screens.open();
        waitForRow("Jan 2025");
        scan("groups");
        mActivity.findViewById(R.id.add).performClick();
        waitUntilReady();
        scan("month group");
        view(R.id.kind_custom).performClick();
        view(R.id.save).performClick();
        waitUntilReady();
        scan("custom group");
        back();

        row("Mar 2025").performClick();
        waitForRow("Expense 1");
        scan("expenses");
        mActivity.findViewById(R.id.add).performClick();
        waitUntilReady();
        view(R.id.save).performClick();
        scan("expense, errors");
        view(R.id.amount).requestFocus();
        ((TextView) view(R.id.amount)).setText("1+2");
        scan("expense, sum");
        view(R.id.category).performClick();
        Taps.rowIn(Taps.dialogOf(screen()).requireView(), R.id.choices, "Food");
        scan("category picker");
        back();
        row("Expense 1").performClick();
        waitUntilReady();
        scan("existing expense");
        view(R.id.delete).performClick();
        scan("delete question");
        back();
        row("Expense 1").performLongClick();
        scan("selection");
        new ViewModelProvider(screen()).get(ExpenseSelection.State.class)
            .set(Collections.emptySet());
        Ui.showMessage(mActivity, "Deleted", 10_000, R.string.undo, () -> {});
        scan("message");
        Ui.dismissMessage(mActivity);
        Screens.settle();

        for (CompareChoice.View kind : CompareChoice.View.values()) {
            CompareChoice.setView(mActivity, kind);
        }
        Ui.openTab(screen(), R.id.nav_compare, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.view_types).isShown());
        for (CompareChoice.View kind : CompareChoice.View.values()) {
            mActivity.findViewById(kind.chip).performClick();
            Screens.settle();
            scan("compare " + kind);
        }

        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.settle();
        scan("search, empty");
        ((TextView) mActivity.findViewById(R.id.text)).setText("e");
        new ViewModelProvider(screen()).get(SearchViewModel.class).setFilter(
            SearchFilter.ALL.withText("e").withAmounts(1L, 5_000L));
        waitForRow("Expense 1");
        scan("search, results");
        mActivity.findViewById(R.id.filter).performClick();
        View sheet = Taps.dialogOf(screen()).requireView();
        Screens.waitUntil(() -> Taps.find(sheet.findViewById(R.id.categories), "Food") != null);
        Taps.find(sheet.findViewById(R.id.categories), "Food").performClick();
        Taps.find(sheet.findViewById(R.id.types), "Need").performClick();
        scan("filter");
        ((DialogFragment) Taps.dialogOf(screen())).dismiss();
        Screens.settle();

        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        File file = new File(ApplicationProvider.getApplicationContext().getCacheDir(), "in.csv");
        Files.write(file.toPath(), "Group,Date,Amount,Description\nFood,someday,1,Tea\n"
            .getBytes(StandardCharsets.UTF_8));
        new ViewModelProvider(mActivity).get(TransferViewModel.class).importCsv(Uri.fromFile(file));
        Screens.waitUntil(() -> mActivity.findViewById(R.id.unreadable_rows).isShown());
        Taps.message(mActivity);
        Ui.dismissMessage(mActivity);
        Screens.settle();
        scan("settings");
        mActivity.findViewById(R.id.colour_theme).performClick();
        scan("colour themes");
        ((DialogFragment) Taps.dialogOf(screen())).dismiss();
        Screens.settle();
        mActivity.findViewById(R.id.mode).performClick();
        scan("mode");
        ((DialogFragment) Taps.dialogOf(screen())).dismiss();
        Screens.settle();
        mActivity.findViewById(R.id.unreadable_rows).performClick();
        waitForRow("Line 2");
        scan("unreadable rows");
        row("Line 2").findViewById(R.id.keep).performClick();
        waitUntilReady();
        view(R.id.save).performClick();
        scan("import row");
        back();
        back();
        mActivity.findViewById(R.id.trash).performClick();
        waitForRow("Old");
        scan("trash");
        back();
        mActivity.findViewById(R.id.categories).performClick();
        waitForRow("Food");
        scan("categories");
        row("Food").performClick();
        waitUntilReady();
        scan("category editor");
        back();
        Screens.close();
    }

    // Measuring

    private void scan(String name) {
        Screens.settle();
        List<Fragment> fragments = mActivity.getSupportFragmentManager().getFragments();
        View top = topDialog(fragments);
        View window = top != null ? top : mActivity.getWindow().getDecorView();
        if (top == null) Screens.showBars(mActivity, 0);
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
        // Part of AppCompat, and the same in every theme: see overflowButton_isWideEnough.
        boolean overflow = view.getClass().getSimpleName().equals("OverflowMenuButton");
        if (seen && !overflow && view.isClickable() && view.isEnabled()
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
        if (!(view instanceof EditText) && layout != null && layout.getLineCount() > 0
            && layout.getEllipsisCount(layout.getLineCount() - 1) > 0) {
            mProblems.add("cut off: “" + text + "” " + nameOf(view) + " on " + name
                + (mTheme.startsWith("font") ? " " + mTheme : ""));
        }
        if (visible.height() < view.getHeight() || visible.width() < view.getWidth()) return;
        // What lies under the + button or a message can be scrolled away or comes back.
        for (int id : new int[] {R.id.add, com.google.android.material.R.id.snackbar_text}) {
            View above = mActivity.findViewById(id);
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

    // Helpers

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View list() {
        return screen().requireView();
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private void waitForRow(String text) {
        row(text);
    }

    /** Scrolls to it: with a large font on a low screen few rows are there at a time. */
    private View row(String text) {
        View[] found = new View[1];
        int[] position = new int[1];
        Screens.waitUntil(() -> {
            RecyclerView rows = list().findViewById(R.id.list);
            if (rows == null || rows.getAdapter() == null) return false;
            for (int i = 0; i < rows.getChildCount(); i++) {
                if (Taps.find(rows.getChildAt(i), text) != null) found[0] = rows.getChildAt(i);
            }
            int count = rows.getAdapter().getItemCount();
            if (found[0] == null && count > 0) rows.scrollToPosition(position[0]++ % count);
            return found[0] != null;
        });
        return found[0];
    }

    private void waitUntilReady() {
        Screens.waitUntil(() -> screen() instanceof DialogFragment && view(R.id.save).isEnabled());
    }

    private void back() {
        Screens.navigation(mActivity).popBackStack();
        Screens.settle();
    }
}
