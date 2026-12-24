package androidsamples.java.ManageExpenses.ui.common;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.util.Pair;
import androidx.fragment.app.Fragment;

import com.google.android.material.datepicker.MaterialDatePicker;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.function.BiConsumer;

/** As {@link DatePicker}, for a first and a last day. */
public final class DateRangePicker {
    private final Fragment mScreen;
    private final String mTag;
    private final BiConsumer<LocalDate, LocalDate> mOnPicked;

    public DateRangePicker(@NonNull Fragment screen, @NonNull String tag,
                           @NonNull BiConsumer<LocalDate, LocalDate> onPicked) {
        mScreen = screen;
        mTag = tag;
        mOnPicked = onPicked;
        MaterialDatePicker<Pair<Long, Long>> open = find();
        if (open != null) listenTo(open);
    }

    /** @param from what to start with; ignored unless there are both */
    public void show(@Nullable LocalDate from, @Nullable LocalDate until) {
        if (find() != null) return; // double tap
        MaterialDatePicker.Builder<Pair<Long, Long>> builder =
            MaterialDatePicker.Builder.dateRangePicker();
        if (from != null && until != null) {
            builder.setSelection(new Pair<>(millis(from), millis(until)));
        }
        MaterialDatePicker<Pair<Long, Long>> picker = builder.build();
        listenTo(picker);
        picker.showNow(mScreen.getChildFragmentManager(), mTag);
    }

    @Nullable
    @SuppressWarnings("unchecked") // only show() uses this tag
    private MaterialDatePicker<Pair<Long, Long>> find() {
        return (MaterialDatePicker<Pair<Long, Long>>)
            mScreen.getChildFragmentManager().findFragmentByTag(mTag);
    }

    private void listenTo(MaterialDatePicker<Pair<Long, Long>> picker) {
        picker.addOnPositiveButtonClickListener(
            days -> mOnPicked.accept(date(days.first), date(days.second)));
    }

    // The picker counts in UTC, whatever the time zone of the phone.

    private static long millis(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    }

    private static LocalDate date(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate();
    }
}
