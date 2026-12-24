package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** What a tap, a finger that moves across and another time do to the selected month. */
public class MonthChoiceTest {
    private static final List<String> PARTS = Arrays.asList("food", "travel");

    private final MonthChoice mChoice = new MonthChoice();

    /** January to June. */
    @Before
    public void setMonths() {
        mChoice.setMonths(months(1, 6), PARTS);
    }

    private static List<YearMonth> months(int first, int last) {
        List<YearMonth> months = new ArrayList<>();
        for (int i = first; i <= last; i++) months.add(YearMonth.of(2026, i));
        return months;
    }

    @Test
    public void tap_selects_moves_andTakesBack() {
        mChoice.tap(3);
        assertEquals(YearMonth.of(2026, 3), mChoice.selectedMonth());
        mChoice.tap(5);
        assertEquals(5, mChoice.shown());
        mChoice.tap(5);
        assertEquals(0, mChoice.shown());
        assertNull(mChoice.selectedMonth());
    }

    @Test
    public void finger_reads_andLeavesTheSelection() {
        mChoice.read(2);
        assertEquals(2, mChoice.shown());
        assertEquals(0, mChoice.selected());
        mChoice.letGo();
        assertEquals(0, mChoice.shown());

        mChoice.select(4);
        mChoice.read(4);
        assertTrue(mChoice.isBeingRead());
        mChoice.read(6);
        assertEquals(6, mChoice.shown());
        assertEquals("what the button opens", 4, mChoice.selected());
        mChoice.letGo();
        assertEquals(4, mChoice.shown());
    }

    @Test
    public void anotherTime_keepsTheMonth_notThePlace() {
        mChoice.select(5);
        mChoice.follow("travel");
        mChoice.setMonths(months(4, 9), PARTS);
        assertEquals(2, mChoice.selected());
        assertEquals("travel", mChoice.followed());
        mChoice.setMonths(months(6, 9), PARTS);
        assertEquals(0, mChoice.selected());
        assertEquals("travel", mChoice.followed());
        mChoice.setMonths(months(4, 9), PARTS);
        assertEquals("does not come back", 0, mChoice.selected());
    }

    @Test
    public void anotherTime_belowTheFinger() {
        mChoice.select(5);
        mChoice.read(2);
        mChoice.setMonths(months(1, 6), PARTS); // the same, for example because of a new expense
        assertEquals(2, mChoice.shown());
        mChoice.setMonths(months(4, 9), PARTS);
        assertFalse(mChoice.isBeingRead());
        assertEquals(2, mChoice.shown());
    }

    @Test
    public void following_endsWithASecondTap_orWithoutThePart() {
        mChoice.follow("food");
        mChoice.follow("travel");
        assertEquals("travel", mChoice.followed());
        mChoice.follow("travel");
        assertNull(mChoice.followed());
        mChoice.follow("rent");
        assertNull("unknown", mChoice.followed());
        mChoice.follow("travel");
        mChoice.setMonths(months(1, 6), Arrays.asList("food", "rent"));
        assertNull(mChoice.followed());
        mChoice.setMonths(months(1, 6), Collections.singletonList("food"));
        mChoice.follow("food");
        assertNull("the only one is all there is", mChoice.followed());
    }

    @Test
    public void restored_ifItIsStillThere() {
        MonthChoice anew = new MonthChoice();
        anew.restore(YearMonth.of(2026, 2), "food");
        anew.setMonths(months(1, 6), PARTS);
        assertEquals(2, anew.shown());
        assertEquals("food", anew.followed());
        anew = new MonthChoice();
        anew.restore(YearMonth.of(2025, 2), "rent");
        anew.setMonths(months(1, 6), PARTS);
        assertEquals(0, anew.shown());
        assertNull(anew.followed());
    }

    @Test
    public void placesThatAreNotThere() {
        mChoice.select(7);
        assertEquals(0, mChoice.shown());
        mChoice.read(99);
        assertEquals(6, mChoice.shown());
        mChoice.setMonths(Collections.emptyList(), Collections.emptyList());
        mChoice.tap(1);
        assertEquals(0, mChoice.shown());
    }
}
