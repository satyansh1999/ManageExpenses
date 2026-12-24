package androidsamples.java.ManageExpenses.testing;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Configuration;
import androidx.work.ListenableWorker;
import androidx.work.Worker;
import androidx.work.WorkerFactory;
import androidx.work.WorkerParameters;
import androidx.work.testing.WorkManagerTestInitHelper;

/** Background work that does nothing, for tests in which the real one would get in the way. */
public final class NoWork extends Worker {
    private NoWork(Context context, WorkerParameters parameters) {
        super(context, parameters);
    }

    @NonNull
    @Override
    public Result doWork() {
        return Result.success();
    }

    /** Call before anything schedules work. */
    public static void start(@NonNull Context context) {
        WorkManagerTestInitHelper.initializeTestWorkManager(context,
            new Configuration.Builder().setWorkerFactory(new WorkerFactory() {
                @Override
                public ListenableWorker createWorker(@NonNull Context context, @NonNull String name,
                                                     @NonNull WorkerParameters parameters) {
                    return new NoWork(context, parameters);
                }
            }).build());
    }
}
