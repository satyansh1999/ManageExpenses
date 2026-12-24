package androidsamples.java.ManageExpenses.lock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.nio.CharBuffer;
import java.util.Arrays;

/**
 * The PIN and the security question: sets, checks, changes, resets and removes them. The app lock
 * is on exactly when a PIN is stored; there is no separate switch that could disagree.
 *
 * <p>A stored PIN that cannot be read still counts as "on". It matches nothing, and the user resets
 * it with the security question. Treating it as "off" would open the app to anyone.
 *
 * <p>A try is counted as wrong and written to storage before the slow check starts, so closing the
 * app during the check gives no free try. Waits are measured with the time since the phone was
 * started. After a restart that time begins again at 0, so the wait begins again too; the same
 * happens when the time of day is changed. A wait can therefore become longer, never shorter.
 *
 * <p>Checking takes a few tenths of a second, so it must not happen on the main thread.
 */
public final class PinManager {
    public static final String PREFS_NAME = "security_prefs";
    static final String KEY_PIN = "pin.record";
    static final String KEY_QUESTION = "answer.question";
    static final String KEY_ANSWER = "answer.record";

    /** How long a correct answer allows to set a new PIN. */
    static final long RESET_TOKEN_VALIDITY_MS = 5 * 60 * 1000;
    /** If the calculated time of the last start moves by more, the phone was restarted. */
    static final long RESTART_TOLERANCE_MS = 2 * 60 * 1000;
    static final int MIN_ANSWER_LENGTH = 3;
    static final int MAX_QUESTION_LENGTH = 200;

    /** The wrong tries of one secret. */
    private static final class Counter {
        final String failures;
        final String lastFailure;
        final String phoneStart;
        final LockoutPolicy policy;

        Counter(String prefix, LockoutPolicy policy) {
            failures = prefix + ".fails";
            lastFailure = prefix + ".lastFail";
            phoneStart = prefix + ".bootRef";
            this.policy = policy;
        }
    }

    private static final Counter PIN_TRIES = new Counter("pin", LockoutPolicy.PIN);
    private static final Counter ANSWER_TRIES = new Counter("answer", LockoutPolicy.ANSWER);

    static final class Result {
        enum Status {
            OK,
            WRONG,
            /** Not even checked, because the user has to wait. */
            LOCKED_OUT
        }

        @NonNull final Status status;
        /** Time until the next try, or 0. */
        final long waitMs;
        /** Only after a correct answer. */
        @Nullable final ResetToken resetToken;

        Result(@NonNull Status status, long waitMs, @Nullable ResetToken resetToken) {
            this.status = status;
            this.waitMs = waitMs;
            this.resetToken = resetToken;
        }

        boolean isOk() {
            return status == Status.OK;
        }

        boolean mustWait() {
            return status == Status.LOCKED_OUT || waitMs > 0;
        }
    }

    /** Proves a correct answer. Works once, for a few minutes, and exists only in memory. */
    static final class ResetToken {
        private final long mExpiresAt;

        private ResetToken(long expiresAt) {
            mExpiresAt = expiresAt;
        }
    }

    private final SecurityStore mStore;
    private final SecurityClock mClock;
    private final CredentialHasher mHasher;
    private final Runnable mOnSwitched;
    /** The only token that is still valid. */
    private ResetToken mActiveToken;

    /** @param onSwitched called on the calling thread after the lock was turned on or off */
    PinManager(@NonNull SecurityStore store, @NonNull SecurityClock clock,
               @NonNull CredentialHasher hasher, @NonNull Runnable onSwitched) {
        mStore = store;
        mClock = clock;
        mHasher = hasher;
        mOnSwitched = onSwitched;
    }

    boolean isPinSet() {
        return mStore.getString(KEY_PIN) != null;
    }

    @Nullable
    String getSecurityQuestion() {
        return mStore.getString(KEY_QUESTION);
    }

    /** Milliseconds until the PIN may be tried again, or 0. */
    synchronized long getPinWait() {
        return remainingWait(PIN_TRIES);
    }

    synchronized long getAnswerWait() {
        return remainingWait(ANSWER_TRIES);
    }

