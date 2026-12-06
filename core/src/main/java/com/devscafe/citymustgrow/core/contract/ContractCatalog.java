package com.devscafe.citymustgrow.core.contract;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.ToIntFunction;

/**
 * Who makes what a contract hands out (R1.23): the goods vanilla villagers sell, each with the
 * profession and the level at which a villager first offers it. A contract can buy such a good only
 * while the village has a living, employed villager of that profession at that level or higher, and
 * only once the contract itself has reached that level by trading. Goods no villager sells (gold,
 * stone) are the market's plain goods: any contract trades them at level 1, and learns nothing from
 * them. Selling to the village is never gated: it is the market buying, not a craftsman making.
 *
 * <p>Only plain items, as the village's stock holds them: what vanilla villagers sell enchanted
 * (diamond armour, an iron sword) is the plain item here, and better items stay with the vanilla
 * trades (R1.39) and the requests (R1.35).
 */
public final class ContractCatalog {

    /** A good a villager of {@code profession} sells from {@code tier} on. */
    public record Entry(ResourceId good, ResourceId profession, int tier) {

        public Entry {
            Objects.requireNonNull(good, "good");
            Objects.requireNonNull(profession, "profession");
            if (tier < ContractLevel.MIN || tier > ContractLevel.MAX) {
                throw new IllegalArgumentException("tier must be 1 to 5: " + tier);
            }
        }
    }

    /** Why a contract may not trade its good today. */
    public enum Refusal {
        /** No living, employed villager of the profession at the good's level. */
        NO_CRAFTSMAN,
        /** The craftsman is there, but the contract has not reached the good's level yet. */
        LEVEL_TOO_LOW
    }

    /**
     * What the catalog says about a contract's good: whether it may trade it, at which level it works,
     * how far its craftsman lets it grow, and the entry that decided (empty for a plain good).
     */
    public record Gate(Optional<Refusal> refusal, int working, int cap, Optional<Entry> entry) {

        public boolean open() {
            return refusal.isEmpty();
        }

        /** The good's level, 1 for a plain good. */
        public int tier() {
            return entry.map(Entry::tier).orElse(ContractLevel.MIN);
        }
    }

    public static final ContractCatalog VANILLA = new ContractCatalog(vanilla());

    private final TreeMap<ResourceId, List<Entry>> byGood = new TreeMap<>();

    public ContractCatalog(List<Entry> entries) {
        for (var entry : entries) {
            byGood.computeIfAbsent(entry.good(), good -> new ArrayList<>()).add(entry);
        }
        byGood.values().forEach(list -> list.sort(Comparator.comparingInt(Entry::tier).thenComparing(Entry::profession)));
    }

    /** Every villager offer of {@code good}, the lowest level first; empty for a plain good. */
    public List<Entry> entries(ResourceId good) {
        return List.copyOf(byGood.getOrDefault(good, List.of()));
    }

    /**
     * Whether a contract with {@code xp} may buy {@code good}, given the best level among the
     * village's villagers of each profession ({@code craftsman}, 0 when there is none).
     */
    public Gate gate(ResourceId good, long xp, ToIntFunction<ResourceId> craftsman) {
        var offers = byGood.get(good);
        if (offers == null) {
            return new Gate(Optional.empty(), ContractLevel.MIN, ContractLevel.MIN, Optional.empty());
        }
        int own = ContractLevel.of(xp);
        Optional<Entry> open = Optional.empty();
        int openCap = 0;
        Optional<Entry> taught = Optional.empty();
        int taughtCap = 0;
        for (var entry : offers) {
            int cap = Math.min(ContractLevel.MAX, craftsman.applyAsInt(entry.profession()));
            if (cap < entry.tier()) {
                continue;
            }
            // Of the craftsmen who could teach it, the best one: the contract grows under them.
            if (own >= entry.tier() && cap > openCap) {
                openCap = cap;
                open = Optional.of(entry);
            } else if (own < entry.tier() && cap > taughtCap) {
                taughtCap = cap;
                taught = Optional.of(entry);
            }
        }
        if (open.isPresent()) {
            return new Gate(Optional.empty(), ContractLevel.working(xp, openCap), openCap, open);
        }
        if (taught.isPresent()) {
            return new Gate(Optional.of(Refusal.LEVEL_TOO_LOW), ContractLevel.working(xp, taughtCap), taughtCap, taught);
        }
        return new Gate(Optional.of(Refusal.NO_CRAFTSMAN), ContractLevel.MIN, 0, Optional.of(offers.get(0)));
    }

