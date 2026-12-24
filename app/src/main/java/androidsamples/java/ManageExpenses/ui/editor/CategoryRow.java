package androidsamples.java.ManageExpenses.ui.editor;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.databinding.ItemUsualCategoryBinding;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.motion.Motion;

/**
 * The usual categories in a row that scrolls sideways, of which one can be chosen with one tap. See
 * view_category_row.xml. {@link LabelFields} says which one is chosen and hears of the taps.
 */
final class CategoryRow {
    /** How small a chip is at the moment of a tap. */
    private static final float PRESSED = 0.92f;

    private final HorizontalScrollView mScroll;
    private final ViewGroup mChips;
    private final UsualCategories mUsual;
    /** Gets null when the one that is chosen has been tapped, which takes the choice back. */
    private final Consumer<Category> mOnTapped;
    private List<Category> mShown = new ArrayList<>();
    @Nullable private UUID mChosen;
    private boolean mIsEnabled = true;

    /** @param root has the views of view_category_row.xml */
    CategoryRow(@NonNull View root, @NonNull UsualCategories usual,
                @NonNull Consumer<Category> onTapped) {
        mScroll = root.findViewById(R.id.usual_categories);
        mChips = root.findViewById(R.id.usual_category_chips);
        mUsual = usual;
        mOnTapped = onTapped;
    }

    /** False as long as there is nothing to offer. The field for the category is then all there is. */
    boolean isThere() {
        return !mShown.isEmpty();
    }

    /**
     * @param all the categories as they are now
     * @param chosen null if there is none
     */
    void show(@NonNull List<Category> all, @Nullable Category chosen) {
        List<Category> list = new ArrayList<>();
        for (UUID id : mUsual.with(chosen == null ? null : chosen.id)) {
            for (Category category : all) if (category.id.equals(id)) list.add(category);
        }
        boolean isNew = !looksLike(list, mShown);
        UUID id = chosen == null ? null : chosen.id;
        boolean hasMoved = id != null && !id.equals(mChosen);
        mShown = list;
        mChosen = id;
        if (isNew) fill();
        for (int i = 0; i < list.size(); i++) {
            ((MaterialButton) mChips.getChildAt(i)).setChecked(list.get(i).id.equals(id));
        }
        mScroll.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
        if (!list.isEmpty() && (isNew || hasMoved)) {
            // Once the chips have their places.
            OneShotPreDrawListener.add(mScroll, () -> bringChosenIntoView(!isNew));
            mScroll.invalidate();
        }
    }

    private static boolean looksLike(List<Category> some, List<Category> others) {
        if (some.size() != others.size()) return false;
        for (int i = 0; i < some.size(); i++) {
            Category one = some.get(i);
            Category other = others.get(i);
            if (!one.id.equals(other.id) || !one.name.equals(other.name)
                || !one.icon.equals(other.icon) || !one.colour.equals(other.colour)) return false;
        }
        return true;
    }

    private void fill() {
        mChips.removeAllViews();
        Context context = mChips.getContext();
        for (Category category : mShown) {
            MaterialButton chip = ItemUsualCategoryBinding.inflate(
                LayoutInflater.from(context), mChips, true).getRoot();
            chip.setText(category.name);
            chip.setIconResource(CategoryLook.Icon.of(category.icon).drawable);
            chip.setIconTint(ColorStateList.valueOf(
                CategoryLook.Colour.of(category.colour).in(context)));
            chip.setEnabled(mIsEnabled);
            chip.setOnClickListener(v -> {
                giveWay(v);
                mOnTapped.accept(category.id.equals(mChosen) ? null : category);
            });
        }
    }

    private static void giveWay(View chip) {
        if (!Motion.isOn(chip.getContext())) return;
        chip.setScaleX(PRESSED);
        chip.setScaleY(PRESSED);
        chip.animate().scaleX(1).scaleY(1)
            .setDuration(Motion.CHANGE).setInterpolator(Motion.SPRING);
    }

    private void bringChosenIntoView(boolean moves) {
        for (int i = 0; i < mChips.getChildCount(); i++) {
            View chip = mChips.getChildAt(i);
            if (!((MaterialButton) chip).isChecked()) continue;
            // Not requestRectangleOnScreen: that would scroll the whole sheet as well.
            int edge = mScroll.getHorizontalFadingEdgeLength();
            int now = mScroll.getScrollX();
            int target = Math.min(chip.getLeft() - edge,
                Math.max(now, chip.getRight() + edge - mScroll.getWidth()));
            if (target == now) return;
            if (moves && Motion.isOn(chip.getContext())) mScroll.smoothScrollTo(target, 0);
            else mScroll.scrollTo(target, 0);
            return;
        }
    }

    void setEnabled(boolean enabled) {
        mIsEnabled = enabled;
        for (int i = 0; i < mChips.getChildCount(); i++) mChips.getChildAt(i).setEnabled(enabled);
    }
}
