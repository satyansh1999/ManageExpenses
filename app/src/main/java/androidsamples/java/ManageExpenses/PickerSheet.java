package androidsamples.java.ManageExpenses;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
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

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.databinding.ItemPickerBinding;
import androidsamples.java.ManageExpenses.databinding.SheetPickerBinding;

/**
 * Lets the user choose a category, a type or a group, or several of them, in a sheet:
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
    private static final String ARG_SEVERAL = "several";
    private static final String ARG_MIN = "min";
    private static final String ARG_MAX = "max";
    /** In the arguments: what is chosen at first. In the saved state: by now. */
    private static final String CHOSEN = "chosen";
    private static final String RESULT_NAMES = "names";

    /** Stand for these choices among the ids of the chosen rows. */
    private static final String NOT_SET = "not_set";
    private static final String NO_CHANGE = "no_change";
    private static final String BY_DATE = "by_date";

    private static final int NO_LIMIT = Integer.MAX_VALUE;

    private enum Kind { CATEGORY, TYPE, GROUP }

    /** What the user has chosen. */
    static final class Picked {
        /** In the order of the list. */
        @NonNull final List<UUID> ids = new ArrayList<>();
        /** The names that belong to {@link #ids}. */
        @NonNull final List<String> names = new ArrayList<>();
        /** Whether "Not set" is chosen; only after {@link Request#withNotSet}. */
        final boolean notSet;
        /** Whether "No change" is chosen; only after {@link Request#withNoChange}. */
        final boolean noChange;

        private Picked(Bundle result) {
            List<String> chosen = strings(result, CHOSEN);
            List<String> allNames = strings(result, RESULT_NAMES);
            notSet = chosen.contains(NOT_SET);
            noChange = chosen.contains(NO_CHANGE);
            for (int i = 0; i < chosen.size(); i++) {
                String key = chosen.get(i);
                if (key.equals(NOT_SET) || key.equals(NO_CHANGE) || key.equals(BY_DATE)) continue;
                ids.add(UUID.fromString(chosen.get(i)));
                names.add(allNames.get(i));
            }
        }

        /** For a single choice: null for "Not set", "No change" and the group of the date. */
        @Nullable
        UUID id() {
            return ids.isEmpty() ? null : ids.get(0);
        }
    }

    /** What to choose from. Ends with {@link #show}. */
    static final class Request {
        private final Bundle mArgs = new Bundle();
        private final ArrayList<String> mChosen = new ArrayList<>();
        private final ArrayList<String> mWithout = new ArrayList<>();

        private Request(String key, Kind kind) {
            mArgs.putString(ARG_KEY, key);
            mArgs.putString(ARG_KIND, kind.name());
        }

        /** Instead of "Category", "Type" or "Group". */
        @NonNull
        Request title(@NonNull String title) {
            mArgs.putString(ARG_TITLE, title);
            return this;
        }

        /** Adds the choice "Not set" at the top. */
        @NonNull
        Request withNotSet() {
            mArgs.putBoolean(ARG_NOT_SET, true);
            return this;
        }

        /** Adds the choice "No change" at the top, for changing several expenses. */
        @NonNull
        Request withNoChange() {
            mArgs.putBoolean(ARG_NO_CHANGE, true);
            return this;
        }

        /**
         * Adds the month group of the date at the top, which need not exist yet. {@link Picked#id} is
         * null if it is chosen.
         */
        @NonNull
        Request withGroupOfDate(@NonNull String name) {
            mArgs.putString(ARG_BY_DATE, name);
            return this;
        }

        /** Leaves out the groups that stand for a month. */
        @NonNull
        Request onlyCustom() {
            mArgs.putBoolean(ARG_ONLY_CUSTOM, true);
            return this;
        }

        /** Leaves something out, for example the group that the expense is in already. */
        @NonNull
        Request without(@NonNull UUID id) {
            mWithout.add(id.toString());
            return this;
        }

        /** Any number, also none. */
        @NonNull
        Request several() {
            return several(0, NO_LIMIT);
        }

        @NonNull
        Request several(int min, int max) {
            mArgs.putBoolean(ARG_SEVERAL, true);
            mArgs.putInt(ARG_MIN, min);
            mArgs.putInt(ARG_MAX, max);
            return this;
        }

        /** What is chosen when the sheet opens; null for nothing. */
        @NonNull
        Request selected(@Nullable UUID id) {
            return selected(id == null ? Collections.emptyList() : Collections.singletonList(id));
        }

        @NonNull
        Request selected(@NonNull Collection<UUID> ids) {
            for (UUID id : ids) mChosen.add(id.toString());
            return this;
        }

        @NonNull
        Request selectedNotSet() {
            mChosen.add(NOT_SET);
            return this;
        }

        @NonNull
        Request selectedGroupOfDate() {
            mChosen.add(BY_DATE);
            return this;
        }

        @NonNull
        Request selectedNoChange() {
            mChosen.add(NO_CHANGE);
            return this;
        }

        /** Does nothing if the sheet is open already, as after a double tap. */
        void show(@NonNull Fragment screen) {
            FragmentManager fragments = screen.getChildFragmentManager();
            String key = mArgs.getString(ARG_KEY);
            if (fragments.findFragmentByTag(key) != null) return;
            mArgs.putStringArrayList(CHOSEN, mChosen);
            mArgs.putStringArrayList(ARG_WITHOUT, mWithout);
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
        final Consumer<CategoryIconView> showIcon;

        Row(String key, String name, @Nullable String detail, Consumer<CategoryIconView> showIcon) {
            this.key = key;
            this.name = name;
            this.detail = detail;
            this.showIcon = showIcon;
        }
    }

    /** Null until the database has answered. */
    @Nullable private List<Row> mRows;
    private final Set<String> mChosen = new LinkedHashSet<>();
    private final Adapter mAdapter = new Adapter();
    private SheetPickerBinding mBinding;
    private boolean mSeveral;
    private int mMin;
    private int mMax;

    /** @param key names the question; pass the same one to {@link #onPicked} */
    @NonNull
    static Request categories(@NonNull String key) {
        return new Request(key, Kind.CATEGORY);
    }

    @NonNull
    static Request types(@NonNull String key) {
        return new Request(key, Kind.TYPE);
    }

    /** Months first, then custom groups. */
    @NonNull
    static Request groups(@NonNull String key) {
        return new Request(key, Kind.GROUP);
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    static void onPicked(@NonNull Fragment screen, @NonNull String key,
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
        mChosen.addAll(strings(savedInstanceState != null ? savedInstanceState : args, CHOSEN));
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putStringArrayList(CHOSEN, new ArrayList<>(mChosen));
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
            ? R.string.category : kind == Kind.TYPE ? R.string.type : R.string.choose_group));
        mBinding.count.setVisibility(mSeveral ? View.VISIBLE : View.GONE);
        mBinding.pickerButtons.setVisibility(mSeveral ? View.VISIBLE : View.GONE);
        mBinding.clear.setOnClickListener(v -> {
            mChosen.clear();
            showChosen();
        });
        mBinding.done.setOnClickListener(v -> finish());
        mBinding.choices.setAdapter(mAdapter);
        observe(kind);
        showChosen();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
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
        } else {
            repository.getGroupSummaries().observe(getViewLifecycleOwner(), groups -> {
                List<Row> rows = new ArrayList<>();
                boolean onlyCustom = requireArguments().getBoolean(ARG_ONLY_CUSTOM);
                for (GroupSummary g : groups) {
                    if (hidesData || (onlyCustom && g.group.isMonth())) continue;
                    rows.add(new Row(g.group.id.toString(), g.group.name,
                        getResources().getQuantityString(
                            R.plurals.expense_count, g.expenseCount, g.expenseCount),
                        icon -> icon.showPlain(
                            g.group.isMonth() ? R.drawable.ic_calendar : R.drawable.ic_groups)));
                }
                showRows(rows, strings(requireArguments(), ARG_WITHOUT).isEmpty()
                    ? R.string.nothing_to_choose : R.string.no_other_group);
            });
        }
    }

    private void showRows(List<Row> found, @StringRes int ifEmpty) {
        Bundle args = requireArguments();
        List<Row> rows = new ArrayList<>();
        if (args.getBoolean(ARG_NO_CHANGE)) {
            rows.add(new Row(NO_CHANGE, getString(R.string.no_change), null,
                icon -> icon.showPlain(R.drawable.ic_no_change)));
        }
        if (args.getBoolean(ARG_NOT_SET)) {
            rows.add(new Row(NOT_SET, getString(R.string.not_set), null,
                CategoryIconView::showNotSet));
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
        mBinding.nothing.setText(ifEmpty);
        mBinding.nothing.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        showChosen();
    }

    @SuppressWarnings("NotifyDataSetChanged") // short lists without animations
    private void showChosen() {
        mAdapter.notifyDataSetChanged();
        int count = mChosen.size();
        mBinding.count.setText(mMin > 0 || mMax != NO_LIMIT
            ? getString(R.string.choose_between, mMin, mMax, count)
            : getString(R.string.chosen_count, count));
        mBinding.done.setEnabled(mRows != null && count >= mMin && count <= mMax);
        mBinding.clear.setEnabled(count > 0);
    }

    private void onTapped(Row row) {
        if (!mSeveral) {
            mChosen.clear();
            mChosen.add(row.key);
            finish();
        } else {
            if (!mChosen.remove(row.key)) mChosen.add(row.key);
            showChosen();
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
        mRows = null; // a second tap finds nothing to choose from
        Bundle result = new Bundle();
        result.putStringArrayList(CHOSEN, chosen);
        result.putStringArrayList(RESULT_NAMES, names);
        getParentFragmentManager().setFragmentResult(
            requireArguments().getString(ARG_KEY, ""), result);
        dismiss();
    }

    private static List<String> strings(Bundle bundle, String key) {
        List<String> list = bundle.getStringArrayList(key);
        return list == null ? Collections.emptyList() : list;
    }

    private final class Adapter extends RecyclerView.Adapter<Holder> {
        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(ItemPickerBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            if (mRows == null) return;
            Row row = mRows.get(position);
            boolean chosen = mChosen.contains(row.key);
            ItemPickerBinding view = holder.binding;
            row.showIcon.accept(view.icon);
            view.name.setText(row.name);
            view.detail.setText(row.detail);
            view.detail.setVisibility(row.detail == null ? View.GONE : View.VISIBLE);
            view.radio.setVisibility(mSeveral ? View.GONE : View.VISIBLE);
            view.check.setVisibility(mSeveral ? View.VISIBLE : View.GONE);
            view.radio.setChecked(chosen);
            view.check.setChecked(chosen);
            // When as many as possible are chosen, the others have to wait.
            boolean enabled = chosen || !mSeveral || mChosen.size() < mMax;
            view.getRoot().setEnabled(enabled);
            view.name.setEnabled(enabled);
            view.check.setEnabled(enabled);
            view.getRoot().setOnClickListener(v -> onTapped(row));
            readAsChoice(view.getRoot(),
                mSeveral ? CheckBox.class : RadioButton.class, chosen);
        }

        @Override
        public int getItemCount() {
            return mRows == null ? 0 : mRows.size();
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
        final ItemPickerBinding binding;

        Holder(ItemPickerBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
