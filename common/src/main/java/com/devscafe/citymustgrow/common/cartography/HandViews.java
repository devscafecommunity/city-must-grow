package com.devscafe.citymustgrow.common.cartography;

import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.cartography.Road;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.protocol.HandView;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Optional;

/** The plan of a village as the Hand's screen and outlines show it ({@link HandView}). */
final class HandViews {

    private HandViews() {
    }

    static HandView of(HandPlan plan, LevelGrowth growth, Orders orders, Optional<Lot> proposal, String verdict) {
        var village = plan.village();
        var center = village.site().center();
        var pinnable = plan.pinnable();
        var lots = new ArrayList<HandView.LotLine>();
        for (var lot : village.plan().lots()) {
            boolean standing = plan.standing(lot.origin()).filter(lot::equals).isPresent();
            var kind = Plots.isPlot(lot) ? HandView.LotKind.PLOT : village.isUnderway(lot) ? HandView.LotKind.UNDERWAY : HandView.LotKind.BUILT;
            var upgrade = standing ? plan.improvesInto(lot).filter(pinnable::contains).map(Object::toString).orElse("") : "";
            lots.add(line(lot, kind, upgrade, standing && plan.demolishable(lot), orders.demolitions().contains(lot.origin())));
        }
        proposal.ifPresent(lot -> lots.add(line(lot, HandView.LotKind.PROPOSED, "", false, false)));
        var zones = orders.zones().stream()
                .map(zone -> new HandView.ZoneLine(HandView.ZoneKind.valueOf(zone.kind().name()), zone.minX(), zone.minZ(), zone.maxX(),
                        zone.maxZ()))
                .toList();
        var pin = orders.pin().map(pinned -> new HandView.PinLine(pinned.building().toString(), pinned.spot().isPresent(),
                        pinned.spot().map(spot -> spot.x()).orElse(0), pinned.spot().map(spot -> spot.z()).orElse(0),
                        pinned.lot().isPresent(), pinned.lot().map(at -> at.x()).orElse(0), pinned.lot().map(at -> at.z()).orElse(0),
                        !pinnable.contains(pinned.building())))
                .orElse(HandView.PinLine.NONE);
        var needs = plan.ranking().stream()
                .map(ranked -> new HandView.NeedLine(ranked.need().id().toString(), ranked.wanted(),
                        ranked.answers().isEmpty() ? "" : ranked.answers().getFirst().id().toString()))
                .toList();
        var roads = orders.roads().stream().map(HandViews::road).toList();
        var why = growth.lastDecision(village.id()).stream()
                .map(attempt -> new HandView.WhyLine(attempt.building().toString(), attempt.outcome().name().toLowerCase(Locale.ROOT)))
                .toList();
        var edge = plan.land().edge().stream().map(column -> new HandView.Edge(column.x(), column.z())).toList();
        return new HandView(false, true, village.name(), center.x(), center.y(), center.z(), edge, lots, zones, pin,
                pinnable.stream().map(Object::toString).toList(), needs, roads, why, verdict);
    }

    private static HandView.LotLine line(Lot lot, HandView.LotKind kind, String upgrade, boolean demolish, boolean ordered) {
        return new HandView.LotLine(lot.building().toString(), kind, lot.origin().x(), lot.origin().y(), lot.origin().z(), lot.width(),
                lot.depth(), upgrade, demolish, ordered);
    }

    private static HandView.RoadLine road(Road road) {
        int columns = Math.max(1, road.columns().size());
        return new HandView.RoadLine(road.from().x(), road.from().z(), road.to().x(), road.to().z(),
                Math.min(100, road.laid() * 100 / columns));
    }
}
