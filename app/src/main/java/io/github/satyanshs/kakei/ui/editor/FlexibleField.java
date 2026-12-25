package io.github.satyanshs.kakei.ui.editor;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.databinding.ViewFlexibleBinding;
import io.github.satyanshs.kakei.logic.insights.FlexibleRule;

/**
 * The switch that says whether an expense is flexible spending, and the line below it that says why.
 * Until the user touches it, it follows the category and the type. Call {@link #show} whenever one of
 * them has changed.
 */
final class FlexibleField {
    /** What the screen keeps. */
    interface Content {
        /** What the user has chosen, or null. */
        @Nullable
        Boolean flexibleByHand();

        void setFlexibleByHand(@Nullable Boolean flexible);

        /** Whether the expense belongs to a recurring one. */
        boolean isRecurring();
    }

    private final ViewFlexibleBinding mBinding;
    private final LabelFields mLabels;
    private final LabelChoice mChoice;
    private final Content mContent;

    /**
     * @param hidesData whether the labels are not those of the user, but those of a new app. The
     *     switch may then show something else than what will be decided, so a tap is always kept
     */
    FlexibleField(@NonNull ViewFlexibleBinding binding, @NonNull LabelFields labels,
                  @NonNull LabelChoice choice, boolean hidesData, @NonNull Content content) {
        mBinding = binding;
        mLabels = labels;
        mChoice = choice;
        mContent = content;
        binding.flexible.setSaveEnabled(false); // its state comes from the screen
        binding.flexible.setOnClickListener(v -> {
            boolean chosen = binding.flexible.isChecked();
            // Back at what it was without the user: from now on it follows the labels again.
            boolean isAutomatic = chosen == decide(null).isFlexible && !hidesData;
            content.setFlexibleByHand(isAutomatic ? null : chosen);
            show();
        });
        show();
    }

    private FlexibleRule decide(@Nullable Boolean byHand) {
        return FlexibleRule.of(byHand, mContent.isRecurring(), mLabels.type(mChoice.type()),
            mLabels.category(mChoice.category()));
    }

    void setEnabled(boolean enabled) {
        mBinding.flexible.setEnabled(enabled);
    }

    void show() {
        FlexibleRule rule = decide(mContent.flexibleByHand());
        mBinding.flexible.setChecked(rule.isFlexible);
        mBinding.flexibleReason.setText(describe(rule));
    }

    private String describe(FlexibleRule rule) {
        Context context = mBinding.getRoot().getContext();
        SpendType type = mLabels.type(mChoice.type());
        Category category = mLabels.category(mChoice.category());
        switch (rule.reason) {
            case BY_HAND:
                return context.getString(R.string.flexible_by_hand);
            case RECURRING:
                return context.getString(R.string.flexible_recurring);
            case WANT:
                return context.getString(R.string.flexible_by_type, type == null ? "" : type.name);
            case CATEGORY:
                return context.getString(
                    R.string.flexible_by_category, category == null ? "" : category.name);
            default:
                return context.getString(R.string.flexible_by_nothing);
        }
    }
}
