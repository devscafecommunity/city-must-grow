package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.worldgen.VillageNeighbours;
import com.devscafe.citymustgrow.common.worldgen.VillageStructure;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;

/**
 * A player explores a world as the game makes it (decision geracao-de-vilas §13): a normal world
 * of a fixed seed with its structures, and no chunk loaded by force. The seed's plan says where
 * the villages round the player stand and at which level; the player goes to the nearest, and to
 * the nearest of those the survey moved as far as it may from the middle of their start chunk
 * (where the game had no village before the site was surveyed), and each is there: found at its
 * hall's bell, on the site and not in the chunk's middle, the hall its own, at the level promised.
 */
final class ExploreClientTests {

    /** The seed of the decision's measurements: a capital stands a few chunks from where the world begins. */
    static final String SEED = "20261220";
    /** How far round the player the plan is read. */
    private static final int REACH = 2_000;
    /** A village is found at its bell, in the hall that stands on the site: nearer it than a moved site is to its chunk's middle. */
    private static final int NEAR = 10;
    /** The furthest the survey moves a village from the middle of its start chunk, said here and not read from it: two chunks. */
    private static final int MOVED = 32;
    /** The land is made as the player comes, the village grown and then found by a pass a second: some 20 seconds for a capital. */
    private static final int MOST_SECONDS = 90;

    /** A village the seed promises: where (the floor its hall stands on), at which level, and the chunk the game starts it in. */
    record Promised(int x, int floor, int z, int level, int chunkX, int chunkZ) {

        /** How far the survey moved it from the middle of its start chunk, where the game alone would seat it. */
        int moved() {
            var start = new ChunkPos(chunkX, chunkZ);
            return Math.max(Math.abs(x - start.getMiddleBlockX()), Math.abs(z - start.getMiddleBlockZ()));
        }

        long squared(int fromX, int fromZ) {
            long dx = x - fromX;
            long dz = z - fromZ;
            return dx * dx + dz * dz;
        }
    }

    /** What the village found at a promised site is: its name, its level, and whether the hall is its own. */
    record Found(String name, int level, boolean hall, int x, int y, int z) {
    }

    private ExploreClientTests() {
    }

    static void run(ClientGameTestContext context) {
        try (var server = context.worldBuilder().setUseConsistentSettings(false)
                .adjustSettings(creator -> {
                    creator.setSeed(SEED);
                    creator.setGenerateStructures(true);
                })
                .createServer(new Properties());
             var connection = server.connect()) {
            connection.getClientWorld().waitForChunksRender();
            server.runCommand("gamemode creative @a");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            var promised = plan(server);
            if (promised.isEmpty()) {
                throw new AssertionError("the seed " + SEED + " should promise a village within " + REACH + " blocks of where the world begins");
            }
            var nearest = promised.getFirst();
            var moved = promised.stream().filter(spot -> spot.moved() == MOVED).findFirst()
                    .orElseThrow(() -> new AssertionError("the seed " + SEED + " should promise, within " + REACH
                            + " blocks, a village moved " + MOVED + " blocks from the middle of its start chunk: " + promised));
            visit(context, server, nearest, "nearest");
            if (!moved.equals(nearest)) {
                visit(context, server, moved, "moved");
            }
        }
    }

    /** The villages the seed promises within {@link #REACH} blocks of the player, the nearest first. */
    private static List<Promised> plan(TestDedicatedServerContext server) {
        return server.computeOnServer(minecraft -> {
            var level = minecraft.overworld();
            var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(BuiltinStructures.VILLAGE_PLAINS);
            if (!(structure instanceof VillageStructure village)) {
                throw new AssertionError("the plains village should be the mod's: " + structure);
            }
            var placement = VillageNeighbours.of(level.registryAccess(), village)
                    .orElseThrow(() -> new AssertionError("the villages should be placed by a set spread at random"));
            var generator = level.getChunkSource().getGenerator();
            var random = level.getChunkSource().randomState();
            long seed = level.getSeed();
            var player = minecraft.getPlayerList().getPlayers().getFirst().blockPosition();
            return VillageNeighbours.cells(placement, seed, new ChunkPos(player), REACH, generator, random, level).stream()
                    .filter(cell -> cell.survey().site().isPresent())
                    .map(cell -> {
                        var site = cell.survey().site().orElseThrow();
                        return new Promised(site.x(), site.floor(), site.z(),
                                village.levelAt(level.registryAccess(), seed, cell.start(), generator, random, level), cell.start().x, cell.start().z);
                    })
                    .sorted(Comparator.comparingLong(spot -> spot.squared(player.getX(), player.getZ())))
                    .toList();
        });
    }

    /** Chunks seen in the screenshots: a capital reaches some six chunks from its bell. */
    private static final int FAR_SIGHT = 12;

    /** How high over the site's floor the player flies in: over the roofs, within the reach of the pass that finds villages. */
    private static final int FLIGHT = 30;

    /**
     * The player flies to the site: the land is made as they come, and the village is found there
     * by the pass that looks round the players. Seen from beside it and from above.
     */
    private static void visit(ClientGameTestContext context, TestDedicatedServerContext server, Promised promised, String shot) {
        server.runCommand("tp @a " + promised.x() + " " + (promised.floor() + FLIGHT) + " " + promised.z() + " 0 60");
        server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers().forEach(player -> {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }));
        Found found = null;
        for (int second = 0; second < MOST_SECONDS && (found == null || !found.hall()); second++) {
            context.waitTicks(20);
            found = found(server, promised);
        }
        if (found == null) {
            throw new AssertionError("the seed promised a village of level " + promised.level() + " at " + promised.x() + " " + promised.z()
                    + " (start chunk " + promised.chunkX() + " " + promised.chunkZ() + "): a player came and found " + all(server));
        }
        // On the ground beside the bell, then high over it: what a player sees coming and from the air.
        server.runCommand("tp @a " + (found.x() - 18) + " " + (found.y() + 14) + " " + (found.z() - 18) + " -45 30");
        context.runOnClient(client -> {
            client.options.hideGui = true;
            client.options.renderDistance().set(FAR_SIGHT);
        });
        context.waitTicks(100);
        context.takeScreenshot("explored_" + shot + "_village_level_" + promised.level());
        server.runCommand("tp @a " + found.x() + " " + (found.y() + 90) + " " + found.z() + " 0 90");
        context.waitTicks(200);
        context.takeScreenshot("explored_" + shot + "_village_from_above");
        context.runOnClient(client -> client.options.hideGui = false);
        if (!found.hall() || found.level() != promised.level()) {
            throw new AssertionError("the village at " + promised.x() + " " + promised.z() + " should have its hall and be of level "
                    + promised.level() + " as the seed promised: " + found);
        }
    }

    /** The village the server knows within {@link #NEAR} blocks of the promised site, if it has found one. */
    private static Found found(TestDedicatedServerContext server, Promised promised) {
        return server.computeOnServer(minecraft -> minecraft.overworld().getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream()
                .filter(village -> Math.abs(village.site().center().x() - promised.x()) <= NEAR
                        && Math.abs(village.site().center().z() - promised.z()) <= NEAR)
                .findFirst()
                .map(village -> new Found(village.name(), village.level(), TownHall.built(village).isPresent(),
                        village.site().center().x(), village.site().center().y(), village.site().center().z()))
                .orElse(null));
    }

    private static String all(TestDedicatedServerContext server) {
        return server.computeOnServer(minecraft -> minecraft.overworld().getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream()
                .map(village -> village.name() + " (level " + village.level() + ") at " + village.site().center())
                .toList().toString());
    }
}
