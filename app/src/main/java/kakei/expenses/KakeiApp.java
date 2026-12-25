package kakei.expenses;

import android.app.Application;

import kakei.expenses.data.backup.AutoBackup;
import kakei.expenses.data.repository.ExpenseRepository;
import kakei.expenses.lock.AppLock;
import kakei.expenses.ui.theme.ThemePrefs;

public class KakeiApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ThemePrefs.applyMode(this);
        ExpenseRepository.init(this);
        AppLock.init(this);
        AutoBackup.init(this);
        Upkeep.init(this);
    }
}
