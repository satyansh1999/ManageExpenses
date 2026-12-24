package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

import androidsamples.java.ManageExpenses.logic.money.Money;

public class ChartMathTest {
    private static final double EXACT = 1e-9;

    private static ChartMath.Range range(long... amounts) {
        return ChartMath.Range.of(Collections.singletonList(amounts));
    }

    @Test
    public void range_alwaysIncludesZero() {
        assertEquals(0, range(500, 200).min, 0);
        assertEquals(500, range(500, 200).max, 0);
        assertEquals(-300, range(-300, -100).min, 0);
        assertEquals(0, range(-300, -100).max, 0);
        assertEquals("nothing to compare", 0, range(0, 0).fraction(0), 0);
        assertEquals(0, range().max, 0);
        ChartMath.Range several = ChartMath.Range.of(Arrays.asList(new long[] {-5}, new long[] {7}));
        assertEquals(-5, several.min, 0);
        assertEquals(7, several.max, 0);
    }

    @Test
    public void bars_areInProportion() {
        ChartMath.Range range = range(1000, 250, 0);
        assertArrayEquals(new double[] {0, 200}, ChartMath.bar(1000, range, 200, 3), EXACT);
        assertArrayEquals(new double[] {0, 50}, ChartMath.bar(250, range, 200, 3), EXACT);
        assertArrayEquals(new double[] {0, 0}, ChartMath.bar(0, range, 200, 3), EXACT);
        assertArrayEquals(new double[] {0, 0}, ChartMath.bar(0, range(0), 200, 3), EXACT);
    }

    @Test
    public void barsBelowZero_growTheOtherWay() {
        ChartMath.Range range = range(-100, 300);
        assertArrayEquals(new double[] {50, 200}, ChartMath.bar(300, range, 200, 3), EXACT);
        assertArrayEquals(new double[] {0, 50}, ChartMath.bar(-100, range, 200, 3), EXACT);
        ChartMath.Range onlyBelow = range(-100, -50);
        assertArrayEquals(new double[] {0, 200}, ChartMath.bar(-100, onlyBelow, 200, 3), EXACT);
        assertArrayEquals(new double[] {100, 200}, ChartMath.bar(-50, onlyBelow, 200, 3), EXACT);
    }

    @Test
    public void smallAmountBesideAVeryLargeOne_isStillSeen() {
        ChartMath.Range range = range(Long.MAX_VALUE, Long.MIN_VALUE, 1, -1);
        assertArrayEquals(new double[] {100, 103}, ChartMath.bar(1, range, 200, 3), EXACT);
        assertArrayEquals(new double[] {97, 100}, ChartMath.bar(-1, range, 200, 3), EXACT);
        assertArrayEquals(new double[] {100, 200},
            ChartMath.bar(Long.MAX_VALUE, range, 200, 3), EXACT);
        // Nothing sticks out where the zero is at the edge.
        ChartMath.Range mostlyBelow = range(-1_000_000_000, 1);
        assertArrayEquals(new double[] {197, 200}, ChartMath.bar(1, mostlyBelow, 200, 3), 1e-6);
    }

    @Test
    public void pieces_fillTheBar() {
        double[][] pieces = ChartMath.pieces(new long[] {500, 0, 250, -80, 250}, 104, 2, 3);
        assertArrayEquals(new double[] {0, 50}, pieces[0], EXACT);
        assertArrayEquals("no piece for zero", new double[] {0, 0}, pieces[1], EXACT);
        assertArrayEquals(new double[] {52, 77}, pieces[2], EXACT);
        assertArrayEquals("nor below zero", new double[] {0, 0}, pieces[3], EXACT);
        assertArrayEquals(new double[] {79, 104}, pieces[4], EXACT);
        for (double[] piece : ChartMath.pieces(new long[] {0, -5}, 100, 2, 3)) {
            assertArrayEquals(new double[] {0, 0}, piece, EXACT);
        }
        assertArrayEquals(new double[] {0, 100},
            ChartMath.pieces(new long[] {1}, 100, 2, 3)[0], EXACT);
    }

    @Test
    public void tinyPieces_haveTheShortestLength() {
        long[] amounts = {1, Money.MAX_STORED_MINOR, 1, 2, Money.MAX_STORED_MINOR};
        double[][] pieces = ChartMath.pieces(amounts, 300, 2, 3);
        for (double[] piece : pieces) assertTrue(piece[1] - piece[0] >= 3 - EXACT);
        assertEquals(300, pieces[4][1], 1e-6);
        assertEquals(pieces[1][1] - pieces[1][0], pieces[4][1] - pieces[4][0], 1e-6);
        // More pieces than there is room for.
        long[] many = new long[50];
        Arrays.fill(many, 1);
        assertTrue(ChartMath.pieces(many, 120, 2, 3)[49][1] <= 120 + EXACT);
    }

    @Test
    public void ticks_areRoundAndEncloseTheRange() {
        assertArrayEquals(new double[] {0, 200, 400, 600, 800, 1000},
            ChartMath.ticks(range(900), 5), EXACT);
        assertArrayEquals(new double[] {-100, 0, 100, 200, 300},
            ChartMath.ticks(range(-40, 260), 4), EXACT);
        assertArrayEquals("without any amount", new double[] {0, 100},
            ChartMath.ticks(range(0), 5), EXACT);
        assertArrayEquals("not less than a hundredth", new double[] {0, 1, 2},
            ChartMath.ticks(range(2), 5), EXACT);
    }