    /** Wrong PINs since the last correct one. */
    synchronized long getPinFailures() {
        return mStore.getLong(PIN_TRIES.failures, 0);
    }

    /** Turns the lock on. Never replaces a PIN that is already there. */
    @WorkerThread
    public void turnOn(@NonNull char[] pin, @NonNull String question, @NonNull char[] answer) {
        synchronized (this) {
            if (isPinSet()) throw new IllegalStateException("There is already a PIN");
            requireValidPin(pin);
            String trimmed = requireValidQuestion(question);
            char[] normalized = requireValidAnswer(answer);
            try {
                SecurityStore.Editor editor = mStore.edit()
                    .putString(KEY_PIN, mHasher.hash(pin))
                    .putString(KEY_QUESTION, trimmed)
                    .putString(KEY_ANSWER, mHasher.hash(normalized));
                clear(editor, PIN_TRIES);
                clear(editor, ANSWER_TRIES);
                if (!editor.commit()) {
                    // Preferences keep a failed change in memory, where it would lock the user out
                    // with a PIN that the app just said it did not save.
                    removeAll().commit();
                    throw new IllegalStateException("Could not save");
                }
            } finally {
                Arrays.fill(normalized, '\0');
            }
        }
        mOnSwitched.run();
    }

    /** Turns the lock off if the PIN is correct, and removes everything that was stored for it. */
    @WorkerThread
    @NonNull
    public Result turnOff(@NonNull char[] pin) {
        synchronized (this) {
            Result result = check(PIN_TRIES, KEY_PIN, pin);
            if (!result.isOk()) return result;
            requireCommit(removeAll());
            mActiveToken = null;
        }
        mOnSwitched.run();
        return new Result(Result.Status.OK, 0, null);
    }

    @WorkerThread
    @NonNull
    synchronized Result verifyPin(@NonNull char[] pin) {
        return check(PIN_TRIES, KEY_PIN, pin);
    }

    /** A wrong current PIN counts like one on the lock screen. */
    @WorkerThread
    @NonNull
    synchronized Result changePin(@NonNull char[] currentPin, @NonNull char[] newPin) {
        requireValidPin(newPin);
        Result result = check(PIN_TRIES, KEY_PIN, currentPin);
        if (result.isOk()) requireCommit(mStore.edit().putString(KEY_PIN, mHasher.hash(newPin)));
        return result;
    }

    /** The caller must have checked the PIN. */
    @WorkerThread
    synchronized void changeSecurityQuestion(@NonNull String question, @NonNull char[] answer) {
        if (!isPinSet()) throw new IllegalStateException("The lock is off");
        String trimmed = requireValidQuestion(question);
        char[] normalized = requireValidAnswer(answer);
        try {
            SecurityStore.Editor editor = mStore.edit()
                .putString(KEY_QUESTION, trimmed)
                .putString(KEY_ANSWER, mHasher.hash(normalized));
            clear(editor, ANSWER_TRIES);
            requireCommit(editor);
        } finally {
            Arrays.fill(normalized, '\0');
        }
    }

    /** If the answer is correct, the result has a token for {@link #resetPin}. */
    @WorkerThread
    @NonNull
    synchronized Result verifySecurityAnswer(@NonNull char[] answer) {
        char[] normalized = CredentialHasher.normalizeAnswer(CharBuffer.wrap(answer));
        try {
            Result result = check(ANSWER_TRIES, KEY_ANSWER, normalized);
            if (!result.isOk()) return result;
            mActiveToken = new ResetToken(mClock.elapsedRealtime() + RESET_TOKEN_VALIDITY_MS);
            return new Result(Result.Status.OK, 0, mActiveToken);
        } finally {
            Arrays.fill(normalized, '\0');
        }
    }

    /** False if the token is no longer valid. It is used up in any case. */
    @WorkerThread
    synchronized boolean resetPin(@NonNull ResetToken token, @NonNull char[] newPin) {
        requireValidPin(newPin);
        boolean valid = token == mActiveToken && mClock.elapsedRealtime() <= token.mExpiresAt;
        mActiveToken = null;
        if (!valid) return false;
        SecurityStore.Editor editor = mStore.edit().putString(KEY_PIN, mHasher.hash(newPin));
        clear(editor, PIN_TRIES);
        clear(editor, ANSWER_TRIES);
        requireCommit(editor);
        return true;
    }

