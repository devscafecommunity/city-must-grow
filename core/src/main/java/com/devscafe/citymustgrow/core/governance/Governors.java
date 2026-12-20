package com.devscafe.citymustgrow.core.governance;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.UUID;

/**
 * Port: who governs a village (decision direito-de-reinar §4). Whatever asks whether a player may
 * act as a village's governor (the Cartographer's Hand, the governance screen, decrees) asks here
 * and nowhere else, so a mayor elected later governs through the same door as a king does now.
 *
 * <p>For {@code feat/mao-do-cartografo}: {@code governs(player, village)} is the whole check; it
 * is true for the village's king and, once elections exist, for its mayor.
 */
public interface Governors {

    /** Who governs {@code village}; {@link Ruler#NONE} if nobody does. */
    Ruler ruler(VillageId village);

    /** Whether {@code player} governs {@code village}: its king, or its elected mayor. */
    default boolean governs(UUID player, VillageId village) {
        return ruler(village).is(player);
    }

    /** Nobody governs anything (a world without the governance system). */
    Governors NOBODY = village -> Ruler.NONE;
}
