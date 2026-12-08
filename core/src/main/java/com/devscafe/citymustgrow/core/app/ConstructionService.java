package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.economy.Payment;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.village.Placement;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Use case: a village starts and finishes buildings. Starting needs a free lot and the whole
 * material cost, paid up front from the stock (nothing is paid without land, nothing is reserved
 * without the materials); the building then faces the village center. A building with a plot set
 * aside for it ({@link Plots}) goes there, if it fits. The stone of the foundation the chosen lot
 * needs ({@link Earthworks}, R2.3) is paid with the rest.
 */
public final class ConstructionService {

    public enum Outcome { STARTED, BUSY, CANNOT_AFFORD, NO_ROOM, NO_TEMPLATE,
        /** No librarian to decide it is needed and can be paid for (RP.5). */
        NO_LIBRARIAN,
        /** No cartographer to choose and check its site (RP.5). */
        NO_CARTOGRAPHER,
        /** Not now: the village is under alarm or threat, or the server has too many works going (R2.11). */
        NOT_NOW }

    private final VillageRepository repository;
    private final LotPlanner planner;
    private final MaterialCosts costs;
    private final ItemGroups groups;
    /** The land each village builds on. */
    private final Function<Village, Land> lands;

    /** Every village builds on the round land of the planner's settings ({@link LotPlanner#heart}). */
    public ConstructionService(VillageRepository repository, LotPlanner planner, MaterialCosts costs, ItemGroups groups) {
        this(repository, planner, costs, groups, village -> planner.heart(village.site().center()));
    }

