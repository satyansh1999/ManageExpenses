package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Arrays;

/**
 * Where the parts of the charts go. Pure Java.
 *
 * <p>Calculates with double: the difference of two large amounts does not always fit in a long, and
 * no screen shows the 16th digit.
 */
public final class ChartMath {
    private ChartMath() {}

    /** The amounts that a chart has room for. Always includes zero, so that lengths can be compared. */
    public static final class Range {
        public final double min;
        final double max;

        public Range(double min, double max) {
            this.min = Math.min(0, min);
            this.max = Math.max(0, max);
        }

        @NonNull
        public static Range of(@NonNull Iterable<long[]> amounts) {
            double min = 0;
            double max = 0;
            for (long[] each : amounts) {
                for (long amount : each) {
                    min = Math.min(min, amount);
                    max = Math.max(max, amount);
                }
            }
            return new Range(min, max);
        }

        /** @return 0 for {@link #min} to 1 for {@link #max}; 0 if the range has only the zero */
        public double fraction(double amount) {
            return max == min ? 0 : (amount - min) / (max - min);
        }
    }

    /**
     * A bar from zero to an amount.
     *
     * @param minLength shortest bar, so that a small amount beside a very large one is still seen
     * @return left and right end; the same for the amount 0
     */
    @NonNull
    public static double[] bar(long amount, @NonNull Range range, double width, double minLength) {
        double zero = range.fraction(0) * width;
        double end = range.fraction(amount) * width;
        if (amount > 0) {
            end = Math.min(width, Math.max(end, zero + minLength));
            zero = Math.min(zero, end - minLength);
        } else if (amount < 0) {
            end = Math.max(0, Math.min(end, zero - minLength));
            zero = Math.max(zero, end + minLength);
        }
        return new double[] {Math.min(zero, end), Math.max(zero, end)};
    }

    /**
     * Divides a bar in proportion to the amounts above zero.
     *
     * @param gap between two pieces
     * @param minLength shortest piece; the others give up room for it
     * @return left and right end of the piece of each amount; both 0 if it has none
     */
    @NonNull
    public static double[][] pieces(@NonNull long[] amounts, double width, double gap, double minLength) {
        double[][] pieces = new double[amounts.length][2];
        int count = 0;
        for (long amount : amounts) if (amount > 0) count++;
        if (count == 0) return pieces;
        double room = Math.max(0, width - gap * (count - 1));
        double shortest = Math.min(minLength, room / count);
        double[] lengths = new double[amounts.length];
        boolean[] fixed = new boolean[amounts.length];
        // Making one piece longer shrinks the others, which can make another one too short.
        for (boolean changed = true; changed; ) {
            changed = false;
            double sum = 0;
            double free = room;
            for (int i = 0; i < amounts.length; i++) {
                if (fixed[i]) free -= shortest;
                else if (amounts[i] > 0) sum += amounts[i];
            }
            for (int i = 0; i < amounts.length; i++) {
                if (amounts[i] <= 0 || fixed[i]) continue;
                lengths[i] = free * (amounts[i] / sum);
                if (lengths[i] < shortest) {
                    lengths[i] = shortest;
                    fixed[i] = true;
                    changed = true;
                }
            }
        }
        double x = 0;
        for (int i = 0; i < amounts.length; i++) {
            if (amounts[i] <= 0) continue;
            pieces[i][0] = x;
            pieces[i][1] = x + lengths[i];
            x += lengths[i] + gap;
        }
        return pieces;
    }

    /**
     * Shares in whole percent. Only amounts above zero have one, and these add up to exactly 100:
     * all are rounded down, and those that lost most by it get what is missing.
     *
     * @return all 0 if no amount is above zero
     */
    @NonNull
    public static int[] percents(@NonNull long[] amounts) {
        int[] percents = new int[amounts.length];
        // BigInteger, because a hundred times a very large amount does not fit in a long.
        BigInteger sum = BigInteger.ZERO;
        for (long amount : amounts) sum = sum.add(BigInteger.valueOf(Math.max(0, amount)));
        if (sum.signum() == 0) return percents;
        int left = 100;
        BigInteger[] remainders = new BigInteger[amounts.length];
        Integer[] order = new Integer[amounts.length];
        for (int i = 0; i < amounts.length; i++) {
            BigInteger[] share = BigInteger.valueOf(Math.max(0, amounts[i]))
                .multiply(BigInteger.valueOf(100)).divideAndRemainder(sum);
            percents[i] = share[0].intValue();
            remainders[i] = share[1];
            left -= percents[i];
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> remainders[b].compareTo(remainders[a])); // stable
        for (int i = 0; i < left; i++) percents[order[i]]++;
        return percents;
    }

