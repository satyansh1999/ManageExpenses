package io.github.satyanshs.kakei.ui.settings;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.ImportRow;
import io.github.satyanshs.kakei.data.model.RecurringItem;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.logic.money.Rates;

public class SettingsViewModel extends ViewModel {
    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();

    final LiveData<List<ExpenseGroup>> groups = mRepository.getGroups();
    final LiveData<Rates> rates = mRepository.getRates();
    final LiveData<List<RecurringItem>> rules = mRepository.getRules();
    final LiveData<List<ImportRow>> unreadableRows = mRepository.getImportRows();
}
