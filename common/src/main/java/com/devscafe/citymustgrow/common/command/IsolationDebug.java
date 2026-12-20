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

    /** The {@code isolation} branch of {@code /citymustgrow debug}. */
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return literal("isolation")
                .executes(ctx -> show(ctx, DEFAULT_RADIUS))
                .then(argument("radius", IntegerArgumentType.integer(VillageNeighbours.REACH / 4, MOST_RADIUS))
                        .executes(ctx -> show(ctx, IntegerArgumentType.getInteger(ctx, "radius"))))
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
        var spots = VillageNeighbours.of(level.registryAccess(), village)
                .map(set -> VillageNeighbours.round(set, seed, here, VillageNeighbours.REACH, generator, random))
                .orElse(java.util.List.of()).stream()
                .sorted(Comparator.comparingLong(spot -> squared(spot, centre))).toList();
        for (var spot : spots) {
            var chunk = new ChunkPos(spot.x() >> 4, spot.z() >> 4);
            var hall = village.plan(seed, chunk, generator, random, level);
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
        var spots = VillageNeighbours.round(placement.get(), seed, here, radius, generator, random);
        long found = System.nanoTime();
        var centre = VillageNeighbours.middle(here);
        var lines = new java.util.ArrayList<String>();
        var byLevel = new TreeMap<Integer, Integer>();
        var remoteness = new java.util.ArrayList<Integer>();
        var sorted = spots.stream().sorted(Comparator.comparingLong(spot -> squared(spot, centre))).toList();
        for (var spot : sorted) {
            var chunk = new ChunkPos(spot.x() >> 4, spot.z() >> 4);
            var isolation = village.isolation(level.registryAccess(), seed, chunk, generator, random).orElseThrow();
            int born = village.levelAt(level.registryAccess(), seed, chunk, generator, random);
            byLevel.merge(born, 1, Integer::sum);
            remoteness.add(isolation.remoteness());
            if (lines.size() < LISTED) {
                lines.add("%d %d: nearest %d, crowd %d, remoteness %d -> level %d (expected %.2f)".formatted(spot.x(), spot.z(),
                        isolation.nearest(), isolation.crowd(), isolation.remoteness(), born,
                        IsolationLevels.DEFAULT.expected(isolation)));
            }
        }
        long rated = System.nanoTime();
        java.util.Collections.sort(remoteness);
        var deciles = remoteness.isEmpty() ? "" : java.util.stream.IntStream.rangeClosed(1, 9)
                .mapToObj(tenth -> Integer.toString(remoteness.get(remoteness.size() * tenth / 10)))
                .collect(Collectors.joining(" "));
        var summary = "%d villages within %d blocks; by level %s; remoteness by tenths %s; found in %.1f ms, rated in %.1f ms (%.3f ms each)"
                .formatted(spots.size(), radius, byLevel.entrySet().stream().map(entry -> entry.getKey() + ":" + entry.getValue())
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
