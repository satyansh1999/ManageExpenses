package androidsamples.java.ManageExpenses.ui.insights;

import android.annotation.SuppressLint;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.SettingsBackup;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.SectionDrag;

/**
 * Chooses which sections the tab Insights shows, and in which order. Every change is stored at once;
 * the tab reads it when the user comes back.
 */
public class CustomiseInsightsFragment extends Fragment
    implements MenuProvider, SectionAdapter.Listener {
    private static final String CONFIRM_RESET = "reset_sections";
    private static final String OPEN = "open";

    /** As it is stored. During a drag the list already shows another order. */
    private InsightsLayout mLayout = InsightsLayout.DEFAULT;
    /** The shown section that has its buttons for moving it. */
    @Nullable private InsightsSection mOpen;
    /** Null without a view, as the next two. */
    @Nullable private RecyclerView mList;
    private SectionAdapter mAdapter;
    private SectionDrag mDrag;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            mOpen = InsightsSection.of(savedInstanceState.getString(OPEN));
        }
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_customise_insights, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mLayout = InsightsLayout.load(requireContext());
        mList = (RecyclerView) view;
        mAdapter = new SectionAdapter(requireContext(), this);
        mAdapter.show(mLayout, mOpen);
        mList.setAdapter(mAdapter);
        mDrag = new SectionDrag(mList, mAdapter, this::onDragEnd);
        requireActivity().addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
        ConfirmDialog.onConfirmed(this, CONFIRM_RESET, this::reset);
        SettingsBackup.restored().observe(getViewLifecycleOwner(), count -> {
            if (isReady()) showRestored(); // else at the end of the drag
        });
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(OPEN, mOpen == null ? null : mOpen.key);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mList = null;
        mAdapter = null;
        mDrag = null;
    }

    /** Stores a new layout and shows it. */
    private void change(InsightsLayout layout) {
        layout.save(requireContext());
        show(layout);
    }

    /** Whether a backup has brought another layout. Every change on this screen is stored at once. */
    private boolean isRestored() {
        return !mLayout.equals(InsightsLayout.load(requireContext()));
    }

    private void showRestored() {
        if (isRestored()) show(InsightsLayout.load(requireContext()));
    }

    private void show(InsightsLayout layout) {
        mLayout = layout;
        if (mOpen != null && !layout.shown().contains(mOpen)) mOpen = null;
        mAdapter.show(layout, mOpen);
        requireActivity().invalidateMenu(); // whether there is anything to reset
    }

    /** Whether the list is free for a change: not while a finger is dragging a row. */
    private boolean isReady() {
        return mList != null && !mDrag.isDragging();
    }

    // Moving a section

    @Override
    public void onTapped(@NonNull InsightsSection section) {
        if (!isReady()) return;
        mOpen = section == mOpen ? null : section;
        mAdapter.show(mLayout, mOpen);
        if (mOpen == null) return;
        RecyclerView list = mList;
        int position = mAdapter.positionOf(section);
        list.post(() -> { // when the row has its new height
            RecyclerView.ViewHolder row = list.findViewHolderForAdapterPosition(position);
            if (row == null) return;
            row.itemView.requestRectangleOnScreen(
                new Rect(0, 0, row.itemView.getWidth(), row.itemView.getHeight()));
        });
    }

    @Override
    public void onMove(@NonNull InsightsSection section, int by) {
        int from = mLayout.shown().indexOf(section);
        int to = from + by;
        if (!isReady() || from == -1 || to < 0 || to >= mLayout.shown().size()) return;
        int position = mAdapter.positionOf(section) + by;
        LinearLayoutManager rows = (LinearLayoutManager) mList.getLayoutManager();
        int first = rows.findFirstVisibleItemPosition();
        View top = rows.findViewByPosition(first);
        if (top != null && isInSight(rows.findViewByPosition(position))) {
            // The row takes the place of the other one, and nothing else moves. By itself the list
            // would follow the row that was at the top, which can put this one above it.
            rows.scrollToPositionWithOffset(first, rows.getDecoratedTop(top)
                - ((ViewGroup.MarginLayoutParams) top.getLayoutParams()).topMargin
                - mList.getPaddingTop());
        } else {
            mList.scrollToPosition(position); // the row stays, and the others move past it
        }
        change(mLayout.move(from, to));
        sayPlace(R.string.customise_moved, section);
    }

    private boolean isInSight(@Nullable View row) {
        return row != null && row.getTop() >= mList.getPaddingTop()
            && row.getBottom() <= mList.getHeight() - mList.getPaddingBottom();
    }

    @Override
    public void onHandleTouched(@NonNull RecyclerView.ViewHolder holder) {
        if (isReady()) mDrag.start(holder);
    }

    private void onDragEnd(boolean lifted) {
        if (mList == null) return;
        InsightsLayout dragged = mAdapter.getLayout();
        boolean restored = isRestored(); // meanwhile: then the drag has moved a row of the old layout
        if (dragged.equals(mLayout) && !restored) return;
        if (lifted && !restored) {
            change(dragged);
            return;
        }
        // Not at once: the list may be in the middle of a layout that has taken the row away.
        mList.post(() -> {
            if (!isReady()) return;
            if (isRestored()) showRestored();
            else mAdapter.show(mLayout, mOpen);
        });
    }

    // Hiding and showing

    @Override
    public void onHide(@NonNull InsightsSection section) {
        int place = mLayout.shown().indexOf(section);
        if (!isReady() || place == -1) return;
        boolean byKey = isUsedByKeyboard();
        change(mLayout.hide(section));
        say(getString(R.string.customise_now_hidden, getString(section.title)));
        goOnAt(place < mLayout.shown().size() ? mAdapter.positionOf(mLayout.shown().get(place))
            : mAdapter.positionOfHeadingHidden(), byKey);
    }

    @Override
    public void onShow(@NonNull InsightsSection section) {
        int place = mLayout.hidden().indexOf(section);
        if (!isReady() || place == -1) return;
        boolean byKey = isUsedByKeyboard();
        change(mLayout.show(section));
        sayPlace(R.string.customise_now_shown, section);
        goOnAt(place < mLayout.hidden().size() ? mAdapter.positionOf(mLayout.hidden().get(place))
            : SectionAdapter.HEADING_SHOWN, byKey);
    }

    // Screen reader and keyboard

    private void sayPlace(@StringRes int text, InsightsSection section) {
        say(getString(text, getString(section.title), mLayout.shown().indexOf(section) + 1,
            mLayout.shown().size()));
    }

    /** Only once: the row says its place in its description, of which a change is not read. */
    private void say(String text) {
        mList.announceForAccessibility(text);
    }

    private boolean isUsedByKeyboard() {
        return !mList.isInTouchMode() && mList.hasFocus();
    }

    /**
     * Where a screen reader or a keyboard goes on when the row that it was on has gone. The list of
     * everybody else stays where it is.
     */
    @SuppressLint("AccessibilityFocus") // the focused row has gone, else it would start at the top
    private void goOnAt(int position, boolean byKey) {
        AccessibilityManager accessibility =
            requireContext().getSystemService(AccessibilityManager.class);
        if (!byKey && !accessibility.isTouchExplorationEnabled()) return;
        if (byKey) while (!mAdapter.isSection(position)) position++; // not on a heading
        RecyclerView list = mList;
        int target = position;
        list.scrollToPosition(target); // no further than needed
        list.post(() -> {
            RecyclerView.ViewHolder row = list.findViewHolderForAdapterPosition(target);
            if (row == null) return;
            if (byKey) row.itemView.requestFocus();
            row.itemView.performAccessibilityAction(
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        });
    }

    // Reset

    private void reset() {
        if (!isReady()) return;
        mOpen = null;
        change(InsightsLayout.DEFAULT);
        mList.scrollToPosition(0);
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
        inflater.inflate(R.menu.customise_insights, menu);
    }

    @Override
    public void onPrepareMenu(@NonNull Menu menu) {
        menu.findItem(R.id.reset).setEnabled(!mLayout.isDefault());
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() != R.id.reset) return false;
        ConfirmDialog.ask(this, CONFIRM_RESET, getString(R.string.customise_reset_title),
            getString(R.string.customise_reset_message), getString(R.string.customise_reset));
        return true;
    }
}
