package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.color.MaterialColors;

import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ViewSettingRowBinding;

/** A line of the settings: icon, title, summary and, if wanted, a switch. The whole row is tapped. */
public class SettingRow extends LinearLayout {
    private final ViewSettingRowBinding mBinding;
    private final boolean mHasSwitch;

    public SettingRow(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(64));
        setPaddingRelative(dp(20), dp(12), dp(20), dp(12));
        TypedValue ripple = new TypedValue();
        context.getTheme().resolveAttribute(
            android.R.attr.selectableItemBackground, ripple, true);
        setBackgroundResource(ripple.resourceId);
        mBinding = ViewSettingRowBinding.inflate(LayoutInflater.from(context), this);

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.SettingRow);
        mBinding.settingIcon.setImageResource(a.getResourceId(R.styleable.SettingRow_icon, 0));
        mBinding.settingTitle.setText(a.getText(R.styleable.SettingRow_title));
        setSummary(a.getText(R.styleable.SettingRow_summary));
        mHasSwitch = a.getBoolean(R.styleable.SettingRow_hasSwitch, false);
        mBinding.settingSwitch.setVisibility(mHasSwitch ? View.VISIBLE : View.GONE);
        if (a.getBoolean(R.styleable.SettingRow_destructive, false)) {
            int red = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError);
            mBinding.settingTitle.setTextColor(red);
            mBinding.settingIcon.setImageTintList(ColorStateList.valueOf(red));
        }
        a.recycle();
    }

    public void setSummary(@Nullable CharSequence summary) {
        mBinding.settingSummary.setText(summary);
        mBinding.settingSummary.setVisibility(summary == null ? View.GONE : View.VISIBLE);
        mBinding.settingSummary.setTextColor(MaterialColors.getColor(
            this, com.google.android.material.R.attr.colorOnSurfaceVariant));
    }

    /** In place of the summary, in red: something that the user has to do something about. */
    public void setProblem(@NonNull CharSequence problem) {
        setSummary(problem);
        mBinding.settingSummary.setTextColor(
            MaterialColors.getColor(this, androidx.appcompat.R.attr.colorError));
    }

    public void setChecked(boolean checked) {
        mBinding.settingSwitch.setChecked(checked);
    }

    /**
     * Called with the new value when the user taps the row. The switch itself moves only with
     * {@link #setChecked}, because the change may need a question or a password first.
     */
    public void setOnSwitched(@NonNull Consumer<Boolean> action) {
        setOnClickListener(v -> action.accept(!mBinding.settingSwitch.isChecked()));
    }

    /**
     * Fades the row as well, so that it looks the way it behaves. Not the summary, which can say why it
     * cannot be used.
     */
    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        float alpha = enabled ? 1 : 0.38f;
        mBinding.settingIcon.setAlpha(alpha);
        mBinding.settingTitle.setAlpha(alpha);
        mBinding.settingSwitch.setAlpha(alpha);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (!mHasSwitch) return;
        info.setClassName("android.widget.Switch");
        info.setCheckable(true);
        info.setChecked(mBinding.settingSwitch.isChecked());
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
