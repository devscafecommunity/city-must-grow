package com.devscafe.citymustgrow.common.cartography;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.core.app.GrowthNeeds;
import com.devscafe.citymustgrow.core.app.GrowthProgram;
import com.devscafe.citymustgrow.core.app.Steering;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.cartography.OrderDesk;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.List;
import java.util.Optional;

/**
 * A village as the order desk sees it, read from the world once per order: its land, what its
 * growth allows, its needs in the governor's order, its standing buildings.
 */
final class HandPlan implements OrderDesk.Plan {

    private final LevelGrowth growth;
    private final Village village;
    private final Land land;
    private final List<GrowthNeeds.Ranked> ranking;
    private final List<ResourceId> first;
    private final List<BuildingType> tree;

    HandPlan(LevelGrowth growth, Village village, Orders orders) {
        this.growth = growth;
        this.village = village;
        this.land = growth.lands().of(village);
        this.ranking = growth.ranking(village);
        this.first = orders.first();
        this.tree = growth.tree();
    }

    Village village() {
        return village;
    }

    Land land() {
        return land;
    }

    /** The needs, in the order the village weighs them under the governor's order. */
    List<GrowthNeeds.Ranked> ranking() {
        return Steering.ordered(ranking, first);
    }

    @Override
    public boolean onLand(int x, int z) {
        return land.contains(x, z);
    }

    @Override
    public List<ResourceId> pinnable() {
        return Steering.pinnable(ranking);
    }

    @Override
    public List<ResourceId> needs() {
        return Steering.needs(ranking, first);
    }

    @Override
    public Optional<Lot> standing(Position origin) {
        return GrowthProgram.standing(village).filter(lot -> lot.origin().equals(origin)).findFirst();
    }

    /** The origin of the standing lot whose corner is the column ({@code x}, {@code z}). */
    Optional<Position> lotAt(int x, int z) {
        return GrowthProgram.standing(village).map(Lot::origin).filter(origin -> origin.x() == x && origin.z() == z).findFirst();
    }

    @Override
    public Optional<ResourceId> improvesInto(Lot lot) {
        return tree.stream().filter(type -> type.id().equals(lot.building())).findFirst().flatMap(BuildingType::upgradesTo);
    }

    @Override
    public boolean demolishable(Lot lot) {
        return !VillageLevel.isTownHall(lot.building()) && growth.knows(village, lot);
    }
}
