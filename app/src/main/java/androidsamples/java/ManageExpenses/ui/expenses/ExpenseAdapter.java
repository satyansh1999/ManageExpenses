package androidsamples.java.ManageExpenses.ui.expenses;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.lifecycle.LifecycleOwner;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.ItemExpenseBinding;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.logic.text.NoteExcerpt;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.common.RowListAdapter;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.motion.Motion;

/** A list of expenses with their categories and types. {@link ExpenseSelection} lets rows be selected. */
public class ExpenseAdapter extends RowListAdapter<ExpenseItem, ExpenseAdapter.Holder> {
    /** Makes a row change in place instead of fading out and in. */
    private static final Object IN_PLACE = new Object();

    /** What a row says below its title. */
    public enum Lines {
        /** Date, category and type in one line. Where the month is known, only the day. */
        SHORT,
        /** The group with the date, then category and type. */
        WITH_GROUP,
        /** The date with its year, then category and type. For lists that do not say the time. */
        WITH_FULL_DATE
    }

    private final Consumer<ExpenseItem> mOnOpen;
    private final Lines mLines;
    @Nullable private ExpenseSelection mSelection;
    @Nullable private Consumer<UUID> mOnDelete;
    private Runnable mOnList = () -> {};
    @Nullable private UUID mThisExpense;
    private String mSearchedText = "";
    private Tags mTags = Tags.NONE;

    /**
     * @param showsGroup whether the rows say which group the expense is in; without it, date,
     *     category and type share a line
     * @param onOpen receives the expense of the row that was tapped
     */
    public ExpenseAdapter(boolean showsGroup, @NonNull Consumer<ExpenseItem> onOpen) {
        mLines = showsGroup ? Lines.WITH_GROUP : Lines.SHORT;
        mOnOpen = onOpen;
        // Keeps the scroll position after a rotation: the list arrives after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    void setSelection(@NonNull ExpenseSelection selection) {
        mSelection = selection;
    }

    /**
     * Lets a single expense be deleted without selecting it, but not while others are selected:
     * with the Delete key and by an action for screen readers. {@link RowSwipe} adds the finger.
     */
    void setOnDelete(@NonNull Consumer<UUID> onDelete) {
        mOnDelete = onDelete;
    }

    /** Whether that is possible now. */
    boolean canDelete() {
        return mOnDelete != null && !isSelecting();
    }

    private boolean isSelecting() {
        return mSelection != null && mSelection.isActive();
    }

    /** @param onList is called each time that the list has changed */
    void setOnList(@NonNull Runnable onList) {
        mOnList = onList;
    }

    /** The row of this expense says "This expense". Call before the first {@code submitList}. */
    public void setThisExpense(@NonNull UUID expenseId) {
        mThisExpense = expenseId;
    }

    void onSelectionChanged() {
        notifyItemRangeChanged(0, getItemCount(), IN_PLACE);
    }

    /** Shows the tags of the expenses, also after one gets another name. */
    public void observeTags(@NonNull LifecycleOwner view) {
        ExpenseRepository.getInstance().getTags().observe(view, tags -> {
            if (tags.equals(mTags)) return;
            mTags = tags;
            notifyItemRangeChanged(0, getItemCount(), IN_PLACE);
        });
    }

    /**
     * Rows that match it only in their note show that part of the note, and rows that match it only in
     * a tag show that tag first.
     */
    public void setSearchedText(@NonNull String text) {
        if (text.equals(mSearchedText)) return;
        mSearchedText = text;
        notifyItemRangeChanged(0, getItemCount(), IN_PLACE);
    }

    @NonNull
    @Override
    protected UUID idOf(@NonNull ExpenseItem row) {
        return row.expense.id;
    }

