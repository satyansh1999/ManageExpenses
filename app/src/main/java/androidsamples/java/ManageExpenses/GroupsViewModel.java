package androidsamples.java.ManageExpenses;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

public class GroupsViewModel extends ViewModel {
    final LiveData<List<ExpenseGroup>> groups = ExpenseRepository.getInstance().getGroups();
}
