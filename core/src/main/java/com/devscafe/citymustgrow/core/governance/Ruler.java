package com.devscafe.citymustgrow.core.governance;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Who governs a village: a king (a player, for good, by the Right to Rule), a mayor (a player
 * elected by the village: not yet, decision villagers-oficios-e-governacao §7 fatia 5) or nobody.
 *
 * @param kind   king, mayor or none
 * @param player the governing player; empty for none
 * @param name   the player's name as it was when they took office; empty for none
 * @param since  the day they took office
 */
public record Ruler(Kind kind, Optional<UUID> player, String name, long since) {

    /** How a village is governed. */
    public enum Kind { KING, MAYOR, NONE }

    /** Nobody governs the village: it runs itself. */
    public static final Ruler NONE = new Ruler(Kind.NONE, Optional.empty(), "", 0);

    public Ruler {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(name, "name");
        if ((kind == Kind.NONE) != player.isEmpty()) {
            throw new IllegalArgumentException("a ruler is a player, and only nobody is no player: " + kind);
        }
    }

    /** {@code player} is king since {@code day}. */
    public static Ruler king(UUID player, String name, long day) {
        return new Ruler(Kind.KING, Optional.of(player), name, day);
    }

    /** Whether {@code someone} is this ruler. */
    public boolean is(UUID someone) {
        return player.filter(someone::equals).isPresent();
    }
}