    /** Rounded half up to the hundredth. */
    static long average(long sum, long count) {
        return count == 0 ? 0 : BigDecimal.valueOf(sum)
            .divide(BigDecimal.valueOf(count), 0, RoundingMode.HALF_UP).longValue();
    }

    /**
     * How much an amount has changed, in whole percent, rounded half away from zero: 50 for half as
     * much again, -100 for nothing left.
     *
     * @return null if a percentage would say nothing: from zero or less, or to less than zero
     */
    @Nullable
    public static Long change(long before, long after) {
        if (before <= 0 || after < 0) return null;
        return BigDecimal.valueOf(after).subtract(BigDecimal.valueOf(before))
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(before), 0, RoundingMode.HALF_UP).longValue();
    }

    /**
     * Round amounts for the lines of an axis: multiples of 1, 2 or 5 times a power of ten. The first
     * and the last enclose the range.
     *
     * @param most how many steps are wanted at most; rounding can add one
     */
    @NonNull
    public static double[] ticks(@NonNull Range range, int most) {
        double span = range.max - range.min;
        if (span == 0) return new double[] {0, 100}; // from 0 to 1.00
        double step = roundUp(span / most);
        long first = (long) Math.floor(range.min / step);
        long last = (long) Math.ceil(range.max / step);
        double[] ticks = new double[(int) (last - first) + 1];
        for (int i = 0; i < ticks.length; i++) ticks[i] = (first + i) * step;
        return ticks;
    }

    private static double roundUp(double value) {
        double power = 1; // amounts are whole hundredths
        while (power * 10 <= value) power *= 10;
        for (int factor : new int[] {1, 2, 5}) if (power * factor >= value) return power * factor;
        return power * 10;
    }

    /**
     * Moves labels apart that would cover each other, each as little as possible.
     *
     * @param wanted centres, in any order
     * @param size height of a label
     * @param min top of the room for the labels
     * @param max bottom of that room; if it is too small, the labels overlap evenly
     * @return centres in the order of {@code wanted}
     */
    @NonNull
    public static double[] spread(@NonNull double[] wanted, double size, double min, double max) {
        int n = wanted.length;
        if (n == 0) return new double[0];
        double step = Math.min(size, n == 1 ? size : Math.max(0, (max - min - size) / (n - 1)));
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Double.compare(wanted[a], wanted[b])); // stable

        // Labels that touch form a block, which lies around the average of what its labels want.
        double[] sums = new double[n];
        int[] counts = new int[n];
        int blocks = 0;
        for (int i = 0; i < n; i++) {
            sums[blocks] = wanted[order[i]];
            counts[blocks++] = 1;
            while (blocks > 1 && centre(sums, counts, blocks - 1, size, step, min, max)
                - centre(sums, counts, blocks - 2, size, step, min, max)
                < (counts[blocks - 1] + counts[blocks - 2]) * step / 2) {
                blocks--;
                sums[blocks - 1] += sums[blocks];
                counts[blocks - 1] += counts[blocks];
            }
        }
        double[] result = new double[n];
        int next = 0;
        for (int b = 0; b < blocks; b++) {
            double top = centre(sums, counts, b, size, step, min, max) - (counts[b] - 1) * step / 2;
            for (int i = 0; i < counts[b]; i++) result[order[next++]] = top + i * step;
        }
        return result;
    }

    private static double centre(double[] sums, int[] counts, int block, double size, double step,
                                 double min, double max) {
        double half = ((counts[block] - 1) * step + size) / 2;
        return Math.max(min + half, Math.min(max - half, sums[block] / counts[block]));
    }

    /** @return where a day is between the first and the last day, from 0 to 1 */
    public static double dayFraction(int day, int days) {
        return days <= 1 ? 0 : (day - 1) / (double) (days - 1);
    }

    /** @return the day at a place between the first day (0) and the last day (1) */
    public static int dayAt(double fraction, int days) {
        return (int) Math.max(1, Math.min(days, Math.round(1 + fraction * (days - 1))));
    }
}
