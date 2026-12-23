package androidsamples.java.ManageExpenses;

import android.graphics.Rect;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.os.BundleCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.databinding.SheetFilterBinding;

/** Sets everything that the search can filter by, except the text. */
public class FilterSheet extends EditorSheet {
    /** The filter, as argument, as state and in the result. */
    static final String FILTER = "filter";
    private static final String TAG = "filter_sheet";
    private static final String CHOOSE_GROUPS = "choose_groups";

    private FilterViewModel mViewModel;
    private SheetFilterBinding mBinding;

    static void show(@NonNull Fragment screen, @NonNull SearchFilter filter) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(TAG) != null) return; // double tap
        Bundle args = new Bundle();
        args.putSerializable(FILTER, filter);
        FilterSheet sheet = new FilterSheet();
        sheet.setArguments(args);
        sheet.showNow(fragments, TAG);
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    static void onChosen(@NonNull Fragment screen, @NonNull Consumer<SearchFilter> action) {
        screen.getChildFragmentManager().setFragmentResultListener(TAG,
            screen.getViewLifecycleOwner(), (key, result) -> action.accept(Objects.requireNonNull(
                BundleCompat.getSerializable(result, FILTER, SearchFilter.class))));
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(FilterViewModel.class);
    }

    @Override
    boolean opensKeyboard() {
        return false;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetFilterBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        // The theme of dialogs allows buttons only one line, too short for a date in a large font.
        for (MaterialButton picker : new MaterialButton[] {
            mBinding.from, mBinding.until, mBinding.groups}) {
            picker.setSingleLine(false);
            picker.setMaxLines(3);
        }
        prepareForErrors(mBinding.minLayout);
        prepareForErrors(mBinding.maxLayout);
        if (savedInstanceState == null) {
            showAmount(mBinding.min, mViewModel.get().minAmount());
            showAmount(mBinding.max, mViewModel.get().maxAmount());
        }
        DatePicker from = new DatePicker(this, "pick_from", this::setFrom);
        DatePicker until = new DatePicker(this, "pick_until", this::setUntil);
        mBinding.from.setOnClickListener(v -> from.show(mViewModel.get().fromDate()));
        mBinding.until.setOnClickListener(v -> until.show(mViewModel.get().toDate()));
        mBinding.removeFrom.setOnClickListener(v -> setFrom(null));
        mBinding.removeUntil.setOnClickListener(v -> setUntil(null));
        mBinding.groups.setOnClickListener(v -> PickerSheet.groups(CHOOSE_GROUPS)
            .title(getString(R.string.filter_choose_groups)).several()
            .selected(mViewModel.get().groupIds()).show(this));
        mBinding.removeGroups.setOnClickListener(v -> setGroups(Collections.emptyList()));
        PickerSheet.onPicked(this, CHOOSE_GROUPS, picked -> setGroups(picked.ids));
        mBinding.clear.setOnClickListener(v -> clear());
        mBinding.buttons.save.setText(R.string.filter_apply);
        mBinding.buttons.save.setOnClickListener(v -> apply());
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());

        showDates();
        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> showGroups());
        mViewModel.categories.observe(getViewLifecycleOwner(), categories -> showCategories());
        mViewModel.types.observe(getViewLifecycleOwner(), types -> showTypes());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private static void showAmount(EditText field, @Nullable Long amount) {
        field.setText(amount == null ? "" : Money.format(amount));
    }

    // Dates

    private void showDates() {
        LocalDate from = mViewModel.get().fromDate();
        LocalDate until = mViewModel.get().toDate();
        mBinding.from.setText(getString(R.string.filter_date_from, describe(from)));
        mBinding.until.setText(getString(R.string.filter_date_until, describe(until)));
        mBinding.removeFrom.setVisibility(from == null ? View.GONE : View.VISIBLE);
        mBinding.removeUntil.setVisibility(until == null ? View.GONE : View.VISIBLE);
        mBinding.datesError.setVisibility(datesAreWrong() ? View.VISIBLE : View.GONE);
    }

    private boolean datesAreWrong() {
        LocalDate from = mViewModel.get().fromDate();
        LocalDate until = mViewModel.get().toDate();
        return from != null && until != null && until.isBefore(from);
    }

    private String describe(@Nullable LocalDate date) {
        return date == null ? getString(R.string.filter_any_date)
            : ActiveFilters.formatDate(requireContext(), date);
    }

    private void setFrom(@Nullable LocalDate date) {
        mViewModel.set(mViewModel.get().withDates(date, mViewModel.get().toDate()));
        showDates();
    }

    private void setUntil(@Nullable LocalDate date) {
        mViewModel.set(mViewModel.get().withDates(mViewModel.get().fromDate(), date));
        showDates();
    }

    // Groups, categories and types

    private void setGroups(List<UUID> ids) {
        mViewModel.set(mViewModel.get().withGroups(ids));
        showGroups();
    }

    private void showGroups() {
        List<ExpenseGroup> groups = mViewModel.groups.getValue();
        if (groups == null) return;
        List<String> names = new ArrayList<>();
        int found = 0;
        for (ExpenseGroup group : groups) {
            if (!mViewModel.get().groupIds().contains(group.id)) continue;
            names.add(group.name);
            found++;
        }
        boolean all = mViewModel.get().groupIds().isEmpty();
        if (!all && found < mViewModel.get().groupIds().size()) {
            names.add(getString(R.string.filter_deleted_group));
        }
        String text = all ? getString(R.string.filter_all_groups)
            : TextUtils.join(getString(R.string.list_separator), names);
        mBinding.groups.setText(text);
        mBinding.groups.setContentDescription(getString(R.string.filter_groups_button, text));
        mBinding.removeGroups.setVisibility(all ? View.GONE : View.VISIBLE);
    }

    private void showCategories() {
        List<Category> categories = mViewModel.categories.getValue();
        if (categories == null) return;
        mBinding.categories.removeAllViews();
        for (Category category : categories) {
            addCategory(category.id, category.name, CategoryLook.Icon.of(category.icon).drawable);
        }
        addCategory(SearchFilter.NOT_SET, getString(R.string.not_set), R.drawable.ic_not_set);
    }

    private void addCategory(UUID id, String name, @DrawableRes int icon) {
        Chip chip = addChip(mBinding.categories, name);
        chip.setChipIconResource(icon);
        chip.setChipIconVisible(true);
        chip.setChecked(mViewModel.get().categoryIds().contains(id));
        chip.setOnCheckedChangeListener((v, checked) -> mViewModel.toggle(
            mViewModel.get().categoryIds(), id, checked, mViewModel.get()::withCategories));
    }

    private void showTypes() {
        List<SpendType> types = mViewModel.types.getValue();
        if (types == null) return;
        mBinding.types.removeAllViews();
        for (SpendType type : types) addType(type.id, type.name);
        addType(SearchFilter.NOT_SET, getString(R.string.not_set));
    }

    private void addType(UUID id, String name) {
        Chip chip = addChip(mBinding.types, name);
        chip.setChecked(mViewModel.get().typeIds().contains(id));
        chip.setOnCheckedChangeListener((v, checked) -> mViewModel.toggle(
            mViewModel.get().typeIds(), id, checked, mViewModel.get()::withTypes));
    }

    private Chip addChip(ChipGroup parent, String text) {
        Chip chip = (Chip) getLayoutInflater().inflate(R.layout.item_choice_chip, parent, false);
        chip.setText(text);
        parent.addView(chip);
        return chip;
    }

    // Buttons

    private void clear() {
        mViewModel.set(SearchFilter.ALL);
        showAmount(mBinding.min, null);
        showAmount(mBinding.max, null);
        showDates();
        showGroups();
        showCategories();
        showTypes();
    }

    private void apply() {
        String minText = textOf(mBinding.min);
        String maxText = textOf(mBinding.max);
        Long min = Money.parse(minText);
        Long max = Money.parse(maxText);
        boolean wrong = datesAreWrong();
        // Backwards, so that the first field with an error gets the focus.
        if (!maxText.isEmpty() && max == null) {
            wrong = showUnreadable(mBinding.maxLayout);
        } else if (min != null && max != null && max < min) {
            showError(mBinding.maxLayout, getString(R.string.filter_amounts_wrong,
                Ui.formatAmount(requireContext(), min)));
            wrong = true;
        }
        if (!minText.isEmpty() && min == null) wrong = showUnreadable(mBinding.minLayout);
        if (datesAreWrong()) {
            mBinding.datesError.requestRectangleOnScreen(new Rect(
                0, 0, mBinding.datesError.getWidth(), mBinding.datesError.getHeight()));
        }
        if (wrong) return;

        Bundle result = new Bundle();
        result.putSerializable(FILTER, mViewModel.get().withAmounts(min, max));
        getParentFragmentManager().setFragmentResult(TAG, result);
        dismiss();
    }

    private boolean showUnreadable(TextInputLayout field) {
        showError(field, getString(R.string.amount_unreadable,
            Ui.formatAmount(requireContext(), Money.MAX_MINOR)));
        return true;
    }

    private static String textOf(EditText field) {
        return field.getText().toString().trim();
    }
}
