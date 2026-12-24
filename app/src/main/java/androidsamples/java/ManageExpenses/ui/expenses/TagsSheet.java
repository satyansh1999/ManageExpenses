package androidsamples.java.ManageExpenses.ui.expenses;

import android.graphics.Rect;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CheckBox;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.TagChange;
import androidsamples.java.ManageExpenses.databinding.ItemTagChoiceBinding;
import androidsamples.java.ManageExpenses.databinding.SheetTagsBinding;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.editor.EditedTags;
import androidsamples.java.ManageExpenses.ui.editor.TagField;

/**
 * Asks which tags the expenses of an {@link ExpenseSelection} get and lose. Changes nothing by itself:
 * the screen gets a {@link TagChange}. A tag that the user has not touched is not in it, so it stays on
 * exactly those expenses that have it.
 */
public class TagsSheet extends EditorSheet {
    private static final String ADDED = "added";
    private static final String REMOVED = "removed";
    private static final String TYPED = "typed";

    private SheetTagsBinding mBinding;
    private TagField mField;
    private Set<UUID> mExpenses = Collections.emptySet();
    private Tags mTags = Tags.NONE;
    /** How many of the expenses have each tag; null until that is known. */
    @Nullable private Map<UUID, Integer> mCounts;
    /** Of the tags in {@link #mCounts}, those that all get, and those that all lose. */
    private final Set<UUID> mAdded = new TreeSet<>();
    private final Set<UUID> mRemoved = new TreeSet<>();
    /** Tags that none of the expenses has, and what is in the field. */
    private EditedTags mTyped = new EditedTags();
    /** The rows that are there, from top to bottom. */
    private final Map<TagInput, ItemTagChoiceBinding> mRows = new LinkedHashMap<>();

    /** @param key also the tag of the fragment */
    public static void show(@NonNull Fragment screen, @NonNull String key) {
        FragmentManager fragments = screen.getChildFragmentManager();
        if (fragments.findFragmentByTag(key) != null) return; // double tap
        new TagsSheet().showNow(fragments, key);
    }

