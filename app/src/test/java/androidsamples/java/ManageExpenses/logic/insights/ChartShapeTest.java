package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What a chart shows on the way from one shape to another. */
public class ChartShapeTest {
    private static final double SIDE = 0.000001;
    private static final int WIDTH = 600;
    private static final int ZERO = 200;

    /** One part, from the first place on. The largest amount is as high as the chart. */
    private static ChartShape chart(boolean isLine, String key, double largest, int first,
                                    double... amounts) {
        int[] places = new int[amounts.length];
        for (int i = 0; i < places.length; i++) places[i] = first + i;
        List<ChartShape.Tick> ticks = Collections.singletonList(
            new ChartShape.Tick(largest, false, String.valueOf(largest)));
        List<ChartShape.Part> parts = new ArrayList<>();
        if (amounts.length > 0) parts.add(new ChartShape.Part(key, isLine, 0));
        ChartShape shape = new ChartShape(false, ticks, places, parts);
        double slot = WIDTH / (double) amounts.length;
        shape.set(ChartShape.RIGHT, WIDTH);
        shape.set(ChartShape.ZERO, ZERO);
        shape.set(ChartShape.UNIT, ZERO / largest);
        shape.set(ChartShape.SLOT, slot);
        shape.setTick(0, 0, 1);
        if (!parts.isEmpty()) shape.setStrength(0, 1);
        for (int i = 0; i < amounts.length; i++) {
            double y = ZERO - ZERO / largest * amounts[i];
            shape.setX(i, (i + 0.5) * slot);
            shape.setLook(i, 1, 0);
            shape.setPiece(0, i, isLine ? y : ZERO, y, 1);
        }
        if (isLine) shape.setLine(0, amounts.length - 1, WIDTH, WIDTH, 7);
        return shape;
    }

    /** The amount that a bar or line seems to have on the scale of the same moment. */
    private static double amount(ChartShape now, int place) {
        int index = now.indexOf(place);
        int last = now.parts.size() - 1;
        return (now.get(ChartShape.ZERO) - now.end(last, index)) / now.get(ChartShape.UNIT);
    }

    @Test
    public void sameMonths_moveBetweenTheirAmounts_andNeverFurther() {
        ChartShape.Move move =
            chart(false, "a", 100, 1, 50, 100).to(chart(false, "a", 400, 1, 400, 100));
        double before = 0;
        for (double part = 0; part <= 1; part += 0.05) {
            ChartShape now = move.at(part);
            assertEquals("the same amount while the scale changes", 100, amount(now, 2), SIDE);
            assertTrue(amount(now, 1) >= Math.max(50, before) - SIDE);
            assertTrue(amount(now, 1) <= 400 + SIDE);
            before = amount(now, 1);
        }
        assertEquals(400, amount(move.at(1), 1), SIDE);
    }

    @Test
    public void bars_growFromAndShrinkToTheZeroLine_andTheOthersSlide() {
        // Months 1 to 3 become 3 to 5.
        ChartShape.Move move =
            chart(false, "a", 100, 1, 10, 20, 30).to(chart(false, "a", 100, 3, 30, 40, 50));
        ChartShape start = move.at(0);
        assertEquals(5, start.places.length);
        assertEquals(500, start.x(start.indexOf(3)), SIDE);
        assertEquals(20, amount(start, 2), SIDE);
        assertEquals(0, amount(start, 4), SIDE);
        assertEquals("beside the chart", 700, start.x(start.indexOf(4)), SIDE);
        ChartShape end = move.at(1);
        assertEquals(100, end.x(end.indexOf(3)), SIDE);
        assertEquals(-100, end.x(end.indexOf(2)), SIDE);
        assertEquals(0, amount(end, 2), SIDE);
        assertEquals(30, amount(end, 3), SIDE);
        assertEquals(40, amount(end, 4), SIDE);
    }

    @Test
    public void timesWithoutACommonMonth_doNotSlide() {
        ChartShape.Move move =
            chart(false, "a", 100, 1, 10, 20).to(chart(false, "a", 100, 11, 30, 40));
        for (double part : new double[] {0, 0.5, 1}) {
            assertEquals(150, move.at(part).x(move.at(part).indexOf(1)), SIDE);
            assertEquals(150, move.at(part).x(move.at(part).indexOf(11)), SIDE);
        }
        assertEquals(5, amount(move.at(0.5), 1), SIDE);
        assertEquals(15, amount(move.at(0.5), 11), SIDE);
    }

