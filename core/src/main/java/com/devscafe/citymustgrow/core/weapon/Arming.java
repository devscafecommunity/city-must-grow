package com.devscafe.citymustgrow.core.weapon;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a troop's equipment asks for instead of an item (decision {@code forja-e-armas} §7): a weapon
 * of a family in a material and a quality. Its parts are not said: each soldier gets its own, picked
 * from its seed among the valid combinations, so two soldiers of one troop hold different weapons of
 * the same kind.
 */
public record Arming(String family, String material, String quality) {

    public Arming {
        Objects.requireNonNull(family, "family");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(quality, "quality");
    }

    /** What a finished weapon answers to. */
    public static Arming of(WeaponRecipe recipe) {
        return new Arming(recipe.family(), recipe.material(), recipe.quality());
    }

    /** Whether {@code recipe} is a weapon of this family and material; the quality is whatever the smith got. */
    public boolean servedBy(WeaponRecipe recipe) {
        return family.equals(recipe.family()) && material.equals(recipe.material());
    }

    /** Why {@code armoury} cannot arm anyone with this; empty when at least one combination is valid. */
    public List<String> problems(Armoury armoury) {
        if (armoury.family(family).isEmpty()) {
            return List.of("no weapon family " + family);
        }
        if (armoury.material(material).isEmpty()) {
            return List.of("no weapon material " + material);
        }
        if (armoury.quality(quality).isEmpty()) {
            return List.of("no weapon quality " + quality);
        }
        if (armoury.combinations(family, material, quality).isEmpty()) {
            return List.of("no valid " + family + " in " + material);
        }
        return List.of();
    }

    /**
     * The weapon of the soldier with {@code seed}: always the same for the same seed, with a part of
     * {@code preferred} (a culture's taste) in every slot where a valid combination has one.
     */
    public Optional<WeaponRecipe> recipe(Armoury armoury, long seed, List<String> preferred) {
        var all = armoury.combinations(family, material, quality);
        if (all.isEmpty()) {
            return Optional.empty();
        }
        int best = 0;
        for (var recipe : all) {
            best = Math.max(best, liked(recipe, preferred));
        }
        int wanted = best;
        var liked = all.stream().filter(recipe -> liked(recipe, preferred) == wanted).toList();
        long mixed = seed * 0x9E3779B97F4A7C15L;
        mixed ^= mixed >>> 29;
        return Optional.of(liked.get((int) Math.floorMod(mixed, (long) liked.size())).withVariation(seed));
    }

    public Optional<WeaponRecipe> recipe(Armoury armoury, long seed) {
        return recipe(armoury, seed, List.of());
    }

    private static int liked(WeaponRecipe recipe, List<String> preferred) {
        int count = 0;
        for (var part : recipe.parts().values()) {
            if (preferred.contains(part)) {
                count++;
            }
        }
        return count;
    }
}
