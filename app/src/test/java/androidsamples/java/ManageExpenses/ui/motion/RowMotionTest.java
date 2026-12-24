package androidsamples.java.ManageExpenses.ui.motion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Finger;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.TotalHeaderView;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.search.FoundExpensesFragmentArgs;

/** Lists whose rows move to their new places, and totals that roll. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RowMotionTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDate TODAY = LocalDate.now();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void addGroups() {
        mRepository = ExpenseRepository.getInstance();
        for (int month = 1; month <= 3; month++) {
            YearMonth ym = YearMonth.of(TODAY.getYear() - 1, month);
            Await.<GroupResult>result(done -> mRepository.addMonthGroup(ym, done));
        }
        mTrip = Screens.addGroup("Goa trip");
        for (int i = 0; i < 4; i++) {
            Expense expense = new Expense(UUID.randomUUID(), mTrip, "Expense " + i,
                TODAY.atTime(12 - i, 0), 10_00 * (i + 1));
            Await.<Boolean>result(done -> mRepository.addExpense(expense, done));
        }
        mActivity = Screens.open();
    }

    /** From here on, time only passes when the test says so. */
    private void watch(int rows) {
        Screens.watchFrames();
        waitUntil(() -> list().getChildCount() >= rows);
        Screens.pass(500);
    }

    @Test
    public void aYear_closesAndOpensSmoothly_alsoWithASecondTapInBetween() {
        watch(6);
        View header = list().getChildAt(0);
        float place = row("Goa trip").getY();
        header.performClick();
        waitUntil(() -> list().getAdapter().getItemCount() == 3);
        Screens.pass(48);
        assertTrue("closes the gap", row("Goa trip").getTranslationY() > 0);
        assertTrue(arrow().getRotation() < 0 && arrow().getRotation() != -90);

        header.performClick();
        waitUntil(() -> list().getAdapter().getItemCount() == 6);
        Screens.pass(48);
        assertTrue("makes room", row("Goa trip").getTranslationY() < 0);
        assertTrue("comes in", list().getChildAt(1).getAlpha() < 1);
        Screens.pass(1_000);
        assertEquals(place, row("Goa trip").getY(), 0);
        assertEquals(0, arrow().getRotation(), 0);
        assertEquals(6, list().getChildCount());
        assertInPlace();
    }

    @Test
    public void anotherOrder_movesTheRows_andCanBeChangedMeanwhile() {
        openTrip();
        watch(4);
        order(SortOrder.LARGEST_FIRST);
        waitUntil(() -> "Expense 3".equals(titleAt(0)));
        Screens.pass(48);
        assertTrue(row("Expense 3").getTranslationY() > 0);
        assertTrue(row("Expense 0").getTranslationY() < 0);
        float[] seen = {row("Expense 3").getY()};
        BooleanSupplier goesOn = () -> {
            float now = row("Expense 3").getY();
            boolean jumps = Math.abs(now - seen[0]) > 1.5f * row("Expense 3").getHeight();
            seen[0] = now;
            return !jumps;
        };
        order(SortOrder.NEWEST_FIRST);
        assertFalse("still on its way", row("Expense 3").getTranslationY() == 0);
        for (int i = 0; i < 60; i++) {
            Screens.pass(16);
            assertTrue("goes on from where it is", goesOn.getAsBoolean());
        }
        assertEquals("Expense 0", titleAt(0));
        assertInPlace();
        assertFalse("the total is the same", total().isRolling());
    }

    @Test
    public void withoutAnimations_theRowsAreThere() {
        openTrip();
        watch(4);
        Screens.setAnimations(false);
        order(SortOrder.LARGEST_FIRST);
        waitUntil(() -> "Expense 3".equals(titleAt(0)));
        assertInPlace();
    }

    @Test
    public void theTotal_rollsForMore_butNotToThatOfSomethingElse() {
        watch(3);
        header().findViewById(R.id.total_label).performClick();
        waitUntil(() -> Taps.hasDialog(screen()));
        Taps.choose(screen(), 1); // last month
        waitUntil(() -> {
            assertFalse(total().isRolling());
            return "₹0.00".contentEquals(total().getText());
        });

        TotalHeaderView header = header();
        header.setAmount(5_00);
        assertTrue(total().isRolling());
        assertEquals("₹5.00", total().getText().toString());
        AppCurrency.remember(mActivity, "USD");
        header.setAmount(6_00);
        assertFalse(total().isRolling());
        AppCurrency.remember(mActivity, "INR");
    }

    @Test
    public void inTheTrash_theRowsBelowCloseTheGap() {
        for (Expense expense : Await.value(mRepository.getExpenses(mTrip))) {
            Await.<UndoToken>result(
                done -> mRepository.deleteExpenses(List.of(expense.id), done));
        }
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        screen().requireView().findViewById(R.id.trash).performClick();
        Screens.settle();
        List<TrashItem> trash = Await.value(mRepository.getTrash());
        assertEquals(4, trash.size());
        watch(4);
        View second = list().getChildAt(1);
        list().getChildAt(0).findViewById(R.id.keep).performClick();
        waitUntil(() -> list().getAdapter().getItemCount() == 3);
        Screens.pass(48);
        assertTrue(second.getTranslationY() > 0);
        Screens.pass(1_000);
        assertInPlace();
        assertEquals(3, list().getChildCount());
    }

    @Test
    public void inTheSearch_aSwipeDeletes_andTheTotalRolls() {
        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.filter_group).isShown());
        ((TextView) screen().requireView().findViewById(R.id.text)).setText("expense");
        swipeInResults();
    }

    @Test
    public void inFoundExpenses_too() {
        Screens.navigation(mActivity).navigate(R.id.found_expenses,
            new FoundExpensesFragmentArgs.Builder(
                SearchFilter.ALL.withText("expense")).build().toBundle());
        swipeInResults();
    }

    private void swipeInResults() {
        watch(4);
        assertEquals("₹100.00", total().getText().toString());
        assertFalse(total().isRolling());
        Finger.on(list(), row("Expense 1")).move(-250, 0, 300).lift();
        waitUntil(() -> "₹80.00".contentEquals(total().getText()));
        assertTrue(total().isRolling());
        waitUntil(() -> list().getAdapter().getItemCount() == 3
            && Taps.snackbar(mActivity) != null);
        Screens.pass(1_000);
        assertInPlace();
        Taps.messageButton(mActivity).performClick();
        waitUntil(() -> list().getAdapter().getItemCount() == 4);
        Screens.pass(1_000);
        assertEquals("₹100.00", total().getText().toString());
        assertEquals("Expense 1", titleAt(1));
        assertInPlace();
    }

    // Helpers

    private void openTrip() {
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
    }

    private void order(SortOrder order) {
        ((Toolbar) mActivity.findViewById(R.id.toolbar)).getMenu()
            .performIdentifierAction(R.id.sort, 0);
        waitUntil(() -> Taps.hasDialog(screen()));
        Taps.choose(screen(), order.ordinal());
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private RecyclerView list() {
        return screen().requireView().findViewById(R.id.list);
    }

    private TotalHeaderView header() {
        return screen().requireView().findViewById(R.id.total_header);
    }

    private RollingTextView total() {
        RollingTextView total = screen().requireView().findViewById(R.id.total);
        return total != null ? total : screen().requireView().findViewById(R.id.result_total);
    }

    private View arrow() {
        return list().getChildAt(0).findViewById(R.id.section_arrow);
    }

    private static String titleOf(View row) {
        TextView title = row.findViewById(R.id.title);
        if (title == null) title = row.findViewById(R.id.name);
        return title == null ? null : title.getText().toString();
    }

    private String titleAt(int position) {
        RecyclerView.ViewHolder row = list().findViewHolderForAdapterPosition(position);
        return row == null ? null : titleOf(row.itemView);
    }

    private View row(String title) {
        View found = null;
        for (int i = 0; i < list().getChildCount(); i++) {
            if (title.equals(titleOf(list().getChildAt(i)))) found = list().getChildAt(i);
        }
        assertNotNull(title, found);
        return found;
    }

    private void assertInPlace() {
        for (int i = 0; i < list().getChildCount(); i++) {
            View row = list().getChildAt(i);
            assertEquals(0, row.getTranslationY(), 0);
            assertEquals(0, row.getTranslationX(), 0);
            assertEquals(1, row.getAlpha(), 0);
            assertEquals(1, row.getScaleX(), 0);
        }
    }

    private static void waitUntil(BooleanSupplier condition) {
        Screens.waitUntil(() -> {
            Screens.pass(16);
            return condition.getAsBoolean();
        });
    }
}
