package androidsamples.java.ManageExpenses;

import android.app.Application;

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
