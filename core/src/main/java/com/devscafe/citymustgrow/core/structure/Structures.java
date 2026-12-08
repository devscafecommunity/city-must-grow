package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Optional;

/**
 * The generators there are, and the two ways into them: {@link #design} answers a village's
 * {@link Brief} with a recipe that works, and {@link #emit} raises a recipe's blueprint again,
 * whenever it is asked for by its id.
 */
public final class Structures {

    /** How many seeds a brief is tried with before it is given up. */
    public static final int ATTEMPTS = 3;

    private static final List<StructureGenerator> GENERATORS = List.of(new HouseGenerator());

    private Structures() {
    }

    public static Optional<StructureGenerator> generator(String type) {
        return GENERATORS.stream().filter(generator -> generator.type().equals(type)).findFirst();
    }

    /** What the recipe's generator makes of it. */
    public static Outcome generate(StructureRecipe recipe) {
        return generator(recipe.type())
                .map(generator -> generator.generate(recipe))
                .orElseGet(() -> new Outcome.Inviable(Phase.PROGRAM, "no generator for " + recipe.type()));
    }

    /** The blueprint of a recipe; empty if the recipe gives no structure. */
    public static Optional<Emission> emit(StructureRecipe recipe) {
        return generate(recipe) instanceof Outcome.Built built
                ? Palettes.find(recipe.palette()).map(palette -> Emission.of(built.plan(), palette))
                : Optional.empty();
    }

    /** The blueprint a generated id stands for; empty for any other id. */
    public static Optional<Emission> emit(ResourceId id) {
        return StructureRecipe.read(id).flatMap(Structures::emit);
    }

    /**
     * A recipe for the brief: a size within its bounds and a seed, tried up to {@link #ATTEMPTS}
     * times, the first that gives a sound structure within the brief's materials. Each try is drawn
     * from the brief's seed, so the same brief always gets the same recipe.
     */
    public static Optional<StructureRecipe> design(Brief brief) {
        var generator = generator(brief.type());
        if (generator.isEmpty() || brief.beds() != 1) {
            // One bed is all a house holds yet; more come with its rooms.
            return Optional.empty();
        }
        int minWidth = Math.max(brief.minWidth(), generator.get().minSize());
        int maxWidth = Math.min(brief.maxWidth(), generator.get().maxSize());
        int minDepth = Math.max(brief.minDepth(), generator.get().minSize());
        int maxDepth = Math.min(brief.maxDepth(), generator.get().maxSize());
        if (minWidth > maxWidth || minDepth > maxDepth) {
            return Optional.empty();
        }
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            var random = Phase.PROGRAM.random(brief.seed()).fork(attempt);
            var recipe = new StructureRecipe(brief.type(), generator.get().version(),
                    minWidth + random.nextInt(maxWidth - minWidth + 1), minDepth + random.nextInt(maxDepth - minDepth + 1),
                    brief.palette(), random.nextLong());
            var emitted = emit(recipe);
            if (emitted.isPresent() && emitted.get().blueprint().bill().values().stream()
                    .allMatch(amount -> amount <= brief.maxPerMaterial())) {
                return Optional.of(recipe);
            }
        }
        return Optional.empty();
    }
}
