package com.devscafe.citymustgrow.common.governance;

import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.world.LandscapeClassifier;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.common.worldgen.FoundingHallPiece;
import com.devscafe.citymustgrow.core.governance.Charter;
import com.devscafe.citymustgrow.core.governance.GovernanceSettings;
import com.devscafe.citymustgrow.core.governance.Reign;
import com.devscafe.citymustgrow.core.governance.Reigning;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.naming.VillageNamer;
import com.devscafe.citymustgrow.core.structure.FoundingHall;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The Right to Rule used (decision direito-de-reinar §3): a new village where the player stands,
 * born as the world's villages are born (their level-1 town hall in the land's palette, its bell, its
 * beds and its ten first people by them, {@link FoundingHall}), with the founding stock a village
 * found in the world starts with, and the player its king for good.
 */
public final class RoyalFounding {

    /** How far ahead of the player the hall's middle stands, so they are not built into it. */
    static final int AHEAD = 12;
    /** Salt of the founding's draws (the hall's design, the village's name). */
    private static final long SALT = 0x52_4F_59_41_4CL;

    /** What came of a use of the charter. */
    public enum Outcome { FOUNDED, DISABLED, ALREADY_KING, TOO_NEAR, NOT_HERE, WATER, NO_HALL }

    /** What came of it, and the village founded. */
    public record Result(Outcome outcome, Optional<Village> village) {

        static Result not(Outcome outcome) {
            return new Result(outcome, Optional.empty());
        }
    }

    private RoyalFounding() {
    }

    /** {@code player} founds a realm in {@code dimension}, ahead of where they stand and look. */
    public static Result found(ServerPlayer player, DimensionRuntime dimension, RealmsSavedData realms,
                               GovernanceSettings settings, WorldContent content) {
        var level = dimension.level();
        var facing = player.getDirection();
        var ahead = player.blockPosition().relative(facing, AHEAD);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ahead.getX(), ahead.getZ()) - 1;
        var spot = new BlockPos(ahead.getX(), ground, ahead.getZ());
        var centers = dimension.villages().all().stream().map(village -> village.site().center()).toList();
        var verdict = Charter.verdict(settings, SettlementScanner.position(spot), centers, realms.of(player.getUUID()).size());
        if (verdict != Charter.Verdict.GO) {
            return Result.not(Outcome.valueOf(verdict.name()));
        }
        if (!level.getFluidState(spot).isEmpty() || !level.getFluidState(spot.above()).isEmpty()) {
            return Result.not(Outcome.WATER);
        }
        var landscape = LandscapeClassifier.classify(level.getBiome(spot));
        var draw = SimRandom.seeded(level.getSeed()).fork(SALT).fork(spot.asLong());
        var recipe = FoundingHall.recipe(landscape, draw.nextLong());
        if (recipe.isEmpty()) {
            return Result.not(Outcome.NO_HALL);
        }
        var piece = hall(recipe.get().id(), spot, facing);
        clear(level, piece);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), piece.reach(),
                new ChunkPos(spot), spot);
        var bell = piece.bell();
        if (bell.isEmpty()) {
            return Result.not(Outcome.NO_HALL);
        }
        var taken = dimension.villages().all().stream().map(Village::name).collect(Collectors.toCollection(TreeSet::new));
        var name = VillageNamer.defaults().name(landscape, draw.fork(1), taken);
        var id = new VillageId(UUID.nameUUIDFromBytes((player.getUUID() + ":" + spot.asLong()).getBytes(StandardCharsets.UTF_8)));
        var village = dimension.founder().found(id, VillageSite.at(SettlementScanner.position(bell.get()), landscape), name);
        village.growPopulation(FoundingHall.FOUNDERS);
        village.updateHomes(FoundingHall.BEDS);
        content.founding().forEach((good, amount) -> {
            if (amount > 0) {
                village.stockpile().deposit(good, amount);
            }
        });
        village.life().chronicle().record(village.day(), Reigning.FOUNDED, village.population());
        dimension.villages().save(village);
        dimension.growth().bornWith(village, piece);
        realms.put(Reign.crowned(village.id(), player.getUUID(), player.getName().getString(), village.day(), settings));
        return new Result(Outcome.FOUNDED, Optional.of(village));
    }

    /**
     * The hall centred on {@code spot}, its door turned to the player (who looks {@code facing}),
     * so they walk straight in.
     */
    static FoundingHallPiece hall(com.devscafe.citymustgrow.api.ResourceId recipe, BlockPos spot, Direction facing) {
        var toPlayer = facing.getOpposite();
        FoundingHallPiece chosen = null;
        for (int rotation = 0; rotation < 4 && chosen == null; rotation++) {
            var probe = FoundingHallPiece.planned(recipe, spot, rotation);
            if (probe.front().name().equals(toPlayer.name())) {
                chosen = probe;
            }
        }
        var turned = chosen == null ? FoundingHallPiece.planned(recipe, spot, 0) : chosen;
        var box = turned.getBoundingBox();
        var origin = new BlockPos(spot.getX() - box.getXSpan() / 2, spot.getY(), spot.getZ() - box.getZSpan() / 2);
        return FoundingHallPiece.planned(recipe, origin, turned.rotation());
    }

    /** What stands where the hall goes (grass, flowers, trees) is cleared from its floor up. */
    private static void clear(ServerLevel level, FoundingHallPiece piece) {
        var box = piece.getBoundingBox();
        BlockPos.betweenClosed(box.minX(), box.minY() + 1, box.minZ(), box.maxX(), box.maxY() + 2, box.maxZ())
                .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
    }
}
