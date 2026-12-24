package androidsamples.java.ManageExpenses.ui.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.charts.MonthChartView;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.motion.Entrance;
import androidsamples.java.ManageExpenses.ui.motion.RollingTextView;
import androidsamples.java.ManageExpenses.ui.search.FoundExpensesFragment;

/** The charts by month while they move: the texts and what a tap does are right all the time. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // compares what is drawn
public class ChartsInMotionTest {
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(1).id;
    private static final UUID TRAVEL = BuiltInLabels.CATEGORIES.get(2).id;
    private static final InsightsChoice.Days WINTER =
        new InsightsChoice.Days(LocalDate.of(2024, 11, 1), LocalDate.of(2025, 2, 28));
    private static final InsightsChoice.Days SPRING =
        new InsightsChoice.Days(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 5, 31));

    @Rule public final Screens screens = new Screens();
    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addExpenses() {
        mGroup = Screens.addGroup("Home");
        add(LocalDate.of(2024, 11, 30), 10_000, FOOD, BuiltInLabels.NEED);
        add(LocalDate.of(2024, 12, 3), 5_000, FOOD, BuiltInLabels.WANT);
        add(LocalDate.of(2024, 12, 4), 15_000, TRAVEL, BuiltInLabels.NEED);
        add(LocalDate.of(2025, 2, 1), 2_000, FOOD, null);
        add(LocalDate.of(2025, 2, 2), 4_000, TRAVEL, BuiltInLabels.WANT);
        add(LocalDate.of(2025, 4, 2), 90_000, TRAVEL, BuiltInLabels.NEED);
    }

    @Test
    public void anotherTime_isInTheTextsAtOnce_andTheChartEndsAsWithoutAnimations() {
        open("types");
        change(choice -> choice.dates = SPRING);
        Bitmap expected = picture();
        change(choice -> choice.dates = WINTER);
        Bitmap winter = picture();

        Screens.watchFrames();
        change(choice -> choice.dates = SPRING);
        assertTrue(chart().isMoving());
        assertEquals("Total of 5 months", text(R.id.time));
        assertEquals("₹960.00", text(R.id.amount));
        Screens.pass(64);
        assertTrue("still on its way", chart().isMoving());
        assertFalse(picture().sameAs(expected) || picture().sameAs(winter));
        Screens.pass(1_000);
        assertFalse(chart().isMoving());
        assertTrue(picture().sameAs(expected));
    }

    @Test
    public void largeAmounts_keepTheirLines_whileTheTimeChanges() {
        add(LocalDate.of(2025, 1, 5), 60_000_000, FOOD, null); // a paisa is less than a float step
        add(LocalDate.of(2025, 2, 5), 50_000_000, TRAVEL, null);
        add(LocalDate.of(2025, 5, 5), 40_000_000, FOOD, null);
        open("categories");
        int before = colouredPixels();
        Screens.watchFrames();
        change(choice -> choice.dates = SPRING);
        Screens.pass(96);
        assertTrue(chart().isMoving());
        assertTrue("as many as " + before, colouredPixels() > before / 2);
    }

    /** Those of the lines; everything else is nearly grey. */
    private int colouredPixels() {
        Bitmap picture = picture();
        int[] pixels = new int[picture.getWidth() * picture.getHeight()];
        picture.getPixels(pixels, 0, picture.getWidth(), 0, 0, picture.getWidth(),
            picture.getHeight());
        float[] colour = new float[3];
        int count = 0;
        for (int pixel : pixels) {
            Color.colorToHSV(pixel, colour);
            if (Color.alpha(pixel) > 128 && colour[1] > 0.5f && colour[2] > 0.3f) count++;
        }
        return count;
    }

    @Test
    public void tapInAMovement_countsWhereTheMonthsWillBe() {
        open("types");
        change(choice -> choice.dates = SPRING);
        Bitmap expected = picture();
        change(choice -> choice.dates = WINTER);
        Screens.watchFrames();
        change(choice -> choice.dates = SPRING);
        Screens.pass(48);
        tap(0.35f);
        assertEquals("February 2025", text(R.id.time));
        assertEquals("₹60.00", text(R.id.amount));
        row(1).performClick();
        assertEquals("Want · February 2025", text(R.id.time));
        Screens.pass(48);
        change(choice -> choice.shares = true);
        assertEquals("Want · February 2025", text(R.id.time));
        Screens.pass(48);
        tap(0.35f); // a quick second tap
        assertEquals("Want · Total of 5 months", text(R.id.time));
        row(1).performClick();
        change(choice -> choice.shares = false);
        Screens.pass(1_000);
        assertTrue("as if there had been none of it", picture().sameAs(expected));
    }

    @Test
    public void shares_canBeDrawnInEveryFrame_whileATypeIsFollowedInAMonth() {
        open("types");
        change(choice -> choice.shares = true);
        Screens.watchFrames();
        tap(0.35f);
        for (int type : new int[] {0, 0, 1, 0, 0}) { // follow, release, another one
            row(type).performClick();
            for (int frame = 0; frame < 30; frame++) {
                picture(); // a colour in between could not be used for the contrast of the text
                Screens.pass(16);
            }
        }
        assertEquals("December 2024", text(R.id.time));
    }

    @Test
    public void aSingleCategory_offersNoClickOnItsRow_afterSeveral() {
        open("categories");
        assertTrue(hasClickAction(row(0)));
        change(choice -> choice.categories = Arrays.asList(FOOD));
        assertFalse(row(0).isClickable());
        assertFalse(hasClickAction(row(0)));
    }

    private static boolean hasClickAction(View view) {
        return view.createAccessibilityNodeInfo().getActionList().stream()
            .anyMatch(action -> action.getId() == AccessibilityNodeInfo.ACTION_CLICK);
    }

    @Test
    public void withoutAnimations_everythingIsThereAtOnce() {
        Screens.setAnimations(false);
        open("categories");
        Screens.watchFrames();
        for (Consumer<InsightsChoice> change : Arrays.<Consumer<InsightsChoice>>asList(
            choice -> choice.dates = SPRING, choice -> choice.combined = true,
            choice -> choice.dates = WINTER, choice -> choice.combined = false)) {
            change(change);
            assertFalse(chart().isMoving());
            row(1).performClick();
            assertFalse(chart().isMoving());
            assertFalse(((RollingTextView) view(R.id.amount)).isRolling());
        }
    }

    @Test
    public void finger_readsMonths_withAStepForEach_andLeavesTheSelection() {
        open("types");
        tap(0.35f);
        assertEquals("December 2024", text(R.id.time));
        touch(MotionEvent.ACTION_DOWN, 0.99f);
        touch(MotionEvent.ACTION_MOVE, 0.9f);
        assertEquals("February 2025", text(R.id.time));
        assertEquals("₹60.00", text(R.id.amount));
        assertEquals(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ? HapticFeedbackConstants.SEGMENT_TICK : HapticFeedbackConstants.CLOCK_TICK,
            shadowOf(chart()).lastHapticFeedbackPerformed());
        assertEquals("the button is about the selected one", "See expenses: December 2024",
            view(R.id.see_expenses).getContentDescription().toString());
        touch(MotionEvent.ACTION_MOVE, 0.7f);
        assertEquals("January 2025", text(R.id.time));
        touch(MotionEvent.ACTION_CANCEL, 0.7f);
        assertEquals("December 2024", text(R.id.time));
        assertEquals("₹200.00", text(R.id.amount));
    }

    @Test
    public void fastFinger_doesNotPileUpRollingDigits() {
        open("types");
        Screens.watchFrames();
        touch(MotionEvent.ACTION_DOWN, 0.99f);
        for (float x = 0.9f; x > 0.2f; x -= 0.05f) {
            touch(MotionEvent.ACTION_MOVE, x);
            Screens.pass(16);
        }
        Screens.pass(150); // since the first month, not since the last
        assertFalse(((RollingTextView) view(R.id.amount)).isRolling());
        assertEquals("November 2024", text(R.id.time));
        assertEquals("₹100.00", text(R.id.amount));
        touch(MotionEvent.ACTION_UP, 0.2f);
        assertEquals("₹360.00", text(R.id.amount));
    }

    @Test
    public void keys_selectAMonth_andEnterGoesBackToAll() {
        open("types");
        for (int i = 0; i < 3; i++) key(KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals("December 2024", text(R.id.time));
        key(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("January 2025", text(R.id.time));
        chart().performClick(); // what the enter key does
        assertEquals("Total of 4 months", text(R.id.time));
        assertTrue(view(R.id.see_expenses).isFocusable());
    }

    @Test
    public void charts_growOnce_afterTheStartOfTheApp() {
        Entrance.forgetAll();
        open("types");
        Bitmap expected = picture();
        Screens.close();
        Entrance.forgetAll();
        Screens.watchFrames();
        open("types");
        assertTrue(chart().isMoving());
        assertFalse(picture().sameAs(expected));
        assertEquals("₹360.00", text(R.id.amount));
        Screens.pass(1_000);
        assertTrue(picture().sameAs(expected));
        tap(0.35f);
        view(R.id.see_expenses).performClick();
        Screens.pass(1_000);
        assertTrue(Screens.screen(mActivity) instanceof FoundExpensesFragment);
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForCharts();
        assertFalse("nothing moves for whoever comes back", chart().isMoving());
        assertEquals("December 2024", text(R.id.time));
    }

    @Test
    public void newNumbersOfOthers_moveNothing() {
        open("types");
        Screens.watchFrames();
        change(choice -> choice.withoutRecurring = !choice.withoutRecurring);
        Screens.pass(32);
        assertFalse(chart().isMoving());
    }

    @Test
    public void chips_theColourSlides_andEveryChipKeepsItsOwnInTheEnd() {
        open("types");
        Chip six = mActivity.findViewById(R.id.span_six_months);
        Chip twelve = mActivity.findViewById(R.id.span_twelve_months);
        ColorStateList own = six.getChipBackgroundColor();
        Screens.watchFrames();
        six.performClick();
        assertTrue("chosen at once", six.isChecked());
        assertNotEquals(own, six.getChipBackgroundColor());
        Screens.pass(48);
        twelve.performClick();
        assertTrue(twelve.isChecked() && !six.isChecked());
        assertEquals("the first one has it back", own, six.getChipBackgroundColor());
        Screens.pass(1_000);
        assertEquals(own, twelve.getChipBackgroundColor());
    }

    // Helpers

    private void add(LocalDate date, long amount, UUID category, UUID type) {
        assertTrue(Await.<Boolean>result(done -> ExpenseRepository.getInstance().addExpense(
            new Expense(UUID.randomUUID(), mGroup, "Expense", date.atTime(12, 0), amount, category,
                type), done)));
    }

    /** The tab with a single section, in the winter. */
    private void open(@NonNull String section) {
        InsightsLayout.parse(section).save(ApplicationProvider.getApplicationContext());
        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = WINTER;
            choice.categories = Arrays.asList(FOOD, TRAVEL);
        }).save(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForCharts();
    }

    private void waitForCharts() {
        Screens.waitUntil(() -> {
            Screens.pass(16); // with a frame that lays it out
            return mActivity.findViewById(R.id.charts) != null
                && mActivity.findViewById(R.id.charts).isShown() && chart().getWidth() > 0;
        });
    }

    /** Until the numbers are there, which are worked out in the background. */
    private void change(Consumer<InsightsChoice> change) {
        InsightsViewModel model =
            new ViewModelProvider(Screens.screen(mActivity)).get(InsightsViewModel.class);
        InsightsChoice wanted = model.getChoice().with(change);
        model.change(change);
        InsightsSection section = model.getLayout().shown().get(0);
        Screens.waitUntil(() ->
            ((Insights) model.numbers(section).getValue()).choice.equals(wanted));
    }

    private <T extends View> T view(int id) {
        return mActivity.findViewById(R.id.column).findViewById(id);
    }

    private MonthChartView chart() {
        return view(R.id.chart);
    }

    private View row(int index) {
        return ((ViewGroup) view(R.id.rows)).getChildAt(index);
    }

    private String text(int id) {
        return ((TextView) view(id)).getText().toString();
    }

    private Bitmap picture() {
        Bitmap bitmap = Bitmap.createBitmap(
            chart().getWidth(), chart().getHeight(), Bitmap.Config.ARGB_8888);
        chart().draw(new Canvas(bitmap));
        return bitmap;
    }

    private void key(int code) {
        assertTrue(chart().dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code)));
    }

    private void tap(float x) {
        touch(MotionEvent.ACTION_DOWN, x);
        touch(MotionEvent.ACTION_UP, x);
    }

    private void touch(int action, float x) {
        MotionEvent event = MotionEvent.obtain(
            0, 0, action, chart().getWidth() * x, chart().getHeight() * 0.5f, 0);
        chart().dispatchTouchEvent(event);
        event.recycle();
    }
}