    @Test
    public void ticks_ofAnyRange() {
        Random random = new Random(1);
        for (int i = 0; i < 2000; i++) {
            long a = random.nextLong() >> random.nextInt(63);
            long b = random.nextLong() >> random.nextInt(63);
            ChartMath.Range range = range(a, b);
            double[] ticks = ChartMath.ticks(range, 5);
            assertTrue(ticks.length >= 2 && ticks.length <= 7);
            assertTrue(ticks[0] <= range.min && ticks[ticks.length - 1] >= range.max);
            for (int t = 1; t < ticks.length; t++) assertTrue(ticks[t] > ticks[t - 1]);
        }
        ChartMath.ticks(range(Long.MIN_VALUE, Long.MAX_VALUE), 5);
    }

    @Test
    public void labels_moveApartOnlyWhereNeeded() {
        assertArrayEquals(new double[] {90, 20, 60},
            ChartMath.spread(new double[] {90, 20, 60}, 10, 0, 100), EXACT);
        assertArrayEquals("around their middle", new double[] {45, 55},
            ChartMath.spread(new double[] {50, 50}, 10, 0, 100), EXACT);
        assertArrayEquals("not beyond the edge", new double[] {5, 15, 80},
            ChartMath.spread(new double[] {0, 1, 80}, 10, 0, 100), EXACT);
        assertEquals(0, ChartMath.spread(new double[0], 10, 0, 100).length);
        assertArrayEquals("too little room: evenly", new double[] {5, 10, 15},
            ChartMath.spread(new double[] {1, 2, 3}, 10, 0, 20), EXACT);
    }

    @Test
    public void labels_neverCoverEachOther() {
        Random random = new Random(2);
        for (int i = 0; i < 2000; i++) {
            double[] wanted = new double[1 + random.nextInt(12)];
            for (int j = 0; j < wanted.length; j++) wanted[j] = random.nextInt(130) - 5;
            double[] centres = ChartMath.spread(wanted, 10, 0, 120);
            for (int a = 0; a < wanted.length; a++) {
                assertTrue(centres[a] >= 5 - EXACT && centres[a] <= 115 + EXACT);
                for (int b = 0; b < wanted.length; b++) {
                    if (a == b) continue;
                    assertTrue(Math.abs(centres[a] - centres[b]) >= 10 - 1e-6);
                    if (wanted[a] < wanted[b]) assertTrue("order", centres[a] < centres[b]);
                }
            }
        }
    }

    @Test
    public void days() {
        assertEquals(0, ChartMath.dayFraction(1, 31), 0);
        assertEquals(1, ChartMath.dayFraction(31, 31), 0);
        for (int day = 1; day <= 31; day++) {
            assertEquals(day, ChartMath.dayAt(ChartMath.dayFraction(day, 31), 31));
        }
        assertEquals("beside the chart", 1, ChartMath.dayAt(-3, 31));
        assertEquals(31, ChartMath.dayAt(9, 31));
    }

    @Test
    public void percents_addUpTo100_withoutAmountsBelowZero() {
        org.junit.Assert.assertArrayEquals(new int[] {34, 33, 33},
            ChartMath.percents(new long[] {1, 1, 1}));
        org.junit.Assert.assertArrayEquals(new int[] {100, 0, 0},
            ChartMath.percents(new long[] {5, -5, 0}));
        org.junit.Assert.assertArrayEquals(new int[] {0, 0},
            ChartMath.percents(new long[] {0, -1}));
        org.junit.Assert.assertArrayEquals(new int[] {50, 50},
            ChartMath.percents(new long[] {Long.MAX_VALUE, Long.MAX_VALUE}));
    }

    @Test
    public void average_isRoundedHalfUp() {
        assertEquals(2, ChartMath.average(3, 2));
        assertEquals(1, ChartMath.average(4, 3));
        assertEquals(-2, ChartMath.average(-3, 2));
        assertEquals("of nothing", 0, ChartMath.average(5, 0));
    }

    @Test
    public void change_inWholePercent_halfAwayFromZero() {
        assertEquals(Long.valueOf(50), ChartMath.change(6_000, 9_000));
        assertEquals(Long.valueOf(1_500), ChartMath.change(500, 8_000));
        assertEquals("-87.5", Long.valueOf(-88), ChartMath.change(4_000, 500));
        assertEquals("12.5", Long.valueOf(13), ChartMath.change(8, 9));
        assertEquals(Long.valueOf(-100), ChartMath.change(250, 0));
        assertEquals(Long.valueOf(0), ChartMath.change(7, 7));
        assertEquals("larger than a long on the way", Long.valueOf(0),
            ChartMath.change(Long.MAX_VALUE, Long.MAX_VALUE));
        org.junit.Assert.assertNull("from nothing", ChartMath.change(0, 5));
        org.junit.Assert.assertNull("from below zero", ChartMath.change(-5, 5));
        org.junit.Assert.assertNull("to below zero", ChartMath.change(5, -1));
    }
}
