package androidsamples.java.ManageExpenses.ui.common;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.QuickAddActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.GroupSummary;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.ItemPickerBinding;
import androidsamples.java.ManageExpenses.databinding.ItemPickerHeadingBinding;
import androidsamples.java.ManageExpenses.databinding.ItemPickerShortcutBinding;
import androidsamples.java.ManageExpenses.databinding.ItemPickerShortcutsBinding;
import androidsamples.java.ManageExpenses.databinding.SheetPickerBinding;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.text.Texts;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseFields;
import androidsamples.java.ManageExpenses.ui.groups.OpenSections;

/**
 * Lets the user choose a category, a type, a tag or a group, or several of them, in a sheet:
 * <pre>
 * // in onViewCreated, so that it is set again after a rotation
 * PickerSheet.onPicked(this, "category", picked -&gt; setCategory(picked.id()));
 * // on a tap
 * PickerSheet.categories("category").withNotSet().selected(categoryId).show(this);
 *
 * // several, for example for a filter; see Picked.ids and Picked.notSet
 * PickerSheet.types("types").withNotSet().several().selected(typeIds).show(this);
 * // between 2 and 12
 * PickerSheet.groups("groups").several(2, 12).selected(groupIds).show(this);
 * // the same, with chips at the top that choose at once; see Picked.shortcut
 * PickerSheet.groups("groups").several(2, 12).withShortcut("latest", "Latest", false).show(this);
 * </pre>
 * A single choice closes the sheet at once; several are confirmed with a button. Closing the sheet
 * in another way changes nothing, and {@code onPicked} is then not called.
 */
public class PickerSheet extends BottomSheetDialogFragment {
    private static final String ARG_KEY = "key";
    private static final String ARG_KIND = "kind";
    private static final String ARG_TITLE = "title";
    private static final String ARG_NOT_SET = "with_not_set";
    private static final String ARG_NO_CHANGE = "with_no_change";
    /** The name of this choice, if there is one. */
    private static final String ARG_BY_DATE = "by_date";
    private static final String ARG_ONLY_CUSTOM = "only_custom";
    private static final String ARG_WITHOUT = "without";
    private static final String ARG_IN_USE = "in_use";
    private static final String ARG_RATES = "rates";
    private static final String ARG_SHORTCUTS = "shortcuts";
    private static final String ARG_SHORTCUT_NAMES = "shortcut_names";
    /** The shortcut that gives what is chosen at first, if one does. */
    private static final String ARG_SHORTCUT_CHOSEN = "shortcut_chosen";
    private static final String ARG_SEVERAL = "several";
    private static final String ARG_ANY_OR_ALL = "any_or_all";
    private static final String ARG_MIN = "min";
    private static final String ARG_MAX = "max";
    /** In the arguments: what is chosen at first. In the saved state: by now. */
    private static final String CHOSEN = "chosen";
    /** As {@link #CHOSEN}, and also in the result. */
    private static final String ALL = "all";
    private static final String RESULT_NAMES = "names";
    private static final String RESULT_SHORTCUT = "shortcut";

    /** Stand for these choices among the ids of the chosen rows. */
    private static final String NOT_SET = "not_set";
    private static final String NO_CHANGE = "no_change";
    private static final String BY_DATE = "by_date";

    private static final int NO_LIMIT = Integer.MAX_VALUE;
    /** With more groups or tags than this, the list can be searched, and groups have headings. */
    private static final int MAX_WITHOUT_SEARCH = 10;
    /** In dp. */
    private static final int LOW_SCREEN = 480;

    /** The line with the chips. */
    private static final Object SHORTCUTS = new Object();

    private enum Kind { CATEGORY, TYPE, TAG, GROUP, CURRENCY }

    /** What the user has chosen. */
    public static final class Picked {
        /** In the order of the list. */
        @NonNull public final List<UUID> ids = new ArrayList<>();
        /** The names that belong to {@link #ids}. */
        @NonNull public final List<String> names = new ArrayList<>();
        /** For currencies, which have a code and no id. */
        @NonNull public final List<String> codes = new ArrayList<>();
        /** The key of the shortcut that was tapped, or null. Then nothing else is chosen. */
        @Nullable public final String shortcut;
        /** Whether "Not set" is chosen; only after {@link Request#withNotSet}. */
        public final boolean notSet;
        /** Whether "No change" is chosen; only after {@link Request#withNoChange}. */
        public final boolean noChange;
        /** Whether all of them are wanted and not any; only after {@link Request#anyOrAll}. */
        public final boolean all;

