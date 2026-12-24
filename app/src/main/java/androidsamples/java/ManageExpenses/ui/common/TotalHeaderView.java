package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;
import android.content.res.TypedArray;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.core.widget.TextViewCompat;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ViewTotalHeaderBinding;

/** The total at the top of a screen, with a label above it and room for a remark below it. */
public class TotalHeaderView extends LinearLayout {
    private final ViewTotalHeaderBinding mBinding;
    private final RollingAmount mAmount;
    private final float mLargestTextSize;
    /** What the total is of, if a screen can show more than one. */
    @Nullable private Object mSubject;
    private boolean mOpens;

    public TotalHeaderView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        int side = dp(24);
        // A screen can ask for less height.
        setPadding(side, getPaddingTop() > 0 ? getPaddingTop() : dp(8),
            side, getPaddingBottom() > 0 ? getPaddingBottom() : dp(20));
        mBinding = ViewTotalHeaderBinding.inflate(LayoutInflater.from(context), this);
        mAmount = new RollingAmount(mBinding.total);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.TotalHeaderView);
        int appearance = a.getResourceId(R.styleable.TotalHeaderView_amountAppearance, 0);
        if (appearance != 0) TextViewCompat.setTextAppearance(mBinding.total, appearance);
        mLargestTextSize = mBinding.total.getTextSize();
        setLabel(a.getText(R.styleable.TotalHeaderView_label));
        a.recycle();
        // Read aloud as one thing: "Total, 1250.00, 12 expenses".
        setFocusable(true);
    }

    public void setLabel(@Nullable CharSequence label) {
        mBinding.totalLabel.setText(label);
        describe();
    }

    /**
     * Lets the user change with a tap on the label what the total is of.
     *
     * @param description what the tap does, for reading it aloud
     */
    public void setOnChange(@NonNull CharSequence description, @NonNull Runnable action) {
        mBinding.totalLabel.setCompoundDrawablesRelativeWithIntrinsicBounds(
            0, 0, R.drawable.ic_drop_down, 0);
        // As high as a finger needs, in place of the space above it. The text stays where it is.
        setPaddingRelative(getPaddingStart(), 0, getPaddingEnd(), getPaddingBottom());
        mBinding.totalLabel.setMinHeight(dp(48));
        mBinding.totalLabel.setPaddingRelative(dp(8), 0, dp(8), 0);
        ((LayoutParams) mBinding.totalLabel.getLayoutParams()).setMarginStart(-dp(8));
        makeButton(mBinding.totalLabel, description, action);
    }

    /** Lets the user see with a tap on the amount what the total is made of; as above. */
    public void setOnOpen(@NonNull CharSequence description, @NonNull Runnable action) {
        makeButton(this, description, action);
        mOpens = true;
        describe();
    }

    /** As a button of its own, the label is no longer read together with the amount. */
    private void describe() {
        if (!mOpens) return;
        String text = getResources().getString(R.string.compare_group_bar,
            mBinding.totalLabel.getText(), mBinding.total.getText());
        CharSequence detail = mBinding.totalDetail.getText();
        setContentDescription(TextUtils.isEmpty(detail) ? text
            : text + getResources().getString(R.string.list_separator) + detail);
    }

    private void makeButton(View view, CharSequence description, Runnable action) {
        TypedValue ripple = new TypedValue();
        getContext().getTheme().resolveAttribute(
            android.R.attr.selectableItemBackground, ripple, true);
        view.setBackgroundResource(ripple.resourceId);
        view.setOnClickListener(v -> action.run());
        ViewCompat.replaceAccessibilityAction(
            view, AccessibilityActionCompat.ACTION_CLICK, description, null);
    }

    /**
     * What the total is of, for example this month. The amount does not roll to that of something
     * else. Only for a screen that can show more than one; compared with {@code equals}.
     */
    public void setSubject(@NonNull Object subject) {
        if (!subject.equals(mSubject)) mAmount.becomesOther();
        mSubject = subject;
    }

    /**
     * Digits that change roll; see {@link RollingAmount}.
     *
     * @param minor in hundredths
     */
    public void setAmount(long minor) {
        mAmount.show(minor);
        // The text view would not ask for it, as its height stays the same; onMeasure must run.
        mBinding.total.requestLayout();
        describe();
    }

    /** For example how many expenses the total is of; null for nothing. */
    public void setDetail(@Nullable CharSequence detail) {
        mBinding.totalDetail.setText(detail);
        mBinding.totalDetail.setVisibility(detail == null ? View.GONE : View.VISIBLE);
        describe();
    }

    /** Makes a long amount smaller, so that it always fits on one line. */
    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float room = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
        mBinding.total.setTextSize(TypedValue.COMPLEX_UNIT_PX, mLargestTextSize);
        float width = mBinding.total.getPaint().measureText(mBinding.total.getText().toString());
        if (width > room && room > 0) {
            // A little less, because letters do not get smaller in exact proportion.
            mBinding.total.setTextSize(
                TypedValue.COMPLEX_UNIT_PX, mLargestTextSize * room / width * 0.98f);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
