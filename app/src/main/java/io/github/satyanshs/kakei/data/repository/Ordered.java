package io.github.satyanshs.kakei.data.repository;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** Puts what the user has moved into its new order. */
public final class Ordered {
    private Ordered() {}

    /** Those that are not in {@code ids} go to the end, as they were. */
    @NonNull
    public static <T> List<T> by(@NonNull List<UUID> ids, @NonNull List<T> all,
                                 @NonNull Function<T, UUID> idOf) {
        Map<UUID, T> left = new LinkedHashMap<>();
        for (T item : all) left.put(idOf.apply(item), item);
        List<T> ordered = new ArrayList<>();
        for (UUID id : ids) {
            T item = left.remove(id);
            if (item != null) ordered.add(item);
        }
        ordered.addAll(left.values());
        return ordered;
    }
}
