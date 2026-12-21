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
            "spotter", "cleric", "caravaneer", "settler", "baker", "innkeeper", "bard", "hunter", "beekeeper", "charcoal_burner", "bandit",
            "horse_dealer");
    /** People drawn in each outfit: the first half men, the rest women. */
    int LOOKS = 8;
    /** Worn by someone of no outfit of their own. */
    String DEFAULT_OUTFIT = "townsfolk";
    /**
     * A troop's outfit is its persona id's path, {@code troop/<culture>/<name>} (decision
     * arvores-de-tropas §6): one for every troop of the data pack, each drawn for {@link #TROOP_LOOKS}
     * people. The data pack, not this interface, says which troops there are.
     */
    String TROOP_PREFIX = "troop/";
    /** People drawn in each troop's outfit: two men, two women. */
    int TROOP_LOOKS = 4;
    /** What a troop's outfit looks like: {@code troop/<culture>/<name>}, lower case. */
    java.util.regex.Pattern TROOP_OUTFIT = java.util.regex.Pattern.compile("troop/[a-z0-9_]+/[a-z0-9_]+");

    /**
     * Whether someone is drawn as a man or a woman: by their given name (the census's), so a woman's
     * name never wears a man's face. Unknown for an actor no census names: then any look of the
     * outfit, as before.
     */
    enum Sex {
        UNKNOWN, MAN, WOMAN;

        /** Of a byte as synced and saved; unknown for anything else. */
        public static Sex of(int ordinal) {
            return ordinal > 0 && ordinal < values().length ? values()[ordinal] : UNKNOWN;
        }
    }

    /** Whether the actor is drawn as a man or a woman. */
    Sex sex();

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

    /** The outfit someone of {@code persona} (a persona id's path) wears: a troop wears its own. */
    static String outfitOf(String persona) {
        if (persona.startsWith(BANDIT_PREFIX)) {
            return BANDIT_OUTFIT;
        }
        return OUTFITS.contains(persona) || troop(persona) ? persona : DEFAULT_OUTFIT;
    }

    /** Every bandit's persona is {@code bandit/<name>} (decision bandidos-e-desvantagem §3.3), and they all wear the bandit's outfit. */
    String BANDIT_PREFIX = "bandit/";
    String BANDIT_OUTFIT = "bandit";

    /** Whether {@code outfit} is a troop's. */
    static boolean troop(String outfit) {
        return TROOP_OUTFIT.matcher(outfit).matches();
    }

    /** How many people are drawn in {@code outfit}. */
    static int looks(String outfit) {
        return troop(outfit) ? TROOP_LOOKS : LOOKS;
    }

    /** Which of the people of {@code outfit} {@code someone} is: the same for them always. */
    static int look(UUID someone, String outfit) {
        return Math.floorMod(look(someone), looks(outfit));
    }

    /**
     * Which of the people of {@code outfit} {@code someone} of {@code sex} is: one of the men (the
     * first half of the looks) or of the women (the rest); any of them when the sex is unknown.
     */
    static int look(UUID someone, Sex sex, String outfit) {
        if (sex == Sex.UNKNOWN) {
            return look(someone, outfit);
        }
        int half = looks(outfit) / 2;
        return (sex == Sex.WOMAN ? half : 0) + Math.floorMod(look(someone), half);
    }
}
