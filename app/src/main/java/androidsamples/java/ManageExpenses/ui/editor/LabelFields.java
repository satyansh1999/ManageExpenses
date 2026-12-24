package androidsamples.java.ManageExpenses.ui.editor;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.QuickAddActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.common.PickerSheet;

/**
 * The two fields for category and type, which show a {@link LabelChoice} and open the pickers: large
 * ones with their names (view_label_fields.xml), or chips (view_expense_chips.xml). Create it in
 * {@code onViewCreated}. The screen keeps the choice; see {@link LabelChoice#toBundle}.
 */
public final class LabelFields {
    private static final String CATEGORY = "pick_category";
    private static final String TYPE = "pick_type";

    private final MaterialButton mCategory;
    private final MaterialButton mType;
    private final boolean mChips;
    private final Runnable mOnChanged;
    private LabelChoice mChoice;
    private final boolean mHidesData;
    private Runnable mOnLoaded = () -> {};
    private List<Category> mCategories = new ArrayList<>();
    private List<SpendType> mTypes = new ArrayList<>();

    /**
     * @param chips whether the fields are chips, which have no room for their names
     * @param onChanged runs whenever the user has chosen something
     */
    public LabelFields(@NonNull Fragment screen, @NonNull MaterialButton category,
                       @NonNull MaterialButton type, boolean chips, @NonNull LabelChoice choice,
                       @NonNull Runnable onChanged) {
        mCategory = category;
        mType = type;
        mChips = chips;
        mChoice = choice;
        mOnChanged = onChanged;
        ExpenseRepository repository = ExpenseRepository.getInstance();
        mHidesData = QuickAddActivity.hidesData(screen.requireActivity());
        repository.getCategories().observe(screen.getViewLifecycleOwner(), categories -> {
            mCategories = mHidesData ? BuiltInLabels.unchanged(categories) : categories;
            show();
            mOnLoaded.run();
        });
        repository.getTypes().observe(screen.getViewLifecycleOwner(), types -> {
            mTypes = mHidesData ? BuiltInLabels.unchangedTypes(types) : types;
            show();
        });
        category.setOnClickListener(v -> pick(PickerSheet.categories(CATEGORY),
            mChoice.changesCategory(), mChoice.category(), screen));
        type.setOnClickListener(v -> pick(PickerSheet.types(TYPE),
            mChoice.changesType(), mChoice.type(), screen));
        PickerSheet.onPicked(screen, CATEGORY, this::onCategoryPicked);
        PickerSheet.onPicked(screen, TYPE, this::onTypePicked);
        show();
    }

    /** @param listener runs whenever the categories have been loaded */
    void setOnLoaded(@NonNull Runnable listener) {
        mOnLoaded = listener;
    }

    void setEnabled(boolean enabled) {
        mCategory.setEnabled(enabled);
        mType.setEnabled(enabled);
    }

    private void pick(PickerSheet.Request request, boolean changes, @Nullable UUID id,
                      Fragment screen) {
        request.withNotSet();
        if (mChoice.forSeveral) request.withNoChange();
        if (!changes) request.selectedNoChange();
        else if (id == null) request.selectedNotSet();
        else request.selected(id);
        request.show(screen);
    }

    private void onCategoryPicked(PickerSheet.Picked picked) {
        Category before = category(mChoice.category());
        if (picked.noChange) mChoice.leaveCategory(before);
        else mChoice.chooseCategory(withKnownType(category(picked.id())), before);
        show();
        mOnChanged.run();
    }

    /** The usual type may be one that must not be shown here, and then must not be chosen unseen. */
    @Nullable
    private Category withKnownType(@Nullable Category c) {
        if (!mHidesData || c == null || type(c.usualTypeId) != null) return c;
        return new Category(c.id, c.name, c.icon, c.colour, null, c.position);
    }

    private void onTypePicked(PickerSheet.Picked picked) {
        if (picked.noChange) mChoice.leaveType();
        else mChoice.chooseType(picked.id());
        show();
        mOnChanged.run();
    }

    /** Null also if it has been deleted in the meantime, or is not loaded yet. */
    @Nullable
    Category category(@Nullable UUID id) {
        for (Category category : mCategories) if (category.id.equals(id)) return category;
        return null;
    }

    @Nullable
    private SpendType type(@Nullable UUID id) {
        for (SpendType type : mTypes) if (type.id.equals(id)) return type;
        return null;
    }

    /** Changes to the labels of another expense. What the user picks from now on goes there. */
    public void show(@NonNull LabelChoice choice) {
        mChoice = choice;
        show();
    }

    /** Call this after changing the {@link LabelChoice} from outside. */
    public void show() {
        Category category = category(mChoice.category());
        show(mCategory, R.string.category, R.string.category_field, mChoice.changesCategory(),
            category == null ? null : category.name,
            category == null ? 0 : CategoryLook.Icon.of(category.icon).drawable,
            category == null ? null : CategoryLook.Colour.of(category.colour));
        SpendType type = type(mChoice.type());
        show(mType, R.string.type, R.string.type_field, mChoice.changesType(),
            type == null ? null : type.name, R.drawable.ic_dot,
            type == null ? null : CategoryLook.Colour.of(type.colour));
    }

    private void show(MaterialButton field, @StringRes int fieldName, @StringRes int text,
                      boolean changes, @Nullable String name, @DrawableRes int icon,
                      @Nullable CategoryLook.Colour colour) {
        Context context = field.getContext();
        String full = context.getString(text, name != null ? name
            : context.getString(changes ? R.string.not_set : R.string.no_change));
        if (mChips) {
            field.setText(name != null ? name : context.getString(fieldName));
            field.setContentDescription(full);
            // Filled once something is chosen. All category colours stand out from this one.
            field.setBackgroundTintList(ColorStateList.valueOf(name == null ? Color.TRANSPARENT
                : MaterialColors.getColor(field,
                    com.google.android.material.R.attr.colorSurfaceContainerHighest)));
        } else {
            field.setText(full);
        }
        field.setIconResource(name != null ? icon
            : changes ? R.drawable.ic_not_set : R.drawable.ic_no_change);
        field.setIconTint(ColorStateList.valueOf(colour != null ? colour.in(context)
            : MaterialColors.getColor(field,
                com.google.android.material.R.attr.colorOnSurfaceVariant)));
    }
}
