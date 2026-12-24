package androidsamples.java.ManageExpenses.ui.settings;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Rates;

public class SettingsViewModel extends ViewModel {
    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();

    final LiveData<List<ExpenseGroup>> groups = mRepository.getGroups();
    final LiveData<Rates> rates = mRepository.getRates();
    final LiveData<List<RecurringItem>> rules = mRepository.getRules();
    final LiveData<List<ImportRow>> unreadableRows = mRepository.getImportRows();
}