    private SecurityStore.Editor removeAll() {
        SecurityStore.Editor editor = mStore.edit()
            .remove(KEY_PIN).remove(KEY_QUESTION).remove(KEY_ANSWER);
        clear(editor, PIN_TRIES);
        clear(editor, ANSWER_TRIES);
        return editor;
    }

    private Result check(Counter tries, String recordKey, char[] secret) {
        long wait = remainingWait(tries);
        if (wait > 0) return new Result(Result.Status.LOCKED_OUT, wait, null);

        long now = mClock.elapsedRealtime();
        long failures = mStore.getLong(tries.failures, 0) + 1;
        requireCommit(mStore.edit()
            .putLong(tries.failures, failures)
            .putLong(tries.lastFailure, now)
            .putLong(tries.phoneStart, phoneStart(now)));

        CredentialHasher.Verification verification =
            mHasher.verify(secret, mStore.getString(recordKey));
        switch (verification) {
            case MATCH:
            case MATCH_NEEDS_REHASH:
                SecurityStore.Editor editor = mStore.edit();
                clear(editor, tries);
                if (verification == CredentialHasher.Verification.MATCH_NEEDS_REHASH) {
                    editor.putString(recordKey, mHasher.hash(secret));
                }
                editor.commit(); // if this fails, only the count stays too high
                return new Result(Result.Status.OK, 0, null);
            default:
                return new Result(Result.Status.WRONG, tries.policy.waitAfter(failures), null);
        }
    }

    private long remainingWait(Counter tries) {
        long wait = tries.policy.waitAfter(mStore.getLong(tries.failures, 0));
        if (wait == 0) return 0;

        long now = mClock.elapsedRealtime();
        long phoneStart = phoneStart(now);
        long lastFailure = mStore.getLong(tries.lastFailure, now);
        long storedStart = mStore.getLong(tries.phoneStart, phoneStart);
        if (now < lastFailure || Math.abs(phoneStart - storedStart) > RESTART_TOLERANCE_MS) {
            // How long ago the last try was is now unknown, so the wait starts again.
            mStore.edit().putLong(tries.lastFailure, now).putLong(tries.phoneStart, phoneStart)
                .commit();
            return wait;
        }
        return Math.max(0, wait - (now - lastFailure));
    }

    /** The time of day at which the phone was started, as far as it can be calculated. */
    private long phoneStart(long elapsedNow) {
        return mClock.currentTimeMillis() - elapsedNow;
    }

    private static void clear(SecurityStore.Editor editor, Counter tries) {
        editor.remove(tries.failures).remove(tries.lastFailure).remove(tries.phoneStart);
    }

    private static void requireCommit(SecurityStore.Editor editor) {
        if (!editor.commit()) throw new IllegalStateException("Could not save");
    }

    private static void requireValidPin(char[] pin) {
        PinRules.Problem problem = PinRules.check(pin);
        if (problem != PinRules.Problem.OK) throw new IllegalArgumentException("PIN: " + problem);
    }

    private static String requireValidQuestion(String question) {
        String trimmed = question.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_QUESTION_LENGTH) {
            throw new IllegalArgumentException("Length of the question");
        }
        return trimmed;
    }

    /** Returns the normalised answer, which the caller wipes. */
    private static char[] requireValidAnswer(char[] answer) {
        char[] normalized = CredentialHasher.normalizeAnswer(CharBuffer.wrap(answer));
        if (normalized.length < MIN_ANSWER_LENGTH) {
            Arrays.fill(normalized, '\0');
            throw new IllegalArgumentException("The answer is too short");
        }
        return normalized;
    }

    static boolean isAcceptableAnswer(@NonNull CharSequence answer) {
        char[] normalized = CredentialHasher.normalizeAnswer(answer);
        Arrays.fill(normalized, '\0');
        return normalized.length >= MIN_ANSWER_LENGTH;
    }
}