    @Test
    public void newLine_isDrawnFromTheLeft_withItsAmounts() {
        ChartShape.Move move =
            chart(true, "a", 100, 1, 10, 20).to(chart(true, "b", 100, 1, 30, 40));
        ChartShape now = move.at(0);
        assertEquals("a goes, b comes", 2, now.parts.size());
        assertEquals("b", now.parts.get(1).key);
        assertEquals(0, now.reach(1), SIDE);
        assertEquals(0, now.numberStrength(1), SIDE);
        assertEquals("never another amount", 40, amount(now, 2), SIDE);
        assertEquals(1, now.numberStrength(0), SIDE);
        now = move.at(1);
        assertEquals(WIDTH, now.reach(1), SIDE);
        assertEquals(1, now.numberStrength(1), SIDE);
        assertEquals(0, now.numberStrength(0), SIDE);
    }

    @Test
    public void sameLine_keepsItsAmountsWhenMonthsAreAdded() {
        ChartShape.Move move =
            chart(true, "a", 100, 3, 10, 20).to(chart(true, "a", 200, 1, 80, 90, 10, 20));
        for (double part : new double[] {0, 0.3, 1}) {
            assertEquals(90, amount(move.at(part), 2), SIDE);
            assertEquals(20, amount(move.at(part), 4), SIDE);
        }
    }

    @Test
    public void lineThatGetsLonger_showsNothingOfThatBefore() {
        ChartShape two = chart(true, "a", 100, 1, 10, 20, 0, 0);
        two.setLine(0, 1, WIDTH, 0, 0);
        ChartShape three = chart(true, "a", 100, 1, 10, 20, 30, 0);
        three.setLine(0, 2, WIDTH, 0, 0);
        ChartShape start = two.to(three).at(0);
        assertEquals(2, start.lastOf(0));
        assertEquals("the third is not reached yet", two.x(1), start.reach(0), SIDE);
        assertEquals(30, amount(start, 3), SIDE);
    }

    @Test
    public void interrupted_goesOnFromWhereItIs() {
        ChartShape.Move first =
            chart(false, "a", 100, 1, 50, 100).to(chart(false, "a", 100, 2, 60, 0));
        ChartShape half = first.at(0.5);
        double height = amount(half, 2);
        double x = half.x(half.indexOf(2));
        ChartShape.Move second = half.to(chart(false, "a", 400, 1, 200, 400));
        assertEquals(height, amount(second.at(0), 2), SIDE);
        assertEquals(x, second.at(0).x(second.at(0).indexOf(2)), SIDE);
        ChartShape end = second.at(1);
        assertEquals(400, amount(end, 2), SIDE);
        assertEquals("gone", 0, amount(end, 3), SIDE);
    }

    @Test
    public void ticks_areAlwaysAtTheirAmount() {
        ChartShape.Move move =
            chart(false, "a", 100, 1, 50).to(chart(false, "a", 200, 1, 50));
        ChartShape now = move.at(0.4);
        assertEquals(2, now.ticks.size());
        for (int i = 0; i < 2; i++) {
            assertEquals(i == 0 ? 100 : 200,
                (now.get(ChartShape.ZERO) - now.tickY(i)) / now.get(ChartShape.UNIT), SIDE);
        }
        assertEquals("the old one goes", 0.6, now.tickStrength(0), SIDE);
        assertEquals(0.4, now.tickStrength(1), SIDE);
    }

    @Test
    public void growing_startsAtTheZeroLine() {
        ChartShape shape = chart(false, "a", 100, 1, 50, 100);
        assertEquals(0, amount(shape.growing().at(0), 2), SIDE);
        assertEquals(50, amount(shape.growing().at(0.5), 2), SIDE);
        assertEquals(100, amount(shape.growing().at(1), 2), SIDE);
    }

    @Test
    public void same_onlyWithTheSameNumbers() {
        ChartShape shape = chart(false, "a", 100, 1, 50, 100);
        assertTrue(shape.isSame(shape.copy()));
        assertTrue(shape.isSame(chart(false, "a", 100, 1, 50, 100)));
        assertFalse(shape.isSame(chart(false, "a", 100, 1, 50, 99)));
        assertFalse(shape.isSame(chart(false, "a", 100, 2, 50, 100)));
        assertFalse(shape.isSame(chart(false, "b", 100, 1, 50, 100)));
    }

    @Test
    public void withoutPlacesOrParts() {
        ChartShape none = chart(false, "a", 100, 1);
        ChartShape some = chart(true, "a", 100, 1, 50);
        assertEquals(50, amount(none.to(some).at(1), 1), SIDE);
        assertEquals(1, some.to(none).at(1).parts.size());
    }
}
