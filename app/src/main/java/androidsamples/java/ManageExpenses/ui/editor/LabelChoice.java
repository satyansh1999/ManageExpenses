package androidsamples.java.ManageExpenses.ui.editor;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.repository.LabelChange;

/**
 * The category and the type while the user chooses them, for one or for several expenses. Choosing a
 * category also chooses its usual type, unless the user has chosen a type by hand.
 */
public final class LabelChoice {
    private static final String SEVERAL = "several";
    private static final String CHANGES_CATEGORY = "changes_category";
    private static final String CATEGORY = "category";
    private static final String CATEGORY_BY_HAND = "category_by_hand";
    private static final String CHANGES_TYPE = "changes_type";
    private static final String TYPE = "type";
    private static final String TYPE_BY_HAND = "type_by_hand";

    /** For several expenses, "No change" is possible too and is what it starts with. */
    final boolean forSeveral;
    private boolean mChangesCategory;
    @Nullable private UUID mCategory;
    private boolean mCategoryByHand;
    private boolean mChangesType;
    @Nullable private UUID mType;
    private boolean mTypeByHand;

    private LabelChoice(boolean forSeveral) {
        this.forSeveral = forSeveral;
        mChangesCategory = !forSeveral;
        mChangesType = !forSeveral;
    }

    /** Starts with what the expense has. Null is "Not set". */
    @NonNull
    public static LabelChoice forOne(@Nullable UUID category, @Nullable UUID type) {
        LabelChoice choice = new LabelChoice(false);
        choice.mCategory = category;
        choice.mType = type;
        return choice;
    }

    /**
     * @param typesAreSet whether any of the expenses has a type. Then a category does not bring its
     *     usual type along, as that would silently replace types chosen earlier.
     */
    @NonNull
    public static LabelChoice forSeveral(boolean typesAreSet) {
        LabelChoice choice = new LabelChoice(true);
        choice.mTypeByHand = typesAreSet;
        return choice;
    }

    public LabelChoice(@NonNull Bundle saved) {
        forSeveral = saved.getBoolean(SEVERAL);
        mChangesCategory = saved.getBoolean(CHANGES_CATEGORY);
        mCategory = toId(saved.getString(CATEGORY));
        mCategoryByHand = saved.getBoolean(CATEGORY_BY_HAND);
        mChangesType = saved.getBoolean(CHANGES_TYPE);
        mType = toId(saved.getString(TYPE));
        mTypeByHand = saved.getBoolean(TYPE_BY_HAND);
    }

    @NonNull
    public Bundle toBundle() {
        Bundle bundle = new Bundle();
        bundle.putBoolean(SEVERAL, forSeveral);
        bundle.putBoolean(CHANGES_CATEGORY, mChangesCategory);
        bundle.putString(CATEGORY, mCategory == null ? null : mCategory.toString());
        bundle.putBoolean(CATEGORY_BY_HAND, mCategoryByHand);
        bundle.putBoolean(CHANGES_TYPE, mChangesType);
        bundle.putString(TYPE, mType == null ? null : mType.toString());
        bundle.putBoolean(TYPE_BY_HAND, mTypeByHand);
        return bundle;
    }

    @Nullable
    private static UUID toId(@Nullable String text) {
        return text == null ? null : UUID.fromString(text);
    }

    /** Replaces everything by what an expense has, once it has been loaded. */
    public void set(@Nullable UUID category, @Nullable UUID type) {
        mCategory = category;
        mType = type;
        mCategoryByHand = false;
        mTypeByHand = false;
    }

    /**
     * Takes over what an earlier expense had. What that one did not have set stays, and so does what
     * the user has chosen here, with the type that came along with it.
     */
    public void fill(@Nullable UUID category, @Nullable UUID type) {
        if (category != null && !mCategoryByHand) mCategory = category;
        boolean keepsType = mType != null && (mTypeByHand || mCategoryByHand);
        if (type != null && !keepsType) mType = type;
    }

    boolean changesCategory() {
        return mChangesCategory;
    }

    /** Null for "Not set" and for "No change". */
    @Nullable
    public UUID category() {
        return mCategory;
    }

    boolean changesType() {
        return mChangesType;
    }

    @Nullable
    public UUID type() {
        return mType;
    }

    /**
     * @param category null for "Not set"
     * @param before the category chosen so far, or null if there is none
     */
    void chooseCategory(@Nullable Category category, @Nullable Category before) {
        followCategory(category, before);
        mChangesCategory = true;
        mCategory = category == null ? null : category.id;
        mCategoryByHand = category != null;
    }

    /** Only for several expenses. */
    void leaveCategory(@Nullable Category before) {
        followCategory(null, before);
        mChangesCategory = false;
        mCategory = null;
    }

    private void followCategory(@Nullable Category category, @Nullable Category before) {
        // A type that the category so far does not explain was chosen by hand, maybe long ago.
        boolean byHand = mTypeByHand
            || (mType != null && (before == null || !mType.equals(before.usualTypeId)));
        if (byHand) return;
        mType = category == null ? null : category.usualTypeId;
        mChangesType = !forSeveral || mType != null;
    }

    /** @param type null for "Not set" */
    public void chooseType(@Nullable UUID type) {
        mTypeByHand = true;
        mChangesType = true;
        mType = type;
    }

    /** Only for several expenses. */
    void leaveType() {
        mTypeByHand = true;
        mChangesType = false;
        mType = null;
    }

    @NonNull
    public LabelChange toChange() {
        LabelChange change = LabelChange.NONE;
        if (mChangesCategory) change = change.category(mCategory);
        if (mChangesType) change = change.type(mType);
        return change;
    }
}
