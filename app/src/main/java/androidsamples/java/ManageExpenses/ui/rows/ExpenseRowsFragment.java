package androidsamples.java.ManageExpenses.ui.rows;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.core.widget.TextViewCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.FragmentExpenseRowsBinding;
import androidsamples.java.ManageExpenses.databinding.ViewOpenRowBinding;
import androidsamples.java.ManageExpenses.logic.money.ExpenseCheck;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.money.SplitBill;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.ConfirmDialog;
import androidsamples.java.ManageExpenses.ui.common.DatePicker;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.PickerSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.common.Undo;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.editor.EditedTags;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseFields;
import androidsamples.java.ManageExpenses.ui.editor.LabelChoice;
import androidsamples.java.ManageExpenses.ui.editor.NotePhotoFields;
import androidsamples.java.ManageExpenses.ui.editor.TagField;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;
import androidsamples.java.ManageExpenses.ui.photos.PhotoChoiceSheet;
import androidsamples.java.ManageExpenses.ui.photos.PhotoSources;
import androidsamples.java.ManageExpenses.ui.photos.PhotoStrip;

/**
 * Adds several expenses to a group at once: rows below each other, of which one is open. What is typed
 * goes to the {@link RowsDraft} with every key; this shows it. {@link RowsColumn} has the closed rows,
 * {@link ReceiptCard} the receipt that they share.
 *
 * <p>There is one set of fields, which changes from row to row. Whatever opens or closes a row must
 * therefore call {@link #showOpenRow}, after it has told the draft.
 *
 * <p>The same screen splits an expense. The rows are its parts then, and {@link SplitBand} above them
 * says what is left of the total.
 */
public class ExpenseRowsFragment extends EditorSheet implements RowsColumn.Listener {
    private static final String DATE_PICKER = "date_picker";
    private static final String GROUP_PICKER = "group_picker";
    private static final String ADD_RECEIPT = "add_receipt";
    private static final String RECEIPT_FROM_PHOTOS = "receipt_from_photos";
    /** In dp. With less, the top bar and the line for the status give way to the rows. */
    private static final int MIN_LIST_HEIGHT = 120;
    /** In dp, of the keys for sums at least: six with their padding. */
    private static final int KEYS_WIDTH = 6 * 48 + 2 * 8;
    /** In dp. More than the bars of the phone, which the first layout may not know yet. */
    private static final int MIN_KEYBOARD_HEIGHT = 100;
    /** In dp. In a large font the band of a split shows only what is left if the rows have less. */
    private static final int MIN_HEIGHT_FOR_WHOLE_BAND = 240;
    /** In dp. */
    private static final int MAX_CONTENT_WIDTH = 640;
    /** In dp at the normal size of text, for Add row, the keys for sums and Save in one line. */
    private static final int MIN_WIDTH_FOR_ONE_LINE = 560;
    private static final int OPEN_MILLIS = 200;
    /** Saving usually takes less, and then nothing should flicker. */
    private static final int SHOW_SAVING_AFTER_MILLIS = 300;

