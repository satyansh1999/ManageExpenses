package androidsamples.java.ManageExpenses;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

public class GroupsViewModel extends ViewModel {
    /** The months, latest first, then the custom groups. */
    final LiveData<List<GroupSummary>> groups = ExpenseRepository.getInstance().getGroupSummaries();
}
