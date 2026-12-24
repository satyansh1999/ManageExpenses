package androidsamples.java.ManageExpenses.lock;

/** The time as {@link PinManager} and {@link LockState} see it. Tests use a clock they can turn. */
public interface SecurityClock {
    /**
     * Milliseconds since the phone was started, including sleep. Waits are measured with this one,
     * because the user cannot change it.
     */
    long elapsedRealtime();

    /** The time of day. Only used to notice that the phone was restarted. */
    long currentTimeMillis();
}
