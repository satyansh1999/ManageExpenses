package io.github.satyanshs.kakei.ui.labels;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.databinding.ItemLabelBinding;
import io.github.satyanshs.kakei.ui.common.SectionDrag;

/** The categories or the types. It only shows them; what a tap does is up to the {@link Listener}. */
final class LabelAdapter extends RecyclerView.Adapter<LabelAdapter.Holder>
    implements SectionDrag.Rows {
    interface Listener {
        void onOpen(@NonNull LabelRow label);

        /** @param by 1 for a step down, -1 for a step up */
        void onMove(@NonNull LabelRow label, int by);

        /** A finger is on the handle of this row. */
        void onHandleTouched(@NonNull RecyclerView.ViewHolder holder);
    }

    private final Listener mListener;
    private List<LabelRow> mRows = new ArrayList<>();

    LabelAdapter(@NonNull Listener listener) {
        mListener = listener;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    void show(@NonNull List<LabelRow> labels) {
        List<LabelRow> before = mRows;
        List<LabelRow> rows = new ArrayList<>(labels); // a drag changes it
        mRows = rows;
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return before.size();
            }

            @Override
            public int getNewListSize() {
                return rows.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return before.get(oldPosition).id.equals(rows.get(newPosition).id);
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return before.get(oldPosition).equals(rows.get(newPosition));
            }
        }).dispatchUpdatesTo(this);
    }

    /** What is on the screen, also in the middle of a drag. */
    @NonNull
    List<LabelRow> getLabels() {
        return new ArrayList<>(mRows);
    }

    // Dragging

    @Override
    public int firstToDrag() {
        return 0;
    }

    @Override
    public int lastToDrag() {
        return mRows.size() - 1;
    }

    @Override
    public void drag(int from, int to) {
        mRows.add(to, mRows.remove(from));
        notifyItemMoved(from, to);
    }

    // Views

    @Override
    public int getItemCount() {
        return mRows.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemLabelBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.show(mRows.get(position));
    }

    final class Holder extends RecyclerView.ViewHolder {
        private final ItemLabelBinding mRow;
        private LabelRow mLabel;

        // The handle has nothing to click: without a movement the row gets the tap.
        @SuppressLint("ClickableViewAccessibility")
        Holder(ItemLabelBinding row) {
            super(row.getRoot());
            mRow = row;
            itemView.setOnClickListener(v -> mListener.onOpen(mLabel));
            row.handle.setVisibility(View.VISIBLE);
            row.handle.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    mListener.onHandleTouched(this);
                }
                return false;
            });
            ViewCompat.setAccessibilityDelegate(itemView, new Actions());
        }

        void show(LabelRow label) {
            mLabel = label;
            Context context = itemView.getContext();
            boolean isCategory = label.icon != null;
            mRow.icon.setVisibility(isCategory ? View.VISIBLE : View.GONE);
            mRow.dot.setVisibility(isCategory ? View.GONE : View.VISIBLE);
            mRow.detail.setVisibility(isCategory ? View.VISIBLE : View.GONE);
            if (isCategory) {
                mRow.icon.show(label.icon, label.colour);
                mRow.detail.setText(context.getString(R.string.labels_usual_type,
                    label.usualType == null ? context.getString(R.string.not_set)
                        : label.usualType));
            } else {
                mRow.dot.setBackgroundTintList(ColorStateList.valueOf(label.colour.in(context)));
            }
            mRow.name.setText(label.name);
        }

        private boolean canMove(int by) {
            int position = getBindingAdapterPosition();
            return position != RecyclerView.NO_POSITION && position + by >= 0
                && position + by < getItemCount();
        }

        /** What a screen reader offers for the row instead of the handle. */
        private final class Actions extends AccessibilityDelegateCompat {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                                          @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (canMove(-1)) add(info, R.id.move_up, R.string.photo_move_up);
                if (canMove(1)) add(info, R.id.move_down, R.string.photo_move_down);
            }

            private void add(AccessibilityNodeInfoCompat info, int id, int label) {
                info.addAction(new AccessibilityActionCompat(
                    id, itemView.getContext().getString(label)));
            }

            @Override
            public boolean performAccessibilityAction(@NonNull View host, int action,
                                                      @Nullable Bundle args) {
                int by = action == R.id.move_up ? -1 : action == R.id.move_down ? 1 : 0;
                if (by == 0) return super.performAccessibilityAction(host, action, args);
                if (!canMove(by)) return false;
                mListener.onMove(mLabel, by);
                return true;
            }
        }
    }
}
