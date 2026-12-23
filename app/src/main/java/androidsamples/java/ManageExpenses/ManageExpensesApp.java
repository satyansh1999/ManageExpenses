package androidsamples.java.ManageExpenses;

import android.app.Application;

public class ManageExpensesApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ExpenseRepository.init(this);
        AppLock.init(this);
    }
}
