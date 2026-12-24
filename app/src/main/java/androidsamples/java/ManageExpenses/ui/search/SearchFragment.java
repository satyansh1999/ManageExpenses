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
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.MenuProvider;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ConcatAdapter;

import com.google.android.material.button.MaterialButton;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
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
import androidsamples.java.ManageExpenses.logic.text.Texts;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.JustSaved;
import androidsamples.java.ManageExpenses.ui.common.RollingAmount;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseAdapter;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseSelection;
import androidsamples.java.ManageExpenses.ui.expenses.NewRows;
import androidsamples.java.ManageExpenses.ui.expenses.RowSwipe;
import androidsamples.java.ManageExpenses.ui.expenses.SharesBar;
import androidsamples.java.ManageExpenses.ui.expenses.SharesSheet;
import androidsamples.java.ManageExpenses.ui.motion.RowAnimator;

/**
 * Finds expenses in all groups. Shows the saved searches and the latest expenses as long as nothing is
 * searched. Its subclass {@link FoundExpensesFragment} shows what another tab has found.
 */
public class SearchFragment extends Fragment implements MenuProvider, SharesSheet.Source {
    /** How many expenses to show as long as nothing is searched. */
    private static final int LATEST = 20;
    /** How many letters of the name of a changed search must be left. */
    private static final int MIN_NAME = 3;
    private static final String SAVE_CHANGES = "save_changed_search";

    private SearchViewModel mViewModel;
    private FragmentSearchBinding mBinding;
    private ExpenseAdapter mAdapter;
    private SavedSearchSection mSavedSection;
    private FilterBar mFilterBar;
    private SharesBar mSharesBar;
    private RollingAmount mTotal;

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
        mSavedSection =
            new SavedSearchSection(requireContext(), this::open, this::openSavedSearches);
        mBinding.list.setAdapter(mAdapter);
        RowAnimator.moveRowsOf(mBinding.list);
        ExpenseSelection.attach(this, mAdapter)
            .setOnModeChanged(active -> mSavedSection.setEnabled(!active));
        RowSwipe.attach(this, mBinding.list, mAdapter);
        JustSaved.onSaved(this, new NewRows(mBinding.list, mAdapter)::show);
        mTotal = new RollingAmount(mBinding.results.resultTotal);

        if (isSearch()) setUpText();
        else mBinding.textLayout.setVisibility(View.GONE);
        mFilterBar = new FilterBar(
            this, mBinding.head.filters, true, mViewModel::getFilter, this::setFilter);
        if (isSearch()) mFilterBar.tellPeriodsApart();
        mSharesBar = new SharesBar(
            this, mBinding.results.shares, mViewModel::getFilter, this::setFilter);

