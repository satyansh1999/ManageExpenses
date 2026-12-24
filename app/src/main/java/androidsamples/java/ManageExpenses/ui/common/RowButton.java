package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;
import android.util.AttributeSet;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.card.MaterialCardView;

/**
 * A row that a screen reader calls a button. The card itself says that it is a card, which is not
 * read, and whether it is checked. It says so after any accessibility delegate, so that one could not
 * change it.
 */
public class RowButton extends MaterialCardView {
    public RowButton(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(@NonNull AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(Button.class.getName());
        info.setCheckable(false);
    }
}
