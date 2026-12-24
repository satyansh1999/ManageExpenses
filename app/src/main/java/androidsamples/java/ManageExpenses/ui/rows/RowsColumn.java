package androidsamples.java.ManageExpenses.ui.rows;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;

import com.google.android.material.color.MaterialColors;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.databinding.ItemClosedRowBinding;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.money.ExpenseCheck;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.EditedTags;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseAdapter;

/**
 * The rows of a {@link RowsDraft} below each other. The view of the open one never leaves the column:
 * the closed ones are put before and after it. So the cursor stays in it, and the keyboard open, when
 * the next row takes the place of the last.
 */
final class RowsColumn {
    interface Listener {
        void onOpen(@NonNull RowsDraft.Row row);

        void onRemove(@NonNull RowsDraft.Row row);

        /** Only for a part of a bill that has something left. */
        void onTakeRest(@NonNull RowsDraft.Row row);
    }

    private final ViewGroup mColumn;
    private final View mOpenRow;
    private final Listener mListener;
    private final Map<UUID, ItemClosedRowBinding> mClosed = new HashMap<>();
    private List<Category> mCategories = new ArrayList<>();
    private List<SpendType> mTypes = new ArrayList<>();
    private Tags mTags = Tags.NONE;
    private boolean mEnabled = true;

    /** @param openRow a child of the column, for the row that is open */
    RowsColumn(@NonNull ViewGroup column, @NonNull View openRow, @NonNull Listener listener) {
        mColumn = column;
        mOpenRow = openRow;
        mListener = listener;
    }

    void setCategories(@NonNull List<Category> categories) {
        mCategories = categories;
    }

    void setTypes(@NonNull List<SpendType> types) {
        mTypes = types;
    }

    void setTags(@NonNull Tags tags) {
        mTags = tags;
    }

    /** Whether rows can be opened and removed, from the next {@link #show} on. */
    void setEnabled(boolean enabled) {
        mEnabled = enabled;
    }

    /** All that are there now, the open one included. */
    @NonNull
    Collection<View> views() {
        List<View> views = new ArrayList<>();
        for (int i = 0; i < mColumn.getChildCount(); i++) views.add(mColumn.getChildAt(i));
        return views;
    }

    /** The view of a closed row; null if there is none. */
    @Nullable
    View closedView(@NonNull RowsDraft.Row row) {
        ItemClosedRowBinding closed = mClosed.get(row.id);
        return closed == null ? null : closed.getRoot();
    }

    /** @param group where the rows go; null while that is not known */
    void show(@NonNull RowsDraft draft, @Nullable ExpenseGroup group) {
        List<RowsDraft.Row> rows = draft.rows();
        RowsDraft.Row open = draft.open();
        int openPlace = open == null ? rows.size() : rows.indexOf(open);
        mOpenRow.setVisibility(open == null ? View.GONE : View.VISIBLE);
        takeAwayMisplaced(rows, openPlace);
        for (int i = 0; i < rows.size(); i++) {
            if (i == openPlace) continue;
            RowsDraft.Row row = rows.get(i);
            ItemClosedRowBinding view = mClosed.get(row.id);
            if (view == null) {
                view = ItemClosedRowBinding.inflate(
                    LayoutInflater.from(mColumn.getContext()), mColumn, false);
                mClosed.put(row.id, view);
                mColumn.addView(view.getRoot(), i);
            }
            bind(view, draft, row, group);
        }
    }

    /** Of a split: which closed parts can take what is left, which changes with every key. */
    void offerRest(@NonNull RowsDraft draft) {
        for (RowsDraft.Row row : draft.rows()) {
            View card = closedView(row);
            if (card != null) offerRest(card, row, draft.canTakeRest(row));
        }
    }

    /** The rows that are gone or open by now, or on the other side of the open one. */
    private void takeAwayMisplaced(List<RowsDraft.Row> rows, int openPlace) {
        Map<UUID, Integer> places = new HashMap<>();
        for (int i = 0; i < rows.size(); i++) places.put(rows.get(i).id, i);
        int openChild = mColumn.indexOfChild(mOpenRow);
        List<View> misplaced = new ArrayList<>();
        Iterator<Map.Entry<UUID, ItemClosedRowBinding>> all = mClosed.entrySet().iterator();
        while (all.hasNext()) {
            Map.Entry<UUID, ItemClosedRowBinding> closed = all.next();
            Integer place = places.get(closed.getKey());
            View view = closed.getValue().getRoot();
            boolean isBefore = mColumn.indexOfChild(view) < openChild;
            if (place != null && place != openPlace && isBefore == place < openPlace) continue;
            misplaced.add(view);
            all.remove();
        }
        for (View view : misplaced) mColumn.removeView(view);
    }

