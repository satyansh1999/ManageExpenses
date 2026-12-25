package io.github.satyanshs.kakei;

import android.app.Application;

import io.github.satyanshs.kakei.data.backup.AutoBackup;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.lock.AppLock;
import io.github.satyanshs.kakei.ui.theme.ThemePrefs;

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
