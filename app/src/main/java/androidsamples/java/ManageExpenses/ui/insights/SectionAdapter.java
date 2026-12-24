package androidsamples.java.ManageExpenses.ui.insights;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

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
import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ItemInsightsHiddenSectionBinding;
import androidsamples.java.ManageExpenses.databinding.ItemInsightsSectionBinding;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.ui.common.SectionDrag;
import androidsamples.java.ManageExpenses.ui.motion.Haptics;

/**
 * The list of the screen Customise: the shown sections in the order of the user, then the hidden
 * ones. It only shows an {@link InsightsLayout}; what a tap does is up to the {@link Listener}.
 */
public class SectionAdapter extends RecyclerView.Adapter<SectionAdapter.Holder>
    implements SectionDrag.Rows {
    interface Listener {
        /** A tap on a shown section. */
        void onTapped(@NonNull InsightsSection section);

        /** @param by 1 for a step down, -1 for a step up */
        void onMove(@NonNull InsightsSection section, int by);

        void onHide(@NonNull InsightsSection section);

        void onShow(@NonNull InsightsSection section);

        /** A finger is on the handle of this shown section. */
        void onHandleTouched(@NonNull RecyclerView.ViewHolder holder);
    }

    /** What a row is. The numbers are the view types. */
    private static final int TEXT = 0;
    private static final int HEADING = 1;
    private static final int SHOWN = 2;
    private static final int HIDDEN = 3;

    /** Positions that never change. If nothing is shown, a sentence is at the second one. */
    static final int HEADING_SHOWN = 1;
    static final int FIRST_SHOWN = 2;

    private static final class Row {
        final int type;
        /** Stays the same while the row does. */
        @NonNull final String id;
        /** For a text or heading what it says, else empty. */
        @NonNull final String text;
        /** Null for a text or heading. */
        @Nullable final InsightsSection section;
        /** For a shown section: its place, counted from 1, and how many are shown. */
        final int place;
        final int count;
        /** For a shown section: whether the line with the buttons is there. */
        final boolean isOpen;

        /** A text or heading. */
        Row(int type, @NonNull String id, @NonNull String text) {
            this(type, id, text, null, 0, 0, false);
        }

        /** A section. A hidden one is another row than the same one shown. */
        Row(int type, @NonNull InsightsSection section, int place, int count, boolean isOpen) {
            this(type, type + section.key, "", section, place, count, isOpen);
        }

        private Row(int type, String id, String text, @Nullable InsightsSection section, int place,
                    int count, boolean isOpen) {
            this.type = type;
            this.id = id;
            this.text = text;
            this.section = section;
            this.place = place;
            this.count = count;
            this.isOpen = isOpen;
        }

        boolean looksLike(@NonNull Row other) {
            return text.equals(other.text) && place == other.place && count == other.count
                && isOpen == other.isOpen;
        }
    }

    private final Context mContext;
    private final Listener mListener;
    private List<Row> mRows = new ArrayList<>();
    private InsightsLayout mLayout = InsightsLayout.DEFAULT;

    SectionAdapter(@NonNull Context context, @NonNull Listener listener) {
        mContext = context;
        mListener = listener;
    }

    /** @param open the shown section that has its line with buttons; null for none */
    void show(@NonNull InsightsLayout layout, @Nullable InsightsSection open) {
        List<Row> before = mRows;
        List<Row> rows = rows(layout, open);
        mRows = rows;
        mLayout = layout;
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
                return before.get(oldPosition).looksLike(rows.get(newPosition));
            }

            /** With a payload a row changes in place, so that the focus and TalkBack stay on it. */
            @Override
            public Object getChangePayload(int oldPosition, int newPosition) {
                return SectionAdapter.this;
            }
        }).dispatchUpdatesTo(this);
    }

    private List<Row> rows(InsightsLayout layout, @Nullable InsightsSection open) {
        List<InsightsSection> shown = layout.shown();
        List<InsightsSection> hidden = layout.hidden();
        List<Row> rows = new ArrayList<>();
        rows.add(new Row(TEXT, "hint", mContext.getString(R.string.customise_hint)));
        rows.add(new Row(HEADING, "heading_shown",
            mContext.getString(R.string.customise_shown, shown.size())));
        for (int i = 0; i < shown.size(); i++) {
            rows.add(new Row(SHOWN, shown.get(i), i + 1, shown.size(), shown.get(i) == open));
        }
        if (shown.isEmpty()) {
            rows.add(new Row(TEXT, "none_shown", mContext.getString(R.string.customise_none_shown)));
        }
        rows.add(new Row(HEADING, "heading_hidden",
            mContext.getString(R.string.customise_hidden, hidden.size())));
        for (InsightsSection section : hidden) rows.add(new Row(HIDDEN, section, 0, 0, false));
        if (hidden.isEmpty()) {
            rows.add(new Row(TEXT, "none_hidden", mContext.getString(R.string.customise_none_hidden)));
        }
        return rows;
    }

    // Places

    /** Of a section, shown or hidden. */
    int positionOf(@NonNull InsightsSection section) {
        for (int i = 0; i < mRows.size(); i++) if (mRows.get(i).section == section) return i;
        return RecyclerView.NO_POSITION;
    }

    int positionOfHeadingHidden() {
        return FIRST_SHOWN + Math.max(1, mLayout.shown().size());
    }

    /** Whether it can be tapped, and not only read. */
    boolean isSection(int position) {
        return position >= 0 && position < mRows.size() && mRows.get(position).section != null;
    }

    // Dragging

    @Override
    public int firstToDrag() {
        return FIRST_SHOWN;
    }

    @Override
    public int lastToDrag() {
        return FIRST_SHOWN + mLayout.shown().size() - 1;
    }

    @Override
    public void pickedUp(@NonNull View row) {
        Haptics.pickedUp(row);
    }

    /**
     * Moves a shown section while it is dragged. What the rows say about their places is right again
     * after the next {@link #show}.
     */
    @Override
    public void drag(int from, int to) {
        mLayout = mLayout.move(from - FIRST_SHOWN, to - FIRST_SHOWN);
        mRows.add(to, mRows.remove(from));
        notifyItemMoved(from, to);
    }

    /** What is on the screen, also in the middle of a drag. */
    @NonNull
    public InsightsLayout getLayout() {
        return mLayout;
    }

    // Views

    @Override
    public int getItemCount() {
        return mRows.size();
    }

    @Override
    public int getItemViewType(int position) {
        return mRows.get(position).type;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        switch (viewType) {
            case SHOWN:
                return new ShownHolder(ItemInsightsSectionBinding.inflate(inflater, parent, false));
            case HIDDEN:
                return new HiddenHolder(
                    ItemInsightsHiddenSectionBinding.inflate(inflater, parent, false));
            default:
                return new TextHolder(inflater.inflate(viewType == HEADING
                    ? R.layout.item_insights_heading : R.layout.item_insights_text, parent, false));
        }
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.show(mRows.get(position));
    }

    abstract static class Holder extends RecyclerView.ViewHolder {
        Holder(@NonNull View view) {
            super(view);
        }

        abstract void show(Row row);
    }

    private static final class TextHolder extends Holder {
        TextHolder(View view) {
            super(view);
        }

        @Override
        void show(Row row) {
            ((TextView) itemView).setText(row.text);
        }
    }

    private final class ShownHolder extends Holder {
        private final ItemInsightsSectionBinding mRow;
        private InsightsSection mSection;
        private boolean mCanMoveUp;
        private boolean mCanMoveDown;

        // The handle has nothing to click: without a movement the row gets the tap.
        @SuppressLint("ClickableViewAccessibility")
        ShownHolder(ItemInsightsSectionBinding row) {
            super(row.getRoot());
            mRow = row;
            itemView.setOnClickListener(v -> mListener.onTapped(mSection));
            row.hide.setOnClickListener(v -> mListener.onHide(mSection));
            row.moveUp.setOnClickListener(v -> mListener.onMove(mSection, -1));
            row.moveDown.setOnClickListener(v -> mListener.onMove(mSection, 1));
            row.handle.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    mListener.onHandleTouched(this);
                }
                return false;
            });
            ViewCompat.setAccessibilityDelegate(itemView, new Actions());
        }

        @Override
        void show(Row row) {
            mSection = Objects.requireNonNull(row.section);
            mCanMoveUp = row.place > 1;
            mCanMoveDown = row.place < row.count;
            String name = mContext.getString(mSection.title);
            mRow.name.setText(name);
            itemView.setContentDescription(
                mContext.getString(R.string.customise_place, name, row.place, row.count));
            mRow.hide.setContentDescription(mContext.getString(R.string.customise_hide_section, name));
            mRow.steps.setVisibility(row.isOpen ? View.VISIBLE : View.GONE);
            setEnabled(mRow.moveUp, mCanMoveUp);
            setEnabled(mRow.moveDown, mCanMoveDown);
        }

        /**
         * A button that is turned off loses the focus of the keyboard. The row gets it then, not the
         * other button, which would undo the last step.
         */
        private void setEnabled(Button button, boolean enabled) {
            if (!enabled && button.isFocused()) itemView.requestFocus();
            button.setEnabled(enabled);
        }

        /** What a screen reader offers for the row, so that it does not have to be opened. */
        private final class Actions extends AccessibilityDelegateCompat {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                                          @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (mCanMoveUp) add(info, R.id.move_up, R.string.photo_move_up);
                if (mCanMoveDown) add(info, R.id.move_down, R.string.photo_move_down);
                add(info, R.id.hide, R.string.customise_hide);
            }

            private void add(AccessibilityNodeInfoCompat info, int id, int label) {
                info.addAction(new AccessibilityActionCompat(id, mContext.getString(label)));
            }

            @Override
            public boolean performAccessibilityAction(@NonNull View host, int action,
                                                      @Nullable Bundle args) {
                if (action == R.id.move_up && mCanMoveUp) mListener.onMove(mSection, -1);
                else if (action == R.id.move_down && mCanMoveDown) mListener.onMove(mSection, 1);
                else if (action == R.id.hide) mListener.onHide(mSection);
                else return super.performAccessibilityAction(host, action, args);
                return true;
            }
        }
    }

    private final class HiddenHolder extends Holder {
        private final ItemInsightsHiddenSectionBinding mRow;

        HiddenHolder(ItemInsightsHiddenSectionBinding row) {
            super(row.getRoot());
            mRow = row;
            ViewCompat.replaceAccessibilityAction(itemView, AccessibilityActionCompat.ACTION_CLICK,
                mContext.getString(R.string.customise_show), null);
        }

        @Override
        void show(Row row) {
            InsightsSection section = Objects.requireNonNull(row.section);
            String name = mContext.getString(section.title);
            String description = mContext.getString(section.description);
            mRow.name.setText(name);
            mRow.description.setText(description);
            itemView.setContentDescription(
                mContext.getString(R.string.customise_hidden_section, name, description));
            itemView.setOnClickListener(v -> mListener.onShow(section));
        }
    }
}
