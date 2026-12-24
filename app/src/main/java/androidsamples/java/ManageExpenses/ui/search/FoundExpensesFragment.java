package androidsamples.java.ManageExpenses.ui.search;

/**
 * The expenses behind a bar, a day or a total: the search without its text field, inside the tab
 * that opened it. Its filter starts as the argument {@code filter}, and the chips can change it.
 */
public class FoundExpensesFragment extends SearchFragment {
    @Override
    boolean isSearch() {
        return false;
    }
}
