package androidsamples.java.ManageExpenses.ui.groups;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.databinding.FragmentGroupEditorBinding;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.ui.common.DatePicker;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** Creates a group or changes one, in a sheet over the list: a month, or a custom group. */
public class GroupEditorFragment extends EditorSheet {
    private GroupEditorViewModel mViewModel;
    private FragmentGroupEditorBinding mBinding;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(GroupEditorViewModel.class);
    }

    /** It starts with the months. The keyboard comes with the choice "Custom". */
    @Override
    protected boolean opensKeyboard() {
        return false;
    }

    @Override
    protected boolean guardsChanges() {
        return true;
    }

    @NonNull
    @Override
    protected List<String> content() {
        return mViewModel.content(name());
    }

    @Override
    protected boolean isSaving() {
        return Boolean.TRUE.equals(mViewModel.saving.getValue());
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentGroupEditorBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mBinding.heading.setText(mViewModel.isNew() ? R.string.new_group : R.string.edit_group);
        keepFocusVisible(mBinding.fields);
        prepareForErrors(mBinding.nameLayout);
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.buttons.save.setOnClickListener(v -> mViewModel.save(name()));

        mBinding.month.setOnChosen(month -> {
            mViewModel.setMonth(month);
            showError(mBinding.monthError, null);
        });
        mBinding.month.setOnYearShown(mViewModel::setYear);
        DatePicker startPicker = new DatePicker(this, "start", date -> setDates(date, mViewModel.getEnd()));
        DatePicker endPicker = new DatePicker(this, "end", date -> setDates(mViewModel.getStart(), date));
        // Each starts at the other date, if that is all there is: they are rarely far apart.
        mBinding.start.setOnClickListener(v -> startPicker.show(
            mViewModel.getStart() != null ? mViewModel.getStart() : mViewModel.getEnd()));
        mBinding.end.setOnClickListener(v -> endPicker.show(
            mViewModel.getEnd() != null ? mViewModel.getEnd() : mViewModel.getStart()));
        mBinding.clearStart.setOnClickListener(v -> setDates(null, mViewModel.getEnd()));
        mBinding.clearEnd.setOnClickListener(v -> setDates(mViewModel.getStart(), null));

        mViewModel.groups.observe(getViewLifecycleOwner(), groups -> onGroupsLoaded());
        mViewModel.saving.observe(getViewLifecycleOwner(), saving -> showReady());
        mViewModel.result.observe(getViewLifecycleOwner(), this::onResult);
    }

    /** The text of an error is saved with the views, but not that it was visible. */
    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        for (TextView error : new TextView[] {mBinding.monthError, mBinding.datesError}) {
            error.setVisibility(error.length() == 0 ? View.GONE : View.VISIBLE);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    private void onGroupsLoaded() {
        ExpenseGroup group = mViewModel.stored();
        if (group == null && !mViewModel.isNew()) {
            dismiss(); // deleted
            return;
        }
        if (!mViewModel.isReady()) {
            mViewModel.start(YearMonth.now());
            if (group != null) {
                mBinding.name.setText(group.name);
                mBinding.name.setSelection(mBinding.name.length());
            }
            rememberContent();
        }
        mBinding.month.setTaken(mViewModel.takenMonths());
        if (mViewModel.getMonth() != null) mBinding.month.setMonth(mViewModel.getMonth());
        if (mViewModel.getYear() != null) mBinding.month.setYear(mViewModel.getYear());
        showReady(); // first: a button checked while it is disabled does not look checked later
        mBinding.kind.clearOnButtonCheckedListeners();
        mBinding.kind.check(mViewModel.isMonthGroup() ? R.id.kind_month : R.id.kind_custom);
        // Only now, so that it reports the user's choices and not the line above.
        mBinding.kind.addOnButtonCheckedListener((kinds, button, checked) -> {
            if (!checked) return;
            mViewModel.setMonthGroup(button == R.id.kind_month);
            showKind();
            if (button == R.id.kind_custom) showKeyboard(mBinding.name);
            else hideKeyboard();
        });
        showKind();
        showDates();
    }

    /** Nothing can be changed before the groups are loaded, nor saved while it is being saved. */
    private void showReady() {
        boolean ready = mViewModel.isReady();
        mBinding.kindMonth.setEnabled(ready);
        mBinding.kindCustom.setEnabled(ready);
        mBinding.buttons.save.setEnabled(
            ready && !Boolean.TRUE.equals(mViewModel.saving.getValue()));
    }

    private void showKind() {
        boolean isMonth = mViewModel.isMonthGroup();
        mBinding.monthPart.setVisibility(isMonth ? View.VISIBLE : View.GONE);
        mBinding.customPart.setVisibility(isMonth ? View.GONE : View.VISIBLE);
        ExpenseGroup group = mViewModel.stored();
        mBinding.kindHint.setVisibility(
            group != null && group.isMonth() != isMonth ? View.VISIBLE : View.GONE);
    }

    private void setDates(@Nullable LocalDate start, @Nullable LocalDate end) {
        mViewModel.setStart(start);
        mViewModel.setEnd(end);
        showDates();
        // At once, not only when saving: the calendar does not show the other date.
        showError(mBinding.datesError, start != null && end != null && end.isBefore(start)
            ? getString(R.string.end_before_start) : null);
    }

    private void showDates() {
        showDate(mBinding.start, mBinding.clearStart, mViewModel.getStart(),
            R.string.start_date, R.string.start_date_none);
        showDate(mBinding.end, mBinding.clearEnd, mViewModel.getEnd(),
            R.string.end_date, R.string.end_date_none);
    }

    private void showDate(MaterialButton field, View clear, @Nullable LocalDate date,
                          @StringRes int text, @StringRes int textIfNone) {
        field.setText(date == null ? getString(textIfNone)
            : getString(text, Ui.formatDate(requireContext(), date.atStartOfDay())));
        clear.setVisibility(date == null ? View.GONE : View.VISIBLE);
    }

    private String name() {
        return Objects.requireNonNull(mBinding.name.getText()).toString();
    }

    private void onResult(@Nullable GroupResult result) {
        if (result == null) return;
        mViewModel.result.setValue(null);
        boolean isMonth = mViewModel.isMonthGroup();
        switch (result.status) {
            case SAVED:
                OpenSections.reveal(requireContext(), Objects.requireNonNull(result.group),
                    mViewModel.groups.getValue() == null ? Collections.emptyList()
                        : mViewModel.groups.getValue());
                dismiss();
                break;
            case NAME_MISSING:
                showError(mBinding.nameLayout, getString(R.string.name_missing));
                break;
            case NAME_TAKEN:
                if (isMonth) {
                    showError(mBinding.monthError, getString(R.string.month_name_taken,
                        Objects.requireNonNull(result.group).name));
                } else {
                    showError(mBinding.nameLayout, getString(R.string.group_name_taken));
                }
                break;
            case MONTH_TAKEN:
                showError(mBinding.monthError, getString(R.string.month_taken,
                    Months.format(Objects.requireNonNull(mViewModel.getMonth()))));
                break;
            case END_BEFORE_START:
                showError(mBinding.datesError, getString(R.string.end_before_start));
                break;
            case GONE:
                Ui.showMessage(requireActivity(), getString(R.string.group_gone));
                dismiss();
                break;
        }
    }
}
