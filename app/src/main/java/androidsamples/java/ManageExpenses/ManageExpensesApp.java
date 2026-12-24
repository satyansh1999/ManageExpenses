package androidsamples.java.ManageExpenses;

import android.app.Application;

import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

public class ManageExpensesApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ThemePrefs.applyMode(this);
        ExpenseRepository.init(this);
        AppLock.init(this);
        AutoBackup.init(this);
        Upkeep.init(this);
        MonthWidget.init(this);
    }
}
