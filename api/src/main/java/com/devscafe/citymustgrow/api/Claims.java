package com.devscafe.citymustgrow.api;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/** The registered {@link ClaimCheck}s: an action is allowed only if every check allows it. */
public final class Claims {

    private static final List<ClaimCheck> CHECKS = new CopyOnWriteArrayList<>();

    private Claims() {
    }

    public static void register(ClaimCheck check) {
        CHECKS.add(Objects.requireNonNull(check, "check"));
    }

    public static void unregister(ClaimCheck check) {
        CHECKS.remove(check);
    }

    /** Whether every registered check allows {@code kind} in {@code area} (true when none is registered). */
    public static boolean allowed(ClaimKind kind, ClaimArea area) {
        for (var check : CHECKS) {
            if (!check.allows(kind, area)) {
                return false;
            }
        }
        return true;
    }
}
