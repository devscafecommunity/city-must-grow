package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.Lot;
import java.util.Map;
import java.util.TreeMap;

/**
 * The light terraforming a lot needs before its building goes up (R2.3), from the ground as it is:
 * {@code cut} blocks of ground above the levelled lot are dug away, {@code fill} blocks of soil go
 * into the hollows inside it, and {@code foundation} blocks of stone go into the hollows under its
 * edge, so the slope holds and neighbouring water stays out. The lot planner keeps the ground
 * within two blocks of the level ({@link BuildOrder#FILL_DEPTH} deep at most); the soil comes from
 * what is dug, the stone is paid for ({@link #cost()}, in {@link #STONE}).
 */
public record Earthworks(long cut, long fill, long foundation) {

    /** What foundations are made of. */
    public static final ResourceId STONE = ResourceId.of("minecraft", "cobblestone");

    public static final Earthworks NONE = new Earthworks(0, 0, 0);

    /** The earthworks of {@code lot} levelled at its origin's y over {@code terrain}. */
    public static Earthworks of(Lot lot, Terrain terrain) {
        int base = lot.origin().y();
        long cut = 0;
        long fill = 0;
        long foundation = 0;
        for (int dx = 0; dx < lot.width(); dx++) {
            for (int dz = 0; dz < lot.depth(); dz++) {
                int ground = terrain.column(lot.origin().x() + dx, lot.origin().z() + dz).groundY();
                cut += Math.max(0, ground - base);
                // The lot's first layer stands at base; under it FILL_DEPTH layers are levelled.
                int hollow = Math.min(BuildOrder.FILL_DEPTH, Math.max(0, base - 1 - ground));
                boolean edge = dx == 0 || dz == 0 || dx == lot.width() - 1 || dz == lot.depth() - 1;
                if (edge) {
                    foundation += hollow;
                } else {
                    fill += hollow;
                }
            }
        }
        return new Earthworks(cut, fill, foundation);
    }

    /** What the earthworks cost: the foundation's stone (the soil is the ground dug away). */
    public Map<MaterialKey, Long> cost() {
        var cost = new TreeMap<MaterialKey, Long>();
        if (foundation > 0) {
            cost.put(new MaterialKey.Item(STONE), foundation);
        }
        return cost;
    }

    /** {@code cost} with the earthworks' added. */
    public Map<MaterialKey, Long> addedTo(Map<MaterialKey, Long> cost) {
        var total = new TreeMap<>(cost);
        cost().forEach((key, amount) -> total.merge(key, amount, Long::sum));
        return total;
    }
}
