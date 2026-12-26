package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.common.worldgen.VillageNeighbours;
import com.devscafe.citymustgrow.common.worldgen.VillageStructure;
import com.devscafe.citymustgrow.core.village.Isolation;
import com.devscafe.citymustgrow.core.village.IsolationLevels;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.Comparator;
import java.util.Locale;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;

/**
 * {@code /citymustgrow debug isolation [radius]}: the villages the seed would put round here, each
 * with how remote it stands and the level it is born at (playtest 2026-12-20: levels by isolation),
 * how many of each level, and what working it out cost. Nothing is generated: it is read from the
 * seed, as the world's generation reads it.
 */
public final class IsolationDebug {

    private static final String PREFIX = "[City Must Grow] ";
    private static final int DEFAULT_RADIUS = 3_000;
    private static final int MOST_RADIUS = 20_000;
    private static final int LISTED = 40;
    private static final double NANOS_PER_MILLI = 1_000_000.0;

    private IsolationDebug() {
    }

    /**
     * {@code /citymustgrow debug seedmap [radius] [x z]}: the plan of the villages round here (or
     * round {@code x z}: the console has no place of its own) drawn from the seed alone
     * ({@link com.devscafe.citymustgrow.common.worldgen.SeedMap}) and written as a PNG in the server's
     * folder; nothing is generated.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> seedMap() {
        return literal("seedmap")
                .executes(ctx -> seedMap(ctx, DEFAULT_RADIUS, null))
                .then(argument("radius", IntegerArgumentType.integer(VillageNeighbours.REACH / 4, MOST_RADIUS))
                        .executes(ctx -> seedMap(ctx, IntegerArgumentType.getInteger(ctx, "radius"), null))
                        .then(argument("x", IntegerArgumentType.integer()).then(argument("z", IntegerArgumentType.integer())
                                .executes(ctx -> seedMap(ctx, IntegerArgumentType.getInteger(ctx, "radius"),
                                        new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0, IntegerArgumentType.getInteger(ctx, "z")))))));
    }

    private static int seedMap(CommandContext<CommandSourceStack> context, int radius, BlockPos centre) {
        var level = context.getSource().getLevel();
        var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(BuiltinStructures.VILLAGE_PLAINS);
        if (!(structure instanceof VillageStructure village) || VillageNeighbours.of(level.registryAccess(), village).isEmpty()) {
            return fail(context, "the plains village is not ours here, or is placed by no set spread at random");
        }
        var here = new ChunkPos(centre != null ? centre : BlockPos.containing(context.getSource().getPosition()));
        var drawn = com.devscafe.citymustgrow.common.worldgen.SeedMap.draw(village, level.registryAccess(), level.getSeed(), here, radius,
                level.getChunkSource().getGenerator(), level.getChunkSource().randomState(), level);
        var file = level.getServer().getServerDirectory().resolve("seedmap_%d_%d_%d_r%d.png".formatted(level.getSeed(),
                here.getMiddleBlockX(), here.getMiddleBlockZ(), radius)).toAbsolutePath().normalize();
        try {
            javax.imageio.ImageIO.write(drawn.image(), "png", file.toFile());
        } catch (java.io.IOException failed) {
            return fail(context, "could not write " + file + ": " + failed.getMessage());
        }
        context.getSource().sendSuccess(() -> Component.literal(PREFIX + drawn.summary() + "\nwritten to " + file), false);
        return drawn.villages().size();
    }

    /** The {@code isolation} branch of {@code /citymustgrow debug}. */
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return literal("isolation")
                .executes(ctx -> show(ctx, DEFAULT_RADIUS))
                .then(argument("radius", IntegerArgumentType.integer(VillageNeighbours.REACH / 4, MOST_RADIUS))
                        .executes(ctx -> show(ctx, IntegerArgumentType.getInteger(ctx, "radius"))))
                .then(literal("calibrate").executes(ctx -> calibrate(ctx, 20))
                        .then(argument("side", IntegerArgumentType.integer(2, 60))
                                .executes(ctx -> calibrate(ctx, IntegerArgumentType.getInteger(ctx, "side")))))
                .then(literal("grow").then(argument("level", IntegerArgumentType.integer(1, 6))
                        .executes(ctx -> grow(ctx, IntegerArgumentType.getInteger(ctx, "level")))));
    }

    /**
     * {@code debug isolation grow <level>}: the nearest village the seed would start here grown, dry,
     * to {@code level} as the world's generation grows it, and what that cost: the generation's price
     * of a village of that level, measured on the land of this world.
     */
    private static int grow(CommandContext<CommandSourceStack> context, int wanted) {
        var level = context.getSource().getLevel();
        var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(BuiltinStructures.VILLAGE_PLAINS);
        var content = com.devscafe.citymustgrow.common.CityMustGrow.running().map(com.devscafe.citymustgrow.common.CityMustGrow::content);
        if (!(structure instanceof VillageStructure village) || content.isEmpty()) {
            return fail(context, "the plains village is not ours here, or no content is loaded");
        }
        var generator = level.getChunkSource().getGenerator();
        var random = level.getChunkSource().randomState();
        long seed = level.getSeed();
        var here = new ChunkPos(BlockPos.containing(context.getSource().getPosition()));
        var centre = VillageNeighbours.middle(here);
        var cells = VillageNeighbours.of(level.registryAccess(), village)
                .map(set -> VillageNeighbours.cells(set, seed, here, VillageNeighbours.REACH, generator, random, level))
                .orElse(java.util.List.of()).stream()
                .filter(cell -> cell.spot().isPresent())
                .sorted(Comparator.comparingLong(cell -> squared(cell.spot().orElseThrow(), centre))).toList();
        for (var cell : cells) {
            var spot = cell.spot().orElseThrow();
            var hall = village.plan(level.registryAccess(), seed, cell.start(), generator, random, level);
            if (hall.isEmpty() || hall.get().bell().isEmpty()) {
                continue;
            }
            long began = System.nanoTime();
            var grown = com.devscafe.citymustgrow.common.worldgen.GrownVillage.grow(content.get(), hall.get(), hall.get().bell().get(),
                    village.landscape(), wanted, seed, generator, random, level, level.getServer().getStructureManager());
            long took = System.nanoTime() - began;
            var message = "a village at %d %d grown to level %d asked: reached %d (%s) in %d steps, %d people, %.0f ms".formatted(
                    spot.x(), spot.z(), wanted, grown.village().level(), grown.stop(), grown.steps().size(),
                    grown.village().population(), took / NANOS_PER_MILLI);
            context.getSource().sendSuccess(() -> Component.literal(PREFIX + message), false);
            return 1;
        }
        return fail(context, "no village the seed starts round here has dry land for its hall");
    }

    /**
     * {@code debug isolation calibrate [side]}: the cheap readings of the land the site survey uses
     * (the noise's sketch and the probe of its density) against the columns the generator really
     * makes, on {@code side} x {@code side} points 97 blocks apart round here: how far each is off, how
     * often each takes land for water or water for land, and what each costs.
     */
    private static int calibrate(CommandContext<CommandSourceStack> context, int side) {
        var level = context.getSource().getLevel();
        var generator = level.getChunkSource().getGenerator();
        var random = level.getChunkSource().randomState();
        var here = BlockPos.containing(context.getSource().getPosition());
        var nanos = new long[3];
        var names = new String[] {"sketch", "probe"};
        var off = new java.util.ArrayList<java.util.List<Integer>>(java.util.List.of(new java.util.ArrayList<>(), new java.util.ArrayList<>()));
        var landAsWater = new int[2];
        var waterAsLand = new int[2];
        int land = 0;
        int water = 0;
        for (int row = 0; row < side; row++) {
            for (int column = 0; column < side; column++) {
                int x = here.getX() + (column - side / 2) * 97;
                int z = here.getZ() + (row - side / 2) * 97;
                var read = com.devscafe.citymustgrow.common.worldgen.NoiseTerrain.readings(generator, random, level, x, z, nanos);
                boolean dry = read[0].surface() == com.devscafe.citymustgrow.core.planning.Terrain.Surface.BUILDABLE;
                land += dry ? 1 : 0;
                water += dry ? 0 : 1;
                for (int i = 0; i < 2; i++) {
                    boolean saysDry = read[i + 1].surface() == com.devscafe.citymustgrow.core.planning.Terrain.Surface.BUILDABLE;
                    if (dry && !saysDry) {
                        landAsWater[i]++;
                    } else if (!dry && saysDry) {
                        waterAsLand[i]++;
                    }
                    if (dry) {
                        off.get(i).add(read[i + 1].groundY() - read[0].groundY());
                    }
                }
            }
        }
        int points = side * side;
        var text = new StringBuilder("%d points: %d land, %d water; a real column %.0f us".formatted(points, land, water,
                nanos[0] / 1e3 / points));
        for (int i = 0; i < 2; i++) {
            var errors = off.get(i);
            java.util.Collections.sort(errors);
            int within2 = (int) errors.stream().filter(e -> Math.abs(e) <= 2).count();
            int within4 = (int) errors.stream().filter(e -> Math.abs(e) <= 4).count();
            int within8 = (int) errors.stream().filter(e -> Math.abs(e) <= 8).count();
            text.append("\n%s: %.1f us; land read as water %d, water read as land %d; on land off by (tenths) %s; within 2: %d, 4: %d, 8: %d of %d"
                    .formatted(names[i], nanos[i + 1] / 1e3 / points, landAsWater[i], waterAsLand[i],
                            errors.isEmpty() ? "" : java.util.stream.IntStream.rangeClosed(0, 10)
                                    .mapToObj(tenth -> Integer.toString(errors.get(Math.min(errors.size() - 1, errors.size() * tenth / 10))))
                                    .collect(Collectors.joining(" ")), within2, within4, within8, errors.size()));
        }
        var message = text.toString();
        context.getSource().sendSuccess(() -> Component.literal(PREFIX + message), false);
        return points;
    }

    private static int show(CommandContext<CommandSourceStack> context, int radius) {
        var level = context.getSource().getLevel();
        var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(BuiltinStructures.VILLAGE_PLAINS);
        if (!(structure instanceof VillageStructure village)) {
            return fail(context, "the plains village is not ours here");
        }
        var placement = VillageNeighbours.of(level.registryAccess(), village);
        if (placement.isEmpty()) {
            return fail(context, "the villages are placed by no set spread at random");
        }
        var generator = level.getChunkSource().getGenerator();
        var random = level.getChunkSource().randomState();
        long seed = level.getSeed();
        var here = new ChunkPos(BlockPos.containing(context.getSource().getPosition()));
        long began = System.nanoTime();
        var cells = VillageNeighbours.cells(placement.get(), seed, here, radius, generator, random, level);
        long found = System.nanoTime();
        var centre = VillageNeighbours.middle(here);
        var lines = new java.util.ArrayList<String>();
        var byLevel = new TreeMap<Integer, Integer>();
        var refused = new TreeMap<String, Integer>();
        var middles = new TreeMap<String, Integer>();
        var remoteness = new java.util.ArrayList<Integer>();
        long samples = 0;
        int byBiome = 0;
        var spots = new java.util.ArrayList<Isolation.Spot>();
        var sorted = cells.stream().sorted(Comparator.comparingLong(
                cell -> squared(cell.spot().orElseGet(() -> VillageNeighbours.middle(cell.start())), centre))).toList();
        for (var cell : sorted) {
            samples += cell.survey().columns();
            byBiome += cell.survey().biome() ? 1 : 0;
            if (cell.spot().isEmpty()) {
                refused.merge(cell.survey().refusal().name().toLowerCase(Locale.ROOT), 1, Integer::sum);
                continue;
            }
            var spot = cell.spot().orElseThrow();
            spots.add(spot);
            var chunk = cell.start();
            var isolation = village.isolation(level.registryAccess(), seed, chunk, generator, random, level).orElseThrow();
            int born = village.levelAt(level.registryAccess(), seed, chunk, generator, random, level);
            var land = village.land(level.registryAccess(), seed, chunk, generator, random, level);
            byLevel.merge(born, 1, Integer::sum);
            remoteness.add(isolation.remoteness());
            if (lines.size() < LISTED) {
                lines.add("%d %d (start chunk %d %d, land %d%%, holds %d): nearest %d, crowd %d, remoteness %d -> level %d (expected %.2f)"
                        .formatted(spot.x(), spot.z(), chunk.x, chunk.z, land.percent(), land.mostLevel(),
                                isolation.nearest(), isolation.crowd(), isolation.remoteness(), born,
                                IsolationLevels.DEFAULT.expected(isolation)));
            }
        }
        long rated = System.nanoTime();
        // What seating the hall in the middle of the chunk alone, as before the survey, would have answered.
        for (var cell : sorted) {
            if (cell.survey().biome()) {
                middles.merge(com.devscafe.citymustgrow.common.worldgen.VillageSites.seat(generator, random, level,
                        cell.start().getMiddleBlockX(), cell.start().getMiddleBlockZ(), generator.getSeaLevel()).refusal().name()
                        .toLowerCase(Locale.ROOT), 1, Integer::sum);
            }
        }
        java.util.Collections.sort(remoteness);
        var deciles = remoteness.isEmpty() ? "" : java.util.stream.IntStream.rangeClosed(1, 9)
                .mapToObj(tenth -> Integer.toString(remoteness.get(remoteness.size() * tenth / 10)))
                .collect(Collectors.joining(" "));
        var summary = ("%d starts, %d in a village's biome, %d villages within %d blocks; no site: %s; the chunk's middle alone: %s; %d points read; "
                + "by level %s; remoteness by tenths %s; found in %.1f ms, rated in %.1f ms (%.3f ms each)")
                .formatted(cells.size(), byBiome, spots.size(), radius, refused, middles, samples, byLevel.entrySet().stream().map(entry -> entry.getKey() + ":" + entry.getValue())
                        .collect(Collectors.joining(" ")), deciles,
                (found - began) / NANOS_PER_MILLI, (rated - found) / NANOS_PER_MILLI,
                spots.isEmpty() ? 0.0 : (rated - found) / NANOS_PER_MILLI / spots.size());
        context.getSource().sendSuccess(() -> Component.literal(PREFIX + summary + "\n" + String.join("\n", lines)
                .toLowerCase(Locale.ROOT)), false);
        return spots.size();
    }

    private static long squared(Isolation.Spot spot, Isolation.Spot centre) {
        long dx = (long) spot.x() - centre.x();
        long dz = (long) spot.z() - centre.z();
        return dx * dx + dz * dz;
    }

    private static int fail(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal(PREFIX + message));
        return 0;
    }
}
