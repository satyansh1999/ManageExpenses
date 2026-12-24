package androidsamples.java.ManageExpenses.ui.insights.cards;

import static org.junit.Assert.assertTrue;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Draws Categories by weekday and No-spend days to app/build/screens/days_*.png; see
 * ScreenPicturesTest.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DaySectionsPicturesTest {
    @Rule public final Screens screens = new Screens();

    private final Random mRandom = new Random(3);
    private UUID mGroup;
    private MainActivity mActivity;

    private void add(LocalDate date, long amount, UUID category) {
        if (mGroup == null) mGroup = Screens.addGroup("Home");
        Boolean saved = Await.result(done -> ExpenseRepository.getInstance().addExpense(
            new Expense(UUID.randomUUID(), mGroup, "Expense", date.atTime(12, 0), amount, category,
                null), done));
        assertTrue(saved);
    }

    private void addMonths(int categories) {
        for (int i = 0; i < 90; i++) {
            LocalDate day = LocalDate.now().minusDays(1 + mRandom.nextInt(150));
            if (day.getDayOfMonth() > 12 && day.getDayOfMonth() < 22) continue;
            int category = mRandom.nextInt(categories);
            add(day, (long) (3_000 * Math.exp(mRandom.nextInt(50) / 10.0)),
                category == 12 ? null : BuiltInLabels.CATEGORIES.get(category).id);
        }
        add(LocalDate.now().minusDays(9), -90_000, BuiltInLabels.CATEGORIES.get(0).id);
    }

    @Test
    public void light() {
        addMonths(13);
        draw("light", true, choice -> {});
    }

    @Test
    public void dark() {
        addMonths(6);
        Screens.use(ColourTheme.DRACULA, ThemePrefs.Mode.DARK);
        draw("dark", true, choice -> {});
        Screens.close();
        Screens.use(ColourTheme.SOLARIZED, ThemePrefs.Mode.DARK);
        draw("solarized", true, choice -> {});
    }

    @Test
    public void largestFont() {
        addMonths(13);
        RuntimeEnvironment.setFontScale(2);
        draw("large_font", true, choice -> {});
    }

    @Test
    public void largerFont() {
        addMonths(13);
        RuntimeEnvironment.setFontScale(1.3f);
        draw("larger_font", false, choice -> {});
    }

    @Test
    public void landscape() {
        addMonths(9);
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        draw("landscape", true, choice -> {});
    }

    @Test
    public void rightToLeft() {
        addMonths(5);
        RuntimeEnvironment.setQualifiers("+ar-ldrtl");
        draw("right_to_left", true, choice -> {});
    }

    @Test
    public void largeAmounts() {
        LocalDate day = LocalDate.now().minusDays(20);
        for (int i = 0; i < 7; i++) {
            add(day.plusDays(i), Money.MAX_MINOR - i, BuiltInLabels.CATEGORIES.get(7).id);
            add(day.plusDays(i), i % 2 == 0 ? 500_000_00 : -400_000_00, null);
        }
        RuntimeEnvironment.setFontScale(2);
        draw("large_amounts", true, choice -> {});
    }

    @Test
    public void tooLittle() {
        add(LocalDate.now().minusDays(2), 500, null);
        draw("too_little", false, choice -> {});
        Screens.close();
        add(LocalDate.now().minusDays(40), -500, null);
        draw("below_zero", false, choice -> {
            choice.gridSpan = InsightsChoice.WeekSpan.DATES;
            choice.gridDates = new InsightsChoice.Days(
                LocalDate.now().minusDays(40), LocalDate.now().minusDays(20));
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = choice.gridDates;
        });
    }

    /** @param tap whether a cell is chosen */
    private void draw(String name, boolean tap, Consumer<InsightsChoice> change) {
        new InsightsChoice().with(change).save(ApplicationProvider.getApplicationContext());
        InsightsLayout.parse("category_weekdays,no_spend")
            .save(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts).isShown());
        Screens.settle();
        View all = ((ViewGroup) mActivity.findViewById(R.id.charts)).getChildAt(0);
        all.setBackgroundColor(MaterialColors.getColor(all, attr.colorSurface));
        if (tap) {
            View cells = ((ViewGroup) mActivity.findViewById(R.id.cells)).getChildAt(1);
            for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                MotionEvent event = MotionEvent.obtain(
                    0, 0, action, cells.getWidth() * 0.65f, cells.getHeight() / 2f, 0);
                cells.dispatchTouchEvent(event);
                event.recycle();
            }
            Screens.settle();
        }
        Screens.picture(all, Math.round(all.getWidth()
            / all.getResources().getDisplayMetrics().density), "days_" + name);
    }
}