    /** Call from {@code onViewCreated}, so that it is set again after a rotation. */
    static void onChosen(@NonNull Fragment screen, @NonNull String key,
                         @NonNull Consumer<TagChange> action) {
        screen.getChildFragmentManager().setFragmentResultListener(key,
            screen.getViewLifecycleOwner(), (requestKey, result) -> action.accept(new TagChange(
                TagInput.fromStrings(result.getStringArrayList(ADDED)), ids(result, REMOVED))));
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) return;
        mAdded.addAll(ids(savedInstanceState, ADDED));
        mRemoved.addAll(ids(savedInstanceState, REMOVED));
        mTyped = new EditedTags(savedInstanceState.getBundle(TYPED));
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putStringArrayList(ADDED, TagInput.toStrings(TagInput.existing(mAdded)));
        outState.putStringArrayList(REMOVED, TagInput.toStrings(TagInput.existing(mRemoved)));
        outState.putBundle(TYPED, mTyped.toBundle());
    }

    private static List<UUID> ids(Bundle bundle, String key) {
        List<UUID> ids = new ArrayList<>();
        for (TagInput tag : TagInput.fromStrings(bundle.getStringArrayList(key))) ids.add(tag.id);
        return ids;
    }

    /** Most tags are chosen with a tap. */
    @Override
    protected boolean opensKeyboard() {
        return false;
    }

    @Override
    protected boolean guardsChanges() {
        return true;
    }

    @NonNull
    @Override
    protected List<String> content() {
        return Arrays.asList(mAdded.toString(), mRemoved.toString(), mTyped.content());
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = SheetTagsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        keepFocusVisible(mBinding.fields);
        ViewCompat.setAccessibilityPaneTitle(view, getString(R.string.tags));
        mField = new TagField(
            this, mBinding.tagField, null, mTyped, () -> "", this::onTyped);
        mField.setEnabled(false);
        new ViewModelProvider(requireParentFragment()).get(ExpenseSelection.State.class).observable()
            .observe(getViewLifecycleOwner(), this::onSelected);
        ExpenseRepository.getInstance().getTags().observe(getViewLifecycleOwner(), tags -> {
            mTags = tags;
            showTags();
        });
        mBinding.buttons.cancel.setOnClickListener(v -> dismiss());
        mBinding.buttons.save.setOnClickListener(v -> save());
        if (savedInstanceState == null) rememberContent();
        showTags();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mRows.clear();
        mCounts = null;
        mBinding = null;
    }

    /** Usually once. But the expenses can be deleted meanwhile, or gone after a restart. */
    private void onSelected(Set<UUID> expenses) {
        if (expenses.isEmpty()) {
            dismiss();
            return;
        }
        mExpenses = expenses;
        mBinding.hint.setText(getResources().getQuantityString(
            R.plurals.set_labels_hint, expenses.size(), expenses.size()));
        ExpenseRepository.getInstance().countTagsAmong(expenses, counts -> {
            if (mBinding == null || !expenses.equals(mExpenses)) return;
            mCounts = counts;
            mField.setEnabled(true);
            mergeTyped();
            showTags();
        });
    }

    // Choosing

    private void onTyped() {
        UUID scrollTo = mergeTyped();
        showTags();
        View row = scrollTo == null ? null : rowOf(TagInput.existing(scrollTo));
        // Once the text has left the field, and the list has its place.
        if (row != null) row.post(() -> row.requestRectangleOnScreen(
            new Rect(0, 0, row.getWidth(), row.getHeight())));
    }

    @Nullable
    private View rowOf(TagInput tag) {
        ItemTagChoiceBinding row = mRows.get(tag);
        return row == null ? null : row.getRoot();
    }

    /**
     * A tag that was typed, and that some of the expenses have, is one of the list.
     *
     * @return the last such tag, or null
     */
    @Nullable
    private UUID mergeTyped() {
        if (mCounts == null) return null;
        UUID last = null;
        List<TagInput> others = new ArrayList<>();
        for (TagInput input : mTyped.inputs()) {
            Tag tag = input.id != null || input.newName == null ? null : mTags.named(input.newName);
            UUID id = tag == null ? input.id : tag.id;
            if (id == null || !mCounts.containsKey(id)) {
                others.add(input);
                continue;
            }
            last = id;
            mRemoved.remove(id);
            if (!haveAll(id)) mAdded.add(id);
        }
        if (last != null) mTyped.set(others);
        return last;
    }

    private int count(UUID tag) {
        Integer count = mCounts == null ? null : mCounts.get(tag);
        return count == null ? 0 : count;
    }

    private boolean haveAll(UUID tag) {
        return count(tag) >= mExpenses.size();
    }

    private void onTap(TagInput tag) {
        if (!isListed(tag)) {
            mTyped.remove(tag);
            mField.show(mTyped); // offers it again
        } else if (mAdded.remove(tag.id)) {
            mRemoved.add(tag.id);
        } else if (!mRemoved.remove(tag.id)) {
            (haveAll(tag.id) ? mRemoved : mAdded).add(tag.id);
        }
        showTags();
    }

    // The list

    private void showTags() {
        if (mBinding == null) return;
        Map<TagInput, String> tags = new LinkedHashMap<>();
        if (mCounts != null) {
            for (EditedTags.Named tag : mTyped.named(mTags)) tags.put(tag.input, tag.name);
            for (Tag tag : mTags.among(mCounts.keySet())) tags.put(TagInput.existing(tag.id), tag.name);
        }
        if (!new ArrayList<>(tags.keySet()).equals(new ArrayList<>(mRows.keySet()))) {
            Map<TagInput, ItemTagChoiceBinding> before = new HashMap<>(mRows);
            mRows.clear();
            mBinding.tags.removeAllViews();
            for (TagInput tag : tags.keySet()) {
                ItemTagChoiceBinding row = before.get(tag);
                if (row == null) row = addRow(tag);
                mRows.put(tag, row);
                mBinding.tags.addView(row.getRoot());
            }
        }
        List<UUID> onAll = new ArrayList<>(mAdded);
        for (Map.Entry<TagInput, String> tag : tags.entrySet()) {
            show(mRows.get(tag.getKey()), tag.getKey(), tag.getValue());
            UUID id = tag.getKey().id;
            if (id != null && haveAll(id) && !mRemoved.contains(id)) onAll.add(id);
        }
        mField.setKnown(onAll);
        mBinding.none.setText(getResources().getQuantityString(
            R.plurals.tags_none_has_any, mExpenses.size()));
        mBinding.none.setVisibility(
            mCounts != null && tags.isEmpty() ? View.VISIBLE : View.GONE);
        mBinding.buttons.save.setEnabled(mCounts != null
            && (!mAdded.isEmpty() || !mRemoved.isEmpty() || !mTyped.isEmpty()));
    }

    private ItemTagChoiceBinding addRow(TagInput tag) {
        ItemTagChoiceBinding row =
            ItemTagChoiceBinding.inflate(getLayoutInflater(), mBinding.tags, false);
        row.getRoot().setOnClickListener(v -> onTap(tag));
        ViewCompat.setAccessibilityDelegate(row.getRoot(), new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(
                @NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(CheckBox.class.getName());
                info.setCheckable(true);
                info.setChecked(row.box.isChecked());
                info.addAction(new AccessibilityActionCompat(
                    AccessibilityNodeInfo.ACTION_CLICK, null));
            }
        });
        return row;
    }

    private void show(ItemTagChoiceBinding row, TagInput tag, String name) {
        int all = mExpenses.size();
        boolean isNew = !isListed(tag);
        int have = isNew ? 0 : count(tag.id);
        boolean added = !isNew && mAdded.contains(tag.id);
        boolean removed = !isNew && mRemoved.contains(tag.id);
        String detail = isNew ? plural(R.plurals.tags_new_for_all, all)
            : added ? getString(R.string.tags_will_be_added, all - have)
            : removed ? getString(R.string.tags_will_be_removed, have)
            : have >= all ? plural(R.plurals.tags_all_have_it, all)
            : getString(R.string.tags_some_have_it, have, all);
        row.name.setText(name);
        row.detail.setText(detail);
        row.detail.setTextColor(MaterialColors.getColor(row.detail, isNew || added || removed
            ? com.google.android.material.R.attr.colorOnSurface
            : com.google.android.material.R.attr.colorOnSurfaceVariant));
        boolean some = !isNew && !added && !removed && have < all;
        row.box.setCheckedState(some ? MaterialCheckBox.STATE_INDETERMINATE
            : removed ? MaterialCheckBox.STATE_UNCHECKED : MaterialCheckBox.STATE_CHECKED);
        row.getRoot().setContentDescription(name + getString(R.string.list_separator) + detail);
        ViewCompat.setStateDescription(
            row.getRoot(), some ? getString(R.string.tags_partially_checked) : null);
    }

    /** Whether any of the expenses has it. */
    private boolean isListed(TagInput tag) {
        return tag.id != null && mCounts != null && mCounts.containsKey(tag.id);
    }

    private String plural(int plural, int count) {
        return getResources().getQuantityString(plural, count, count);
    }

    // Saving

    private void save() {
        if (!mField.finish()) return;
        mBinding.buttons.save.setEnabled(false); // double tap
        List<TagInput> added = new ArrayList<>(TagInput.existing(mAdded));
        added.addAll(mTyped.inputs());
        Bundle result = new Bundle();
        result.putStringArrayList(ADDED, TagInput.toStrings(added));
        result.putStringArrayList(REMOVED, TagInput.toStrings(TagInput.existing(mRemoved)));
        getParentFragmentManager().setFragmentResult(String.valueOf(getTag()), result);
        dismiss();
    }
}
