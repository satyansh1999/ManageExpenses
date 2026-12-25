package io.github.satyanshs.kakei.ui.labels;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.repository.LabelResult;
import io.github.satyanshs.kakei.databinding.FragmentLabelEditorBinding;
import io.github.satyanshs.kakei.ui.common.CategoryIconView;
import io.github.satyanshs.kakei.ui.common.CategoryLook;
import io.github.satyanshs.kakei.ui.common.ChoiceDialog;
import io.github.satyanshs.kakei.ui.common.ConfirmDialog;
import io.github.satyanshs.kakei.ui.common.EditorSheet;

/** Adds, edits or deletes a category or a type, in a sheet over the list. */
public class LabelEditorFragment extends EditorSheet {
    private static final String CHOOSE_USUAL_TYPE = "usual_type";
    private static final String CONFIRM_DELETE = "delete_label";
    private static final int MAX_NAME_LENGTH = 50;

    private LabelEditorViewModel mViewModel;
    private FragmentLabelEditorBinding mBinding;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(LabelEditorViewModel.class);
    }

    @Override
    protected boolean opensKeyboard() {
        return mViewModel.isNew();
    }

    @Nullable
    @Override
    protected View opener() {
        return mViewModel.isNew() ? addButton() : null;
    }

    @Override
    protected boolean guardsChanges() {
        return true;
    }

    @NonNull
    @Override
    protected List<String> content() {
        return Arrays.asList(Objects.requireNonNull(mBinding.name.getText()).toString().trim(),
            mViewModel.getColour().key, mViewModel.isCategory() ? mViewModel.getIcon().key : "",
            String.valueOf(mViewModel.getUsualType()), String.valueOf(mViewModel.isFlexible()));
    }

    @Override
    protected boolean isSaving() {
        return mViewModel.isBusy();
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentLabelEditorBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        boolean isNew = mViewModel.isNew();
        boolean isCategory = mViewModel.isCategory();
        if (isCategory) {
            mBinding.heading.setText(isNew
                ? R.string.labels_new_category : R.string.labels_edit_category);
            mBinding.delete.setContentDescription(getString(R.string.labels_delete_category));
        } else {
            mBinding.heading.setText(isNew ? R.string.labels_new_type : R.string.labels_edit_type);
            mBinding.delete.setContentDescription(getString(R.string.labels_delete_type));
        }
        mBinding.delete.setVisibility(isNew ? View.GONE : View.VISIBLE);
        int forCategories = isCategory ? View.VISIBLE : View.GONE;
        mBinding.previewIcon.setVisibility(forCategories);
        mBinding.usualTypePart.setVisibility(forCategories);
        mBinding.flexiblePart.setVisibility(forCategories);
        mBinding.iconLabel.setVisibility(forCategories);
        mBinding.icons.setVisibility(forCategories);
        mBinding.previewDot.setVisibility(isCategory ? View.GONE : View.VISIBLE);
        if (isNew && savedInstanceState == null) mBinding.name.requestFocus();
        prepareForErrors(mBinding.nameLayout);
        addColours();
        if (isCategory) addIcons();

        mBinding.usualType.setOnClickListener(v -> chooseUsualType());
        ChoiceDialog.onChosen(this, CHOOSE_USUAL_TYPE, index -> {
            List<SpendType> types = mViewModel.types.getValue();
            if (types == null || index > types.size()) return;
            mViewModel.setUsualType(index == 0 ? null : types.get(index - 1).id);
            showUsualType();
        });
        mBinding.flexible.setSaveEnabled(false); // its state comes from the view model
        mBinding.flexible.setChecked(mViewModel.isFlexible());
        mBinding.flexible.setOnClickListener(
            v -> mViewModel.setFlexible(mBinding.flexible.isChecked()));
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.buttons.save.setOnClickListener(v -> save());
        mBinding.delete.setOnClickListener(v -> mViewModel.countAffected());
        ConfirmDialog.onConfirmed(this, CONFIRM_DELETE, mViewModel::delete);

        mViewModel.categories.observe(getViewLifecycleOwner(), list -> {
            if (isCategory) onLoaded(mViewModel.storedCategory());
        });
        mViewModel.types.observe(getViewLifecycleOwner(), list -> {
            if (isCategory) showUsualType();
            else onLoaded(mViewModel.storedType());
        });
        mViewModel.busy.observe(getViewLifecycleOwner(), busy -> showReady());
        mViewModel.saved.observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            mViewModel.saved.setValue(null);
            onSaved(result);
        });
        mViewModel.affected.observe(getViewLifecycleOwner(), count -> {
            if (count == null) return;
            mViewModel.affected.setValue(null);
            confirmDelete(count[0], count[1]);
        });
        mViewModel.deleted.observe(getViewLifecycleOwner(), deleted -> dismiss());
        showLook();
        if (isNew && savedInstanceState == null) rememberContent();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    /** @param stored a {@link Category} or {@link SpendType}, or null if it has been deleted */
    private void onLoaded(@Nullable Object stored) {
        if (mViewModel.isNew()) return;
        if (stored == null) {
            if (!mViewModel.isBusy()) dismiss(); // else this sheet has deleted it
        } else if (!mViewModel.isReady()) {
            if (stored instanceof Category) mViewModel.onFieldsFilled((Category) stored);
            else mViewModel.onFieldsFilled((SpendType) stored);
            mBinding.name.setText(mViewModel.getStoredName());
            mBinding.flexible.setChecked(mViewModel.isFlexible());
            rememberContent();
            showLook();
            showUsualType();
            showReady();
        }
    }

    /** What exists already can be changed only once it is loaded. */
    private void showReady() {
        boolean ready = mViewModel.isReady() && !mViewModel.isBusy();
        mBinding.name.setEnabled(mViewModel.isReady()); // stays enabled, or it loses the focus
        mBinding.usualType.setEnabled(ready);
        mBinding.flexible.setEnabled(ready);
        mBinding.buttons.save.setEnabled(ready);
        mBinding.delete.setEnabled(ready);
    }

    private void addColours() {
        for (CategoryLook.Colour colour : CategoryLook.Colour.values()) {
            View dot = new View(requireContext());
            dot.setBackgroundResource(R.drawable.colour_dot);
            dot.setBackgroundTintList(ColorStateList.valueOf(colour.in(requireContext())));
            mBinding.colours.add(dot, getString(colour.label), index -> {
                mViewModel.setColour(CategoryLook.Colour.values()[index]);
                showLook();
            });
        }
    }

    private void addIcons() {
        for (CategoryLook.Icon icon : CategoryLook.Icon.values()) {
            CategoryIconView picture = new CategoryIconView(requireContext(), null);
            picture.setTag(icon);
            mBinding.icons.add(picture, getString(icon.label), index -> {
                mViewModel.setIcon(CategoryLook.Icon.values()[index]);
                showLook();
            });
        }
    }

    /** Shows the chosen colour and icon everywhere in the sheet. */
    private void showLook() {
        if (!mViewModel.isReady()) return;
        CategoryLook.Colour colour = mViewModel.getColour();
        mBinding.colourLabel.setText(
            getString(R.string.labels_colour, getString(colour.label)));
        mBinding.colours.setChosen(colour.ordinal());
        mBinding.previewDot.setBackgroundTintList(
            ColorStateList.valueOf(colour.in(requireContext())));
        if (!mViewModel.isCategory()) return;
        CategoryLook.Icon icon = mViewModel.getIcon();
        mBinding.previewIcon.show(icon, colour);
        mBinding.iconLabel.setText(getString(R.string.labels_icon, getString(icon.label)));
        mBinding.icons.setChosen(icon.ordinal());
        for (CategoryLook.Icon each : CategoryLook.Icon.values()) {
            mBinding.icons.<CategoryIconView>findViewWithTag(each).show(each, colour);
        }
    }

    private void showUsualType() {
        List<SpendType> types = mViewModel.types.getValue();
        if (types == null) return;
        String name = getString(R.string.not_set);
        for (SpendType type : types) {
            if (type.id.equals(mViewModel.getUsualType())) name = type.name;
        }
        mBinding.usualType.setText(getString(R.string.labels_usual_type, name));
    }

    private void chooseUsualType() {
        List<SpendType> types = mViewModel.types.getValue();
        if (types == null) return;
        UUID current = mViewModel.getUsualType();
        String[] options = new String[types.size() + 1];
        options[0] = getString(R.string.not_set);
        int chosen = 0;
        for (int i = 0; i < types.size(); i++) {
            options[i + 1] = types.get(i).name;
            if (types.get(i).id.equals(current)) chosen = i + 1;
        }
        ChoiceDialog.ask(this, CHOOSE_USUAL_TYPE,
            getString(R.string.labels_choose_usual_type), options, chosen);
    }

    private void save() {
        if (!mViewModel.isReady()) return;
        String name = Objects.requireNonNull(mBinding.name.getText()).toString().trim();
        // An imported name may be longer; that must not stop the user from changing the colour.
        if (name.length() > MAX_NAME_LENGTH && !name.equals(mViewModel.getStoredName())) {
            showError(mBinding.nameLayout, getResources().getQuantityString(
                R.plurals.title_too_long, MAX_NAME_LENGTH, MAX_NAME_LENGTH));
        } else {
            mViewModel.save(name);
        }
    }

    private void onSaved(LabelResult result) {
        switch (result) {
            case NAME_MISSING:
                showError(mBinding.nameLayout, getString(R.string.name_missing));
                break;
            case NAME_TAKEN:
                showError(mBinding.nameLayout, getString(mViewModel.isCategory()
                    ? R.string.labels_category_taken : R.string.labels_type_taken));
                break;
            case SAVED:
            case GONE:
                dismiss();
        }
    }

    private void confirmDelete(int expenses, int inTrash) {
        String message;
        if (expenses == 0 && inTrash == 0) {
            message = getString(R.string.labels_no_expense_affected);
        } else if (inTrash == 0) {
            message = getResources().getQuantityString(
                R.plurals.labels_expenses_affected, expenses, expenses);
        } else if (expenses == 0) {
            message = getResources().getQuantityString(
                R.plurals.labels_trash_affected, inTrash, inTrash);
        } else {
            message = getResources().getQuantityString(
                R.plurals.labels_expenses_and_trash_affected, expenses, expenses, inTrash);
        }
        int categories = mViewModel.categoriesWithThisType();
        if (categories > 0) {
            message += " " + getResources().getQuantityString(
                R.plurals.labels_categories_affected, categories, categories);
        }
        ConfirmDialog.askToDelete(this, CONFIRM_DELETE,
            getString(R.string.labels_delete_title, mViewModel.getStoredName()),
            message + " " + getString(R.string.labels_cannot_undo), getString(R.string.delete));
    }
}
