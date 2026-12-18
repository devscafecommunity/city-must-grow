package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What one person likes to be given (decision conversas-e-relacoes): a kind of gift they love, one
 * they like, one they dislike, drawn once from who they are; and the things of their trade, which
 * they always like. What is no gift at all (dirt, stone) is worth nothing and is not taken.
 *
 * @param loved    the kind they love
 * @param liked    the kind they like
 * @param disliked the kind they dislike
 * @param trade    the things of their trade (a farmer's hoe); empty for none
 */
public record Tastes(Kind loved, Kind liked, Kind disliked, Set<ResourceId> trade) {

    /** Kinds of gift. */
    public enum Kind {
        FOOD("bread", "baked_potato", "cooked_beef", "cooked_porkchop", "cooked_chicken", "cooked_mutton", "cooked_rabbit",
                "cooked_cod", "cooked_salmon", "apple", "golden_carrot", "mushroom_stew", "rabbit_stew", "beetroot_soup",
                "carrot", "melon_slice"),
        SWEETS("cake", "cookie", "pumpkin_pie", "honey_bottle", "sweet_berries", "glow_berries", "golden_apple"),
        FLOWERS("dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip",
                "pink_tulip", "oxeye_daisy", "cornflower", "lily_of_the_valley", "sunflower", "lilac", "rose_bush", "peony",
                "torchflower", "pink_petals", "wither_rose"),
        GEMS("emerald", "diamond", "amethyst_shard", "gold_ingot", "lapis_lazuli", "quartz", "gold_nugget"),
        BOOKS("book", "writable_book", "written_book", "enchanted_book", "map", "filled_map");

        private final Set<ResourceId> items;

        Kind(String... items) {
            this.items = Stream.of(items).map(path -> ResourceId.of(ResourceId.DEFAULT_NAMESPACE, path))
                    .collect(Collectors.toUnmodifiableSet());
        }

        public Set<ResourceId> items() {
            return items;
        }
    }

    /** What a gift of the kind they love is worth. */
    public static final int LOVED = 10;
    /** A gift of the kind they like, or of their trade. */
    public static final int LIKED = 5;
    /** Any other gift. */
    public static final int PLAIN = 2;
    /** A gift of the kind they dislike. */
    public static final int DISLIKED = -4;

    /** The things of each trade, by profession id (vanilla's and the mod's own). */
    static final Map<ResourceId, Set<ResourceId>> TRADES = Map.ofEntries(
            trade("farmer", "iron_hoe", "diamond_hoe", "bone_meal", "wheat_seeds"),
            trade("fisherman", "fishing_rod", "cod", "salmon"),
            trade("shepherd", "shears", "white_wool"),
            trade("fletcher", "bow", "crossbow", "arrow", "feather", "flint"),
            trade("librarian", "ink_sac", "feather", "paper"),
            trade("cartographer", "compass", "paper", "spyglass"),
            trade("cleric", "glowstone_dust", "redstone", "rabbit_foot"),
            trade("armorer", "iron_ingot", "iron_chestplate", "shield"),
            trade("weaponsmith", "iron_ingot", "iron_sword", "iron_axe"),
            trade("toolsmith", "iron_ingot", "iron_pickaxe", "iron_shovel"),
            trade("butcher", "porkchop", "beef", "mutton", "chicken"),
            trade("leatherworker", "leather", "rabbit_hide"),
            trade("mason", "clay_ball", "stone_bricks", "quartz_block"),
            // The mod's own trades (decision oficios-proprios).
            own("baker", "wheat", "bread", "sugar", "egg"),
            own("innkeeper", "cooked_beef", "potato", "sweet_berries"),
            own("bard", "note_block", "jukebox", "music_disc_cat"),
            own("hunter", "bow", "arrow", "rabbit_hide"),
            own("beekeeper", "honey_bottle", "honeycomb", "glass_bottle"),
            own("charcoal_burner", "charcoal", "oak_log", "iron_axe"));

    private static Map.Entry<ResourceId, Set<ResourceId>> trade(String profession, String... items) {
        return named(ResourceId.DEFAULT_NAMESPACE, profession, items);
    }

    private static Map.Entry<ResourceId, Set<ResourceId>> own(String profession, String... items) {
        return named("citymustgrow", profession, items);
    }

    private static Map.Entry<ResourceId, Set<ResourceId>> named(String namespace, String profession, String... items) {
        return Map.entry(ResourceId.of(namespace, profession),
                Stream.of(items).map(path -> ResourceId.of(ResourceId.DEFAULT_NAMESPACE, path)).collect(Collectors.toUnmodifiableSet()));
    }

    public Tastes {
        Objects.requireNonNull(loved, "loved");
        Objects.requireNonNull(liked, "liked");
        Objects.requireNonNull(disliked, "disliked");
        trade = Set.copyOf(trade);
        if (loved == liked || loved == disliked || liked == disliked) {
            throw new IllegalArgumentException("three different kinds: " + loved + ", " + liked + ", " + disliked);
        }
    }

    /** The tastes of {@code person}, of {@code profession} (a vanilla profession id; empty for none): always the same. */
    public static Tastes of(InhabitantId person, Optional<ResourceId> profession) {
        var random = SimRandom.seeded(person.value().getMostSignificantBits() ^ person.value().getLeastSignificantBits() * 31);
        var kinds = new ArrayList<>(List.of(Kind.values()));
        var loved = kinds.remove(random.nextInt(kinds.size()));
        var liked = kinds.remove(random.nextInt(kinds.size()));
        var disliked = kinds.remove(random.nextInt(kinds.size()));
        return new Tastes(loved, liked, disliked, profession.map(id -> TRADES.getOrDefault(id, Set.of())).orElse(Set.of()));
    }

    /** The kind of gift {@code item} is; empty for no gift (unless it is of a trade). */
    public static Optional<Kind> kindOf(ResourceId item) {
        return Stream.of(Kind.values()).filter(kind -> kind.items().contains(item)).findFirst();
    }

    /** What {@code item} is worth as a gift to them; 0 for what is no gift, which they do not take. */
    public int worth(ResourceId item) {
        var kind = kindOf(item);
        if (kind.filter(loved::equals).isPresent()) {
            return LOVED;
        }
        if (kind.filter(disliked::equals).isPresent()) {
            return DISLIKED;
        }
        if (kind.filter(liked::equals).isPresent() || trade.contains(item)) {
            return LIKED;
        }
        return kind.isPresent() ? PLAIN : 0;
    }
}
