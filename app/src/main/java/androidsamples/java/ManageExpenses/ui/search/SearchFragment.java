package androidsamples.java.ManageExpenses.ui.search;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.MenuProvider;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.FloatingWindow;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.SearchStore;
import androidsamples.java.ManageExpenses.databinding.FragmentSearchBinding;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SearchResult;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.JustSaved;
import androidsamples.java.ManageExpenses.ui.common.RollingAmount;
import androidsamples.java.ManageExpenses.ui.common.ShrinkOnScroll;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseAdapter;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseSelection;
import androidsamples.java.ManageExpenses.ui.expenses.NewRows;
import androidsamples.java.ManageExpenses.ui.expenses.RowSwipe;
import androidsamples.java.ManageExpenses.ui.expenses.SharesBar;
import androidsamples.java.ManageExpenses.ui.expenses.SharesSheet;
import androidsamples.java.ManageExpenses.ui.motion.RowAnimator;

/**
 * Finds expenses in all groups. Shows the latest expenses as long as nothing is searched. A search can
 * be saved with the floating button, and opened again from the {@link SavedSearchesSheet}; its name is
 * then the title. The subclass {@link FoundExpensesFragment} shows what another tab has found.
 */
public class SearchFragment extends Fragment implements MenuProvider, SharesSheet.Source {
    /** How many expenses to show as long as nothing is searched. */
    private static final int LATEST = 20;
    private static final String SAVE_CHANGES = "save_changed_search";

    private SearchViewModel mViewModel;
    private FragmentSearchBinding mBinding;
    private ExpenseAdapter mAdapter;
    private FilterBar mFilterBar;
    private SharesBar mSharesBar;
    private RollingAmount mTotal;
    /** Whether expenses are selected, which hides what would lead away from them. */
    private boolean mIsSelecting;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(SearchViewModel.class);
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentSearchBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mAdapter = new ExpenseAdapter(true, item -> Ui.navigate(this, NavGraphDirections
            .editExpense(item.expense.groupId).setExpenseId(item.expense.id)));
        mAdapter.observeTags(getViewLifecycleOwner());
        mBinding.list.setAdapter(mAdapter);
        RowAnimator.moveRowsOf(mBinding.list);
        mIsSelecting = false; // until it says so
        ExpenseSelection.attach(this, mAdapter).setOnModeChanged(active -> {
            mIsSelecting = active;
            showSaveButton();
        });
        RowSwipe.attach(this, mBinding.list, mAdapter);
        JustSaved.onSaved(this, new NewRows(mBinding.list, mAdapter)::show);
        mTotal = new RollingAmount(mBinding.results.resultTotal);

        if (isSearch()) setUpText();
        else mBinding.textLayout.setVisibility(View.GONE);
        mFilterBar = new FilterBar(
            this, mBinding.filters, true, mViewModel::getFilter, this::setFilter);
        if (isSearch()) mFilterBar.tellPeriodsApart();
        mSharesBar = new SharesBar(
            this, mBinding.results.shares, mViewModel::getFilter, this::setFilter);

