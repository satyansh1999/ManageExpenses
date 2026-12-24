package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.SpendType;

/**
 * What a bulk edit changes. {@code LabelChange.NONE.category(id)} sets the category and leaves the
 * type; {@code LabelChange.NONE.type(null)} makes the type "Not set" and leaves the category.
 */
public final class LabelChange {
    public static final LabelChange NONE = new LabelChange(false, null, false, null);

    public final boolean changesCategory;
    @Nullable public final UUID categoryId;
    public final boolean changesType;
    @Nullable public final UUID typeId;

    private LabelChange(boolean changesCategory, @Nullable UUID categoryId, boolean changesType,
                        @Nullable UUID typeId) {
        this.changesCategory = changesCategory;
        this.categoryId = categoryId;
        this.changesType = changesType;
        this.typeId = typeId;
    }

    /** @param id a {@link Category}, or null for "Not set" */
    @NonNull
    public LabelChange category(@Nullable UUID id) {
        return new LabelChange(true, id, changesType, typeId);
    }

    /** @param id a {@link SpendType}, or null for "Not set" */
    @NonNull
    public LabelChange type(@Nullable UUID id) {
        return new LabelChange(changesCategory, categoryId, true, id);
    }

    /** True if this changes nothing. */
    public boolean isNone() {
        return !changesCategory && !changesType;
    }
}
