package androidsamples.java.ManageExpenses.ui.expenses;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.databinding.ViewSharesBinding;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.insights.GroupShares;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.compare.CompareAdapter;

/**
 * Where the money of the expenses in a list went: a bar with the largest categories in words. It
 * opens a {@link SharesSheet}, and what is chosen there becomes the filter of the list.
 */
public final class SharesBar {
    /** How many categories the line below the bar names. */
    private static final int NAMED = 3;

    private final ViewSharesBinding mBinding;

    /**
     * Create it in {@code onViewCreated}, so that an open sheet finds it again after a rotation.
     *
     * @param onFilter receives the filter with the chosen category or type
     */
    public <F extends Fragment & SharesSheet.Source> SharesBar(
            @NonNull F screen, @NonNull ViewSharesBinding binding,
            @NonNull Supplier<SearchFilter> filter, @NonNull Consumer<SearchFilter> onFilter) {
        mBinding = binding;
        View button = binding.getRoot();
        button.setOnClickListener(v -> SharesSheet.show(screen));
        ViewCompat.setAccessibilityDelegate(button, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host,
                                                          @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        ViewCompat.replaceAccessibilityAction(button, AccessibilityActionCompat.ACTION_CLICK,
            screen.getString(R.string.shares_open), null);
        SharesSheet.onChosen(screen,
            id -> onFilter.accept(filter.get().withCategories(Collections.singleton(id))),
            id -> onFilter.accept(filter.get().withTypes(Collections.singleton(id))));
    }

    public void hide() {
        mBinding.getRoot().setVisibility(View.GONE);
    }

    /** Hides the bar if it would say nothing, such as with a single category. */
    public void show(@NonNull List<ExpenseItem> items) {
        GroupShares shares = GroupShares.of(items);
        if (!shares.hasSeveralCategories()) {
            hide();
            return;
        }
        View root = mBinding.getRoot();
        Context context = root.getContext();
        root.setVisibility(View.VISIBLE);
        long[] amounts = new long[shares.categories.size()];
        int[] colours = new int[amounts.length];
        List<UUID> keys = new ArrayList<>();
        for (int i = 0; i < amounts.length; i++) {
            Comparison.Part category = shares.categories.get(i);
            keys.add(category.filterId());
            amounts[i] = category.total;
            colours[i] = CompareAdapter.colourOf(root, category);
        }
        mBinding.sharesBar.showPieces(amounts, colours, keys);
        List<String> largest = new ArrayList<>();
        for (Comparison.Part category : shares.largest(NAMED)) {
            largest.add(context.getString(R.string.share_short,
                CompareAdapter.nameOf(context, category), category.percents[0]));
        }
        mBinding.sharesText.setText(TextUtils.join(" · ", largest));
        root.setContentDescription(context.getString(R.string.shares_spoken,
            TextUtils.join(context.getString(R.string.list_separator), largest)));
    }
}
