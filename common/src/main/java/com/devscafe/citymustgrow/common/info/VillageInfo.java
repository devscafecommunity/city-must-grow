package com.devscafe.citymustgrow.common.info;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.defense.LevelDefense;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.network.Neighbourhood;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.VillageBook;
import com.devscafe.citymustgrow.protocol.VillageStatus;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * What players may know about a village, read from the running simulation: the HUD line
 * ({@link VillageStatus}) and the village book ({@link VillageBook}). Read-only: nothing here
 * changes the village, the player is no mayor.
 */
public final class VillageInfo {

    /** A player this close to a village's center is in it. */
    public static final int RADIUS = 48;
    /** The book lists this many of the largest stocks. */
    static final int STOCK_LINES = 36;

    private VillageInfo() {
    }

    public static VillageStatus status(DimensionRuntime dimension, Village village) {
        var report = dimension.defense().report(village.id());
        var building = village.construction().map(construction -> construction.lot().building().toString()).orElse("");
        return new VillageStatus(true, village.name(), village.level(), village.population(), village.homes(),
                report.map(found -> found.guards().size()).orElse(dimension.defense().hiredGuards(village.id()).size()),
                report.map(LevelDefense.Report::alarm).orElse(false),
                report.map(found -> found.threats().size()).orElse(0), building,
                dimension.constructionProgress(village).orElse(0));
    }

    public static VillageBook book(DimensionRuntime dimension, Village village, long gameTime) {
        var status = status(dimension, village);
        var report = dimension.defense().report(village.id());
        var jobs = village.workforce().assignments().entrySet().stream()
                .map(job -> new VillageBook.Count(job.getKey().toString(), job.getValue()))
                .toList();
        var stock = village.stockpile().snapshot().entrySet().stream()
                .filter(entry -> entry.getValue() > 0 && !entry.getKey().equals(Market.CURRENCY))
                .sorted(Comparator.comparing(Map.Entry<ResourceId, Long>::getValue)
                        .reversed().thenComparing(Map.Entry::getKey))
                .limit(STOCK_LINES)
                .map(entry -> new VillageBook.Count(entry.getKey().toString(), entry.getValue()))
                .toList();
        var needs = dimension.growth().needs(village).stream().map(BuildingType::id).map(Object::toString).toList();
        var wanted = dimension.growth().materialsWanted(village.id()).entrySet().stream()
                .map(want -> new VillageBook.Count(want.getKey().toString(), want.getValue()))
                .sorted(Comparator.comparing(VillageBook.Count::id))
                .toList();
        var defense = new VillageBook.Defense(status.guards(), report.map(found -> found.borrowed().size()).orElse(0),
                status.alarm(), status.threats(), report.map(found -> found.shelters()).orElse(0),
                TownHall.built(village).isPresent());
        var network = dimension.network();
        List<VillageBook.Neighbour> neighbours = Neighbourhood.of(dimension.villages().all(),
                        network.settings().neighbourRadius()).lanes().stream()
                .filter(lane -> lane.link().involves(village.id()))
                .map(lane -> new VillageBook.Neighbour(
                        dimension.villages().find(lane.link().other(village.id())).map(Village::name).orElse("?"),
                        lane.distance(), network.network().affinity(lane.link()),
                        network.network().road(lane.link()).isPresent()))
                .sorted(Comparator.comparingInt(VillageBook.Neighbour::distance))
                .toList();
        int caravans = (int) network.network().caravans().stream().filter(caravan -> caravan.involves(village.id())).count();
        return new VillageBook(village.name(), GameTime.day(gameTime) + 1, village.population(), village.homes(),
                village.stockpile().amount(Market.CURRENCY), jobs, stock, needs, wanted, status.building(),
                status.progress(), defense, neighbours, caravans);
    }
}
