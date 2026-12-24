package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.testing.Screens;

/** Few changes are named one by one, so that the rows can move; many are not. */
@RunWith(AndroidJUnit4.class)
public class RowListAdapterTest {
    private final List<String> mChanges = new ArrayList<>();
    private Rows mRows;

    @Before
    public void listen() {
        mRows = new Rows();
        mRows.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override
            public void onChanged() {
                mChanges.add("all");
            }

            @Override
            public void onItemRangeInserted(int start, int count) {
                mChanges.add("+" + start + "/" + count);
            }

            @Override
            public void onItemRangeRemoved(int start, int count) {
                mChanges.add("-" + start + "/" + count);
            }

            @Override
            public void onItemRangeMoved(int from, int to, int count) {
                mChanges.add(from + ">" + to);
            }

            @Override
            public void onItemRangeChanged(int start, int count, @Nullable Object payload) {
                mChanges.add("=" + start + "/" + count);
            }
        });
    }

    @Test
    public void fewChangesInAVeryLongList_areNamed() {
        List<UUID> list = ids(20_000);
        show(list);
        assertEquals(List.of("+0/20000"), mChanges);
        List<UUID> next = new ArrayList<>(list);
        next.remove(15_000);
        next.add(3, UUID.randomUUID());
        mChanges.clear();
        show(next);
        assertEquals(2, mChanges.size());
        assertTrue(mChanges.contains("+3/1"));
        mChanges.clear();
        show(new ArrayList<>(next));
        assertEquals("nothing has changed", Collections.emptyList(), mChanges);
    }

    @Test
    public void manyChanges_areNot() {
        List<UUID> list = ids(20_000);
        show(list);
        mChanges.clear();
        List<UUID> turned = new ArrayList<>(list);
        Collections.reverse(turned);
        show(turned);
        assertEquals(List.of("all"), mChanges);
    }

    @Test
    public void anotherOrderOfAShortList_movesItsRows() {
        List<UUID> list = ids(3);
        show(list);
        mChanges.clear();
        show(List.of(list.get(2), list.get(0), list.get(1)));
        assertEquals(List.of("2>0"), mChanges);
    }

    @Test
    public void ofSeveralListsAtOnce_theLastOneStays() {
        List<UUID> list = ids(1_000);
        show(list);
        List<String> shown = new ArrayList<>();
        mRows.submitList(list.subList(0, 500), () -> shown.add("first"));
        mRows.submitList(list.subList(0, 990), () -> shown.add("second"));
        mRows.submitList(Collections.emptyList(), () -> shown.add("empty"));
        List<UUID> last = ids(5);
        mRows.submitList(last, () -> shown.add("last"));
        Screens.waitUntil(() -> shown.contains("last"));
        assertEquals(List.of("empty", "last"), shown);
        assertEquals(last, mRows.getCurrentList());
    }

    private void show(List<UUID> list) {
        boolean[] shown = {false};
        mRows.submitList(list, () -> shown[0] = true);
        Screens.waitUntil(() -> shown[0]);
        assertEquals(list, mRows.getCurrentList());
        assertEquals(list.size(), mRows.getItemCount());
    }

    private static List<UUID> ids(int count) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) ids.add(UUID.randomUUID());
        return ids;
    }

    private static final class Rows extends RowListAdapter<UUID, RecyclerView.ViewHolder> {
        @NonNull
        @Override
        protected UUID idOf(@NonNull UUID row) {
            return row;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RecyclerView.ViewHolder(new View(parent.getContext())) {};
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {}
    }
}
