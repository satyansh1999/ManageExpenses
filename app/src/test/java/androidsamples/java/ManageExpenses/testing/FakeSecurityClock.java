package androidsamples.java.ManageExpenses.testing;

import androidsamples.java.ManageExpenses.lock.SecurityClock;

/** Manually advanced {@link SecurityClock} for JVM tests. */
public final class FakeSecurityClock implements SecurityClock {
    /** Milliseconds since "boot". */
    public long elapsed = 10_000_000L;
    /** Wall-clock time of "boot". */
    public long bootWallTime = 1_700_000_000_000L;

    @Override
    public long elapsedRealtime() {
        return elapsed;
    }

    @Override
    public long currentTimeMillis() {
        return bootWallTime + elapsed;
    }

    public void advance(long ms) {
        elapsed += ms;
    }

    /** Simulates a reboot {@code downtimeMs} after now, with {@code uptimeMs} since the new boot. */
    public void reboot(long downtimeMs, long uptimeMs) {
        long wallNow = currentTimeMillis() + downtimeMs + uptimeMs;
        elapsed = uptimeMs;
        bootWallTime = wallNow - uptimeMs;
    }
}
