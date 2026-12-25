package io.github.satyanshs.kakei.ui.labels;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.databinding.FragmentLabelsBinding;
import io.github.satyanshs.kakei.ui.common.SectionDrag;
import io.github.satyanshs.kakei.ui.common.Ui;

/**
 * The list of the categories or of the types, depending on its argument. Their order here is that of
 * all lists to choose from.
 */
public class LabelsFragment extends Fragment implements LabelAdapter.Listener {
    /** Null without a view, as the next ones. */
    @Nullable private FragmentLabelsBinding mBinding;
    private LabelAdapter mAdapter;
    private SectionDrag mDrag;
    private LabelsViewModel mViewModel;
    private boolean mAreCategories;
    /** As they are shown. During a drag the list already has another order. */
    private List<LabelRow> mShown = new ArrayList<>();
    /** How many new orders are on their way to the database, which has an older one until then. */
    private int mSaving;

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentLabelsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mAreCategories = LabelsFragmentArgs.fromBundle(requireArguments()).getCategories();
        mViewModel = new ViewModelProvider(this).get(LabelsViewModel.class);
        mAdapter = new LabelAdapter(this);
        mBinding.list.setAdapter(mAdapter);
        mDrag = new SectionDrag(mBinding.list, mAdapter, this::onDragEnd);
        mBinding.add.setContentDescription(getString(
            mAreCategories ? R.string.labels_new_category : R.string.labels_new_type));
        mBinding.add.setOnClickListener(v -> Ui.navigate(this,
            LabelsFragmentDirections.editLabel(mAreCategories)));
        if (mAreCategories) {
            mBinding.empty.show(R.drawable.ic_category,
                R.string.labels_no_categories, R.string.labels_no_categories_hint);
        } else {
            mBinding.empty.show(R.drawable.ic_label,
                R.string.labels_no_types, R.string.labels_no_types_hint);
        }
        mViewModel.labels.observe(getViewLifecycleOwner(), labels -> showStored());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }

    /** Whether the list is free for a change: not while a finger is dragging a row. */
    private boolean isReady() {
        return mBinding != null && !mDrag.isDragging();
    }

    /** Shows what the database has, unless it is about to change; then it says so again. */
    private void showStored() {
        List<LabelRow> stored = mViewModel.labels.getValue();
        if (stored == null || !isReady() || mSaving > 0) return;
        show(stored);
        mBinding.empty.setVisibility(stored.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void show(List<LabelRow> labels) {
        mShown = labels;
        mAdapter.show(labels);
    }

    @Override
    public void onOpen(@NonNull LabelRow label) {
        if (!isReady()) return;
        Ui.navigate(this, LabelsFragmentDirections.editLabel(mAreCategories).setLabelId(label.id));
    }

    // Order

    @Override
    public void onMove(@NonNull LabelRow label, int by) {
        int from = idsOf(mShown).indexOf(label.id);
        int to = from + by;
        if (!isReady() || from == -1 || to < 0 || to >= mShown.size()) return;
        SectionDrag.keepInSight(mBinding.list, to);
        List<LabelRow> moved = new ArrayList<>(mShown);
        moved.add(to, moved.remove(from));
        saveOrder(moved);
        mBinding.list.announceForAccessibility(
            getString(R.string.saved_search_moved, label.name, to + 1, moved.size()));
    }

    @Override
    public void onHandleTouched(@NonNull RecyclerView.ViewHolder holder) {
        if (isReady()) mDrag.start(holder);
    }

    private void onDragEnd(boolean lifted) {
        if (mBinding == null) return;
        List<LabelRow> dragged = mAdapter.getLabels();
        if (lifted && !idsOf(dragged).equals(idsOf(mShown))) {
            saveOrder(dragged);
            return;
        }
        // Not at once: the list may be in the middle of a layout that has taken the row away.
        mBinding.list.post(() -> {
            if (!isReady()) return;
            show(mShown);
            showStored(); // which may have changed meanwhile
        });
    }

    private static List<UUID> idsOf(List<LabelRow> labels) {
        List<UUID> ids = new ArrayList<>();
        for (LabelRow label : labels) ids.add(label.id);
        return ids;
    }

    /** Shows the new order at once, and not the old one again that the database still has. */
    private void saveOrder(List<LabelRow> ordered) {
        show(ordered);
        mSaving++;
        mViewModel.order(idsOf(ordered), new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(Boolean done) {
                mSaving--;
                if (mBinding == null) return;
                // Else the new order comes from the database in a moment.
                List<LabelRow> stored = mViewModel.labels.getValue();
                if (stored != null && idsOf(stored).equals(idsOf(mShown))) showStored();
            }

            @Override
            public void onError(@NonNull Exception error) {
                mSaving--;
                if (mBinding != null) showStored();
            }
        });
    }
}
