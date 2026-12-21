package com.devscafe.citymustgrow.core.weapon;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Everything weapons are made of (families, parts, materials, qualities) and the rules that turn a
 * recipe into a weapon (decision forja-e-armas, section 2):
 * <ul>
 * <li>parts fit by family and by tags: a heavy head asks a two-handed shaft;</li>
 * <li>mass is the sum of the parts, the metal ones weighed by the material;</li>
 * <li>the point of balance comes from the parts' masses and places; the further out it sits, the
 * slower the weapon (and the harder a cut or a blow lands): this is what a pommel is for;</li>
 * <li>each family has historical mass limits, and what falls outside is refused;</li>
 * <li>the maker's variation moves length and mass a little, always the same for the same seed.</li>
 * </ul>
 * Immutable; {@link #refusals} says why a combination is refused.
 */
public final class Armoury {

    /** The most the maker's hand moves a length or a mass: 7.5% either way. */
    public static final double VARIATION = 0.075;
    /** A weapon this long reaches as far as the bare arm; each metre more adds a block. */
    public static final double PLAIN_REACH_CM = 95;
    public static final double MIN_REACH = -0.5;
    public static final double MAX_REACH = 2.5;
    /** The most balance takes from, or gives to, the speed. */
    public static final double MAX_BALANCE_SWAY = 0.25;
    /** The share of the speed lost to a far balance that comes back as damage, for cuts and blows. */
    public static final double FORWARD_WEIGHT_DAMAGE = 0.5;
    /** Where a tapering blade's or head's weight sits, as a share of its length from its base. */
    private static final double HEAD_CENTRE = 0.32;
    private static final double POMMEL_LENGTH_SHARE = 0.5;

    public static final Armoury EMPTY = new Armoury(List.of(), List.of(), List.of(), List.of());

    private final Map<String, Family> families = new TreeMap<>();
    private final Map<String, Part> parts = new TreeMap<>();
    private final Map<String, Material> materials = new TreeMap<>();
    private final Map<String, Quality> qualities = new TreeMap<>();

    public Armoury(Collection<Family> families, Collection<Part> parts, Collection<Material> materials,
                   Collection<Quality> qualities) {
        families.forEach(family -> this.families.put(family.id(), family));
        parts.forEach(part -> this.parts.put(part.id(), part));
        materials.forEach(material -> this.materials.put(material.id(), material));
        qualities.forEach(quality -> this.qualities.put(quality.id(), quality));
    }

    public Collection<Family> families() {
        return Collections.unmodifiableCollection(families.values());
    }

    public Collection<Part> parts() {
        return Collections.unmodifiableCollection(parts.values());
    }

    public Collection<Material> materials() {
        return Collections.unmodifiableCollection(materials.values());
    }

    public Collection<Quality> qualities() {
        return Collections.unmodifiableCollection(qualities.values());
    }

    public Optional<Family> family(String id) {
        return Optional.ofNullable(families.get(id));
    }

    public Optional<Part> part(String id) {
        return Optional.ofNullable(parts.get(id));
    }

    public Optional<Material> material(String id) {
        return Optional.ofNullable(materials.get(id));
    }

    public Optional<Quality> quality(String id) {
        return Optional.ofNullable(qualities.get(id));
    }

    /** The parts of {@code slot} that name {@code family} (or any family), by id. */
    public List<Part> partsFor(String family, Slot slot) {
        return parts.values().stream().filter(part -> part.slot() == slot && part.fits(family)).toList();
    }

    public boolean isEmpty() {
        return families.isEmpty();
    }

    /** Why {@code recipe} is not a weapon; empty when it is one. */
    public List<Refusal> refusals(WeaponRecipe recipe) {
        var refused = new ArrayList<Refusal>();
        var family = families.get(recipe.family());
        if (family == null) {
            refused.add(new Refusal(Refusal.Reason.UNKNOWN_FAMILY, recipe.family()));
        }
        var material = materials.get(recipe.material());
        if (material == null) {
            refused.add(new Refusal(Refusal.Reason.UNKNOWN_MATERIAL, recipe.material()));
        }
        if (!qualities.containsKey(recipe.quality())) {
            refused.add(new Refusal(Refusal.Reason.UNKNOWN_QUALITY, recipe.quality()));
        }
        if (family == null) {
            return refused;
        }
        var chosen = new ArrayList<Part>();
        for (var slot : Slot.values()) {
            var id = recipe.part(slot);
            if (id.isEmpty()) {
                if (family.slots().contains(slot)) {
                    refused.add(new Refusal(Refusal.Reason.MISSING_PART, "a " + family.id() + " needs a " + slot.key()));
                }
                continue;
            }
            if (!family.slots().contains(slot)) {
                refused.add(new Refusal(Refusal.Reason.SLOT_NOT_IN_FAMILY, "a " + family.id() + " has no " + slot.key()));
                continue;
            }
            var part = parts.get(id.get());
            if (part == null) {
                refused.add(new Refusal(Refusal.Reason.UNKNOWN_PART, id.get()));
            } else if (part.slot() != slot) {
                refused.add(new Refusal(Refusal.Reason.WRONG_SLOT, part.id() + " is a " + part.slot().key() + ", not a " + slot.key()));
            } else if (!part.fits(family.id())) {
                refused.add(new Refusal(Refusal.Reason.PART_NOT_FOR_FAMILY, part.id() + " does not go on a " + family.id()));
            } else {
                chosen.add(part);
            }
        }
        if (!refused.isEmpty() || material == null) {
            return refused;
        }
        var tags = new TreeSet<String>();
        chosen.forEach(part -> tags.addAll(part.tags()));
        for (var part : chosen) {
            for (var tag : part.requires()) {
                if (!tags.contains(tag)) {
                    refused.add(new Refusal(Refusal.Reason.MISSING_TAG, part.id() + " needs a part that is " + tag));
                }
            }
        }
        if (chosen.stream().noneMatch(part -> part.slot() == Slot.HEAD && part.damage().isPresent())) {
            refused.add(new Refusal(Refusal.Reason.NO_DAMAGE_KIND, "the head gives no kind of damage"));
        }
        int mass = mass(chosen, material, 1.0);
        if (mass < family.minMassGrams()) {
            refused.add(new Refusal(Refusal.Reason.TOO_LIGHT, mass + " g is under the " + family.minMassGrams() + " g of a "
                    + family.id()));
        } else if (mass > family.maxMassGrams()) {
            refused.add(new Refusal(Refusal.Reason.TOO_HEAVY, mass + " g is over the " + family.maxMassGrams() + " g of a "
                    + family.id()));
        }
        return refused;
    }

    public boolean valid(WeaponRecipe recipe) {
        return refusals(recipe).isEmpty();
    }

    /** What {@code recipe} comes to, if it is a weapon. */
    public Optional<WeaponStats> stats(WeaponRecipe recipe) {
        if (!valid(recipe)) {
            return Optional.empty();
        }
        var family = families.get(recipe.family());
        var material = materials.get(recipe.material());
        var quality = qualities.get(recipe.quality());
        var head = parts.get(recipe.partOrNone(Slot.HEAD));
        var grip = parts.get(recipe.partOrNone(Slot.GRIP));
        var guard = parts.get(recipe.partOrNone(Slot.GUARD));
        var pommel = parts.get(recipe.partOrNone(Slot.POMMEL));
        double longer = sway(recipe.variation(), 0x4c454e);
        double heavier = sway(recipe.variation(), 0x4d4153);

        double headLength = head.lengthCm() * longer;
        double gripLength = grip.lengthCm();
        double headMass = head.massGrams() * material.massFactor() * heavier;
        double gripMass = grip.massGrams();
        double guardMass = guard == null ? 0 : guard.massGrams() * material.massFactor();
        double pommelMass = pommel == null ? 0 : pommel.massGrams() * material.massFactor();
        double total = headMass + gripMass + guardMass + pommelMass;

        // Places along the weapon, in cm from where it is held (the guard, or the leading hand).
        double length;
        double moment;
        if (family.guarded()) {
            double pommelLength = pommel == null ? 0 : pommel.lengthCm();
            length = pommelLength + gripLength + headLength;
            moment = headMass * headLength * HEAD_CENTRE
                    - gripMass * gripLength / 2
                    - pommelMass * (gripLength + pommelLength * POMMEL_LENGTH_SHARE);
        } else {
            double held = gripLength * family.hand();
            double headAt = family.headExtends() ? gripLength + headLength * HEAD_CENTRE : gripLength - headLength / 2;
            length = family.headExtends() ? gripLength + headLength : gripLength;
            moment = headMass * (headAt - held) + gripMass * (gripLength / 2 - held)
                    - pommelMass * held;
        }
        double balance = moment / total;

        double slower = clamp((balance - family.balanceCm()) * family.balancePenalty(), -MAX_BALANCE_SWAY, MAX_BALANCE_SWAY);
        double speed = family.speed() * quality.speed() * (1 - slower);
        double damage = family.damage() * material.hardness() * quality.damage();
        for (var part : new Part[]{head, grip, guard, pommel}) {
            if (part != null) {
                speed *= part.speedMultiplier();
                damage *= part.damageMultiplier();
            }
        }
        var kind = head.damage().orElseThrow();
        if (kind == DamageKind.BLUNT) {
            damage *= HitRules.DEFAULTS.bluntDamage();
        }
        if (kind != DamageKind.PIERCE) {
            damage *= 1 + slower * FORWARD_WEIGHT_DAMAGE;
        }
        double reach = clamp((length - PLAIN_REACH_CM) / 100.0, MIN_REACH, MAX_REACH);
        int durability = Math.max(1, (int) Math.round(family.durability() * material.durability() * quality.durability()));
        return Optional.of(new WeaponStats(round(damage, 10), round(speed, 100), round(reach, 100), (int) Math.round(total),
                (int) Math.round(length), round(balance, 10), durability, kind, family.hold()));
    }

    /** Every tag the recipe's parts carry. */
    public TreeSet<String> tags(WeaponRecipe recipe) {
        var tags = new TreeSet<String>();
        recipe.parts().values().forEach(id -> part(id).ifPresent(part -> tags.addAll(part.tags())));
        return tags;
    }

    /** Every valid combination of parts of {@code family} in {@code material} and {@code quality}, in a fixed order. */
    public List<WeaponRecipe> combinations(String family, String material, String quality) {
        var of = families.get(family);
        if (of == null) {
            return List.of();
        }
        var found = new ArrayList<WeaponRecipe>();
        for (var head : choices(of, Slot.HEAD)) {
            for (var guard : choices(of, Slot.GUARD)) {
                for (var grip : choices(of, Slot.GRIP)) {
                    for (var pommel : choices(of, Slot.POMMEL)) {
                        var recipe = WeaponRecipe.of(family, head, guard, grip, pommel, material, quality, "", 0);
                        if (valid(recipe)) {
                            found.add(recipe);
                        }
                    }
                }
            }
        }
        return found;
    }

    /** One valid weapon of {@code family} in {@code material}, always the same: the {@code pick}-th of its combinations. */
    public Optional<WeaponRecipe> sample(String family, String material, String quality, int pick) {
        var all = combinations(family, material, quality);
        return all.isEmpty() ? Optional.empty() : Optional.of(all.get(Math.floorMod(pick, all.size())));
    }

    private List<String> choices(Family family, Slot slot) {
        if (!family.slots().contains(slot)) {
            return List.of("");
        }
        return partsFor(family.id(), slot).stream().map(Part::id).toList();
    }

    private static int mass(List<Part> chosen, Material material, double heavier) {
        double total = 0;
        for (var part : chosen) {
            total += part.metal() ? part.massGrams() * material.massFactor() * (part.slot() == Slot.HEAD ? heavier : 1) : part.massGrams();
        }
        return (int) Math.round(total);
    }

    /** The maker's hand: a factor within {@link #VARIATION} of one, the same for the same seed; none for seed 0. */
    static double sway(long seed, long salt) {
        if (seed == 0) {
            return 1.0;
        }
        long z = seed * 0x9E3779B97F4A7C15L + salt;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        double unit = (z >>> 11) / (double) (1L << 53);
        return 1 + (unit * 2 - 1) * VARIATION;
    }

    private static double clamp(double value, double low, double high) {
        return Math.max(low, Math.min(high, value));
    }

    private static double round(double value, int steps) {
        return Math.round(value * steps) / (double) steps;
    }
}