        private Picked(Bundle result) {
            List<String> chosen = strings(result, CHOSEN);
            List<String> allNames = strings(result, RESULT_NAMES);
            shortcut = result.getString(RESULT_SHORTCUT);
            notSet = chosen.contains(NOT_SET);
            noChange = chosen.contains(NO_CHANGE);
            all = result.getBoolean(ALL);
            for (int i = 0; i < chosen.size(); i++) {
                String key = chosen.get(i);
                if (key.equals(NOT_SET) || key.equals(NO_CHANGE) || key.equals(BY_DATE)) continue;
                if (Rates.isCode(key)) {
                    codes.add(key);
                    continue;
                }
                ids.add(UUID.fromString(chosen.get(i)));
                names.add(allNames.get(i));
            }
        }

        /** For a single choice: null for "Not set", "No change" and the group of the date. */
        @Nullable
        public UUID id() {
            return ids.isEmpty() ? null : ids.get(0);
        }
    }

    /** What to choose from. Ends with {@link #show}. */
    public static final class Request {
        private final Bundle mArgs = new Bundle();
        private final ArrayList<String> mChosen = new ArrayList<>();
        private final ArrayList<String> mWithout = new ArrayList<>();
        private final ArrayList<String> mShortcuts = new ArrayList<>();
        private final ArrayList<String> mShortcutNames = new ArrayList<>();

        private Request(String key, Kind kind) {
            mArgs.putString(ARG_KEY, key);
            mArgs.putString(ARG_KIND, kind.name());
        }

        /** Instead of "Category", "Type" or "Group". */
        @NonNull
        public Request title(@NonNull String title) {
            mArgs.putString(ARG_TITLE, title);
            return this;
        }

        /** Adds the choice "Not set" at the top. */
        @NonNull
        public Request withNotSet() {
            mArgs.putBoolean(ARG_NOT_SET, true);
            return this;
        }

        /** Adds the choice "No change" at the top, for changing several expenses. */
        @NonNull
        public Request withNoChange() {
            mArgs.putBoolean(ARG_NO_CHANGE, true);
            return this;
        }

        /**
         * Adds the month group of the date at the top, which need not exist yet. {@link Picked#id} is
         * null if it is chosen.
         */
        @NonNull
        public Request withGroupOfDate(@NonNull String name) {
            mArgs.putString(ARG_BY_DATE, name);
            return this;
        }

        /** Leaves out the groups that stand for a month. */
        @NonNull
        public Request onlyCustom() {
            mArgs.putBoolean(ARG_ONLY_CUSTOM, true);
            return this;
        }

        /**
         * Adds a chip above the list. A tap on it is the answer and closes the sheet; what it stands
         * for is up to the screen.
         *
         * @param isChosen whether it stands for what is chosen when the sheet opens
         */
        @NonNull
        public Request withShortcut(@NonNull String key, @NonNull String name, boolean isChosen) {
            mShortcuts.add(key);
            mShortcutNames.add(name);
            if (isChosen) mArgs.putString(ARG_SHORTCUT_CHOSEN, key);
            return this;
        }

        /** Leaves something out, for example the group that the expense is in already. */
        @NonNull
        public Request without(@NonNull UUID id) {
            mWithout.add(id.toString());
            return this;
        }

        /** Leaves out the currencies that are not and have never been in use in the app. */
        @NonNull
        public Request onlyInUse() {
            mArgs.putBoolean(ARG_IN_USE, true);
            return this;
        }

        /** Shows what each currency is worth. Without that of the app, and without a mark. */
        @NonNull
        public Request withRates() {
            mArgs.putBoolean(ARG_RATES, true);
            return this;
        }

        @NonNull
        public Request selectedCurrency(@NonNull String code) {
            mChosen.add(code);
            return this;
        }

        /** Any number, also none. */
        @NonNull
        public Request several() {
            return several(0, NO_LIMIT);
        }

        /**
         * Once two are chosen, asks whether any or all of them are wanted. "Not set" never goes with
         * "all": the one that is chosen later counts.
         *
         * @param all what is chosen when the sheet opens
         */
        @NonNull
        public Request anyOrAll(boolean all) {
            mArgs.putBoolean(ARG_ANY_OR_ALL, true);
            mArgs.putBoolean(ALL, all);
            return this;
        }

