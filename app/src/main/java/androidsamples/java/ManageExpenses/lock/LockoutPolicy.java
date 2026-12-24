package androidsamples.java.ManageExpenses.lock;

/**
 * How long to wait after wrong tries. {@link PinManager} does the counting.
 *
 * <pre>
 *   PIN, wrong tries      1-4   5     6      7      8       9       10 and more
 *   wait                  none  30 s  1 min  5 min  15 min  30 min  60 min
 *
 *   Answer, wrong tries   1-3   4       5    6    7 and more
 *   wait                  none  15 min  1 h  4 h  24 h
 * </pre>
 *
 * The waits for the answer are longer because it is easier to guess than a PIN, and a correct
 * answer replaces the PIN.
 */
final class LockoutPolicy {
    private static final long SECOND = 1000;
    private static final long MINUTE = 60 * SECOND;
    private static final long HOUR = 60 * MINUTE;

    static final LockoutPolicy PIN = new LockoutPolicy(4,
        30 * SECOND, MINUTE, 5 * MINUTE, 15 * MINUTE, 30 * MINUTE, 60 * MINUTE);
    static final LockoutPolicy ANSWER = new LockoutPolicy(3,
        15 * MINUTE, HOUR, 4 * HOUR, 24 * HOUR);

    private final int mFreeTries;
    private final long[] mWaits;

    private LockoutPolicy(int freeTries, long... waits) {
        mFreeTries = freeTries;
        mWaits = waits;
    }

    /** @param failures wrong tries in a row; the wait is counted from the last one */
    long waitAfter(long failures) {
        if (failures <= mFreeTries) return 0;
        return mWaits[(int) Math.min(failures - mFreeTries - 1, mWaits.length - 1)];
    }
}
