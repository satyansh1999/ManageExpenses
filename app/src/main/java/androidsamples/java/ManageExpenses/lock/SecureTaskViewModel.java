package androidsamples.java.ManageExpenses.lock;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * For the screens of the lock: checks one secret at a time in the background and keeps the result
 * for the screen, also if it is just being turned.
 *
 * <p>Subclasses keep what was typed and wipe it in {@link #onCleared()}. None of it goes into saved
 * state, so if Android closes the app in the background, the screen starts again from the
 * beginning. That is intended, although other screens of the app keep what was typed.
 */
public class SecureTaskViewModel extends ViewModel {
    static final class Outcome {
        /** The number given to {@link #run}. */
        final int task;
        /** Null if the task failed, for example because nothing could be saved. */
        @Nullable final Object value;

        private Outcome(int task, @Nullable Object value) {
            this.task = task;
            this.value = value;
        }
    }

    /**
     * One thread for all of them, so that tries are counted one after the other. Only for the lock:
     * a long backup on this thread would keep the user from unlocking.
     */
    private static final ExecutorService EXECUTOR =
        Executors.newSingleThreadExecutor(work -> new Thread(work, "app-lock"));

    private final Handler mMainThread = new Handler(Looper.getMainLooper());
    private final MutableLiveData<Outcome> mOutcome = new MutableLiveData<>();
    private final MutableLiveData<Boolean> mBusy = new MutableLiveData<>(false);
    /** The running task. A result of any other one is no longer wanted. */
    private Object mRunning;

    /** Null when there is nothing to handle. */
    @NonNull
    final LiveData<Outcome> outcome() {
        return mOutcome;
    }

    @NonNull
    final LiveData<Boolean> busy() {
        return mBusy;
    }

    public final boolean isBusy() {
        return mRunning != null;
    }

    /** Call when the outcome was handled, so that it does not come again after a rotation. */
    @MainThread
    final void consumeOutcome() {
        mOutcome.setValue(null);
    }

    /**
     * Forgets a result that has not been handled, also that of a task which is still running. The
     * task itself goes on, so a wrong try still counts.
     */
    @MainThread
    final void dropOutcome() {
        mRunning = null;
        mBusy.setValue(false);
        mOutcome.setValue(null);
    }

    /** @return false if another task is running; this one is then not started */
    @MainThread
    final boolean run(int number, @NonNull Callable<?> task) {
        if (isBusy()) return false;
        Object running = new Object();
        mRunning = running;
        mBusy.setValue(true);
        EXECUTOR.execute(() -> {
            Object value;
            try {
                value = task.call();
            } catch (Exception e) {
                value = null;
            }
            Outcome outcome = new Outcome(number, value);
            mMainThread.post(() -> {
                if (mRunning != running) return;
                mRunning = null;
                mBusy.setValue(false);
                mOutcome.setValue(outcome);
            });
        });
        return true;
    }
}