    // One closed row

    private void bind(ItemClosedRowBinding view, RowsDraft draft, RowsDraft.Row row,
                      @Nullable ExpenseGroup group) {
        Context context = mColumn.getContext();
        boolean empty = row.isEmpty();
        List<String> spoken = new ArrayList<>();
        spoken.add(context.getString(
            draft.isSplit ? R.string.split_number_of : R.string.rows_number_of,
            draft.numberOf(row), draft.rows().size()));

        String title = empty ? context.getString(R.string.rows_empty)
            : ExpenseAdapter.titleOf(context, row.title.trim());
        view.closedTitle.setText(title);
        view.closedTitle.setTextColor(MaterialColors.getColor(view.closedTitle, empty
            ? com.google.android.material.R.attr.colorOnSurfaceVariant
            : com.google.android.material.R.attr.colorOnSurface));
        spoken.add(title);

        ExpenseCheck check = draft.check(row);
        Rates rates = draft.rates();
        String amount = empty || check.result.status != Calculator.Status.OK ? ""
            : Ui.formatAmount(context, check.result.amountMinor,
                rates == null ? AppCurrency.get(context) : draft.currencyOf(row).currency(rates));
        show(view.closedAmount, amount);
        if (!amount.isEmpty()) spoken.add(amount);

        view.closedIcon.setVisibility(empty ? View.INVISIBLE : View.VISIBLE);
        if (empty) {
            view.closedDetail.setText(R.string.rows_not_saved);
            spoken.add(context.getString(R.string.rows_not_saved));
        } else {
            showDateAndLabels(view, row, spoken);
        }
        boolean outside = !empty && group != null && RowsDraft.isOutside(row, group);
        show(view.closedOutside, outside ? describeOutside(context, group) : "");
        if (outside) spoken.add(describeOutside(context, group));

        boolean hasNote = !row.note.trim().isEmpty();
        int photos = empty ? 0 : draft.countPhotos(row);
        view.closedNote.setVisibility(hasNote ? View.VISIBLE : View.GONE);
        view.closedPhotos.setVisibility(photos > 0 ? View.VISIBLE : View.GONE);
        if (photos > 0) {
            spoken.add(context.getResources().getQuantityString(
                hasNote ? R.plurals.has_note_and_photos : R.plurals.has_photos, photos, photos));
        } else if (hasNote) {
            spoken.add(context.getString(R.string.has_note));
        }

        List<String> tags = new ArrayList<>();
        if (!empty) for (EditedTags.Named tag : row.tags.named(mTags)) tags.add(tag.name);
        view.closedTags.setVisibility(tags.isEmpty() ? View.GONE : View.VISIBLE);
        if (!tags.isEmpty()) {
            spoken.add(context.getString(R.string.tags_names,
                TextUtils.join(context.getString(R.string.list_separator), tags)));
        }

        List<String> missing = empty ? new ArrayList<>()
            : describeMissing(context, check, draft.tagProblem(row));
        view.missingLine.setVisibility(missing.isEmpty() ? View.GONE : View.VISIBLE);
        view.missing.setText(TextUtils.join(" · ", missing));
        int colour = MaterialColors.getColor(view.missing, row.isMarked()
            ? androidx.appcompat.R.attr.colorError
            : com.google.android.material.R.attr.colorOnSurfaceVariant);
        view.missing.setTextColor(colour);
        view.missingIcon.setImageTintList(ColorStateList.valueOf(colour));
        spoken.addAll(missing);

        View card = view.getRoot();
        card.setContentDescription(
            TextUtils.join(context.getString(R.string.list_separator), spoken));
        card.setEnabled(mEnabled);
        if (card.hasOnClickListeners()) return; // the row of a view never changes
        card.setOnClickListener(v -> mListener.onOpen(row));
        ViewCompat.replaceAccessibilityAction(card, AccessibilityActionCompat.ACTION_CLICK,
            context.getString(R.string.rows_open_row), null);
        if (row.isOriginal()) return;
        ViewCompat.addAccessibilityAction(card, context.getString(R.string.rows_remove),
            (v, arguments) -> {
                if (!mEnabled) return false;
                mListener.onRemove(row);
                return true;
            });
    }

