package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.core.planning.Avenues;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;

/**
 * The avenues of the villages of a level ({@link Avenues}, drawn from the level's seed and each
 * village's center), for whoever plans lots or lays ways in it: one answer for all, so no lot is
 * planned across an avenue another part of the mod lays. Where the {@code avenues} system is
 * switched off, villages have none and grow round their square as before.
 */
public final class VillageAvenues {

    private static volatile Predicate<ServerLevel> enabled = level -> true;

    private VillageAvenues() {
    }

    /** Set once by the composition root: whether villages have avenues in a level (the {@code avenues} switch). */
    public static void enabledBy(Predicate<ServerLevel> switchedOn) {
        enabled = switchedOn;
    }

    /** The avenues of the village at a center in {@code level}; read each time, so a config reload applies at once. */
    public static Function<Position, Avenues> of(ServerLevel level) {
        long seed = level.getSeed();
        return center -> enabled.test(level) ? Avenues.of(seed, center) : Avenues.NONE;
    }

    /** A planner of lots for the villages of {@code level}, along their avenues. */
    public static LotPlanner planner(ServerLevel level) {
        return new LotPlanner(LotPlanner.Settings.defaults(), of(level));
    }
}