    public ConstructionService(VillageRepository repository, LotPlanner planner, MaterialCosts costs, ItemGroups groups,
                               Function<Village, Land> lands) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.planner = Objects.requireNonNull(planner, "planner");
        this.costs = Objects.requireNonNull(costs, "costs");
        this.groups = Objects.requireNonNull(groups, "groups");
        this.lands = Objects.requireNonNull(lands, "lands");
    }

    /** Starts a building known only by its blueprint (the lot is recorded under the blueprint id). */
    public Outcome start(Village village, Blueprint blueprint, Terrain terrain) {
        return start(village, blueprint.id(), blueprint, terrain);
    }

    /** Starts a building of kind {@code building} (e.g. {@code citymustgrow:house}) from {@code blueprint}. */
    public Outcome start(Village village, ResourceId building, Blueprint blueprint, Terrain terrain) {
        return start(village, building, blueprint, terrain, Placement.CENTER);
    }

    /** As {@link #start(Village, ResourceId, Blueprint, Terrain)}, the lot chosen for its {@link Placement}. */
    public Outcome start(Village village, ResourceId building, Blueprint blueprint, Terrain terrain, Placement placement) {
        if (village.construction().isPresent()) {
            return Outcome.BUSY;
        }
        var cost = costs.costOf(blueprint.bill());
        if (!Payment.canPay(village.stockpile(), cost, groups)) {
            return Outcome.CANNOT_AFFORD;
        }
        var center = village.site().center();
        var reserved = Plots.plotFor(village.plan(), building);
        // R2.1: a plot set aside long ago is checked again; one the world has since spoiled is given up.
        var roomy = reserved.filter(set -> set.width() >= blueprint.width() && set.depth() >= blueprint.depth());
        var plot = roomy.filter(set -> planner.stillFits(set, terrain));
        if (roomy.isPresent() && plot.isEmpty()) {
            village.plan().remove(roomy.get());
        }
        var lot = plot.map(set -> new Lot(building, new Position(set.origin().x() + (set.width() - blueprint.width()) / 2,
                        set.origin().y(), set.origin().z() + (set.depth() - blueprint.depth()) / 2),
                        blueprint.width(), blueprint.depth()))
                .or(() -> planner.plan(building, blueprint.width(), blueprint.depth(), lands.apply(village), village.plan(),
                        terrain, placement));
        if (lot.isEmpty()) {
            return Outcome.NO_ROOM;
        }
        // R2.3: where the ground falls away under the lot's edge, a stone foundation is paid for too.
        var total = Earthworks.of(lot.get(), terrain).addedTo(cost);
        if (!Payment.tryPay(village.stockpile(), total, groups)) {
            return Outcome.CANNOT_AFFORD;
        }
        plot.ifPresent(village.plan()::remove);
        village.plan().add(lot.get());
        village.startConstruction(new Construction(lot.get(), blueprint.id(), Orientation.facingCenter(blueprint, lot.get(), center)));
        repository.save(village);
        return Outcome.STARTED;
    }

    /**
     * Starts repairing the building on {@code lot} (R3.12): {@code missing} holds the placements an
     * attack took, and only they are paid for, up front like any work. The builder then goes over
     * the whole blueprint and puts back what is not there; what still stands costs it no turn.
     */
    public Outcome repair(Village village, Lot lot, Blueprint blueprint, int rotation,
                          List<com.devscafe.citymustgrow.core.building.Placement> missing) {
        if (village.construction().isPresent()) {
            return Outcome.BUSY;
        }
        if (!village.plan().lots().contains(lot)) {
            return Outcome.NO_ROOM;
        }
        var cost = costs.costOf(repairBill(blueprint, missing));
        if (!Payment.tryPay(village.stockpile(), cost, groups)) {
            return Outcome.CANNOT_AFFORD;
        }
        village.startConstruction(Construction.repair(lot, blueprint.id(), rotation));
        repository.save(village);
        return Outcome.STARTED;
    }

    /**
     * Starts improving the building on {@code old} (built from {@code oldBlueprint}, turned
     * {@code oldRotation}) into a {@code building} from {@code blueprint}, where it stands: on the
     * same lot or on the lot widened into the free ground beside it ({@link LotPlanner#enlarge}),
     * lying either way. The material of the building that comes out goes into the new one, so the
     * village pays only the difference ({@link #upgradeCost}). The new lot takes the old one's turn
     * among the village's lots.
     */
    public Outcome upgrade(Village village, Lot old, Blueprint oldBlueprint, int oldRotation, ResourceId building,
                           Blueprint blueprint, Terrain terrain) {
        if (village.construction().isPresent()) {
            return Outcome.BUSY;
        }
        if (!village.plan().lots().contains(old)) {
            return Outcome.NO_ROOM;
        }
        var cost = upgradeCost(blueprint, oldBlueprint);
        if (!Payment.canPay(village.stockpile(), cost, groups)) {
            return Outcome.CANNOT_AFFORD;
        }
        var center = village.site().center();
        var lot = planner.enlarge(old, building, blueprint.width(), blueprint.depth(), center, village.plan(), terrain)
                .or(() -> blueprint.isSquare() ? Optional.empty()
                        : planner.enlarge(old, building, blueprint.depth(), blueprint.width(), center, village.plan(), terrain));
        if (lot.isEmpty()) {
            return Outcome.NO_ROOM;
        }
        if (!Payment.tryPay(village.stockpile(), cost, groups)) {
            return Outcome.CANNOT_AFFORD;
        }
        village.plan().replace(old, lot.get());
        village.startConstruction(Construction.upgrade(lot.get(), blueprint.id(),
                Orientation.facingCenter(blueprint, lot.get(), center),
                new Construction.Replaced(old, oldBlueprint.id(), oldRotation)));
        repository.save(village);
        return Outcome.STARTED;
    }

    /**
     * What improving a building from {@code old} into {@code blueprint} takes: the new one's
     * materials less the old one's, which come out of it and go back in (never below nothing).
     */
    public java.util.Map<MaterialKey, Long> upgradeCost(Blueprint blueprint, Blueprint old) {
        var cost = new java.util.LinkedHashMap<MaterialKey, Long>(costs.costOf(blueprint.bill()));
        costs.costOf(old.bill()).forEach((key, had) -> cost.computeIfPresent(key, (same, owed) -> owed > had ? owed - had : null));
        return java.util.Map.copyOf(cost);
    }

    /** What putting back {@code missing} of {@code blueprint} takes. */
    public static java.util.Map<ResourceId, Long> repairBill(Blueprint blueprint,
                                                          List<com.devscafe.citymustgrow.core.building.Placement> missing) {
        return new Blueprint(blueprint.id(), blueprint.width(), blueprint.height(), blueprint.depth(), missing,
                blueprint.items(), blueprint.front()).bill();
    }

    /**
     * Gives up an abandoned work: the lot is freed and the share of the materials not yet built in
     * is refunded to the stock ({@code (total - done) / total} of each cost; a cost by tag goes back as
     * the member of the tag the village holds most of, or is lost if it holds none). Returns what was
     * refunded; empty if the village is not building.
     */
    public java.util.Map<ResourceId, Long> abandon(Village village, Blueprint blueprint) {
        var construction = village.construction();
        if (construction.isEmpty()) {
            return java.util.Map.of();
        }
        if (construction.get().repair() || construction.get().replaces().isPresent()) {
            // The building stays (as far as the improvement got); what was not put in is not refunded.
            village.finishConstruction();
            repository.save(village);
            return java.util.Map.of();
        }
        int total = Math.max(1, BuildOrder.steps(blueprint).size());
        int left = Math.max(0, total - construction.get().stepsDone());
        var refund = new java.util.TreeMap<ResourceId, Long>();
        costs.costOf(blueprint.bill()).forEach((key, amount) -> {
            long share = amount * left / total;
            if (share <= 0) {
                return;
            }
            switch (key) {
                case MaterialKey.Item item -> refund.merge(item.id(), share, Long::sum);
                case MaterialKey.Tag tag -> village.stockpile().snapshot().entrySet().stream()
                        .filter(held -> groups.contains(tag.id(), held.getKey()))
                        .max(java.util.Map.Entry.<ResourceId, Long>comparingByValue().thenComparing(
                                java.util.Map.Entry.comparingByKey(java.util.Comparator.reverseOrder())))
                        .ifPresent(held -> refund.merge(held.getKey(), share, Long::sum));
            }
        });
        refund.forEach(village.stockpile()::deposit);
        village.plan().remove(construction.get().lot());
        village.finishConstruction();
        repository.save(village);
        return java.util.Map.copyOf(refund);
    }

    public void finish(Village village) {
        village.finishConstruction();
        repository.save(village);
    }
}