        @NonNull
        public Request several(int min, int max) {
            mArgs.putBoolean(ARG_SEVERAL, true);
            mArgs.putInt(ARG_MIN, min);
            mArgs.putInt(ARG_MAX, max);
            return this;
        }

        /** What is chosen when the sheet opens; null for nothing. */
        @NonNull
        public Request selected(@Nullable UUID id) {
            return selected(id == null ? Collections.emptyList() : Collections.singletonList(id));
        }

        @NonNull
        public Request selected(@NonNull Collection<UUID> ids) {
            for (UUID id : ids) mChosen.add(id.toString());
            return this;
        }

        @NonNull
        public Request selectedNotSet() {
            mChosen.add(NOT_SET);
            return this;
        }

        @NonNull
        public Request selectedGroupOfDate() {
            mChosen.add(BY_DATE);
            return this;
        }

        @NonNull
        public Request selectedNoChange() {
            mChosen.add(NO_CHANGE);
            return this;
        }

        /** Does nothing if the sheet is open already, as after a double tap. */
        public void show(@NonNull Fragment screen) {
            FragmentManager fragments = screen.getChildFragmentManager();
            String key = mArgs.getString(ARG_KEY);
            if (fragments.findFragmentByTag(key) != null) return;
            mArgs.putStringArrayList(CHOSEN, mChosen);
            mArgs.putStringArrayList(ARG_WITHOUT, mWithout);
            mArgs.putStringArrayList(ARG_SHORTCUTS, mShortcuts);
            mArgs.putStringArrayList(ARG_SHORTCUT_NAMES, mShortcutNames);
            PickerSheet sheet = new PickerSheet();
            sheet.setArguments(mArgs);
            sheet.showNow(fragments, key);
        }
    }

    /** A line of the list. */
    private static final class Row {
        /** The id as text, or {@link #NOT_SET}, {@link #NO_CHANGE} or {@link #BY_DATE}. */
        final String key;
        final String name;
        @Nullable final String detail;
        /** Null for a list without icons. */
        @Nullable final Consumer<CategoryIconView> showIcon;
        /** The heading it belongs below, if there are any. */
        @Nullable final String section;

        Row(String key, String name, @Nullable String detail,
            @Nullable Consumer<CategoryIconView> showIcon) {
            this(key, name, detail, showIcon, null);
        }

        Row(String key, String name, @Nullable String detail,
            @Nullable Consumer<CategoryIconView> showIcon, @Nullable String section) {
            this.key = key;
            this.name = name;
            this.detail = detail;
            this.showIcon = showIcon;
            this.section = section;
        }

        /** Also by the code of a currency, but not by an id, which the user does not see. */
        boolean matches(String searchKey) {
            return Texts.searchKey(name).contains(searchKey)
                || (Rates.isCode(key) && Texts.nameKey(key).contains(searchKey));
        }
    }

    /** Null until the database has answered. */
    @Nullable private List<Row> mRows;
    /**
     * Those of them that match what is typed in the search field, each a {@link Row}. Between them
     * headings, each a String, and at the top {@link #SHORTCUTS} if there are any.
     */
    private List<Object> mShown = Collections.emptyList();
    @StringRes private int mIfEmpty = R.string.nothing_to_choose;
    private final Set<String> mChosen = new LinkedHashSet<>();
    private final Adapter mAdapter = new Adapter();
    private SheetPickerBinding mBinding;
    private boolean mSeveral;
    private boolean mAll;
    private int mMin;
    private int mMax;

    /** @param key names the question; pass the same one to {@link #onPicked} */
    @NonNull
    public static Request categories(@NonNull String key) {
        return new Request(key, Kind.CATEGORY);
    }

    @NonNull
    public static Request types(@NonNull String key) {
        return new Request(key, Kind.TYPE);
    }

    /** In alphabetical order, without icons. "Not set" is called "No tag". */
    @NonNull
    public static Request tags(@NonNull String key) {
        return new Request(key, Kind.TAG);
    }

    /** Months first, then custom groups. */
    @NonNull
    public static Request groups(@NonNull String key) {
        return new Request(key, Kind.GROUP);
    }

