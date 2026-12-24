package androidsamples.java.ManageExpenses.lock;

/**
 * Marks an activity that may show while the app is locked. Every activity without this mark is
 * covered until the PIN has been entered.
 *
 * <p>A marked activity must not show anything that is already in the app when
 * {@link AppLock#isEnabled()}: no suggestions, totals or names. It must run in a task of its own
 * ({@code android:taskAffinity=""} in the manifest), or the lock screen of an activity below it
 * would come up over it. Being in it counts as being outside the app, so it never keeps the app
 * unlocked.
 */
public interface ShowsWhileLocked {}