    @Override
    protected void onCurrentListChanged(@NonNull List<ExpenseItem> previous,
                                        @NonNull List<ExpenseItem> current) {
        if (mSelection != null) mSelection.onListChanged(current);
        mOnList.run();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemExpenseBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ExpenseItem item = getItem(position);
        ItemExpenseBinding row = holder.binding;
        Context context = row.getRoot().getContext();
        showContent(row, item, mLines, mSearchedText, mTags);
        if (item.expense.id.equals(mThisExpense)) markAsThisExpense(row, item);

        boolean selecting = isSelecting();
        if (selecting || !item.expense.id.equals(holder.expenseId)) holder.stopLight();
        holder.expenseId = item.expense.id;
        boolean selected = selecting && mSelection.isSelected(item.expense.id);
        row.icon.setRowSelected(selected);
        MaterialCardView card = row.getRoot();
        card.setCheckable(true); // else setChecked does nothing
        card.setChecked(selected);
        card.setCheckable(selecting); // else TalkBack says "not checked" for every row
        card.setOnClickListener(v -> {
            if (isSelecting()) mSelection.toggle(item.expense.id);
            else mOnOpen.accept(item);
        });
        letDelete(holder);
        if (mSelection == null) return;
        card.setOnLongClickListener(v -> {
            mSelection.toggle(item.expense.id);
            return true;
        });
        ViewCompat.replaceAccessibilityAction(card, AccessibilityActionCompat.ACTION_LONG_CLICK,
            context.getString(R.string.select_expense), null);
    }

