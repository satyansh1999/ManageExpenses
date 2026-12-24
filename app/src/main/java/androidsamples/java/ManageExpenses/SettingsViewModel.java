package androidsamples.java.ManageExpenses;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

public class SettingsViewModel extends ViewModel {
    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();

    final LiveData<List<ExpenseGroup>> groups = mRepository.getGroups();
    final LiveData<Rates> rates = mRepository.getRates();
    final LiveData<List<RecurringItem>> rules = mRepository.getRules();
    final LiveData<List<ImportRow>> unreadableRows = mRepository.getImportRows();
}