    /** An action for the screen reader, which would else have to open the row for it. */
    private void offerRest(View card, RowsDraft.Row row, boolean possible) {
        Integer offered = (Integer) card.getTag();
        if (possible == (offered != null)) return;
        if (!possible) {
            ViewCompat.removeAccessibilityAction(card, offered);
            card.setTag(null);
            return;
        }
        card.setTag(ViewCompat.addAccessibilityAction(card,
            mColumn.getContext().getString(R.string.split_take_rest), (v, arguments) -> {
                if (!mEnabled) return false;
                mListener.onTakeRest(row);
                return true;
            }));
    }

    private static void show(TextView view, String text) {
        view.setText(text);
        view.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** "14 May · Food · ● Need", with spaces that keep the date and the type together. */
    private void showDateAndLabels(ItemClosedRowBinding view, RowsDraft.Row row,
                                   List<String> spoken) {
        Context context = mColumn.getContext();
        SpannableStringBuilder line = new SpannableStringBuilder();
        LocalDateTime date = row.date();
        if (date != null) {
            String day = Ui.formatDayAndMonth(context, date);
            line.append(day.replace(' ', '\u00A0'));
            spoken.add(day);
        }
        Category category = category(row.labels.category());
        if (category == null) {
            view.closedIcon.showNotSet();
        } else {
            view.closedIcon.show(CategoryLook.Icon.of(category.icon),
                CategoryLook.Colour.of(category.colour));
            if (line.length() > 0) line.append(" · ");
            line.append(category.name);
            spoken.add(category.name);
        }
        SpendType type = type(row.labels.type());
        if (type != null) {
            if (line.length() > 0) line.append(" · ");
            line.append("●", new ForegroundColorSpan(
                    CategoryLook.Colour.of(type.colour).in(context)),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE).append('\u00A0').append(type.name);
            spoken.add(type.name);
        }
        view.closedDetail.setText(line);
    }

    /** That the date is not one that the group is for. */
    @NonNull
    static String describeOutside(@NonNull Context context, @NonNull ExpenseGroup group) {
        return context.getString(group.isMonth()
            ? R.string.rows_outside_month : R.string.rows_outside_dates, group.name);
    }

    private static List<String> describeMissing(Context context, ExpenseCheck check,
                                                @Nullable EditedTags.Problem tags) {
        List<String> missing = new ArrayList<>();
        if (check.title == ExpenseCheck.Title.MISSING) {
            missing.add(context.getString(R.string.rows_title_missing));
        } else if (check.title == ExpenseCheck.Title.TOO_LONG) {
            missing.add(context.getString(R.string.rows_title_too_long));
        }
        if (check.amount == ExpenseCheck.Amount.MISSING) {
            missing.add(context.getString(R.string.rows_amount_missing));
        } else if (check.amount == ExpenseCheck.Amount.ZERO) {
            missing.add(context.getString(R.string.rows_amount_zero));
        }
        switch (check.rate) {
            case MISSING:
                missing.add(context.getString(R.string.rows_rate_missing));
                break;
            case INVALID:
                missing.add(context.getString(R.string.rate_invalid));
                break;
            case WORTH_TOO_LARGE:
                missing.add(context.getString(R.string.amount_too_large,
                    Ui.formatAmount(context, Money.MAX_MINOR)));
                break;
            default:
        }
        if (tags != null) {
            missing.add(context.getString(tags == EditedTags.Problem.TOO_LONG
                ? R.string.rows_tag_too_long : R.string.rows_too_many_tags));
        }
        return missing;
    }

    /** Null also if it has been deleted meanwhile, or is not loaded yet. */
    @Nullable
    private Category category(@Nullable UUID id) {
        for (Category category : mCategories) if (category.id.equals(id)) return category;
        return null;
    }

    @Nullable
    private SpendType type(@Nullable UUID id) {
        for (SpendType type : mTypes) if (type.id.equals(id)) return type;
        return null;
    }
}
