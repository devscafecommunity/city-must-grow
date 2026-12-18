package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.structure.Brief;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What the structure generator draws for a village (docs/decisions/village-progression.md,
 * section 8): its buildings follow a seed of its own, so two villages of one landscape are not
 * alike; their palette is the landscape's, the richer the higher the village has risen; and a
 * building improved where it stands is the same recipe grown (a bed more, a floor more, better
 * walls), on its own footprint where that is enough.
 *
 * <p>Every answer is the id of a blueprint ({@link StructureRecipe#id}), which the village builds,
 * repairs and remembers like a template's.
 */
public final class VillageDesigns {

    /** How far a building may grow past its lot, a side at a time, when it is improved. */
    private static final int[][] GROWTH = {{0, 0}, {2, 0}, {0, 2}, {2, 2}, {4, 2}, {2, 4}, {4, 4}};

    private VillageDesigns() {
    }

    /**
     * The blueprint the village would raise for {@code type} on new land: a size within what the
     * type allows, by the village's seed for its next lot. Empty for a building that is not
     * generated, or that the generator cannot make.
     */
    public static Optional<ResourceId> fresh(Village village, BuildingType type) {
        return type.generated().flatMap(asked -> Structures.design(new Brief(asked.type(), asked.floors(), asked.beds(),
                asked.minWidth(), asked.maxWidth(), asked.minDepth(), asked.maxDepth(), palette(village), Long.MAX_VALUE,
                seed(village, village.plan().lots().size()))).map(StructureRecipe::id));
    }

    /**
     * A {@code type} as the village would draw it, whatever its seed: what the village weighs the
     * type's cost by ({@link GrowthCosts}). The same for every village of a palette, so it is drawn
     * once; empty for a building that is not generated.
     */
    public static Optional<ResourceId> typical(Village village, BuildingType type) {
        return type.generated().flatMap(asked -> Structures.design(new Brief(asked.type(), asked.floors(), asked.beds(),
                asked.minWidth(), asked.maxWidth(), asked.minDepth(), asked.maxDepth(), palette(village), Long.MAX_VALUE,
                TYPICAL_SEED)).map(StructureRecipe::id));
    }

    /** The seed of {@link #typical}. */
    static final long TYPICAL_SEED = 0x7E1CA1L;

    /**
     * The smallest the village could raise for {@code type}, for land with no room for
     * {@link #fresh}; empty if that is no smaller, or cannot be made.
     */
    public static Optional<ResourceId> smallest(Village village, BuildingType type) {
        return type.generated().flatMap(asked -> {
            // The smallest the type allows, or what the generator builds in this palette if that is more.
            int least = Structures.generator(asked.type()).map(generator -> generator.minSize(palette(village))).orElse(1);
            int wide = Math.min(Math.max(asked.minWidth(), least), asked.maxWidth());
            int deep = Math.min(Math.max(asked.minDepth(), least), asked.maxDepth());
            return Structures.design(new Brief(asked.type(), asked.floors(), asked.beds(), wide, wide, deep, deep,
                    palette(village), Long.MAX_VALUE, seed(village, village.plan().lots().size())));
        }).map(StructureRecipe::id)
                .filter(small -> !fresh(village, type).equals(Optional.of(small)));
    }

    /**
     * What the building on {@code old} may become as a {@code type}, the likeliest first: the same
     * recipe grown on its own footprint (a building the generator drew keeps its seed, so its box
     * and its door stay; any other is drawn anew for its lot), then on footprints two and four
     * wider. Only those the generator can make; empty for a type that is not generated.
     */
    public static List<ResourceId> grown(Village village, BuildingType type, Lot old, ResourceId oldBlueprint) {
        var asked = type.generated();
        var generator = asked.flatMap(found -> Structures.generator(found.type()));
        if (asked.isEmpty() || generator.isEmpty()) {
            return List.of();
        }
        var stood = StructureRecipe.read(Look.template(oldBlueprint)).filter(recipe -> recipe.type().equals(asked.get().type())
                && recipe.version() == generator.get().version());
        long seed = stood.map(StructureRecipe::seed).orElseGet(() -> seed(village,
                old.origin().x() * 73_856_093L ^ old.origin().z() * 83_492_791L));
        int width = stood.map(StructureRecipe::width).orElse(old.width());
        int depth = stood.map(StructureRecipe::depth).orElse(old.depth());
        var designs = new ArrayList<ResourceId>();
        // Never under what the generator builds in the village's palette (a sloped roof wants room for its eaves).
        int least = generator.get().minSize(palette(village));
        int leastWide = Math.min(Math.max(asked.get().minWidth(), least), asked.get().maxWidth());
        int leastDeep = Math.min(Math.max(asked.get().minDepth(), least), asked.get().maxDepth());
        for (var more : GROWTH) {
            int wide = Math.clamp(width + more[0], leastWide, asked.get().maxWidth());
            int deep = Math.clamp(depth + more[1], leastDeep, asked.get().maxDepth());
            var recipe = new StructureRecipe(asked.get().type(), generator.get().version(), wide, deep, asked.get().floors(),
                    asked.get().beds(), palette(village), seed);
            if (!designs.contains(recipe.id()) && Structures.emit(recipe).isPresent()) {
                designs.add(recipe.id());
            }
        }
        return List.copyOf(designs);
    }

    /** The palette the village builds in now. */
    public static String palette(Village village) {
        return Palettes.forVillage(village.site().landscape(), village.level());
    }

    /** A seed of the village's own for one of its buildings. */
    private static long seed(Village village, long building) {
        var id = village.id().value();
        return SimRandom.seeded(id.getMostSignificantBits() ^ id.getLeastSignificantBits()).fork(building).nextLong();
    }
}