    private ExpenseRowsViewModel mViewModel;
    private RowsDraft mDraft;
    private FragmentExpenseRowsBinding mBinding;
    private ViewOpenRowBinding mRow;
    private PhotoSources mPhotoSources;
    private PhotoSources mReceiptSources;
    private ExpenseFields mFields;
    private NotePhotoFields mNotePhotoFields;
    private TagField mTagField;
    private RowsColumn mColumn;
    private ReceiptCard mReceipt;
    private DatePicker mDatePicker;
    /** The message that is there now, or null. */
    @Nullable private ExpenseRowsViewModel.Message mShownMessage;
    private boolean mSavingTakesLong;
    /** Not the queue of a view: closing the dialog detaches them, and then nothing can be taken back. */
    private final Handler mMainThread = new Handler(Looper.getMainLooper());
    private final Runnable mShowSaving = () -> {
        mSavingTakesLong = true;
        showStatus();
    };
    /** While it is hidden it cannot be measured. */
    private int mTopBarHeight;
    /** Of the screen without the keyboard, as far as is known by now. */
    private int mFullHeight;
    /** Whether there is never room for the text of the button for another row. */
    private boolean mIsAddAlwaysShort;
    private int mAddIconSize;
    private int mAddIconPadding;
    /** Null if this is no split. */
    @Nullable private SplitBand mBand;
    private boolean mIsBandCompact;
    /** As it was last, with the total and without. */
    private int mBandHeight;
    private int mCompactBandHeight;
    /** Whether the expense that is split was not loaded yet when the screen opened. */
    private boolean mWaitsForOriginal;
    /** Whether the total of a new expense has to be asked for as soon as the rates are known. */
    private boolean mAsksForBill;
    /** False only until the screen shows what it starts with. */
    private boolean mHasStarted;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(ExpenseRowsViewModel.class);
        mDraft = mViewModel.draft;
        // The answer of the camera finds its way by the order of these two.
        mPhotoSources = new PhotoSources(this, mViewModel::askedPhotos);
        mReceiptSources = new PhotoSources(this, () -> mDraft.receipt().photos());
    }

    @Override
    public void onResume() {
        super.onResume();
        mPhotoSources.onBackInFront();
        mReceiptSources.onBackInFront();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        // As in ExpenseEditorFragment: not when Android only closes the activity for a while.
        if (isRemoving() || requireActivity().isFinishing()) mViewModel.onClosed();
    }

    @Override
    protected boolean fillsScreen() {
        return true;
    }

    @Override
    protected boolean opensKeyboard() {
        return true;
    }

    // Leaving

    @Override
    protected boolean guardsChanges() {
        return true;
    }

    /** Only whether there is something to lose: this goes into the saved state. */
    @NonNull
    @Override
    protected List<String> content() {
        // What a split brings along from the editor of a new expense is not saved anywhere, and counts.
        return Collections.singletonList(String.valueOf(mHasStarted && mDraft.hasContent()));
    }

    @Override
    protected boolean isSaving() {
        return mViewModel.isSaving();
    }

    @Override
    protected void askToDiscard(@NonNull String key) {
        int count = mDraft.count();
        if (mViewModel.splitsSaved()) {
            ConfirmDialog.askToDiscard(this, key, getString(R.string.split_discard),
                getString(R.string.split_discard_message));
        } else if (count == 0) {
            ConfirmDialog.askToDiscard(this, key, getString(R.string.receipt_discard), null);
        } else {
            ConfirmDialog.askToDiscard(this, key,
                getResources().getQuantityString(R.plurals.rows_discard, count, count),
                getString(R.string.rows_discard_message));
        }
    }

    // The screen

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentExpenseRowsBinding.inflate(inflater, container, false);
        mRow = mBinding.openRow;
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mHasStarted = savedInstanceState != null;
        mFullHeight = 0;
        if (mDraft.isSplit) setUpSplit(savedInstanceState == null);
        setUpSizes();
        mColumn = new RowsColumn(mBinding.rows, mRow.getRoot(), this);
        mReceipt = new ReceiptCard(this, mBinding.receipt, mDraft, this::showReady);
        setUpFields();
        setUpKeyboard();
        setUpPhotos();
        setUpGroup();
        showOpenRow();
        if (savedInstanceState == null) {
            if (mDraft.isSplit) typeAmount();
            else mRow.expense.title.requestFocus();
            rememberContent();
            mHasStarted = true;
        }

        mBinding.close.setOnClickListener(v -> onBack());
        mBinding.bottom.addRow.setOnClickListener(v -> addRow());
        mBinding.bottom.save.setOnClickListener(v -> save());
        mRow.number.setOnClickListener(v -> closeRow());
        ViewCompat.replaceAccessibilityAction(mRow.number, AccessibilityActionCompat.ACTION_CLICK,
            getString(R.string.rows_close_row), null);
        mRow.remove.setOnClickListener(v -> {
            RowsDraft.Row open = mDraft.open();
            if (open != null) onRemove(open);
        });

        mViewModel.rates.observe(getViewLifecycleOwner(), rates -> {
            mViewModel.onRates(rates, Undo.of(this));
            showReady();
            if (!mAsksForBill) return;
            mAsksForBill = false;
            // Once everything else is there.
            if (!mDraft.isBillRight()) mBinding.getRoot().post(this::askForBill);
        });
        mViewModel.categories.observe(getViewLifecycleOwner(), categories -> {
            mColumn.setCategories(categories);
            showReady();
        });
        mViewModel.types.observe(getViewLifecycleOwner(), types -> {
            mColumn.setTypes(types);
            showReady();
        });
        ExpenseRepository.getInstance().getTags().observe(getViewLifecycleOwner(), tags -> {
            mDraft.setTags(tags);
            mColumn.setTags(tags);
            showReady();
        });
        mViewModel.saving.observe(getViewLifecycleOwner(), this::onSaving);
        mViewModel.saved.observe(getViewLifecycleOwner(), saved -> {
            if (saved) dismiss();
        });
        mViewModel.message.observe(getViewLifecycleOwner(), this::showMessage);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mMainThread.removeCallbacks(mShowSaving);
        mShownMessage = null;
        mBinding = null;
        mRow = null;
    }

    /** Shows what can be done by now, and all that depends on more than one row. */
    private void showReady() {
        boolean canType = mViewModel.canType();
        mFields.setEnabled(canType);
        mTagField.setEnabled(canType);
        mNotePhotoFields.show();
        mRow.chips.date.setEnabled(canType && isDateKnown());
        mRow.number.setEnabled(canType);
        mRow.remove.setEnabled(canType);
        mReceipt.show(canType);
        if (mBand != null) mBand.setEnabled(canType);
        SharedReceipt receipt = mDraft.receipt();
        mBinding.addReceipt.setEnabled(canType && !receipt.isAdding());
        mBinding.addReceipt.setContentDescription(getString(
            receipt.isActive() ? R.string.receipt_replace : R.string.receipt_for_all));
        mColumn.setEnabled(canType);
        mColumn.show(mDraft, group());
        showDate();
        showCount();
        showStatus();
        showKeyActions();
    }

    /** What a key can change besides the field itself. */
    private void showCount() {
        int count = mDraft.count();
        TextView save = mBinding.bottom.save;
        save.setText(count == 0 ? getString(R.string.save) : getString(R.string.rows_save, count));
        save.setContentDescription(count == 0 ? null
            : getResources().getQuantityString(
                mDraft.isSplit ? R.plurals.split_save_spoken : R.plurals.rows_save_spoken,
                count, count));
        save.setEnabled(mViewModel.canSave());
        mBinding.bottom.addRow.setEnabled(mViewModel.canType() && mDraft.canAdd());
        if (mDraft.receipt().isActive()) mReceipt.show(mViewModel.canType());
        mViewModel.forgetOldRefusal();
        if (mBand == null) return;
        showBand();
        showKeyActions();
    }

    private void showStatus() {
        boolean saving = mSavingTakesLong && mViewModel.isSaving();
        String text = saving ? getString(R.string.rows_saving)
            : mDraft.isAddingPhotos() ? getString(R.string.rows_adding_photo)
            : mDraft.isFull() ? getString(R.string.rows_full, RowsDraft.MAX_ROWS) : "";
        if (!text.contentEquals(mBinding.status.getText())) mBinding.status.setText(text);
        mBinding.savingProgress.setVisibility(saving ? View.VISIBLE : View.GONE);
        giveRoomToRows();
    }

    private Context context() {
        return mBinding.getRoot().getContext();
    }

    private int toPixels(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    // Sizes

    private void setUpSizes() {
        Configuration screen = getResources().getConfiguration();
        boolean oneLine = areKeysBesideButtons();
        if (ExpenseFields.isTextLarge(context())
            || (oneLine && screen.screenWidthDp / screen.fontScale < MIN_WIDTH_FOR_ONE_LINE)) {
            mIsAddAlwaysShort = true;
            shortenAdd(true);
        }
        if (oneLine && screen.fontScale > 1) {
            // The keys are higher then. Above the keyboard, a field needs all the room there is.
            View buttons = mBinding.bottom.buttons;
            buttons.setPaddingRelative(
                buttons.getPaddingStart(), 0, buttons.getPaddingEnd(), 0);
        }
        if (ExpenseFields.isTextLarge(context())) {
            // Or the name of the group would be cut off, also if it is only "May 2026".
            TextViewCompat.setTextAppearance(mBinding.heading,
                com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        }
        if (screen.orientation == Configuration.ORIENTATION_PORTRAIT
            && screen.screenWidthDp > MAX_CONTENT_WIDTH) {
            int side = toPixels((screen.screenWidthDp - MAX_CONTENT_WIDTH) / 2);
            mBinding.getRoot().setPadding(side, 0, side, 0);
        }
        // The strip of photos goes to the edges of a sheet. Here these are the edges of the row.
        RecyclerView photos = mRow.extras.photos;
        int edge = toPixels(12);
        ViewGroup.MarginLayoutParams size = (ViewGroup.MarginLayoutParams) photos.getLayoutParams();
        size.setMarginStart(-edge);
        size.setMarginEnd(-edge);
        photos.setPaddingRelative(edge, 0, toPixels(4), 0);

        keepFocusVisible(mBinding.scroll);
        mBinding.scroll.addOnLayoutChangeListener((v, left, top, right, bottom,
                                                   oldLeft, oldTop, oldRight, oldBottom) -> {
            // The keyboard has opened: more of the row than the field with the cursor, if possible.
            if (bottom - top < oldBottom - oldTop && isTypingInRow()) v.post(this::showWholeRow);
        });
        mBinding.getRoot().addOnLayoutChangeListener((v, left, top, right, bottom,
            oldLeft, oldTop, oldRight, oldBottom) -> v.post(this::giveRoomToRows));
    }

    /** Makes the button for another row its icon alone, or gives it its text back. */
    private void shortenAdd(boolean isShort) {
        MaterialButton add = mBinding.bottom.addRow;
        if (isShort == (add.length() == 0)) return;
        if (isShort) {
            mAddIconSize = add.getIconSize();
            mAddIconPadding = add.getIconPadding();
        }
        String text = getString(mDraft.isSplit ? R.string.split_add : R.string.rows_add);
        add.setText(isShort ? null : text);
        add.setContentDescription(isShort ? text : null);
        add.setIconPadding(isShort ? 0 : mAddIconPadding);
        add.setIconSize(isShort ? toPixels(24) : mAddIconSize);
    }

    /** On a phone on its side the keyboard leaves almost nothing. */
    private void giveRoomToRows() {
        if (mBinding == null) return;
        if (mBinding.topBar.getVisibility() == View.VISIBLE) {
            mTopBarHeight = mBinding.topBar.getHeight();
        }
        int room = mBinding.getRoot().getHeight() - mBinding.bottom.getRoot().getHeight()
            - mTopBarHeight;
        mFullHeight = Math.max(mFullHeight, mBinding.getRoot().getHeight());
        // Without the keyboard there is room to scroll, so nothing has to give way.
        boolean isTyping = mBinding.getRoot().isLaidOut()
            && (isKeyboardOpen()
                || mFullHeight - mBinding.getRoot().getHeight() >= toPixels(MIN_KEYBOARD_HEIGHT))
            && mBinding.getRoot().findFocus() instanceof EditText;
        if (mBand != null && mDraft.bill() != null) room -= shrinkBand(room, isTyping);
        boolean hide = isTyping && room < toPixels(MIN_LIST_HEIGHT);
        if (mBand != null && mDraft.bill() != null) {
            mBinding.band.getRoot().setVisibility(hide ? View.GONE : View.VISIBLE);
            boolean isShort = hide && mDraft.bill().totalMinor() != 0;
            mBinding.bottom.leftShort.setVisibility(isShort ? View.VISIBLE : View.GONE);
            // Or a narrow phone would break the amount over two lines.
            shortenAdd(isShort || mIsAddAlwaysShort);
            if (isShort) leaveRoomToKeys();
            // Where the keys have a line of their own, it would take half of what is free.
            if (!areKeysBesideButtons()) {
                mBinding.bottom.between.setVisibility(isShort ? View.GONE : View.VISIBLE);
            }
        }
        if (hide && mBinding.topBar.getVisibility() == View.VISIBLE) {
            // Until now there was hardly a place for the field.
            OneShotPreDrawListener.add(mBinding.rows, this::showWholeRow);
        }
        mBinding.topBar.setVisibility(hide ? View.GONE : View.VISIBLE);
        mBinding.status.setVisibility(
            hide || mBinding.status.length() == 0 ? View.GONE : View.VISIBLE);
    }

    /**
     * Leaves only what is left in the band of a split if the text is large and the keyboard open.
     *
     * @param room for the band and the rows
     * @return the height that the band has then
     */
    private int shrinkBand(int room, boolean isTyping) {
        View band = mBinding.band.getRoot();
        if (band.getVisibility() == View.VISIBLE && !band.isLayoutRequested()) {
            if (mIsBandCompact) mCompactBandHeight = band.getHeight();
            else mBandHeight = band.getHeight();
        }
        mIsBandCompact = isTyping && ExpenseFields.isTextLarge(context())
            && room - mBandHeight < toPixels(MIN_HEIGHT_FOR_WHOLE_BAND);
        mBand.setCompact(mIsBandCompact);
        return mIsBandCompact ? mCompactBandHeight : mBandHeight;
    }

    /** On a phone on its side. */
    private boolean areKeysBesideButtons() {
        return mBinding.bottom.keys.getRoot().getParent() == mBinding.bottom.buttons;
    }

    /** What is left of a split goes to a second line before it makes the keys beside it too narrow. */
    private void leaveRoomToKeys() {
        if (!areKeysBesideButtons()) return;
        View buttons = mBinding.bottom.buttons;
        int width = buttons.getWidth() - buttons.getPaddingLeft() - buttons.getPaddingRight()
            - mBinding.bottom.addRow.getWidth() - mBinding.bottom.save.getWidth()
            - toPixels(KEYS_WIDTH + 2 * 8);
        TextView left = mBinding.bottom.leftShort;
        width = Math.max(width, toPixels(48));
        if (left.getMaxWidth() != width) left.setMaxWidth(width);
    }

    private boolean isTypingInRow() {
        return mBinding != null && (mRow.expense.title.hasFocus() || mRow.expense.amount.hasFocus()
            || mRow.expense.rate.hasFocus());
    }

    /** Scrolls until all of the open row is there, or its top, and always the field in use. */
    private void showWholeRow() {
        if (mBinding == null || mDraft.open() == null) return;
        View row = mRow.getRoot();
        int height = mBinding.scroll.getHeight();
        int margin = toPixels(3);
        int top = mBinding.rows.getTop() + row.getTop() - margin;
        int bottom = mBinding.rows.getTop() + row.getBottom() + margin;
        int now = mBinding.scroll.getScrollY();
        int target = bottom - top > height || top < now ? top : Math.max(now, bottom - height);
        View field = isTypingInRow() ? findField(row.findFocus()) : null;
        if (field != null) {
            // If it does not fit below the top of the row, it comes to the top itself. Its result or
            // error is then there as well, and a message does not cover it.
            Rect place = new Rect(0, 0, field.getWidth(), field.getHeight());
            mBinding.scroll.offsetDescendantRectToMyCoords(field, place);
            if (place.bottom > target + height) target = place.top - margin;
        }
        if (field == null && hasAnimations()) {
            mBinding.scroll.smoothScrollBy(0, target - now, OPEN_MILLIS);
        } else {
            mBinding.scroll.scrollTo(0, target);
        }
    }

    /** The whole field around the text, with its name and its error. */
    private static View findField(View text) {
        View field = text;
        while (!(field instanceof TextInputLayout)) field = (View) field.getParent();
        return field;
    }

    // The open row

    private void setUpFields() {
        mRow.chips.group.setVisibility(View.GONE);
        EditText[] fields = {
            mRow.expense.title, mRow.expense.amount, mRow.expense.rate, mRow.extras.note};
        for (EditText field : fields) field.setSaveEnabled(false); // the draft has the texts
        mFields = new ExpenseFields(this, mRow.getRoot(), mBinding.bottom.keys.getRoot(),
            mBinding.bottom.between, LabelChoice.forOne(null, null), new CurrencyChoice(null));
        if (mDraft.isSplit) mFields.useForParts();
        mFields.suggestTitles(mViewModel.suggestions,
            () -> mDraft.open() != null && mViewModel.canType());
        mFields.setOnLabelPicked(this::showReady);
        ExpenseFields.onTextChanged(mRow.expense.title, text -> {
            if (mDraft.open() == null) return;
            mDraft.open().title = text;
            showTitleSelection();
            showCount();
        });
        ExpenseFields.onTextChanged(mRow.expense.amount, text -> {
            if (mDraft.open() == null) return;
            mDraft.open().amount = text;
            showCount();
        });
        ExpenseFields.onTextChanged(mRow.expense.rate, text -> {
            if (mDraft.open() == null) return;
            mDraft.open().rate = text;
            showCount();
        });
        ExpenseFields.onTextChanged(mRow.extras.note, text -> {
            if (mDraft.open() == null) return;
            mDraft.open().note = text;
            showCount();
        });
        mTagField = new TagField(this, mRow.tagField, mRow.chips.getRoot(), new EditedTags(),
            mFields::title, this::showCount);
        mDatePicker = new DatePicker(this, DATE_PICKER, date -> {
            RowsDraft.Row open = mDraft.open();
            if (open != null) open.setDay(date);
            showDate();
        });
        mRow.chips.date.setOnClickListener(v -> {
            RowsDraft.Row open = mDraft.open();
            if (open == null || open.date() == null) return;
            mDatePicker.show(open.date().toLocalDate());
        });
    }

    /** Fills the fields with the row that is open now, and shows all others closed. */
    private void showOpenRow() {
        RowsDraft.Row row = mDraft.open();
        // Also takes away the free line that an error of the row before would leave.
        mRow.expense.titleLayout.setErrorEnabled(false);
        mRow.expense.amountLayout.setErrorEnabled(false);
        mRow.expense.rateLayout.setErrorEnabled(false);
        if (row == null) {
            mFields.show(LabelChoice.forOne(null, null), new CurrencyChoice(null), "", "", "");
            mNotePhotoFields.show(new NoRow(), "");
            mTagField.show(new EditedTags());
        } else {
            // Read first: every text that is put in a field goes to the row again.
            String note = row.note;
            mFields.show(row.labels, mDraft.currencyOf(row), row.title, row.amount, row.rate);
            mNotePhotoFields.show(new RowContent(row), note);
            mTagField.show(row.tags);
            int number = mDraft.numberOf(row);
            boolean isPart = mDraft.isSplit;
            mRow.number.setText(
                getString(isPart ? R.string.split_number : R.string.rows_number, number));
            mRow.number.setContentDescription(
                getString(isPart ? R.string.split_number_open : R.string.rows_number_open,
                    number, mDraft.rows().size()));
            mRow.remove.setContentDescription(getString(
                isPart ? R.string.split_remove_number : R.string.rows_remove_number, number));
            mRow.remove.setVisibility(row.isOriginal() ? View.GONE : View.VISIBLE);
        }
        showTitleSelection();
        showReady();
    }

    /** A title that the app has put in is selected as a whole, so that typing replaces it. */
    private void showTitleSelection() {
        RowsDraft.Row row = mDraft.open();
        mRow.expense.title.setSelectAllOnFocus(row != null && row.hasStartTitle());
    }

    /** Puts the cursor in the amount of the open row, with all of it selected. */
    private void typeAmount() {
        mFields.selectAmountOnFirstFocus(() -> {});
        showKeyboard(mRow.expense.amount);
    }

    private boolean isDateKnown() {
        RowsDraft.Row row = mDraft.open();
        return row != null && row.date() != null;
    }

    private void showDate() {
        RowsDraft.Row row = mDraft.open();
        LocalDateTime date = row == null ? null : row.date();
        if (date != null) ExpenseFields.showDate(mRow.chips.date, date);
        ExpenseGroup group = group();
        boolean outside = row != null && group != null && RowsDraft.isOutside(row, group);
        mRow.outside.setVisibility(outside ? View.VISIBLE : View.GONE);
        if (outside) mRow.outside.setText(RowsColumn.describeOutside(context(), group));
    }

    // Opening, closing, adding and removing

    @Override
    public void onOpen(@NonNull RowsDraft.Row row) {
        mDraft.open(row);
        changeRows();
        focusForScreenReader(mRow.number);
    }

    private void closeRow() {
        RowsDraft.Row row = mDraft.open();
        if (row == null) return;
        mDraft.open(null);
        changeRows();
        focusForScreenReader(mColumn.closedView(row));
    }

    /** Shows which row is open now, without the keyboard: often only a chip is to be changed. */
    private void changeRows() {
        stopTyping();
        // Before the transition, which moves the views back to where they were.
        OneShotPreDrawListener.add(mBinding.rows, this::showWholeRow);
        if (hasAnimations()) {
            ChangeBounds change = new ChangeBounds();
            change.setDuration(OPEN_MILLIS);
            for (View view : mColumn.views()) change.addTarget(view);
            TransitionManager.beginDelayedTransition(mBinding.rows, change);
        }
        showOpenRow();
    }

    /** Whether the user has not turned them off. Before Android 8 they are then over at once. */
    private static boolean hasAnimations() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private void stopTyping() {
        mBinding.list.requestFocus();
        hideKeyboard();
    }

    /**
     * Opens a new row at the end with the cursor in its title, or in the amount of a part, because
     * that is what changes. The keyboard stays, if it is open.
     */
    private void addRow() {
        if (!mViewModel.canType() || !mDraft.canAdd()) return;
        mViewModel.add();
        showOpenRow();
        if (mDraft.isSplit) typeAmount();
        else showKeyboard(mRow.expense.title);
        OneShotPreDrawListener.add(mBinding.rows, this::showWholeRow);
    }

    @Override
    public void onRemove(@NonNull RowsDraft.Row row) {
        int index = mDraft.rows().indexOf(row);
        stopTyping();
        mViewModel.remove(row);
        showOpenRow();
        List<RowsDraft.Row> rows = mDraft.rows();
        View next = index >= rows.size() ? mBinding.bottom.addRow
            : rows.get(index) == mDraft.open() ? mRow.number : mColumn.closedView(rows.get(index));
        focusForScreenReader(next);
    }

    private void bringBack() {
        RowsDraft.Row row = mDraft.bringBack();
        showOpenRow();
        if (row != null) focusForScreenReader(mColumn.closedView(row));
    }

    // The bill of a split

    private void setUpSplit(boolean isNew) {
        mBand = new SplitBand(
            mBinding.band, mViewModel.splitsSaved() ? null : this::askForBill, this::takeRest);
        mBand.setShort(mBinding.bottom.leftShort);
        mBinding.heading.setText(R.string.split_heading);
        ViewCompat.setAccessibilityPaneTitle(mBinding.getRoot(), mBinding.heading.getText());
        mBinding.bottom.addRow.setText(R.string.split_add);
        mAsksForBill = isNew && !mViewModel.splitsSaved();
        mWaitsForOriginal = Boolean.TRUE.equals(mViewModel.loading.getValue());
        mViewModel.loading.observe(getViewLifecycleOwner(), loading -> {
            if (loading || !mWaitsForOriginal) return;
            mWaitsForOriginal = false;
            showOpenRow();
            typeAmount();
        });
        BillSheet.onSaved(this, (amount, rate, currency) -> {
            RowsDraft.Row filled = mDraft.changeBill(amount, rate, currency);
            if (filled != null) mDraft.open(filled);
            showOpenRow();
            if (filled != null) typeAmount();
        });
    }

    private void showBand() {
        BillDraft bill = mDraft.bill();
        Rates rates = mDraft.rates();
        if (bill == null || rates == null) return;
        RowsDraft.Row open = mDraft.open();
        String rate = bill.neededRate(rates);
        mBand.show(bill.totalMinor(), bill.currency().currency(rates),
            rate == null || rate.isEmpty() ? null : rate, mDraft.divided(),
            open != null && mDraft.canTakeRest(open));
        mColumn.offerRest(mDraft);
        giveRoomToRows();
    }

    private void askForBill() {
        BillDraft bill = mDraft.bill();
        if (mBinding == null || bill == null || getChildFragmentManager().isStateSaved()) return;
        BillSheet.show(this, bill.amount(), bill.rate(), bill.currency());
    }

    private void takeRest() {
        RowsDraft.Row open = mDraft.open();
        if (open == null) return;
        mDraft.takeRest(open);
        ExpenseFields.put(mRow.expense.amountLayout, open.amount);
    }

    @Override
    public void onTakeRest(@NonNull RowsDraft.Row row) {
        mDraft.takeRest(row);
        showReady();
    }

    /** Once the view has its place. Does nothing without a screen reader. */
    @SuppressLint("AccessibilityFocus") // the focused row has changed, else it would start at the top
    private static void focusForScreenReader(@Nullable View view) {
        if (view == null) return;
        view.post(() -> view.performAccessibilityAction(
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
    }

    // From the keyboard

    private void setUpKeyboard() {
        mRow.expense.amount.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_NEXT) return false;
            if (mRow.expense.rateLayout.getVisibility() == View.VISIBLE) {
                showKeyboard(mRow.expense.rate);
                mRow.expense.rate.selectAll(); // or a new rate would be typed in front of the old one
            } else {
                addRow();
            }
            return true;
        });
        mRow.expense.rate.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_NEXT) return false;
            addRow();
            return true;
        });
    }

    /**
     * In the last row the key goes on with the next expense, in others it closes the keyboard. Also
     * while the row is empty: the key would have to change with the first digit, and with it the
     * keyboard would start again. In a split there is a next part only as long as something is left.
     */
    private void showKeyActions() {
        RowsDraft.Row row = mDraft.open();
        int action = row != null && mDraft.isLast(row) && !mDraft.isFull()
            && (!mDraft.isSplit || mDraft.divided().state == SplitBill.State.LEFT)
            ? EditorInfo.IME_ACTION_NEXT : EditorInfo.IME_ACTION_DONE;
        setKeyAction(mRow.expense.amount, action);
        setKeyAction(mRow.expense.rate, action);
    }

    private static void setKeyAction(EditText field, int action) {
        int options = action | EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        if (field.getImeOptions() == options) return;
        field.setImeOptions(options);
        if (field.hasFocus()) {
            field.getContext().getSystemService(InputMethodManager.class).restartInput(field);
        }
    }

    // Photos and the receipt

    private void setUpPhotos() {
        mNotePhotoFields = new NotePhotoFields(this, mRow.extras, mRow.addNote, mRow.addPhoto,
            new NoRow(), mPhotoSources, () -> {});
        mDraft.photoChanges().observe(getViewLifecycleOwner(), changes -> showReady());

        mBinding.addReceipt.setOnClickListener(v -> askForReceipt());
        ChoiceDialog.onChosen(this, ADD_RECEIPT, index -> {
            int source = PhotoSources.hasCamera(context()) ? index : index + 1;
            if (source == 0) mReceiptSources.openCamera();
            else if (source == 1) mReceiptSources.openPicker();
            else useOwnPhoto();
        });
        PhotoChoiceSheet.onChosen(this, RECEIPT_FROM_PHOTOS, this::useAsReceipt);
        mDraft.receipt().photos().problem().observe(getViewLifecycleOwner(), problem ->
            showError(mBinding.receiptProblem, problem == null ? null : problem.describe(context())));
    }

    private void askForReceipt() {
        boolean hasCamera = PhotoSources.hasCamera(context());
        boolean hasPhotos = !photosForReceipt().isEmpty();
        if (!hasCamera && !hasPhotos) {
            mReceiptSources.openPicker();
            return;
        }
        List<String> sources = new ArrayList<>();
        if (hasCamera) sources.add(getString(R.string.take_photo));
        sources.add(getString(R.string.receipt_choose_photo));
        if (hasPhotos) sources.add(getString(R.string.receipt_use_photo));
        ChoiceDialog.askWhatToDo(this, ADD_RECEIPT, getString(R.string.receipt_for_all),
            sources.toArray(new String[0]));
    }

    /** Those of the expense that is split, which often has the receipt already. */
    private List<UUID> photosForReceipt() {
        return mDraft.isSplit ? mDraft.rows().get(0).photos.idsToSave() : Collections.emptyList();
    }

    private void useOwnPhoto() {
        List<UUID> photos = photosForReceipt();
        if (photos.size() == 1) useAsReceipt(photos.get(0));
        else if (!photos.isEmpty()) PhotoChoiceSheet.show(this, RECEIPT_FROM_PHOTOS, photos);
    }

    private void useAsReceipt(UUID photo) {
        if (!photosForReceipt().contains(photo)) return; // removed meanwhile
        mDraft.receipt().use(photo);
        showReady();
    }

    /** Note and photos of one row. */
    private final class RowContent implements NotePhotoFields.Content {
        private final RowsDraft.Row mOfRow;

        RowContent(RowsDraft.Row row) {
            mOfRow = row;
        }

        @Override
        public boolean isNoteOpen() {
            return mOfRow.noteOpen;
        }

        @Override
        public void openNote() {
            mOfRow.noteOpen = true;
        }

        @Override
        public boolean canType() {
            return mViewModel.canType();
        }

        @Override
        public boolean canChangePhotos() {
            return mViewModel.canType();
        }

        @NonNull
        @Override
        public EditedPhotos photos() {
            return mOfRow.photos;
        }

        @Override
        public void onAddPhoto() {
            mViewModel.onAddPhoto(mOfRow);
        }

        @Nullable
        @Override
        public PhotoStrip.Receipt receipt() {
            if (!mDraft.showsReceipt(mOfRow)) return null;
            boolean attached = mDraft.hasReceipt(mOfRow);
            EditedPhotos.Item item =
                new EditedPhotos.Item(mDraft.receipt().id(), true, !attached, null);
            return new PhotoStrip.Receipt(item, R.drawable.ic_receipt,
                getString(R.string.receipt_for_all),
                getString(attached ? R.string.receipt_remove : R.string.receipt_bring_back), () -> {
                    mDraft.setReceipt(mOfRow, !attached);
                    showReady();
                });
        }

        /** Undo of a split could not bring them back. */
        @Override
        public boolean keepsSavedPhotos() {
            return mOfRow.isOriginal();
        }

        @Nullable
        @Override
        public CharSequence photoHint() {
            List<String> hints = new ArrayList<>();
            if (mOfRow.isOriginal() && mOfRow.photos.hasSaved()) {
                hints.add(getString(R.string.split_old_photos));
            }
            if (mDraft.hasNoRoomForReceipt(mOfRow)) hints.add(getString(R.string.receipt_no_room));
            return hints.isEmpty() ? null : String.join(" ", hints);
        }
    }

    /** While all rows are closed. */
    private static final class NoRow implements NotePhotoFields.Content {
        private final EditedPhotos mPhotos =
            new EditedPhotos(ExpenseRepository.getInstance().photos());

        @Override
        public boolean isNoteOpen() {
            return false;
        }

        @Override
        public void openNote() {}

        @Override
        public boolean canType() {
            return false;
        }

        @Override
        public boolean canChangePhotos() {
            return false;
        }

        @NonNull
        @Override
        public EditedPhotos photos() {
            return mPhotos;
        }
    }

    // The group

    @Nullable
    private ExpenseGroup group() {
        return mViewModel.isGroupGone() ? null : mViewModel.group.getValue();
    }

    private void setUpGroup() {
        mViewModel.group.observe(getViewLifecycleOwner(), group -> {
            mViewModel.onGroup(group, LocalDateTime.now());
            if (group != null && !mDraft.isSplit) {
                mBinding.heading.setText(getString(R.string.rows_heading, group.name));
                ViewCompat.setAccessibilityPaneTitle(
                    mBinding.getRoot(), mBinding.heading.getText());
            }
            showGroupGone();
            showReady();
        });
        PickerSheet.onPicked(this, GROUP_PICKER, picked -> {
            mViewModel.setGroup(picked.id());
            showGroupGone();
            showReady();
        });
        mBinding.chooseGroup.setOnClickListener(v -> PickerSheet.groups(GROUP_PICKER).show(this));
    }

    private void showGroupGone() {
        // While the rows are being saved, the answer of the repository counts.
        boolean gone = !mViewModel.isSaving()
            && (mViewModel.isGroupGone() || mViewModel.isOriginalChanged());
        // The parts of a saved expense cannot go to another group: they have to stay with it.
        boolean changed = mViewModel.isOriginalChanged();
        mBinding.groupError.setText(
            changed ? R.string.split_original_changed : R.string.rows_group_gone);
        mBinding.chooseGroup.setVisibility(changed ? View.GONE : View.VISIBLE);
        boolean wasThere = mBinding.groupGone.getVisibility() == View.VISIBLE;
        mBinding.groupGone.setVisibility(gone ? View.VISIBLE : View.GONE);
        if (gone && !wasThere) mBinding.scroll.post(() -> {
            if (mBinding != null) mBinding.scroll.scrollTo(0, 0);
        });
    }

    // Saving and messages

    private void save() {
        mTagField.finish(); // the draft does it for the closed rows
        RowsDraft.Row incomplete = mViewModel.save(Undo.of(this));
        if (incomplete == null) {
            if (!mViewModel.isSaving() && !mDraft.isBillRight()) askForBill();
            return;
        }
        mDraft.open(incomplete);
        showOpenRow();
        // Puts the cursor in the first field that is wrong.
        mTagField.finish();
        mFields.check(mDraft.allowedTitle(incomplete), null);
        if (mDraft.isSplit
            && mDraft.check(incomplete).rate == ExpenseCheck.Rate.WORTH_TOO_LARGE) {
            showError(mRow.expense.amountLayout, getString(
                R.string.amount_too_large, Ui.formatAmount(context(), Money.MAX_MINOR)));
        }
        View field = mRow.getRoot().findFocus();
        if (field instanceof EditText) showKeyboard((EditText) field);
        OneShotPreDrawListener.add(mBinding.rows, this::showWholeRow);
    }

    private void onSaving(boolean saving) {
        mMainThread.removeCallbacks(mShowSaving);
        mSavingTakesLong = false;
        if (saving) mMainThread.postDelayed(mShowSaving, SHOW_SAVING_AFTER_MILLIS);
        showGroupGone();
        showReady();
    }

    private void showMessage(@Nullable ExpenseRowsViewModel.Message message) {
        if (message == mShownMessage) return;
        if (message == null) {
            Ui.dismissMessage(requireActivity(), describe(mShownMessage));
            mShownMessage = null;
            return;
        }
        if (message.millisLeft() <= 0) { // a rotation long after it had gone
            mViewModel.onMessageGone(message);
            return;
        }
        mShownMessage = message;
        boolean undo = message.removed > 0;
        Ui.showMessage(this, describe(message), message.millisLeft(),
            undo ? R.string.undo : android.R.string.ok, () -> {
                if (undo && mViewModel.message.getValue() == message) bringBack();
                mViewModel.onMessageGone(message);
            }, () -> mViewModel.onMessageGone(message));
    }

    private String describe(ExpenseRowsViewModel.Message message) {
        if (message.refusal != null) return describe(message.refusal, message.differenceMinor);
        return message.removed > 0 ? getString(
                mDraft.isSplit ? R.string.split_removed : R.string.rows_removed, message.removed)
            : getResources().getQuantityString(
                mDraft.isSplit ? R.plurals.split_need_attention : R.plurals.rows_need_attention,
                message.incomplete, message.incomplete);
    }

    private String describe(RowsDraft.Refusal refusal, long differenceMinor) {
        if (refusal == RowsDraft.Refusal.ONE_PART) return getString(R.string.split_refused_one_part);
        String difference = Ui.formatAmount(context(), differenceMinor,
            Objects.requireNonNull(mDraft.bill()).currency()
                .currency(Objects.requireNonNull(mDraft.rates())));
        return getString(refusal == RowsDraft.Refusal.LEFT
            ? R.string.split_refused_left : R.string.split_refused_too_much, difference);
    }
}
