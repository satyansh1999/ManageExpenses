package androidsamples.java.ManageExpenses;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

/**
 * What has to be done regularly: adding recurring expenses, making automatic backups and emptying the
 * trash. It happens when the app is opened, once a day, and in the background while the app is
 * closed. Both ways may overlap, as each task checks by itself whether it has been done.
 *
 * <p>For the trash, a run in the background counts as a start of the app. The process may be days
 * old by then, and it is what notices early that the clock has changed. The trash always comes
 * first; see {@code checkClock} in {@link ExpenseRepository}.
 *
 * <p>The background work exists only for users who have a recurring expense or the automatic backup.
 * It needs no network. Android decides when exactly it runs, and may delay it for hours.
 */
public final class Upkeep {
    static final String WORK_NAME = "upkeep";
    /** Often enough to add an expense on its day, although Android delays the work. */
    private static final int HOURS = 6;

    private Upkeep() {}

    /** Call once, when the app starts, after the repository and {@link AutoBackup}. */
    static void init(@NonNull Application app) {
        app.registerActivityLifecycleCallbacks(new OnOpened());
    }

    /**
     * Starts the background work unless it exists. It ends by itself when there is nothing to do any
     * more. Can be called on any thread.
     */
    public static void schedule(@NonNull Context context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(UpkeepWorker.class, HOURS, TimeUnit.HOURS).build());
    }

    /** What is done when the app is opened. */
    static void run(@NonNull Context context) {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        repository.purgeTrash();
        // The backup afterwards, so that it has the expenses of today.
        repository.addDueExpenses(new ExpenseRepository.Callback<Integer>() {
            @Override
            public void onResult(Integer added) {
                AutoBackup.getInstance().runIfDue();
            }

            @Override
            public void onError(@NonNull Exception error) {
                AutoBackup.getInstance().runIfDue();
            }
        });
        repository.scheduleUpkeepIfNeeded();
        if (AutoBackup.getInstance().isEnabled()) schedule(context);
    }

    /**
     * Android can keep the process of an app for weeks, so the start of the process is not enough:
     * this looks each time a screen appears whether a new day has begun.
     */
    private static final class OnOpened implements Application.ActivityLifecycleCallbacks {
        @Nullable private LocalDate mLast;

        @Override
        public void onActivityStarted(@NonNull Activity activity) {
            LocalDate today = LocalDate.now();
            if (today.equals(mLast)) return;
            mLast = today;
            run(activity.getApplicationContext());
        }

        @Override
        public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle state) {}

        @Override
        public void onActivityResumed(@NonNull Activity activity) {}

        @Override
        public void onActivityPaused(@NonNull Activity activity) {}

        @Override
        public void onActivityStopped(@NonNull Activity activity) {}

        @Override
        public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {}

        @Override
        public void onActivityDestroyed(@NonNull Activity activity) {}
    }

    /** Public, because WorkManager creates it by its name. */
    public static final class UpkeepWorker extends Worker {
        public UpkeepWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
            super(context, parameters);
        }

        @NonNull
        @Override
        public Result doWork() {
            ExpenseRepository repository = ExpenseRepository.getInstance();
            AutoBackup backup = AutoBackup.getInstance();
            boolean failed = false;
            try {
                repository.purgeTrashNow();
            } catch (Exception e) {
                failed = true;
            }
            try {
                repository.addDueExpensesNow();
            } catch (Exception e) {
                failed = true; // for example because the storage is full
            }
            try {
                backup.runIfDueAndWait();
            } catch (InterruptedException e) {
                return Result.retry(); // Android stops the work
            }
            if (!backup.isEnabled() && !repository.hasActiveRules()) {
                WorkManager.getInstance(getApplicationContext()).cancelUniqueWork(WORK_NAME);
            }
            return failed ? Result.retry() : Result.success();
        }
    }
}