    /** Whatever a swipe does must also be possible without one. */
    private void letDelete(Holder holder) {
        boolean can = canDelete();
        if (can == (holder.deleteAction != 0)) return;
        View card = holder.itemView;
        if (!can) {
            card.setOnKeyListener(null);
            ViewCompat.removeAccessibilityAction(card, holder.deleteAction);
            holder.deleteAction = 0;
            return;
        }
        card.setOnKeyListener((v, key, event) -> {
            if (key != KeyEvent.KEYCODE_FORWARD_DEL && key != KeyEvent.KEYCODE_DEL) return false;
            // Not again while the key stays down: another row has the focus by then.
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                delete(holder);
            }
            return true;
        });
        holder.deleteAction = ViewCompat.addAccessibilityAction(
            card, card.getContext().getString(R.string.delete), (v, arguments) -> delete(holder));
    }

    private boolean delete(Holder holder) {
        if (!canDelete() || holder.getBindingAdapterPosition() == RecyclerView.NO_POSITION) {
            return false;
        }
        mOnDelete.accept(holder.expenseId);
        return true;
    }

    @Override
    public void onViewRecycled(@NonNull Holder holder) {
        holder.stopLight();
    }

    /**
     * Fills a row, except for what the card around it does.
     *
     * @param searchedText as in {@link #setSearchedText}
     * @param tags all of the app
     */
    public static void showContent(@NonNull ItemExpenseBinding row, @NonNull ExpenseItem item,
                                   @NonNull Lines lines, @NonNull String searchedText,
                                   @NonNull Tags tags) {
        Context context = row.getRoot().getContext();
        row.title.setText(titleOf(context, item.expense.title));
        row.recurringIcon.setVisibility(item.isRecurring ? View.VISIBLE : View.GONE);
        row.splitIcon.setVisibility(item.isSplit ? View.VISIBLE : View.GONE);
        row.amount.setText(describeAmount(context, item.expense));
        showDateAndLabels(row, item, lines);
        List<String> names = tags.names(item.tagIds());
        row.tagsLine.setVisibility(names.isEmpty() ? View.GONE : View.VISIBLE);
        if (!names.isEmpty()) {
            row.tags.show(names, TagLine.reason(item.expense, searchedText));
        }
        showNoteAndPhotos(row, item, searchedText);
    }

    /** As it was entered. For a foreign currency, what it is worth in that of the app comes below. */
    private static CharSequence describeAmount(Context context, Expense expense) {
        String amount = Ui.formatAmount(context, expense.amountMinor, expense.currency);
        if (expense.currency.equals(AppCurrency.get(context))) return amount;
        SpannableStringBuilder text = new SpannableStringBuilder(amount).append('\n');
        int start = text.length();
        text.append(Ui.formatAmount(context, expense.mainMinor));
        text.setSpan(new RelativeSizeSpan(0.8f), start, text.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)),
            start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    private static void showDateAndLabels(ItemExpenseBinding row, ExpenseItem item, Lines lines) {
        Context context = row.getRoot().getContext();
        showCategoryIcon(row, item);
        LocalDateTime date = item.expense.date;
        String full = Ui.formatDate(context, date);
        boolean inItsMonth = YearMonth.from(date).equals(Months.recognise(item.groupName));
        SpannableStringBuilder labels = describeLabels(context, item);
        String spokenLabels = speakLabels(context, item);
        if (lines != Lines.SHORT) {
            if (lines == Lines.WITH_GROUP) {
                // Short enough for one line, and without saying the month twice: "Dec 2025 · 9 Tue".
                row.date.setText(context.getString(R.string.group_and_date, item.groupName,
                    inItsMonth ? Ui.formatDay(date) : Ui.formatShortDate(context, date)));
                row.date.setContentDescription(item.groupName + ", " + full);
            } else {
                row.date.setText(full);
            }
            row.labels.setText(labels);
            row.labels.setContentDescription(spokenLabels);
            row.labels.setVisibility(labels.length() == 0 ? View.GONE : View.VISIBLE);
            return;
        }
        // All on one line: "14 Sat · Food · ● Need". No-break spaces keep the date together.
        String day = inItsMonth ? Ui.formatDay(date) : Ui.formatDayAndMonth(context, date);
        SpannableStringBuilder line = new SpannableStringBuilder(day.replace(' ', '\u00A0'));
        if (labels.length() > 0) line.append(" · ").append(labels);
        row.date.setText(line);
        row.date.setContentDescription(spokenLabels.isEmpty() ? full
            : full + context.getString(R.string.list_separator) + spokenLabels);
        row.labels.setVisibility(View.GONE);
    }

    private static void showCategoryIcon(ItemExpenseBinding row, ExpenseItem item) {
        if (item.categoryName == null) {
            row.icon.showNotSet();
        } else {
            row.icon.show(CategoryLook.Icon.of(item.categoryIcon),
                CategoryLook.Colour.of(item.categoryColour));
        }
    }

    /** For example "Food · ● Need"; empty if neither is set. */
    private static SpannableStringBuilder describeLabels(Context context, ExpenseItem item) {
        SpannableStringBuilder text = new SpannableStringBuilder();
        if (item.categoryName != null) text.append(item.categoryName);
        if (item.typeName != null) {
            if (text.length() > 0) text.append(" · ");
            // A dot in the colour of the type. No-break spaces keep it with the name.
            text.append("●", new ForegroundColorSpan(
                    CategoryLook.Colour.of(item.typeColour).in(context)),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE).append('\u00A0').append(item.typeName);
        }
        return text;
    }

    /** The same without the dot. */
    private static String speakLabels(Context context, ExpenseItem item) {
        if (item.categoryName == null) return item.typeName == null ? "" : item.typeName;
        return item.typeName == null ? item.categoryName
            : item.categoryName + context.getString(R.string.list_separator) + item.typeName;
    }

    private static void showNoteAndPhotos(ItemExpenseBinding row, ExpenseItem item,
                                          String searchedText) {
        Resources resources = row.getRoot().getResources();
        int photos = item.photoCount;
        row.noteOrPhotos.setVisibility(item.hasNoteOrPhotos() ? View.VISIBLE : View.GONE);
        if (item.hasNoteOrPhotos()) {
            row.noteOrPhotos.setImageResource(
                photos > 0 ? R.drawable.ic_attachment : R.drawable.ic_note);
            row.noteOrPhotos.setContentDescription(photos == 0
                ? resources.getString(R.string.has_note)
                : resources.getQuantityString(item.expense.hasNote()
                    ? R.plurals.has_note_and_photos : R.plurals.has_photos, photos, photos));
        }

        NoteExcerpt found = NoteExcerpt.of(item.expense, searchedText);
        row.foundInNote.setVisibility(found == null ? View.GONE : View.VISIBLE);
        if (found == null) return;
        String text = resources.getString(R.string.found_in_note, found.text);
        int start = text.indexOf(found.text) + found.start; // the label may be longer elsewhere
        SpannableString marked = new SpannableString(text);
        marked.setSpan(new StyleSpan(Typeface.BOLD), start, start + found.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        marked.setSpan(new ForegroundColorSpan(MaterialColors.getColor(
                row.foundInNote, com.google.android.material.R.attr.colorOnSurface)),
            start, start + found.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        row.foundInNote.setText(marked);
    }

    /** In a line of its own above the category and type. */
    private static void markAsThisExpense(ItemExpenseBinding row, ExpenseItem item) {
        Context context = row.getRoot().getContext();
        String mark = context.getString(R.string.part_this_expense);
        SpannableStringBuilder text = new SpannableStringBuilder(mark);
        text.setSpan(new StyleSpan(Typeface.BOLD), 0, mark.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(MaterialColors.getColor(
                row.labels, com.google.android.material.R.attr.colorOnSurface)),
            0, mark.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        SpannableStringBuilder labels = describeLabels(context, item);
        if (labels.length() > 0) text.append('\n').append(labels);
        row.labels.setText(text);
        String spokenLabels = speakLabels(context, item);
        row.labels.setContentDescription(spokenLabels.isEmpty() ? mark
            : mark + context.getString(R.string.list_separator) + spokenLabels);
        row.labels.setVisibility(View.VISIBLE);
    }

    /** The title to show for an expense; old versions of the app allowed it to be empty. */
    @NonNull
    public static String titleOf(@NonNull Context context, @NonNull String title) {
        return title.trim().isEmpty() ? context.getString(R.string.no_title) : title;
    }

    static class Holder extends RecyclerView.ViewHolder {
        /** How long a new expense stands out. */
        private static final int LIGHT = 1_100;
        /** How much of the main colour the row has at first. The text on it stays easy to read. */
        private static final float STRENGTH = 0.15f;

        final ItemExpenseBinding binding;
        /** Whose row it is at the moment. */
        @Nullable UUID expenseId;
        /** The id of the action that deletes, for screen readers; 0 if there is none. */
        int deleteAction;
        @Nullable private ValueAnimator mLight;

        Holder(@NonNull ItemExpenseBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        /** Makes the row stand out for a moment, because its expense is new. */
        void light() {
            stopLight();
            if (!Motion.canBeSeen(itemView)) return;
            int calm = MaterialColors.getColor(
                itemView, com.google.android.material.R.attr.colorSurfaceContainer);
            int lit = MaterialColors.layer(calm, MaterialColors.getColor(
                itemView, androidx.appcompat.R.attr.colorPrimary), STRENGTH);
            ValueAnimator light = ValueAnimator.ofArgb(lit, calm).setDuration(LIGHT);
            light.setInterpolator(null); // evenly
            light.addUpdateListener(a ->
                binding.getRoot().setCardBackgroundColor((int) a.getAnimatedValue()));
            light.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(@NonNull Animator animation) {
                    if (mLight == animation) mLight = null;
                    // Which also knows how a selected row looks.
                    binding.getRoot().setCardBackgroundColor(AppCompatResources.getColorStateList(
                        itemView.getContext(), R.color.row_background));
                }
            });
            mLight = light;
            light.start();
        }

        boolean isLit() {
            return mLight != null;
        }

        void stopLight() {
            if (mLight != null) mLight.cancel();
        }
    }
}
