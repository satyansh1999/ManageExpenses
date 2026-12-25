package io.github.satyanshs.kakei.logic.insights;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.List;

import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.logic.text.Texts;

/**
 * Decides whether an expense is flexible spending: money that the user could have kept or spent
 * otherwise. What the user has said about the expense counts most. Otherwise a recurring expense is
 * not flexible, a want is, and for everything else the category says it. Pure Java.
 */
public final class FlexibleRule {
    /** What has decided, in this order. */
    public enum Reason { BY_HAND, RECURRING, WANT, CATEGORY, NOTHING }

    /** For a type of the user that means the same as the built-in one. */
    private static final List<String> WANTS = Arrays.asList("want", "wants");

    public final boolean isFlexible;
    @NonNull public final Reason reason;

    private FlexibleRule(boolean isFlexible, Reason reason) {
        this.isFlexible = isFlexible;
        this.reason = reason;
    }

    /**
     * @param byHand what the user has said, or null
     * @param isRecurring whether a recurring expense has added it or was made from it
     * @param type null for "Not set", as the category
     */
    @NonNull
    public static FlexibleRule of(@Nullable Boolean byHand, boolean isRecurring,
                                  @Nullable SpendType type, @Nullable Category category) {
        if (byHand != null) return new FlexibleRule(byHand, Reason.BY_HAND);
        if (isRecurring) return new FlexibleRule(false, Reason.RECURRING);
        if (type != null && isWant(type)) return new FlexibleRule(true, Reason.WANT);
        return category != null ? new FlexibleRule(category.flexible, Reason.CATEGORY)
            : new FlexibleRule(true, Reason.NOTHING);
    }

    private static boolean isWant(SpendType type) {
        return type.id.equals(BuiltInLabels.WANT) || WANTS.contains(Texts.nameKey(type.name));
    }
}
