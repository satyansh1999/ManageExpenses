package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.testing.MonthSections;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Draws the sections by month to app/build/screens/months_*.png; see ScreenPicturesTest. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MonthSectionsPicturesTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    @Before
    public void addExpense() {
        Screens.addExpense(Screens.addGroup("Home"), "Tea", LocalDate.now().atTime(0, 0), 500);
    }

    /** The examples of the specification, below each other. */
    private void examples(String name) {
        mActivity = MonthSections.openEmptyTab();
        MonthSections.estimateExample().show(mActivity, InsightsSection.ESTIMATE, choice -> {});
        MonthSections.yearAgoExample().show(mActivity, InsightsSection.YEAR_AGO, choice -> {});
        MonthSections.fixedExample()
            .show(mActivity, InsightsSection.FIXED, MonthSections::thisYear);
        save(name);
    }

    private void save(String name) {
        View column = mActivity.findViewById(R.id.column);
        column.setBackgroundColor(MaterialColors.getColor(column, attr.colorSurface));
        Screens.picture(column, Math.round(column.getWidth()
            / column.getResources().getDisplayMetrics().density), "months_" + name);
    }

    @Test
    public void light() {
        examples("light");
    }

    @Test
    public void dark() {
        Screens.use(ColourTheme.DRACULA, ThemePrefs.Mode.DARK);
        examples("dark");
        Screens.close();
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        examples("dark_navy");
    }

    @Test
    public void largestFont() {
        RuntimeEnvironment.setFontScale(2);
        examples("large_font");
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        examples("landscape");
    }

    @Test
    public void belowTheFinger_andTheQuestion() {
        mActivity = MonthSections.openEmptyTab();
        View card = MonthSections.yearAgoExample()
            .show(mActivity, InsightsSection.YEAR_AGO, choice -> {});
        View chart = card.findViewById(R.id.chart);
        touch(chart, MotionEvent.ACTION_DOWN, 0.5f);
        touch(chart, MotionEvent.ACTION_MOVE, 0.8f);
        Screens.picture(mActivity, "months_finger");
        touch(chart, MotionEvent.ACTION_MOVE, 0.2f);
        Screens.picture(mActivity, "months_finger_no_data");
        touch(chart, MotionEvent.ACTION_UP, 0.2f);
        touch(chart, MotionEvent.ACTION_DOWN, 0.8f);
        touch(chart, MotionEvent.ACTION_UP, 0.8f);
        Screens.picture(mActivity, "months_question");
    }

    private static void touch(View chart, int action, float x) {
        MotionEvent event = MotionEvent.obtain(
            0, 0, action, chart.getWidth() * x, chart.getHeight() / 2f, 0);
        chart.dispatchTouchEvent(event);
        event.recycle();
        Screens.settle();
    }

    @Test
    public void tooLittle() {
        mActivity = MonthSections.openEmptyTab();
        MonthSections early = MonthSections.estimateExample();
        early.today = LocalDate.of(2026, 4, 4);
        early.show(mActivity, InsightsSection.ESTIMATE, choice -> {});
        MonthSections late = new MonthSections();
        late.add("2026-04-28", 100_000);
        late.today = LocalDate.of(2026, 4, 28);
        late.show(mActivity, InsightsSection.ESTIMATE, choice -> {});
        MonthSections last = MonthSections.estimateExample();
        last.today = LocalDate.of(2026, 4, 30);
        last.show(mActivity, InsightsSection.ESTIMATE, choice -> {});
        late.show(mActivity, InsightsSection.YEAR_AGO, choice -> {});
        late.show(mActivity, InsightsSection.FIXED, choice -> {});
        late.show(mActivity, InsightsSection.YEAR_AGO,
            MonthSections.dates("2026-05-01", "2026-06-30"));
        late.show(mActivity, InsightsSection.FIXED,
            MonthSections.dates("2024-05-01", "2024-06-30"));
        save("too_little");
    }

    private MonthSections belowZero() {
        MonthSections sections = new MonthSections();
        sections.add("2025-01-05", 2_500_000);
        sections.add("2025-02-05", -1_200_000);
        sections.add("2025-04-01", 900_000);
        sections.add("2026-01-05", -800_000);
        sections.add("2026-02-05", 1_400_000);
        sections.add("2026-03-05", -300_000, true);
        sections.add("2026-04-01", 700_000, true);
        sections.add("2026-04-02", -950_000);
        sections.addRule(5_000, "EUR", "2026-01-15");
        sections.addRule(64_900, "INR", "2026-01-15");
        return sections;
    }

    @Test
    public void amountsBelowZero() {
        mActivity = MonthSections.openEmptyTab();
        for (InsightsSection section : new InsightsSection[] {
            InsightsSection.ESTIMATE, InsightsSection.YEAR_AGO, InsightsSection.FIXED}) {
            belowZero().show(mActivity, section, MonthSections::thisYear);
        }
        save("below_zero");
    }

    @Test
    public void twelveMonths_andVeryLargeAmounts() {
        mActivity = MonthSections.openEmptyTab();
        MonthSections sections = new MonthSections();
        for (int i = 0; i < 40; i++) {
            LocalDate month = LocalDate.of(2023, 1, 3).plusMonths(i);
            sections.add(month.toString(), 1_500_000 + 700_000L * (i * 7 % 5), i % 2 == 0);
        }
        sections.add("2025-10-04", 1);
        sections.show(mActivity, InsightsSection.YEAR_AGO,
            MonthSections.dates("2023-05-01", "2026-04-30"));
        sections.show(mActivity, InsightsSection.FIXED,
            MonthSections.dates("2023-05-01", "2026-04-30"));
        MonthSections large = new MonthSections();
        large.add("2025-04-01", Money.MAX_STORED_MINOR / 100);
        large.add("2026-04-01", Money.MAX_STORED_MINOR / 90);
        large.add("2026-04-02", Money.MAX_STORED_MINOR / 90);
        for (InsightsSection section : new InsightsSection[] {
            InsightsSection.ESTIMATE, InsightsSection.YEAR_AGO}) {
            large.show(mActivity, section, choice -> {});
        }
        save("twelve");
        ViewGroup column = mActivity.findViewById(R.id.column);
        column.removeAllViews();
        Screens.close();
        RuntimeEnvironment.setFontScale(2);
        mActivity = MonthSections.openEmptyTab();
        for (InsightsSection section : new InsightsSection[] {
            InsightsSection.ESTIMATE, InsightsSection.YEAR_AGO}) {
            large.show(mActivity, section, choice -> {});
        }
        save("large_amounts_large_font");
    }
}
