package com.devscafe.citymustgrow.core.weapon;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The rules of the forge (decision forja-e-armas, section 4): what each part takes to forge, what
 * each metal item is, and how the way a piece was worked becomes its quality. Pure: the stations
 * only keep the {@link Work record} of what was done and ask here.
 *
 * @param gramsPerUnit   the iron one bloom or ingot gives
 * @param gramsPerBlow   the iron one good blow shapes
 * @param minBlows       the fewest blows any part takes
 * @param maxBlows       the most
 * @param overrides      parts whose blows and metal are said outright
 * @param metals         what each metal item is made of (item id to material id)
 * @param grindSweetFrom the first pass of the grindstone that gives a keen edge
 * @param grindSweetTo   the last one; beyond it the edge is ground thin
 */
public record Forging(int gramsPerUnit, int gramsPerBlow, int minBlows, int maxBlows, Map<String, Need> overrides,
                      Map<String, String> metals, int grindSweetFrom, int grindSweetTo) {

    /** Qualities from worst to best. */
    public static final List<String> LADDER = List.of("cracked", "rusty", "common", "balanced", "tempered", "masterwork");
    /** The share of a piece's quality that is the smith's doing; the rest is the metal's. */
    public static final double PROCESS_SHARE = 2.0 / 3.0;
    /** Cold blows that crack a piece whatever else was done. */
    public static final int CRACKING_FLAWS = 4;
    /** How much the head counts for the assembled weapon's quality, against 1 for each other part. */
    public static final int HEAD_WEIGHT = 3;

    public static final Forging DEFAULTS = new Forging(450, 55, 4, 16, Map.of(), Map.of(), 6, 10);

    /** What forging a part takes: good blows, and units of metal (blooms or ingots). */
    public record Need(int blows, int metal) {
        public Need {
            if (blows <= 0 || metal <= 0) {
                throw new IllegalArgumentException("a forged part needs blows and metal");
            }
        }
    }

    /** How the piece was hardened. */
    public enum Quench {
        NONE, TOO_COLD, RIGHT, TOO_HOT;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** What quenching at this heat is. Cold metal is not quenched at all. */
        public static Quench at(Heat.Band band) {
            return switch (band) {
                case WHITE -> TOO_HOT;
                case RED -> RIGHT;
                case WARM -> TOO_COLD;
                case COLD -> NONE;
            };
        }
    }

    /** The state of an edge on the grindstone. */
    public enum Edge {
        DULL, KEEN, THIN;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * What was done to a piece.
     *
     * @param hotBlows  blows struck while it was workable
     * @param coldBlows blows struck cold: flaws
     * @param grinding  passes on the grindstone
     */
    public record Work(int hotBlows, int coldBlows, Quench quench, int grinding) {

        public static final Work NONE = new Work(0, 0, Quench.NONE, 0);

        public Work {
            hotBlows = Math.max(0, hotBlows);
            coldBlows = Math.max(0, coldBlows);
            grinding = Math.max(0, grinding);
        }

        public Work blow(boolean hot) {
            return hot ? new Work(hotBlows + 1, coldBlows, quench, grinding) : new Work(hotBlows, coldBlows + 1, quench, grinding);
        }

        public Work quenched(Quench how) {
            return new Work(hotBlows, coldBlows, how, grinding);
        }

        public Work ground() {
            return new Work(hotBlows, coldBlows, quench, grinding + 1);
        }
    }

    public Forging {
        overrides = java.util.Collections.unmodifiableMap(new TreeMap<>(overrides));
        metals = java.util.Collections.unmodifiableMap(new TreeMap<>(metals));
        if (gramsPerUnit <= 0 || gramsPerBlow <= 0 || minBlows <= 0 || maxBlows < minBlows || grindSweetFrom <= 0
                || grindSweetTo < grindSweetFrom) {
            throw new IllegalArgumentException("forging rules need positive numbers");
        }
    }

    /** Whether the part is forged (metal: heads, guards, pommels) rather than made of wood and leather. */
    public boolean forgeable(Part part) {
        return part.metal();
    }

    /** What forging {@code part} takes; empty for a part that is not forged. */
    public Optional<Need> need(Part part) {
        if (!forgeable(part)) {
            return Optional.empty();
        }
        var said = overrides.get(part.id());
        if (said != null) {
            return Optional.of(said);
        }
        int blows = Math.max(minBlows, Math.min(maxBlows, (int) Math.ceil(part.massGrams() / (double) gramsPerBlow)));
        int metal = Math.max(1, (int) Math.ceil(part.massGrams() / (double) gramsPerUnit));
        return Optional.of(new Need(blows, metal));
    }

    /** The parts {@code metal} units can become, in the armoury's order: the anvil's templates. */
    public List<Part> templates(Armoury armoury, int metal) {
        var fit = new ArrayList<Part>();
        for (var part : armoury.parts()) {
            var need = need(part);
            if (need.isPresent() && need.get().metal() <= metal) {
                fit.add(part);
            }
        }
        return fit;
    }

    /** The material of a metal item, if it is one the forge works. */
    public Optional<String> material(String item) {
        return Optional.ofNullable(metals.get(item));
    }

    /** Whether the part takes an edge on the grindstone. */
    public static boolean edged(Part part) {
        return part.slot() == Slot.HEAD && part.damage().isPresent() && part.damage().get() != DamageKind.BLUNT;
    }

    public Edge edge(int grinding) {
        return grinding < grindSweetFrom ? Edge.DULL : grinding <= grindSweetTo ? Edge.KEEN : Edge.THIN;
    }

    /** How well the smith did, from 0 to 1. */
    public double process(Work work, boolean edged) {
        int blows = work.hotBlows() + work.coldBlows();
        double hammer = blows == 0 ? 0.5 : work.hotBlows() / (double) blows;
        double quench = switch (work.quench()) {
            case RIGHT -> 1.0;
            case NONE -> 0.5;
            case TOO_COLD -> 0.35;
            case TOO_HOT -> 0.1;
        };
        if (!edged) {
            return 0.6 * hammer + 0.4 * quench;
        }
        double edge = switch (edge(work.grinding())) {
            case KEEN -> 1.0;
            case DULL -> work.grinding() == 0 ? 0.4 : 0.4 + 0.6 * work.grinding() / grindSweetFrom;
            case THIN -> 0.3;
        };
        return 0.5 * hammer + 0.3 * quench + 0.2 * edge;
    }

    /** What the metal brings, from 0 (the poorest iron) to 1 (the best steel), by its hardness. */
    public static double metal(Material material) {
        return Math.max(0, Math.min(1, (material.hardness() - 0.85) / 0.25));
    }

    /** The whole score: two thirds the process, one third the material. */
    public double score(Work work, Material material, boolean edged) {
        return PROCESS_SHARE * process(work, edged) + (1 - PROCESS_SHARE) * metal(material);
    }

    /**
     * The quality a piece comes to. Too many cold blows, or a white-hot quench on a flawed piece,
     * crack it; a piece that was never hardened right is at best balanced.
     */
    public String quality(Work work, Material material, boolean edged) {
        if (work.coldBlows() >= CRACKING_FLAWS || (work.quench() == Quench.TOO_HOT && work.coldBlows() > 0)) {
            return "cracked";
        }
        double score = score(work, material, edged);
        String quality = score < 0.38 ? "cracked" : score < 0.66 ? "common" : score < 0.78 ? "balanced"
                : score < 0.9 ? "tempered" : "masterwork";
        if (work.quench() != Quench.RIGHT && LADDER.indexOf(quality) > LADDER.indexOf("balanced")) {
            return "balanced";
        }
        return quality;
    }

    /**
     * The quality of a weapon from its parts' ({@code HEAD} first counts {@link #HEAD_WEIGHT} times):
     * the weighted mean of their places on the ladder, rounded down. A cracked head is a cracked weapon.
     */
    public static String assembled(Map<Slot, String> qualities) {
        int sum = 0;
        int weight = 0;
        for (var each : qualities.entrySet()) {
            int rank = Math.max(0, LADDER.indexOf(each.getValue()));
            int counts = each.getKey() == Slot.HEAD ? HEAD_WEIGHT : 1;
            sum += rank * counts;
            weight += counts;
        }
        if (weight == 0) {
            return "common";
        }
        if ("cracked".equals(qualities.get(Slot.HEAD))) {
            return "cracked";
        }
        return LADDER.get(sum / weight);
    }

    /**
     * Whether every family can be had whole: each of its slots has a part that is forged or that
     * {@code crafted} (the parts made by plain recipes) holds. Returns what is missing.
     */
    public List<String> unobtainable(Armoury armoury, java.util.Collection<String> crafted) {
        var missing = new ArrayList<String>();
        for (var family : armoury.families()) {
            for (var slot : family.slots()) {
                boolean had = false;
                for (var part : armoury.partsFor(family.id(), slot)) {
                    had |= forgeable(part) || crafted.contains(part.id());
                }
                if (!had) {
                    missing.add(family.id() + "/" + slot.key());
                }
            }
        }
        return missing;
    }
}
