package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.UUID;

/**
 * What the client may know about an actor ({@code citymustgrow:actor}) beyond what vanilla already
 * syncs (equipment, scale, custom name): the server-side entity implements it with synced data, the
 * client renderer reads it. Part of the wire contract: changing it bumps {@link ProtocolVersion}.
 */
public interface ActorView {

    /** Undyed brown, close to a plains villager's robe. */
    int DEFAULT_CLOTHES_COLOR = 0x8C6A4B;

    /**
     * The outfits the people wear (decision vida-social-e-gente-propria §4), one per office or trade,
     * each drawn for {@link #LOOKS} people ({@code tools/skinsmith}).
     */
    List<String> OUTFITS = List.of("townsfolk", "farmer", "woodcutter", "miner", "builder", "guard", "heavy_guard", "archer",
            "spotter", "cleric", "caravaneer", "settler", "baker", "innkeeper", "bard", "hunter", "beekeeper", "charcoal_burner");
    /** People drawn in each outfit: the first half men, the rest women. */
    int LOOKS = 8;
    /** Worn by someone of no outfit of their own. */
    String DEFAULT_OUTFIT = "townsfolk";

    /** RGB the actor's clothes are dyed with, from its persona. */
    int clothesColor();

    /** What the actor wears: one of {@link #OUTFITS}. */
    String outfit();

    /** Which of the {@link #LOOKS} people of an outfit {@code someone} is: the same for them always. */
    static int look(UUID someone) {
        long mixed = someone.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ someone.getLeastSignificantBits();
        mixed ^= mixed >>> 33;
        return (int) Math.floorMod(mixed, (long) LOOKS);
    }

    /** The outfit someone of {@code persona} (a persona id's path) wears. */
    static String outfitOf(String persona) {
        return OUTFITS.contains(persona) ? persona : DEFAULT_OUTFIT;
    }
}
