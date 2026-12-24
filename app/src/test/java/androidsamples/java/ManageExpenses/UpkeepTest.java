package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.lifecycle.MutableLiveData;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.work.Configuration;
import androidx.work.ListenableWorker;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.testing.TestWorkerBuilder;
import androidx.work.testing.WorkManagerTestInitHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;

/** The regular work, in the background and when the app is opened. Uses the repository of the app. */
@RunWith(AndroidJUnit4.class)
public class UpkeepTest {
    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final ExpenseRepository mUsual = ExpenseRepository.getInstance();
    private ExpenseRepository mRepository;

    @Before
    public void startApp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(mContext,
            new Configuration.Builder().build());
        ExpenseRepository.setInstance(null); // the usual one has the database of an earlier test
        ExpenseRepository.init(mContext);
        mRepository = ExpenseRepository.getInstance();
        AutoBackup.init(mContext);
    }

    @After
    public void restoreUsual() {
        ExpenseRepository.setInstance(mUsual);
        AutoBackup.init(mContext);
    }

    private boolean isScheduled() {
        try {
            List<WorkInfo> work = WorkManager.getInstance(mContext)
                .getWorkInfosForUniqueWork(Upkeep.WORK_NAME).get();
            return !work.isEmpty() && !work.get(0).getState().isFinished();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private ListenableWorker.Result work() throws Exception {
        // On another thread, as WorkManager does.
        ExecutorService thread = Executors.newSingleThreadExecutor();
        try {
            Upkeep.UpkeepWorker worker =
                TestWorkerBuilder.from(mContext, Upkeep.UpkeepWorker.class, thread).build();
            return thread.submit(worker::doWork).get(10, TimeUnit.SECONDS);
        } finally {
            thread.shutdown();
        }
    }

    private RecurringRule addRule() {
        LocalDate today = LocalDate.now();
        RecurringRule rule = RecurringRule.create("Rent", 1, null, null, null, null, Unit.DAY, 1,
            today, null);
        assertEquals(1, Await.<RecurringResult>result(c -> mRepository.addRule(rule, c)).added);
        return rule;
    }

    private int count() {
        return Await.value(mRepository.search(new MutableLiveData<>(SearchFilter.ALL))).items.size();
    }

    @Test
    public void nothingToDo_nothingIsScheduled() {
        Upkeep.run(mContext);
        assertEquals(0, (int) Await.<Integer>result(mRepository::addDueExpenses));
        assertTrue(!isScheduled());
    }

    @Test
    public void aRule_startsTheWork_whichEndsByItself() throws Exception {
        RecurringRule rule = addRule();
        Screens.waitUntil(this::isScheduled);
        assertEquals(ListenableWorker.Result.success(), work());
        assertTrue(isScheduled());
        assertEquals("already added", 1, count());

        Await.<Boolean>result(c -> mRepository.deleteRule(rule.id, c));
        assertEquals(ListenableWorker.Result.success(), work());
        Screens.waitUntil(() -> !isScheduled());
    }

    @Test
    public void openingAndWorkingAtTheSameTime_addsOnce() throws Exception {
        RecurringRule rule = RecurringRule.create("Rent", 1, null, null, null, null, Unit.DAY, 1,
            LocalDate.now().minusDays(20), null);
        // As after a restore: the rule is there, and nothing has been added yet.
        ExpenseDatabase database =
            ExpenseDatabase.builder(mContext, "upkeep-test").allowMainThreadQueries().build();
        database.recurringDao().insertRule(rule);
        ExpenseRepository repository =
            new ExpenseRepository(mContext, database, LocalDateTime::now);
        ExpenseRepository.setInstance(repository);
        try {
            Upkeep.run(mContext);
            assertEquals(ListenableWorker.Result.success(), work());
            Await.<Integer>result(repository::addDueExpenses);
            assertEquals(21, database.expenseDao().allExpenses().size());
            assertEquals(21, database.recurringDao().allOccurrences().size());
        } finally {
            ExpenseRepository.setInstance(mRepository);
            database.close();
            mContext.deleteDatabase("upkeep-test");
        }
    }
}
