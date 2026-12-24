package androidsamples.java.ManageExpenses.ui.insights;

import static org.junit.Assert.assertTrue;

import android.view.MotionEvent;
import android.view.View;

import androidx.core.widget.NestedScrollView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Draws the tab Insights to app/build/screens/insights_*.png; see ScreenPicturesTest. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class InsightsPicturesTest {
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;

    @Rule public final Screens screens = new Screens();

    private final Random mRandom = new Random(7);
    private UUID mGroup;
    private MainActivity mActivity;

    private void add(LocalDate date, long amount, UUID category, UUID type) {
        if (mGroup == null) mGroup = Screens.addGroup("Home");
        Boolean saved = Await.result(done -> ExpenseRepository.getInstance().addExpense(
            new Expense(UUID.randomUUID(), mGroup, "Expense", date.atTime(12, 0), amount, category,
                type), done));
        assertTrue(saved);
    }

    /** As someone would have after more than a year. */
    private void addMonths(int count) {
        LocalDate today = LocalDate.now();
        for (int m = count - 1; m >= 0; m--) {
            YearMonth month = YearMonth.from(today).minusMonths(m);
            add(month.atDay(1), 1_500_000, BuiltInLabels.CATEGORIES.get(3).id, BuiltInLabels.NEED);
            for (int i = 0; i < 14; i++) {
                LocalDate day = month.atDay(1 + mRandom.nextInt(28));
                if (day.isAfter(today)) continue;
                UUID type = i % 7 == 0 ? null : BuiltInLabels.TYPES.get(mRandom.nextInt(3)).id;
                add(day, 5_000 + mRandom.nextInt(300_000), i % 5 == 0 ? null
                    : BuiltInLabels.CATEGORIES.get(mRandom.nextInt(6)).id, type);
            }
        }
    }

    @Test
    public void light() {
        addMonths(9);
        whole("light", choice -> {});
        mActivity.findViewById(R.id.months).findViewById(R.id.chart).dispatchTouchEvent(
            MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 100, 100, 0));
        mActivity.findViewById(R.id.months).findViewById(R.id.chart).dispatchTouchEvent(
            MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, 400, 100, 0));
        Screens.picture(mActivity, "insights_light_screen");
        Screens.close();
        whole("light_lines", this::severalCategories);
        Screens.close();
        whole("light_combined", choice -> {
            severalCategories(choice);
            choice.combined = true;
            choice.shares = true;
            choice.span = InsightsChoice.Span.TWELVE_MONTHS;
        });
    }

    private void severalCategories(InsightsChoice choice) {
        List<UUID> ids = new ArrayList<>(Arrays.asList(SearchFilter.NOT_SET));
        for (int i = 0; i < 4; i++) ids.add(BuiltInLabels.CATEGORIES.get(i).id);
        choice.categories = ids;
        choice.shares = true;
    }

    @Test
    public void dark() {
        addMonths(9);
        Screens.use(ColourTheme.DRACULA, ThemePrefs.Mode.DARK);
        whole("dark", this::severalCategories);
    }

    @Test
    public void manyMonths() {
        addMonths(40);
        whole("many", choice -> {
            severalCategories(choice);
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(LocalDate.now().minusYears(4), LocalDate.now());
            choice.weekSpan = InsightsChoice.WeekSpan.DATES;
            choice.weekDates = choice.dates;
        });
    }

    @Test
    public void largestFont() {
        addMonths(9);
        RuntimeEnvironment.setFontScale(2);
        whole("large_font", this::severalCategories);
        Screens.close();
        whole("large_font_bars", choice -> choice.span = InsightsChoice.Span.TWELVE_MONTHS);
    }

    @Test
    public void landscape() {
        addMonths(9);
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        whole("landscape", choice -> choice.span = InsightsChoice.Span.TWELVE_MONTHS);
        Screens.picture(mActivity, "insights_landscape_screen");
    }

    @Test
    public void difficultAmounts() {
        YearMonth month = YearMonth.now();
        add(month.minusMonths(3).atDay(4), Money.MAX_STORED_MINOR / 2, FOOD, BuiltInLabels.NEED);
        add(month.minusMonths(2).atDay(4), -900_000_000_000L, FOOD, BuiltInLabels.WANT);
        add(month.minusMonths(1).atDay(4), -900_000_000_000L, null, BuiltInLabels.WANT);
        add(month.minusMonths(1).atDay(5), 1_000_000_000_000L, FOOD, BuiltInLabels.NEED);
        add(month.atDay(1), 100, FOOD, null);
        whole("difficult", choice -> {});
        Screens.close();
        RuntimeEnvironment.setFontScale(2);
        whole("difficult_large_font", choice -> choice.shares = true);
    }

    @Test
    public void nothing_andOnlyToday() {
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        Screens.picture(mActivity, "insights_empty");
        Screens.close();
        add(LocalDate.now(), 12_000, FOOD, null);
        whole("only_today", choice -> {});
        Screens.close();
        whole("no_expenses", choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(
                LocalDate.of(2020, 1, 1), LocalDate.of(2020, 4, 4));
        });
    }

    /** All cards at once, also those that the screen has no room for. */
    private void whole(String name, Consumer<InsightsChoice> change) {
        new InsightsChoice().with(change).save(RuntimeEnvironment.getApplication());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts).isShown());
        Screens.settle();
        NestedScrollView content = mActivity.findViewById(R.id.charts);
        View all = content.getChildAt(0);
        all.setBackgroundColor(com.google.android.material.color.MaterialColors.getColor(
            all, com.google.android.material.R.attr.colorSurface));
        Screens.picture(mActivity, "insights_" + name + "_top");
        save(all, name);
    }

    private static void save(View all, String name) {
        Screens.picture(all, Math.round(all.getWidth()
            / all.getResources().getDisplayMetrics().density), "insights_" + name);
    }
}