    /** All of the world: those that the app knows first, then by name. See {@link Picked#codes}. */
    @NonNull
    public static Request currencies(@NonNull String key) {
        return new Request(key, Kind.CURRENCY);
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    public static void onPicked(@NonNull Fragment screen, @NonNull String key,
                                @NonNull Consumer<Picked> action) {
        screen.getChildFragmentManager().setFragmentResultListener(key,
            screen.getViewLifecycleOwner(),
            (requestKey, result) -> action.accept(new Picked(result)));
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = requireArguments();
        mSeveral = args.getBoolean(ARG_SEVERAL);
        mMin = args.getInt(ARG_MIN);
        mMax = args.getInt(ARG_MAX);
        Bundle state = savedInstanceState != null ? savedInstanceState : args;
        mChosen.addAll(strings(state, CHOSEN));
        mAll = state.getBoolean(ALL);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putStringArrayList(CHOSEN, new ArrayList<>(mChosen));
        outState.putBoolean(ALL, mAll);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetPickerBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle args = requireArguments();
        Kind kind = Kind.valueOf(args.getString(ARG_KIND));
        String title = args.getString(ARG_TITLE);
        mBinding.heading.setText(title != null ? title : getString(kind == Kind.CATEGORY
            ? R.string.category : kind == Kind.TYPE ? R.string.type
            : kind == Kind.TAG ? R.string.tags
            : kind == Kind.CURRENCY ? R.string.currency : R.string.choose_group));
        mBinding.count.setVisibility(mSeveral ? View.VISIBLE : View.GONE);
        mBinding.pickerButtons.setVisibility(mSeveral ? View.VISIBLE : View.GONE);
        mBinding.clear.setOnClickListener(v -> {
            mChosen.clear();
            mAll = false;
            showChosen();
        });
        if (args.getBoolean(ARG_ANY_OR_ALL)) setUpAnyOrAll();
        mBinding.done.setOnClickListener(v -> finish());
        mBinding.choices.setAdapter(mAdapter);
        if (kind == Kind.CURRENCY && !args.getBoolean(ARG_IN_USE)) {
            setUpSearch(R.string.currency_search, WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        observe(kind);
        showChosen();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void setUpSearch(@StringRes int hint, int softInputMode) {
        mBinding.searchLayout.setHint(getString(hint));
        mBinding.searchLayout.setVisibility(View.VISIBLE);
        ExpenseFields.onTextChanged(mBinding.search, text -> showChosen());
        // Else the sheet would get lower with every letter, and the field would run away.
        mBinding.getRoot().setMinimumHeight(getResources().getDisplayMetrics().heightPixels);
        Objects.requireNonNull(requireDialog().getWindow())
            .setSoftInputMode(softInputMode);
    }

    private boolean isLowScreen() {
        return getResources().getConfiguration().screenHeightDp < LOW_SCREEN;
    }

    /** On a phone on its side, heading, search and buttons would leave no room for the list. */
    private void giveRoomToTheList() {
        if (!isLowScreen()) return;
        mBinding.heading.setVisibility(View.GONE);
        ViewCompat.setAccessibilityPaneTitle(mBinding.getRoot(), mBinding.heading.getText());
    }

    // Any or all

    private void setUpAnyOrAll() {
        if (isLowScreen()) {
            mBinding.getRoot().removeView(mBinding.anyOrAll);
            mBinding.anyOrAll.setPadding(0, 0, 0, 0);
            mBinding.pickerButtons.addView(mBinding.anyOrAll, 0,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        mBinding.any.setOnClickListener(v -> setAll(false));
        mBinding.all.setOnClickListener(v -> setAll(true));
    }

    private void setAll(boolean all) {
        if (all == mAll) return;
        mAll = all;
        if (all) mChosen.remove(NOT_SET);
        sayAnyOrAll();
        showChosen();
    }

    /** Because it changes something else as well, or by itself. */
    private void sayAnyOrAll() {
        mBinding.getRoot().announceForAccessibility(getString(R.string.filter_mode_selected,
            getString(mAll ? R.string.filter_all_of_them : R.string.filter_any_of_them)));
    }

    private void showAnyOrAll() {
        boolean asks = requireArguments().getBoolean(ARG_ANY_OR_ALL) && mChosen.size() > 1;
        mBinding.anyOrAll.setVisibility(asks ? View.VISIBLE : View.GONE);
        mBinding.anyOrAll.check(mAll ? R.id.all : R.id.any);
    }

    /** The chips can cover the row that was tapped. */
    private void keepInSight(Row row) {
        int position = mShown.indexOf(row);
        mBinding.choices.post(() -> { // when the list has its new height
            if (mBinding != null && position != -1) mBinding.choices.scrollToPosition(position);
        });
    }

    private void observe(Kind kind) {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        boolean hidesData = QuickAddActivity.hidesData(requireActivity());
        if (kind == Kind.CATEGORY) {
            repository.getCategories().observe(getViewLifecycleOwner(), categories -> {
                List<Row> rows = new ArrayList<>();
                for (Category c : hidesData ? BuiltInLabels.unchanged(categories) : categories) {
                    rows.add(new Row(c.id.toString(), c.name, null, icon -> icon.show(
                        CategoryLook.Icon.of(c.icon), CategoryLook.Colour.of(c.colour))));
                }
                showRows(rows, R.string.nothing_to_choose);
            });
        } else if (kind == Kind.TYPE) {
            repository.getTypes().observe(getViewLifecycleOwner(), types -> {
                List<Row> rows = new ArrayList<>();
                for (SpendType t : hidesData ? BuiltInLabels.unchangedTypes(types) : types) {
                    rows.add(new Row(t.id.toString(), t.name, null,
                        icon -> icon.showType(CategoryLook.Colour.of(t.colour))));
                }
                showRows(rows, R.string.nothing_to_choose);
            });
        } else if (kind == Kind.TAG) {
            repository.getTags().observe(getViewLifecycleOwner(), tags -> {
                List<Row> rows = new ArrayList<>();
                if (!hidesData) {
                    for (Tag tag : tags.all()) {
                        rows.add(new Row(tag.id.toString(), tag.name, null, null));
                    }
                }
                if (rows.size() > MAX_WITHOUT_SEARCH) setUpSearchInLongList(R.string.filter_search_tags);
                showRows(rows, R.string.nothing_to_choose);
            });
        } else if (kind == Kind.CURRENCY) {
            repository.getRates().observe(getViewLifecycleOwner(),
                rates -> showRows(currencyRows(rates, hidesData), R.string.currency_none_found));
        } else {
            repository.getGroupSummaries().observe(getViewLifecycleOwner(), groups -> {
                List<Row> rows = new ArrayList<>();
                boolean onlyCustom = requireArguments().getBoolean(ARG_ONLY_CUSTOM);
                boolean isLong = !hidesData && isLong(groups, onlyCustom);
                if (isLong) setUpSearchInLongList(R.string.search_groups);
                for (GroupSummary g : groups) {
                    if (hidesData || (onlyCustom && g.group.isMonth())) continue;
                    rows.add(new Row(g.group.id.toString(), g.group.name,
                        getResources().getQuantityString(
                            R.plurals.expense_count, g.expenseCount, g.expenseCount),
                        icon -> icon.showPlain(
                            g.group.isMonth() ? R.drawable.ic_calendar : R.drawable.ic_groups),
                        isLong && !onlyCustom ? sectionOf(g.group) : null));
                }
                showRows(rows, strings(requireArguments(), ARG_WITHOUT).isEmpty()
                    ? R.string.nothing_to_choose : R.string.no_other_group);
            });
        }
    }

    private void setUpSearchInLongList(@StringRes int hint) {
        if (mBinding.searchLayout.getVisibility() == View.VISIBLE) return;
        // Most look for something near the top, so the keyboard does not cover the list.
        setUpSearch(hint, WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        giveRoomToTheList();
    }

    private static boolean isLong(List<GroupSummary> groups, boolean onlyCustom) {
        int count = 0;
        for (GroupSummary g : groups) if (!onlyCustom || !g.group.isMonth()) count++;
        return count > MAX_WITHOUT_SEARCH;
    }

    /** The year or "Custom", as on the first screen. */
    private String sectionOf(ExpenseGroup group) {
        Integer year = OpenSections.yearOf(group);
        return year == null ? getString(R.string.kind_custom) : String.valueOf(year);
    }

    private List<Row> currencyRows(Rates rates, boolean hidesData) {
        boolean withRates = requireArguments().getBoolean(ARG_RATES);
        Set<String> codes = new LinkedHashSet<>();
        codes.add(rates.main);
        if (!hidesData) codes.addAll(rates.codes());
        if (!requireArguments().getBoolean(ARG_IN_USE)) {
            codes.addAll(Currencies.all(requireContext()));
        }
        if (withRates) codes.remove(rates.main);
        List<Row> rows = new ArrayList<>();
        for (String code : codes) {
            String rate = withRates ? rates.readable(code) : null;
            String symbol = Currencies.symbol(requireContext(), code);
            rows.add(new Row(code, Currencies.name(requireContext(), code),
                rate != null ? getString(R.string.rate_line, code, rate, rates.main)
                    : symbol.equals(code) ? code
                    : getString(R.string.currency_code_and_symbol, code, symbol),
                icon -> icon.showPlain(R.drawable.ic_currency)));
        }
        return rows;
    }

    private boolean isKind(Kind kind) {
        return kind.name().equals(requireArguments().getString(ARG_KIND));
    }

    private void showRows(List<Row> found, @StringRes int ifEmpty) {
        Bundle args = requireArguments();
        List<Row> rows = new ArrayList<>();
        if (args.getBoolean(ARG_NO_CHANGE)) {
            rows.add(new Row(NO_CHANGE, getString(R.string.no_change), null,
                icon -> icon.showPlain(R.drawable.ic_no_change)));
        }
        if (args.getBoolean(ARG_NOT_SET)) {
            rows.add(isKind(Kind.TAG)
                ? new Row(NOT_SET, getString(R.string.filter_no_tag), null, null)
                : new Row(NOT_SET, getString(R.string.not_set), null, CategoryIconView::showNotSet));
        }
        String byDate = args.getString(ARG_BY_DATE);
        if (byDate != null) {
            rows.add(new Row(BY_DATE, byDate, null, icon -> icon.showPlain(R.drawable.ic_calendar)));
        }
        List<String> without = strings(args, ARG_WITHOUT);
        for (Row row : found) if (!without.contains(row.key)) rows.add(row);
        // What has been deleted in the meantime cannot be chosen, and must not count.
        Set<String> keys = new LinkedHashSet<>();
        for (Row row : rows) keys.add(row.key);
        mChosen.retainAll(keys);
        mRows = rows;
        mIfEmpty = ifEmpty;
        showChosen();
    }

    @SuppressWarnings("NotifyDataSetChanged") // short lists without animations
    private void showChosen() {
        String wanted = Texts.searchKey(
            Objects.requireNonNull(mBinding.search.getText()).toString());
        mShown = new ArrayList<>();
        String section = null;
        for (Row row : mRows == null ? Collections.<Row>emptyList() : mRows) {
            if (!row.matches(wanted)) continue;
            if (row.section != null && !row.section.equals(section)) mShown.add(row.section);
            section = row.section;
            mShown.add(row);
        }
        mBinding.nothing.setVisibility(
            mRows != null && mShown.isEmpty() ? View.VISIBLE : View.GONE);
        mBinding.nothing.setText(wanted.isEmpty() || isKind(Kind.CURRENCY) ? mIfEmpty
            : isKind(Kind.TAG) ? R.string.filter_no_such_tag : R.string.search_nothing);
        if (mRows != null && wanted.isEmpty()
            && !strings(requireArguments(), ARG_SHORTCUTS).isEmpty()) {
            mShown.add(0, SHORTCUTS);
        }
        mAdapter.notifyDataSetChanged();
        int count = mChosen.size();
        mBinding.count.setText(mMin > 0 || mMax != NO_LIMIT
            ? getString(R.string.choose_between, mMin, mMax, count)
            : getString(R.string.chosen_count, count));
        mBinding.done.setEnabled(mRows != null && count >= mMin && count <= mMax);
        mBinding.clear.setEnabled(count > 0);
        showAnyOrAll();
    }

    private void onTapped(Row row) {
        if (!mSeveral) {
            mChosen.clear();
            mChosen.add(row.key);
            finish();
        } else {
            boolean asked = mBinding.anyOrAll.getVisibility() == View.VISIBLE;
            if (!mChosen.remove(row.key)) mChosen.add(row.key);
            if (mAll && mChosen.contains(NOT_SET)) {
                mAll = false;
                if (mChosen.size() > 1) sayAnyOrAll();
            }
            showChosen();
            if (!asked && mBinding.anyOrAll.getVisibility() == View.VISIBLE) keepInSight(row);
        }
    }

    private void finish() {
        if (mRows == null || isStateSaved()) return;
        ArrayList<String> chosen = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();
        for (Row row : mRows) {
            if (!mChosen.contains(row.key)) continue;
            chosen.add(row.key);
            names.add(row.name);
        }
        Bundle result = new Bundle();
        result.putStringArrayList(CHOSEN, chosen);
        result.putStringArrayList(RESULT_NAMES, names);
        result.putBoolean(ALL, mAll && chosen.size() > 1);
        answer(result);
    }

    private void onShortcut(String key) {
        if (mRows == null || isStateSaved()) return;
        Bundle result = new Bundle();
        result.putString(RESULT_SHORTCUT, key);
        answer(result);
    }

    private void answer(Bundle result) {
        mRows = null; // a second tap finds nothing to choose from
        getParentFragmentManager().setFragmentResult(
            requireArguments().getString(ARG_KEY, ""), result);
        dismiss();
    }

    private static List<String> strings(Bundle bundle, String key) {
        List<String> list = bundle.getStringArrayList(key);
        return list == null ? Collections.emptyList() : list;
    }

    /** Fills the line with the chips. The one that stands for what is ticked is checked. */
    private void showShortcuts(ChipGroup chips) {
        chips.removeAllViews();
        Bundle args = requireArguments();
        List<String> keys = strings(args, ARG_SHORTCUTS);
        List<String> names = strings(args, ARG_SHORTCUT_NAMES);
        boolean unchanged = mChosen.equals(new HashSet<>(strings(args, CHOSEN)));
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            boolean chosen = unchanged && key.equals(args.getString(ARG_SHORTCUT_CHOSEN));
            Chip chip = ItemPickerShortcutBinding.inflate(getLayoutInflater(), chips, false).getRoot();
            chip.setText(names.get(i));
            chip.setChecked(chosen);
            chip.setOnClickListener(v -> {
                chip.setChecked(chosen); // it is no switch
                onShortcut(key);
            });
            chips.addView(chip);
        }
    }

    private final class Adapter extends RecyclerView.Adapter<Holder> {
        @Override
        public int getItemViewType(int position) {
            Object line = mShown.get(position);
            return line == SHORTCUTS ? R.layout.item_picker_shortcuts
                : line instanceof Row ? R.layout.item_picker : R.layout.item_picker_heading;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            return new Holder(
                viewType == R.layout.item_picker ? ItemPickerBinding.inflate(inflater, parent, false)
                : viewType == R.layout.item_picker_heading
                    ? ItemPickerHeadingBinding.inflate(inflater, parent, false)
                : ItemPickerShortcutsBinding.inflate(inflater, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Object line = mShown.get(position);
            if (line == SHORTCUTS) {
                showShortcuts(((ItemPickerShortcutsBinding) holder.binding).shortcuts);
            } else if (line instanceof Row) {
                bind((ItemPickerBinding) holder.binding, (Row) line);
            } else {
                ((ItemPickerHeadingBinding) holder.binding).getRoot().setText((String) line);
            }
        }

        private void bind(ItemPickerBinding view, Row row) {
            boolean chosen = mChosen.contains(row.key);
            view.icon.setVisibility(row.showIcon == null ? View.GONE : View.VISIBLE);
            if (row.showIcon != null) row.showIcon.accept(view.icon);
            view.name.setText(row.name);
            view.detail.setText(row.detail);
            view.detail.setVisibility(row.detail == null ? View.GONE : View.VISIBLE);
            boolean asList = requireArguments().getBoolean(ARG_RATES);
            view.radio.setVisibility(mSeveral || asList ? View.GONE : View.VISIBLE);
            view.check.setVisibility(mSeveral ? View.VISIBLE : View.GONE);
            view.radio.setChecked(chosen);
            view.check.setChecked(chosen);
            // When as many as possible are chosen, the others have to wait.
            boolean enabled = chosen || !mSeveral || mChosen.size() < mMax;
            view.getRoot().setEnabled(enabled);
            view.name.setEnabled(enabled);
            view.check.setEnabled(enabled);
            view.getRoot().setOnClickListener(v -> onTapped(row));
            if (!asList) {
                readAsChoice(view.getRoot(),
                    mSeveral ? CheckBox.class : RadioButton.class, chosen);
            }
        }

        @Override
        public int getItemCount() {
            return mShown.size();
        }
    }

    /** TalkBack then reads the row as one thing, for example "Food, checked, radio button". */
    private static void readAsChoice(View row, Class<? extends Button> as, boolean checked) {
        ViewCompat.setAccessibilityDelegate(row, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(
                @NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(as.getName());
                info.setCheckable(true);
                info.setChecked(checked);
            }
        });
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        final ViewBinding binding;

        Holder(ViewBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