        SortOrder.onChosen(this, order -> {
            mViewModel.setOrder(order);
            showSavedLine();
            SearchResult result = mViewModel.result.getValue();
            if (result == null || showsOnlyLatest(result)) return;
            mAdapter.submitList(order.sort(result.items), () -> {
                if (mBinding != null) mBinding.list.scrollToPosition(0);
            });
        });
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        mViewModel.filter().observe(getViewLifecycleOwner(), filter -> {
            mFilterBar.show();
            showSavedLine();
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
        mViewModel.saved().observe(getViewLifecycleOwner(), saved -> {
            showSavedLine();
            showState();
        });
        mFilterBar.texts().observe(getViewLifecycleOwner(), texts -> showState());
        mBinding.head.savedLine.openSaved.setOnClickListener(v -> openSavedSearches());
        mBinding.head.savedLine.openSaved.addOnLayoutChangeListener((v, left, top, right, bottom,
                                                                     oldLeft, oldTop, oldRight,
                                                                     oldBottom) -> {
            if (right - left != oldRight - oldLeft) {
                v.post(() -> {
                    if (mBinding != null) showSavedLine(); // with as much of the name as fits now
                });
            }
        });
        mBinding.head.savedLine.saveSearch.setOnClickListener(v -> save());
        ChoiceDialog.onChosen(this, SAVE_CHANGES, index -> {
            if (index == 0) update();
            else saveAsNew();
        });
        SaveSearchSheet.onSaved(this, search -> {
            mViewModel.setOpen(search);
            showSavedLine();
            mBinding.head.savedLine.openSaved.announceForAccessibility(
                getString(R.string.saved_search_saved_as, search.name));
        });
        SavedSearchesFragment.onOpened(this, this::open);
    }

    private void openSavedSearches() {
        hideKeyboard();
        Ui.navigate(this, SearchFragmentDirections.openSavedSearches());
    }

    /** Puts what it searches for in place of the text, the filters and the order. */
    private void open(SavedSearch search) {
        SearchFilter before = mViewModel.getFilter();
        mViewModel.open(search);
        mBinding.text.setText(mViewModel.getFilter().text()); // changes nothing in the filter
        hideKeyboard();
        showSavedLine();
        if (before.equals(mViewModel.getFilter())) showState(); // else once there is a result
        mBinding.list.scrollToPosition(0);
    }

    /** The line that says which one is open and lets the user save. There only during a search. */
    private void showSavedLine() {
        List<SavedSearch> saved = mViewModel.saved().getValue();
        boolean isShown = isSearch() && saved != null && !mViewModel.getFilter().isEmpty();
        mBinding.head.savedLine.getRoot().setVisibility(isShown ? View.VISIBLE : View.GONE);
        if (!isShown) return;
        SavedSearch open = mViewModel.getOpen();
        boolean isChanged = mViewModel.isChanged(AppCurrency.get(requireContext()));
        MaterialButton openSaved = mBinding.head.savedLine.openSaved;
        // Not gone, so that the other button stays at the end.
        openSaved.setVisibility(
            open == null && saved.isEmpty() ? View.INVISIBLE : View.VISIBLE);
        openSaved.setIconResource(
            open == null ? R.drawable.ic_bookmark : R.drawable.ic_bookmark_filled);
        openSaved.setText(open == null ? getString(R.string.saved_searches)
            : isChanged ? describeChanged(openSaved, open.name) : open.name);
        openSaved.setContentDescription(open == null ? null // the text
            : isChanged ? getString(R.string.saved_search_changed, open.name) : open.name);
        Button save = mBinding.head.savedLine.saveSearch;
        save.setVisibility(open == null || isChanged ? View.VISIBLE : View.GONE);
        save.setText(
            open == null ? R.string.saved_search_save : R.string.saved_search_save_changes);
    }

    /**
     * "Goa trip · Changed". A long name is cut, and not the end of the text, as a button would. If
     * nearly nothing of the name would be left, only the name: the button "Save…" says the rest.
     */
    private String describeChanged(Button button, String name) {
        String text = getString(R.string.saved_search_changed, name);
        int width = button.getWidth() - button.getCompoundPaddingStart()
            - button.getCompoundPaddingEnd();
        if (button.getWidth() == 0) return text; // comes here again after the layout
        for (int length = name.length() - 1; button.getPaint().measureText(text) > width; length--) {
            if (length < MIN_NAME) return name;
            text = getString(R.string.saved_search_changed,
                Objects.requireNonNull(Texts.cut(name, length)).trim() + "…");
        }
        return text;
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
                showSavedLine();
                if (result.search == null) return;
                Ui.showMessage(requireActivity(),
                    getString(R.string.saved_search_updated, result.search.name));
            });
    }

    /** Above the latest expenses. */
    private void showSavedSection(boolean onlyLatest, boolean hasLatest) {
        List<SavedSearch> saved = mViewModel.saved().getValue();
        FilterTexts texts = mFilterBar.texts().getValue();
        // Not before the first layout: after a rotation the list goes to where it was.
        boolean wasAtTop = mBinding.list.getChildCount() > 0
            && !mBinding.list.canScrollVertically(-1);
        if (onlyLatest && saved != null && texts != null && !saved.isEmpty()) {
            mSavedSection.show(SavedSearchText.of(saved, texts), hasLatest);
            if (mBinding.list.getAdapter() == mAdapter) { // the first time
                mBinding.list.setAdapter(new ConcatAdapter(mSavedSection, mAdapter));
            }
        } else {
            mSavedSection.hide();
        }
        // Else what is added at the top would be out of sight.
        if (wasAtTop) mBinding.list.scrollToPosition(0);
    }

    // The list

    /** The old result stays until the new one is there. */
    private void showState() {
        SearchResult result = mViewModel.result.getValue();
        if (result == null) return;
        // All at once, so that the latest expenses do not make room for the saved searches later.
        if (isSearch() && (mViewModel.saved().getValue() == null
            || mFilterBar.texts().getValue() == null)) return;
        boolean onlyLatest = showsOnlyLatest(result);
        List<ExpenseItem> items = onlyLatest
            ? result.latest(LocalDate.now(), LATEST) : mViewModel.getOrder().sort(result.items);
        showSavedSection(onlyLatest, !items.isEmpty());
        boolean hasSection = mSavedSection.getItemCount() > 0;
        boolean empty = items.isEmpty() && !hasSection;
        mBinding.latest.setVisibility(
            onlyLatest && !empty && !hasSection ? View.VISIBLE : View.GONE);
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
        SearchResult result = mViewModel.result.getValue();
        menu.findItem(R.id.sort).setVisible(
            result != null && !showsOnlyLatest(result) && !result.items.isEmpty());
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() != R.id.sort) return false;
        SortOrder.ask(this, mViewModel.getOrder());
        return true;
    }
}
