package androidsamples.java.ManageExpenses.ui.motion;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.view.OneShotPreDrawListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The rows of a short list in a card, each for one thing such as a category. When the list changes,
 * a thing keeps its row, which moves to its new place, so that one can see what overtook what. A row
 * that joins the list fades in.
 *
 * <p>The order of the views is the new one at once, for taps, the keyboard and screen readers, and
 * the focus stays on its row.
 *
 * @param <T> what the screen needs to fill a row
 */
public final class MovingRows<T> {
    private final ViewGroup mParent;
    private final Function<T, View[]> mViews;
    private Map<Object, T> mRows = new LinkedHashMap<>();
    private boolean mWasShown;

    /**
     * @param parent has only these rows
     * @param views the views of a row, which are children of the parent, from top to bottom
     */
    public MovingRows(@NonNull ViewGroup parent, @NonNull Function<T, View[]> views) {
        mParent = parent;
        mViews = views;
    }

    /**
     * Sets which rows there are. The caller then fills them.
     *
     * @param keys what the rows are for, from top to bottom, each only once
     * @param add adds the views of a new row at the end of the parent. It receives whether the row
     *     joins a list that was on the screen before, so that its bar may grow
     * @return one row for each key
     */
    @NonNull
    public List<T> show(@NonNull List<?> keys, @NonNull Function<Boolean, T> add) {
        boolean moves = mWasShown && mParent.isAttachedToWindow() && mParent.isLaidOut();
        mWasShown = true;
        Map<View, Float> before = new HashMap<>();
        for (Map.Entry<Object, T> row : mRows.entrySet()) {
            for (View view : mViews.apply(row.getValue())) {
                if (!keys.contains(row.getKey())) mParent.removeView(view);
                else if (moves && view.isLaidOut()) before.put(view, view.getY());
            }
        }
        Map<Object, T> rows = new LinkedHashMap<>();
        List<View> added = new ArrayList<>();
        for (Object key : keys) {
            T row = mRows.get(key);
            if (row == null) {
                row = add.apply(moves);
                for (View view : mViews.apply(row)) added.add(view);
            }
            rows.put(key, row);
        }
        mRows = rows;
        putInOrder();
        if (moves && Motion.isOn(mParent.getContext())) {
            // Where the rows are is known after the next layout.
            OneShotPreDrawListener.add(mParent, () -> move(before, added));
        }
        return new ArrayList<>(rows.values());
    }

    /** Does not take the views out of the parent, which would lose the focus. */
    private void putInOrder() {
        int place = 0;
        boolean isInOrder = true;
        for (T row : mRows.values()) {
            for (View view : mViews.apply(row)) isInOrder &= mParent.getChildAt(place++) == view;
        }
        if (isInOrder) return;
        for (T row : mRows.values()) {
            for (View view : mViews.apply(row)) mParent.bringChildToFront(view);
        }
    }

    private void move(Map<View, Float> before, List<View> added) {
        if (!Motion.canBeSeen(mParent)) return;
        before.forEach((view, y) -> {
            float way = y - view.getTop();
            // One that is on its way to the same place just goes on.
            if (view.getParent() != mParent || way == view.getTranslationY()) return;
            view.setTranslationY(way);
            view.animate().translationY(0).setDuration(Motion.CHANGE)
                .setInterpolator(Motion.SPRING);
        });
        for (View view : added) {
            view.setAlpha(0);
            view.animate().alpha(1).setDuration(Motion.CHANGE).setInterpolator(Motion.GLIDE);
        }
    }
}
