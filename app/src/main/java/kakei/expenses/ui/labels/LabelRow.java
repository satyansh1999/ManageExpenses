package kakei.expenses.ui.labels;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Objects;
import java.util.UUID;

import kakei.expenses.data.model.Category;
import kakei.expenses.data.model.SpendType;
import kakei.expenses.ui.common.CategoryLook;

/** A category or a type, as their lists show it. */
final class LabelRow {
    @NonNull final UUID id;
    @NonNull final String name;
    @NonNull final CategoryLook.Colour colour;
    /** Null for a type. */
    @Nullable final CategoryLook.Icon icon;
    /** Of a category: the name of its usual type, or null. */
    @Nullable final String usualType;

    LabelRow(@NonNull SpendType type) {
        id = type.id;
        name = type.name;
        colour = CategoryLook.Colour.of(type.colour);
        icon = null;
        usualType = null;
    }

    LabelRow(@NonNull Category category, @Nullable String usualType) {
        id = category.id;
        name = category.name;
        colour = CategoryLook.Colour.of(category.colour);
        icon = CategoryLook.Icon.of(category.icon);
        this.usualType = usualType;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof LabelRow)) return false;
        LabelRow other = (LabelRow) o;
        return id.equals(other.id) && name.equals(other.name) && colour == other.colour
            && icon == other.icon && Objects.equals(usualType, other.usualType);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
