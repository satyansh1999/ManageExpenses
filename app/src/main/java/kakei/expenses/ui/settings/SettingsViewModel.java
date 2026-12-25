package kakei.expenses.ui.settings;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import kakei.expenses.data.model.ExpenseGroup;
import kakei.expenses.data.model.ImportRow;
import kakei.expenses.data.model.RecurringItem;
import kakei.expenses.data.repository.ExpenseRepository;
import kakei.expenses.logic.money.Rates;

public class SettingsViewModel extends ViewModel {
    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();

    final LiveData<List<ExpenseGroup>> groups = mRepository.getGroups();
    final LiveData<Rates> rates = mRepository.getRates();
    final LiveData<List<RecurringItem>> rules = mRepository.getRules();
    final LiveData<List<ImportRow>> unreadableRows = mRepository.getImportRows();
}
