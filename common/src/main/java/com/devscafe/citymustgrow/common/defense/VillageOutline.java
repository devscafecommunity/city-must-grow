package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;

/**
 * What outlines a village on the ground: its beds, workplaces and bell (every point of interest
 * near the center) and the corners of its lots. The guards' rounds go round it, and the
 * cartographer's wall a margin further out.
 */
public final class VillageOutline {

    /** Points of interest this far from the center belong to the village. */
    public static final int RADIUS = 48;

    private VillageOutline() {
    }

    public static List<Position> points(ServerLevel level, Village village) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        var outline = new ArrayList<Position>();
        outline.add(center);
        level.getPoiManager().findAll(type -> true, pos -> true, centerPos, RADIUS, PoiManager.Occupancy.ANY)
                .map(SettlementScanner::position)
                .forEach(outline::add);
        village.plan().lots().forEach(lot -> outline.addAll(corners(lot)));
        return List.copyOf(outline);
    }

    private static List<Position> corners(Lot lot) {
        var origin = lot.origin();
        return List.of(origin, new Position(lot.maxX(), origin.y(), origin.z()),
                new Position(origin.x(), origin.y(), lot.maxZ()), new Position(lot.maxX(), origin.y(), lot.maxZ()));
    }
}
