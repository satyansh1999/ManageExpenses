package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Computes a value from other LiveData on a background thread, again whenever one of them changes.
 * Emits nothing until all of them have a value.
 */
public final class ComputedLiveData<T> extends MediatorLiveData<T> {
    /** Gets the current values on the main thread and returns the work for the other thread. */
    public interface Preparation<T> {
        /** @return null if there is nothing to compute yet */
        @Nullable
        @MainThread
        Supplier<T> prepare();
    }

    private final Executor mExecutor;
    private final Preparation<T> mPreparation;
    private final Set<LiveData<?>> mWaitingFor = new HashSet<>();
    /** Written on the main thread; tells the other thread that its work is out of date. */
    private volatile int mVersion;

    public ComputedLiveData(@NonNull Executor executor, @NonNull Preparation<T> preparation,
                            @NonNull LiveData<?>... sources) {
        mExecutor = executor;
        mPreparation = preparation;
        for (LiveData<?> source : sources) mWaitingFor.add(source);
        for (LiveData<?> source : sources) {
            addSource(source, value -> {
                mWaitingFor.remove(source);
                if (mWaitingFor.isEmpty()) compute();
            });
        }
    }

    private void compute() {
        Supplier<T> work = mPreparation.prepare();
        if (work == null) return;
        int version = ++mVersion;
        mExecutor.execute(() -> {
            if (version != mVersion) return;
            T value = work.get();
            if (version == mVersion) postValue(value);
        });
    }
}
