package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.content.res.ColorStateList;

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

import androidsamples.java.ManageExpenses.databinding.ViewLabelFieldsBinding;

/**
 * The two fields of view_label_fields.xml, which show a {@link LabelChoice} and open the pickers.
 * Create it in {@code onViewCreated}. The screen keeps the choice; see {@link LabelChoice#toBundle}.
 */
final class LabelFields {
    private static final String CATEGORY = "pick_category";
    private static final String TYPE = "pick_type";

    private final ViewLabelFieldsBinding mBinding;
    private final Runnable mOnChanged;
    private final LabelChoice mChoice;
    private final boolean mHidesData;
    private Runnable mOnLoaded = () -> {};
    private List<Category> mCategories = new ArrayList<>();
    private List<SpendType> mTypes = new ArrayList<>();

    /** @param onChanged runs whenever the user has chosen something */
    LabelFields(@NonNull Fragment screen, @NonNull ViewLabelFieldsBinding binding,
                @NonNull LabelChoice choice, @NonNull Runnable onChanged) {
        mBinding = binding;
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
        binding.category.setOnClickListener(v -> pick(PickerSheet.categories(CATEGORY),
            mChoice.changesCategory(), mChoice.category(), screen));
        binding.type.setOnClickListener(v -> pick(PickerSheet.types(TYPE),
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
        mBinding.category.setEnabled(enabled);
        mBinding.type.setEnabled(enabled);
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

    /** Call this after changing the {@link LabelChoice} from outside. */
    void show() {
        Category category = category(mChoice.category());
        show(mBinding.category, R.string.category_field, mChoice.changesCategory(),
            category == null ? null : category.name,
            category == null ? 0 : CategoryLook.Icon.of(category.icon).drawable,
            category == null ? null : CategoryLook.Colour.of(category.colour));
        SpendType type = type(mChoice.type());
        show(mBinding.type, R.string.type_field, mChoice.changesType(),
            type == null ? null : type.name, R.drawable.ic_dot,
            type == null ? null : CategoryLook.Colour.of(type.colour));
    }

    private static void show(MaterialButton field, @StringRes int text, boolean changes,
                             @Nullable String name, @DrawableRes int icon,
                             @Nullable CategoryLook.Colour colour) {
        Context context = field.getContext();
        field.setText(context.getString(text, name != null ? name
            : context.getString(changes ? R.string.not_set : R.string.no_change)));
        field.setIconResource(name != null ? icon
            : changes ? R.drawable.ic_not_set : R.drawable.ic_no_change);
        field.setIconTint(ColorStateList.valueOf(colour != null ? colour.in(context)
            : MaterialColors.getColor(field,
                com.google.android.material.R.attr.colorOnSurfaceVariant)));
    }
}