        SortOrder.onChosen(this, order -> {
            mViewModel.setOrder(order);
            showSaveButton();
            SearchResult result = mViewModel.result.getValue();
            if (result == null || showsOnlyLatest(result)) return;
            mAdapter.submitList(order.sort(result.items), () -> {
                if (mBinding != null) mBinding.list.scrollToPosition(0);
            });
        });
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        mViewModel.filter().observe(getViewLifecycleOwner(), filter -> {
            mFilterBar.show();
            showSaved();
        });
        mViewModel.result.observe(getViewLifecycleOwner(), result -> showState());
        if (isSearch()) setUpSavedSearches();
    }

    /** False if the screen is only about its filter: then there is no text, and no filter finds all. */
    boolean isSearch() {
        return true;
    }

    private void setFilter(SearchFilter filter) {
        mViewModel.setFilter(filter);
        mBinding.list.scrollToPosition(0);
    }

    @Override
    public void observeShown(@NonNull LifecycleOwner owner,
                             @NonNull Consumer<List<ExpenseItem>> onShown) {
        mViewModel.result.observe(owner, result -> onShown.accept(result.items));
    }

    private void setUpText() {
        mBinding.text.setText(mViewModel.getFilter().text());
        mBinding.text.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                mViewModel.setFilter(mViewModel.getFilter().withText(s.toString()));
            }
        });
        mBinding.text.setOnEditorActionListener((v, action, event) -> {
            hideKeyboard();
            return true;
        });
    }

    /** Puts the cursor into the search field and opens the keyboard. */
    public void startTyping() {
        mBinding.text.requestFocus();
        mBinding.text.setSelection(mBinding.text.length());
        keyboard().show(WindowInsetsCompat.Type.ime());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void hideKeyboard() {
        keyboard().hide(WindowInsetsCompat.Type.ime());
        mBinding.text.clearFocus();
    }

    private WindowInsetsControllerCompat keyboard() {
        return new WindowInsetsControllerCompat(requireActivity().getWindow(), mBinding.text);
    }

    // Saved searches

    private void setUpSavedSearches() {
        mViewModel.saved().observe(getViewLifecycleOwner(), saved -> showSaved());
        mBinding.list.addOnScrollListener(new ShrinkOnScroll(mBinding.saveSearch));
        mBinding.saveSearch.setOnClickListener(v -> save());
        mBinding.getRoot().addOnLayoutChangeListener((v, left, top, right, bottom,
                                                      oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top == oldBottom - oldTop) return;
            v.post(() -> {
                if (mBinding != null) showSaveButton(); // or not, for the keyboard
            });
        });
        ChoiceDialog.onChosen(this, SAVE_CHANGES, index -> {
            if (index == 0) update();
            else saveAsNew();
        });
        SaveSearchSheet.onSaved(this, search -> {
            mViewModel.setOpen(search);
            showSaved();
            mBinding.getRoot().announceForAccessibility(
                getString(R.string.saved_search_saved_as, search.name));
        });
        SavedSearchesFragment.onOpened(this, this::open);
    }

    /** All of them, to order, rename and delete them. */
    void openSavedSearches() {
        hideKeyboard();
        Ui.navigate(this, SearchFragmentDirections.openSavedSearches());
    }

    /** Puts what it searches for in place of the text, the filters and the order. */
    void open(@NonNull SavedSearch search) {
        SearchFilter before = mViewModel.getFilter();
        mViewModel.open(search);
        mBinding.text.setText(mViewModel.getFilter().text()); // changes nothing in the filter
        hideKeyboard();
        showSaved();
        if (before.equals(mViewModel.getFilter())) showState(); // else once there is a result
        mBinding.list.scrollToPosition(0);
    }

    private void showSaved() {
        if (!isSearch()) return;
        showTitle();
        showSaveButton();
    }

    /** After a back gesture this comes once the screen is there, and all else before. */
    @Override
    public void onResume() {
        super.onResume();
        if (isSearch()) showTitle();
    }

    /** The name of the saved search that is open. Not while the screen is only leaving or coming. */
    private void showTitle() {
        ActionBar bar = ((AppCompatActivity) requireActivity()).getSupportActionBar();
        NavDestination inFront =
            NavHostFragment.findNavController(this).getCurrentDestination();
        if (bar == null || !(inFront instanceof FloatingWindow || Ui.isInFront(this))) return;
        SavedSearch open = mViewModel.getOpen();
        bar.setTitle(open == null ? getString(R.string.tab_search) : open.name);
    }

    /** There as long as something is searched that is not saved like this, and there is room. */
    private void showSaveButton() {
        SavedSearch open = mViewModel.getOpen();
        boolean isShown = isSearch() && !mIsSelecting && hasRoomForButton()
            && mViewModel.saved().getValue() != null
            && !mViewModel.getFilter().isEmpty()
            && (open == null || mViewModel.isChanged(AppCurrency.get(requireContext())));
        if (!isShown) {
            mBinding.saveSearch.hide();
            return;
        }
        mBinding.saveSearch.setText(
            open == null ? R.string.saved_search_save : R.string.saved_search_save_changes);
        mBinding.saveSearch.show();
    }

    /** On its side, with the keyboard open, the button would cover the field and its cross. */
    private boolean hasRoomForButton() {
        int height = mBinding.getRoot().getHeight();
        return height == 0 // not known yet
            || height - mBinding.textLayout.getBottom() >= mBinding.list.getPaddingBottom();
    }

    private void save() {
        hideKeyboard();
        SavedSearch open = mViewModel.getOpen();
        if (open == null) {
            saveAsNew();
            return;
        }
        ChoiceDialog.askWhatToDo(this, SAVE_CHANGES,
            getString(R.string.saved_search_text, open.name),
            new String[] {getString(R.string.saved_search_update),
                getString(R.string.saved_search_save_as_new)});
    }

    private void saveAsNew() {
        List<SavedSearch> saved = mViewModel.saved().getValue();
        FilterTexts texts = mFilterBar.texts().getValue();
        if (saved == null || texts == null) return;
        if (saved.size() >= SavedSearch.MAX_COUNT) {
            Ui.showMessage(requireActivity(),
                getString(R.string.saved_searches_full, SavedSearch.MAX_COUNT),
                R.string.import_rows_show, () -> {
                    if (mBinding != null) openSavedSearches();
                });
            return;
        }
        SearchFilter filter = mViewModel.toSave(AppCurrency.get(requireContext()));
        SortOrder order = mViewModel.getOrder();
        SaveSearchSheet.show(this, SearchStore.freeName(texts.name(filter), saved),
            texts.describe(SearchContent.of(filter, order)), filter, order);
    }

    private void update() {
        SavedSearch open = mViewModel.getOpen();
        if (open == null) return;
        ExpenseRepository.getInstance().updateSavedSearch(open.id,
            mViewModel.toSave(AppCurrency.get(requireContext())), mViewModel.getOrder(), result -> {
                if (result.search == null) mViewModel.close(); // it was deleted
                else mViewModel.setOpen(result.search);
                if (mBinding == null) return;
                showSaved();
                if (result.search == null) return;
                Ui.showMessage(requireActivity(),
                    getString(R.string.saved_search_updated, result.search.name));
            });
    }

    // The list

    /** The old result stays until the new one is there. */
    private void showState() {
        SearchResult result = mViewModel.result.getValue();
        if (result == null) return;
        boolean onlyLatest = showsOnlyLatest(result);
        List<ExpenseItem> items = onlyLatest
            ? result.latest(LocalDate.now(), LATEST) : mViewModel.getOrder().sort(result.items);
        boolean empty = items.isEmpty();
        mBinding.latest.setVisibility(onlyLatest && !empty ? View.VISIBLE : View.GONE);
        mBinding.results.resultLine.setVisibility(onlyLatest || empty ? View.GONE : View.VISIBLE);
        mBinding.list.setVisibility(empty ? View.GONE : View.VISIBLE);
        mBinding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (onlyLatest) {
            mSharesBar.hide();
            mBinding.empty.show(
                R.drawable.ic_search, R.string.search_empty, R.string.search_empty_hint);
        } else {
            mBinding.empty.show(R.drawable.ic_search, R.string.search_nothing,
                result.missingRate != null
                    ? getString(R.string.filter_no_rate_hint, result.missingRate)
                    : getString(isSearch() ? R.string.search_nothing_hint
                        : R.string.filter_nothing_hint));
            mBinding.results.resultCount.setText(Ui.describeCount(requireContext(),
                R.plurals.expense_count, items.size(), result.converted));
            mTotal.show(result.totalMinor);
            mSharesBar.show(items);
        }
        mAdapter.setSearchedText(result.filter.text());
        Ui.showList(mBinding.list, mAdapter, items);
        requireActivity().invalidateMenu();
    }

    private boolean showsOnlyLatest(SearchResult result) {
        return isSearch() && result.filter.isEmpty();
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.search, menu);
    }

    /** The latest expenses have an order of their own, and nothing found has none. */
    @Override
    public void onPrepareMenu(@NonNull Menu menu) {
        menu.findItem(R.id.open_saved).setVisible(isSearch());
        SearchResult result = mViewModel.result.getValue();
        menu.findItem(R.id.sort).setVisible(
            result != null && !showsOnlyLatest(result) && !result.items.isEmpty());
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.sort) {
            SortOrder.ask(this, mViewModel.getOrder());
        } else if (item.getItemId() == R.id.open_saved) {
            hideKeyboard();
            SavedSearchesSheet.show(this);
        } else {
            return false;
        }
        return true;
    }
}
