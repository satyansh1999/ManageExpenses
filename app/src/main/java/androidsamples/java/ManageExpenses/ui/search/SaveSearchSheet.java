package androidsamples.java.ManageExpenses.ui.search;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.SavedSearchResult;
import androidsamples.java.ManageExpenses.databinding.SheetSaveSearchBinding;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;

/** Asks for the name of a new {@link SavedSearch}, or for another name of one that is there. */
public class SaveSearchSheet extends EditorSheet {
    private static final String TAG = "save_search";
    private static final String SAVED = "search_saved";
    private static final String REPLACE = "replace_search";
    private static final String ARG_NAME = "name";
    private static final String ARG_FINDS = "finds";
    private static final String ARG_FILTER = "filter";
    private static final String ARG_ORDER = "order";
    private static final String ARG_ID = "id";

    /** What is on its way to the database, also while the phone is turned. */
    public static class Saving extends ViewModel {
        private boolean mBusy;
        /** Null once it has been dealt with. */
        private final MutableLiveData<SavedSearchResult> mResult = new MutableLiveData<>();

        private void start(Consumer<ExpenseRepository.Callback<SavedSearchResult>> work) {
            if (mBusy) return;
            mBusy = true;
            work.accept(new ExpenseRepository.Callback<>() {
                @Override
                public void onResult(SavedSearchResult result) {
                    mBusy = false;
                    mResult.setValue(result);
                }

                @Override
                public void onError(@NonNull Exception error) {
                    mBusy = false;
                }
            });
        }
    }

    private SheetSaveSearchBinding mBinding;
    private Saving mSaving;

    /**
     * Asks for the name of a new one.
     *
     * @param name to suggest
     * @param finds what it finds, in words
     */
    static void show(@NonNull Fragment screen, @NonNull String name, @NonNull String finds,
                     @NonNull SearchFilter filter, @NonNull SortOrder order) {
        Bundle args = new Bundle();
        args.putSerializable(ARG_FILTER, filter);
        args.putString(ARG_ORDER, order.name());
        show(screen, name, finds, args);
    }

    /** Asks for another name. */
    static void rename(@NonNull Fragment screen, @NonNull SavedSearch search, @NonNull String finds) {
        Bundle args = new Bundle();
        args.putString(ARG_ID, search.id.toString());
        show(screen, search.name, finds, args);
    }

    private static void show(Fragment screen, String name, String finds, Bundle args) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return; // double tap
        args.putString(ARG_NAME, name);
        args.putString(ARG_FINDS, finds);
        SaveSearchSheet sheet = new SaveSearchSheet();
        sheet.setArguments(args);
        sheet.showNow(fragments, TAG);
    }

    /** Call from {@code onViewCreated}. @param action receives the search as it is stored now */
    static void onSaved(@NonNull Fragment screen, @NonNull Consumer<SavedSearch> action) {
        screen.getChildFragmentManager().setFragmentResultListener(SAVED,
            screen.getViewLifecycleOwner(), (key, result) -> action.accept(fromBundle(result)));
    }

    // A saved search as the result of a fragment

    @NonNull
    static Bundle toBundle(@NonNull SavedSearch search) {
        Bundle bundle = new Bundle();
        bundle.putString("id", search.id.toString());
        bundle.putString("name", search.name);
        bundle.putInt("position", search.position);
        bundle.putString("content", search.content);
        return bundle;
    }

    @NonNull
    static SavedSearch fromBundle(@NonNull Bundle bundle) {
        return new SavedSearch(UUID.fromString(bundle.getString("id")), bundle.getString("name", ""),
            bundle.getInt("position"), bundle.getString("content", ""));
    }

    @Override
    protected boolean opensKeyboard() {
        return true;
    }

    /** Of a new one the button on the screen below. In the list of all there is none. */
    @Nullable
    @Override
    protected View opener() {
        View button = requireActivity().findViewById(R.id.save_search);
        return button != null && button.isShown() ? button : null;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetSaveSearchBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle args = requireArguments();
        mSaving = new ViewModelProvider(this).get(Saving.class);
        if (renamed() != null) mBinding.heading.setText(R.string.saved_search_rename_heading);
        mBinding.finds.setText(args.getString(ARG_FINDS));
        SearchFilter filter = filter();
        if (filter != null && filter.period() != null) {
            mBinding.note.setText(noteAbout(filter.period()));
            mBinding.note.setVisibility(View.VISIBLE);
        }
        prepareForErrors(mBinding.nameLayout);
        keepFocusVisible(mBinding.scroll);
        if (savedInstanceState == null) {
            mBinding.name.setText(args.getString(ARG_NAME));
            mBinding.name.selectAll();
            mBinding.name.requestFocus();
        }
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.buttons.save.setOnClickListener(v -> save(false));
        ConfirmDialog.onConfirmed(this, REPLACE, () -> save(true));
        mSaving.mResult.observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            mSaving.mResult.setValue(null);
            onResult(result);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    @StringRes
    private static int noteAbout(Period period) {
        switch (period) {
            case THIS_MONTH: return R.string.saved_search_note_this_month;
            case LAST_MONTH: return R.string.saved_search_note_last_month;
            default: return R.string.saved_search_note_this_year;
        }
    }

    /** The one that gets another name; null for a new one. */
    @Nullable
    private UUID renamed() {
        String id = requireArguments().getString(ARG_ID);
        return id == null ? null : UUID.fromString(id);
    }

    /** What a new one searches for; null if it is only a name that changes. */
    @Nullable
    private SearchFilter filter() {
        return (SearchFilter) requireArguments().getSerializable(ARG_FILTER);
    }

    private void save(boolean replaces) {
        String name = Objects.requireNonNull(mBinding.name.getText()).toString();
        ExpenseRepository repository = ExpenseRepository.getInstance();
        UUID renamed = renamed();
        SearchFilter filter = filter();
        mSaving.start(callback -> {
            if (renamed != null) {
                repository.renameSavedSearch(renamed, name, callback);
            } else {
                repository.addSavedSearch(name, Objects.requireNonNull(filter),
                    SortOrder.valueOf(requireArguments().getString(ARG_ORDER)), replaces, callback);
            }
        });
    }

    private void onResult(SavedSearchResult result) {
        switch (result.status) {
            case SAVED:
                getParentFragmentManager().setFragmentResult(
                    SAVED, toBundle(Objects.requireNonNull(result.search)));
                dismiss();
                break;
            case GONE:
                dismiss();
                break;
            case NAME_MISSING:
                showError(mBinding.nameLayout, getString(R.string.name_missing));
                break;
            case NAME_TOO_LONG:
                showError(mBinding.nameLayout, getResources().getQuantityString(
                    R.plurals.title_too_long, SavedSearch.MAX_NAME_LENGTH,
                    SavedSearch.MAX_NAME_LENGTH));
                break;
            case TOO_MANY: // only if a restore has added some meanwhile
                showError(mBinding.nameLayout,
                    getString(R.string.saved_searches_full, SavedSearch.MAX_COUNT));
                break;
            case NAME_TAKEN:
                if (renamed() != null) {
                    showError(mBinding.nameLayout, getString(R.string.saved_search_name_taken));
                } else {
                    ConfirmDialog.ask(this, REPLACE, getString(R.string.saved_search_replace_title,
                            Objects.requireNonNull(result.search).name),
                        getString(R.string.saved_search_replace_message),
                        getString(R.string.saved_search_replace));
                }
                break;
        }
    }
}
