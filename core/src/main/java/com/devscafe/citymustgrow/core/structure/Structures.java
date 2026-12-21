package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The generators there are, and the two ways into them: {@link #design} answers a village's
 * {@link Brief} with a recipe that works, and {@link #emit} raises a recipe's blueprint again,
 * whenever it is asked for by its id.
 */
public final class Structures {

    /** How many seeds a brief is tried with before it is given up. */
    public static final int ATTEMPTS = 3;

    private static final List<StructureGenerator> GENERATORS = java.util.stream.Stream.concat(java.util.stream.Stream.of(
            new HouseGenerator(),
            new WatchtowerGenerator(),
            new StorehouseGenerator(),
            new GarrisonGenerator(),
            new ChurchGenerator(),
            new HallGenerator(),
            new WallTowerGenerator(),
            new GatehouseGenerator(),
            new BridgeGenerator(),
            new FarmGenerator(),
            new WellGenerator(),
            new MarketGenerator(),
            new TavernGenerator()), WorkshopGenerator.all().stream()).toList();
    /**
     * The blueprints and recipes last asked for. A recipe always gives the same blueprint and a brief
     * the same recipe, and a village asks for the same few every time it weighs what to build (what
     * each answer costs, what it would raise, what an improved house would become): drawn anew each
     * time, one decision ran the generator a dozen times over.
     */
    private static final int REMEMBERED = 128;
    private static final Remembered<StructureRecipe, Optional<Emission>> EMITTED = new Remembered<>(REMEMBERED);
    private static final Remembered<Brief, Optional<StructureRecipe>> DESIGNED = new Remembered<>(REMEMBERED);
    private static final Remembered<StructureRecipe, List<Anchor>> ANCHORED = new Remembered<>(REMEMBERED);
    private static final Remembered<StructureRecipe, Set<Indoors.Cell>> ENCLOSED = new Remembered<>(REMEMBERED);
    private static final AtomicLong GENERATED = new AtomicLong();

    private Structures() {
    }

    public static Optional<StructureGenerator> generator(String type) {
        return GENERATORS.stream().filter(generator -> generator.type().equals(type)).findFirst();
    }

    /** How many structures the generators have drawn so far: what remembering them saves is seen here. */
    public static long generated() {
        return GENERATED.get();
    }

    /** What the recipe's generator makes of it, drawn now. */
    public static Outcome generate(StructureRecipe recipe) {
        GENERATED.incrementAndGet();
        return generator(recipe.type())
                .map(generator -> generator.generate(recipe))
                .orElseGet(() -> new Outcome.Inviable(Phase.PROGRAM, "no generator for " + recipe.type()));
    }

    /** The blueprint of a recipe; empty if the recipe gives no structure. */
    public static Optional<Emission> emit(StructureRecipe recipe) {
        return EMITTED.get(recipe, asked -> generate(asked) instanceof Outcome.Built built
                ? Palettes.find(asked.palette()).map(palette -> Emission.of(built.plan(), palette))
                : Optional.empty());
    }

    /**
     * The places a recipe's structure marks (its door, its beds, its stores, its lookout), in the
     * cells of its blueprint; none if the recipe gives no structure. Remembered like the blueprints:
     * the game asks for them every time it looks for the village's chest or its posts.
     */
    public static List<Anchor> anchors(StructureRecipe recipe) {
        return ANCHORED.get(recipe, asked -> generate(asked) instanceof Outcome.Built built ? built.plan().anchors() : List.of());
    }

    /** The air a recipe's structure closes in behind its doors ({@link Indoors}); none if it gives no structure. */
    public static Set<Indoors.Cell> indoors(StructureRecipe recipe) {
        return ENCLOSED.get(recipe, asked -> generate(asked) instanceof Outcome.Built built ? Indoors.of(built.plan()) : Set.of());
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
        return DESIGNED.get(brief, Structures::designNow);
    }

    private static Optional<StructureRecipe> designNow(Brief brief) {
        var generator = generator(brief.type());
        if (generator.isEmpty()) {
            return Optional.empty();
        }
        int minWidth = Math.max(brief.minWidth(), generator.get().minSize(brief.palette()));
        int maxWidth = Math.min(brief.maxWidth(), generator.get().maxSize());
        int minDepth = Math.max(brief.minDepth(), generator.get().minSize(brief.palette()));
        int maxDepth = Math.min(brief.maxDepth(), generator.get().maxSize());
        if (minWidth > maxWidth || minDepth > maxDepth) {
            return Optional.empty();
        }
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            var random = Phase.PROGRAM.random(brief.seed()).fork(attempt);
            var recipe = new StructureRecipe(brief.type(), generator.get().version(),
                    minWidth + random.nextInt(maxWidth - minWidth + 1), minDepth + random.nextInt(maxDepth - minDepth + 1),
                    brief.floors(), brief.beds(), brief.palette(), random.nextLong());
            var emitted = emit(recipe);
            if (emitted.isPresent() && emitted.get().blueprint().bill().values().stream()
                    .allMatch(amount -> amount <= brief.maxPerMaterial())) {
                return Optional.of(recipe);
            }
        }
        return Optional.empty();
    }
}