    private static List<Entry> vanilla() {
        var list = new ArrayList<Entry>();
        var sells = new TreeMap<String, Map<Integer, List<String>>>();
        sells.put("armorer", Map.of(
                1, List.of("iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots"),
                2, List.of("bell", "chainmail_boots", "chainmail_leggings"),
                3, List.of("chainmail_helmet", "chainmail_chestplate", "shield"),
                4, List.of("diamond_leggings", "diamond_boots"),
                5, List.of("diamond_helmet", "diamond_chestplate")));
        sells.put("butcher", Map.of(
                1, List.of("rabbit_stew"),
                2, List.of("cooked_porkchop", "cooked_chicken")));
        sells.put("cartographer", Map.of(
                1, List.of("map"),
                4, List.of("item_frame"),
                5, List.of("globe_banner_pattern")));
        sells.put("cleric", Map.of(
                1, List.of("redstone"),
                2, List.of("lapis_lazuli"),
                3, List.of("glowstone"),
                4, List.of("ender_pearl"),
                5, List.of("experience_bottle")));
        sells.put("farmer", Map.of(
                1, List.of("bread"),
                2, List.of("pumpkin_pie", "apple"),
                3, List.of("cookie"),
                4, List.of("cake"),
                5, List.of("golden_carrot", "glistering_melon_slice")));
        sells.put("fisherman", Map.of(
                1, List.of("cod_bucket", "cooked_cod"),
                2, List.of("cooked_salmon", "campfire"),
                3, List.of("fishing_rod")));
        sells.put("fletcher", Map.of(
                1, List.of("arrow", "flint"),
                2, List.of("bow"),
                3, List.of("crossbow")));
        sells.put("leatherworker", Map.of(
                1, List.of("leather_leggings", "leather_chestplate"),
                2, List.of("leather_helmet", "leather_boots"),
                4, List.of("leather_horse_armor"),
                5, List.of("saddle")));
        sells.put("librarian", Map.of(
                1, List.of("bookshelf"),
                2, List.of("lantern"),
                3, List.of("glass"),
                4, List.of("clock", "compass"),
                5, List.of("name_tag")));
        sells.put("mason", Map.of(
                1, List.of("brick"),
                2, List.of("chiseled_stone_bricks"),
                3, List.of("polished_andesite", "polished_diorite", "polished_granite", "dripstone_block"),
                5, List.of("quartz_pillar", "quartz_block")));
        sells.put("shepherd", Map.of(
                1, List.of("shears"),
                2, List.of("white_wool"),
                3, List.of("white_bed"),
                5, List.of("painting")));
        sells.put("toolsmith", Map.of(
                1, List.of("stone_axe", "stone_shovel", "stone_pickaxe", "stone_hoe"),
                2, List.of("bell"),
                3, List.of("iron_axe", "iron_shovel", "iron_pickaxe", "diamond_hoe"),
                4, List.of("diamond_axe", "diamond_shovel"),
                5, List.of("diamond_pickaxe")));
        sells.put("weaponsmith", Map.of(
                1, List.of("iron_axe", "iron_sword"),
                2, List.of("bell"),
                4, List.of("diamond_axe"),
                5, List.of("diamond_sword")));
        sells.forEach((profession, tiers) -> new TreeMap<>(tiers).forEach((tier, goods) -> goods.forEach(good ->
                list.add(new Entry(ResourceId.parse(good), ResourceId.parse(profession), tier)))));
        return List.copyOf(list);
    }
}
