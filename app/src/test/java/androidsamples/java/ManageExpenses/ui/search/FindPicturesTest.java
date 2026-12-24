package androidsamples.java.ManageExpenses.ui.search;

import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.charts.DayChartView;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.compare.CompareAdapter;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Draws the tabs Compare and Search to app/build/screens/find_*.png; see ScreenPicturesTest. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FindPicturesTest {
    @Rule public final Screens screens = new Screens();

    private final Random mRandom = new Random(7);
    private final List<UUID> mGroups = new ArrayList<>();
    private MainActivity mActivity;

    private UUID addMonth(int number) {
        YearMonth month = YearMonth.of(2025, 1).plusMonths(number - 1);
        GroupResult result = Await.result(callback ->
            ExpenseRepository.getInstance().addMonthGroup(month, callback));
        mGroups.add(result.group.id);
        return result.group.id;
    }

    private void add(UUID group, String title, LocalDateTime date, long amount, int category,
                     UUID type) {
        Boolean saved = Await.result(callback -> ExpenseRepository.getInstance().addExpense(
            new Expense(UUID.randomUUID(), group, title, date, amount,
                category < 0 ? null : BuiltInLabels.CATEGORIES.get(category).id, type), callback));
        assertTrue(saved);
    }

    /** Some expenses in every one of the last months of 2025. */
    private void addMonths(int count, int expenses) {
        UUID[] types = {BuiltInLabels.NEED, BuiltInLabels.WANT, BuiltInLabels.TYPES.get(2).id, null};
        for (int m = 13 - count; m <= 12; m++) {
            UUID group = addMonth(m);
            int days = YearMonth.of(2025, m).lengthOfMonth();
            for (int i = 0; i < expenses; i++) {
                int category = mRandom.nextInt(7) - 1;
                add(group, "Expense " + i, LocalDateTime.of(2025, m,
                    1 + mRandom.nextInt(days), 12, 0), 5_000 + mRandom.nextInt(900_000), category,
                    types[mRandom.nextInt(4)]);
            }
        }
    }

    private void addDifficultGroups() {
        UUID trip = Screens.addGroup("Goa trip with everyone from the office and their families");
        UUID refunds = Screens.addGroup("Refunds");
        UUID empty = Screens.addGroup("Nothing yet");
        LocalDateTime day = LocalDateTime.of(2025, 5, 5, 12, 0);
        add(trip, "Flat", day, Money.MAX_STORED_MINOR, 3, BuiltInLabels.NEED);
        add(trip, "Lunch", day, 125_000, 0, BuiltInLabels.WANT);
        add(refunds, "Deposit", day, -300_000_000_000L, 3, BuiltInLabels.NEED);
        add(refunds, "Lunch", day, 90_000, 0, BuiltInLabels.WANT);
        mGroups.addAll(Arrays.asList(trip, refunds, empty));
    }

    @Test
    public void light() {
        addMonths(3, 25);
        compare("light_");
        search("light_");
    }

    @Test
    public void dark() {
        addMonths(3, 25);
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        compare("dark_");
        search("dark_");
    }

    @Test
    public void twelveMonths() {
        addMonths(12, 9);
        CompareChoice.setGroups(RuntimeEnvironment.getApplication(), mGroups);
        for (ColourTheme theme : new ColourTheme[] {ColourTheme.SOLARIZED, ColourTheme.DRACULA}) {
            Screens.use(theme, theme == ColourTheme.DRACULA
                ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            compare("twelve_" + theme.key + "_");
            Screens.close();
        }
    }

    @Test
    public void difficultAmounts() {
        addDifficultGroups();
        compare("difficult_");
    }

    @Test
    public void difficultAmounts_inTheLargestFont() {
        addDifficultGroups();
        RuntimeEnvironment.setFontScale(2);
        compare("difficult_large_font_");
    }

    @Test
    public void largestFont() {
        addMonths(3, 25);
        RuntimeEnvironment.setFontScale(2);
        compare("large_font_");
        search("large_font_");
    }

    @Test
    public void largestFont_twelveMonths() {
        addMonths(12, 9);
        CompareChoice.setGroups(RuntimeEnvironment.getApplication(), mGroups);
        RuntimeEnvironment.setFontScale(2);
        compare("twelve_large_font_");
    }

    @Test
    public void landscape() {
        addMonths(3, 25);
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        compare("landscape_");
        search("landscape_");
    }

    private void compare(String prefix) {
        String name = "find_" + prefix;
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_compare, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.groups).isShown()
            && list().getChildCount() > 0);
        for (CompareChoice.View view : CompareChoice.View.values()) {
            View chip = mActivity.findViewById(view.chip);
            if (chip.getVisibility() != View.VISIBLE) continue;
            chip.performClick();
            Screens.picture(mActivity, name + view.key);
            whole(name + view.key + "_whole");
            if (view == CompareChoice.View.DAYS) {
                ((DayChartView) mActivity.findViewById(R.id.chart)).requestFocus();
                mActivity.findViewById(R.id.chart).dispatchKeyEvent(new KeyEvent(
                    KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT));
                for (int i = 0; i < 14; i++) {
                    mActivity.findViewById(R.id.chart).dispatchKeyEvent(new KeyEvent(
                        KeyEvent.ACTION_DOWN,
                        KeyEvent.KEYCODE_DPAD_LEFT));
                }
                whole(name + view.key + "_chosen_day");
            }
        }
        mActivity.findViewById(R.id.groups).performClick();
        Screens.waitUntil(() -> sheet().requireView().findViewById(R.id.done).isEnabled());
        Screens.picture(mActivity, name + "choose_groups");
        sheet().dismiss();
        Screens.settle();
    }

    /** All cards at once, also those that the screen has no room for. */
    private void whole(String name) {
        RecyclerView list = list();
        CompareAdapter adapter = (CompareAdapter) list.getAdapter();
        android.widget.LinearLayout all = new android.widget.LinearLayout(mActivity);
        all.setOrientation(android.widget.LinearLayout.VERTICAL);
        all.setBackgroundColor(com.google.android.material.color.MaterialColors.getColor(
            list, com.google.android.material.R.attr.colorSurface));
        for (int i = 0; i < Math.min(4, adapter.getItemCount()); i++) {
            CompareAdapter.Holder holder = adapter.createViewHolder(all, adapter.getItemViewType(i));
            adapter.onBindViewHolder(holder, i);
            all.addView(holder.itemView);
        }
        float dp = list.getResources().getDisplayMetrics().density;
        Screens.picture(all, Math.round(list.getWidth() / dp), name);
    }

    private void search(String prefix) {
        String name = "find_" + prefix + "search";
        if (mActivity == null) mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_search, new SearchFragmentArgs.Builder()
            .build().toBundle());
        Screens.picture(mActivity, name + "_start");
        SearchFilter filter = SearchFilter.ALL.withText("e")
            .withCategories(Arrays.asList(BuiltInLabels.CATEGORIES.get(0).id, SearchFilter.NOT_SET))
            .withDates(LocalDate.of(2025, 11, 1), LocalDate.of(2025, 12, 24))
            .withAmounts(10_000L, null);
        Ui.openTab(Screens.screen(mActivity), R.id.nav_compare, null);
        Screens.settle();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_search, new SearchFragmentArgs.Builder()
            .setFilter(filter).build().toBundle());
        Screens.waitUntil(() -> list() != null && list().isShown() && list().getChildCount() > 0);
        Screens.picture(mActivity, name + "_results");
        mActivity.findViewById(R.id.shares).performClick();
        Screens.picture(mActivity, name + "_shares");
        sheet().dismiss();
        Screens.settle();
        mActivity.findViewById(R.id.filter_amount).performClick();
        Screens.picture(mActivity, name + "_amounts");
        ((TextView) sheet().requireView().findViewById(R.id.max)).setText("5");
        sheet().requireView().findViewById(R.id.save).performClick();
        Screens.picture(mActivity, name + "_amounts_error");
        sheet().dismiss();
        Screens.settle();
        ((TextView) mActivity.findViewById(R.id.text)).setText("xyz");
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        Screens.picture(mActivity, name + "_nothing");
        Ui.openTab(Screens.screen(mActivity), R.id.nav_compare, null);
        Screens.settle();
    }

    @Test
    public void nothingToCompare() {
        addMonth(1);
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_compare, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        Screens.picture(mActivity, "find_compare_empty");
        addMonth(2);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.groups).isShown());
        Screens.picture(mActivity, "find_compare_no_expenses");
    }

    private RecyclerView list() {
        return Screens.screen(mActivity).requireView().findViewById(R.id.list);
    }

    private DialogFragment sheet() {
        return (DialogFragment) Screens.screen(mActivity)
            .getChildFragmentManager().getFragments().get(0);
    }
}
