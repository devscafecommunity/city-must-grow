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
import com.devscafe.citymustgrow.core.village.Grounds;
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
 *
 * <p>A building that grows a grade where it stands (the town hall into a manor, then a castle)
 * keeps the rest of its plot as its {@link Grounds}, and grows over them: the larger building is
 * turned to face where the old one faced, its door on the old door's line.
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
        return start(village, building, blueprint, terrain, placement, false);
    }

    /**
     * As {@link #start(Village, ResourceId, Blueprint, Terrain, Placement)}; with {@code grounds},
     * a building raised in the middle of the plot set aside for it keeps the rest of the plot as its
     * {@link Grounds}, to grow on later. Then only its own lot need still be fit to build on: the
     * grounds are looked at again when it grows.
     */
    public Outcome start(Village village, ResourceId building, Blueprint blueprint, Terrain terrain, Placement placement,
                         boolean grounds) {
        // Beside the works under way, as many as its builder's tables allow (decision oficinas-vivas §3).
        if (!BuilderSlots.free(village)) {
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
        var plot = roomy.filter(set -> planner.stillFits(grounds ? centred(set, building, blueprint) : set, terrain));
        if (roomy.isPresent() && plot.isEmpty()) {
            village.plan().remove(roomy.get());
        }
        var lot = plot.map(set -> centred(set, building, blueprint))
                .or(() -> sited(village, building, blueprint, terrain, placement));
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
        if (grounds) {
            plot.ifPresent(set -> Grounds.setAside(village.plan(), lot.get(), set));
        }
        village.startConstruction(new Construction(lot.get(), blueprint.id(), Orientation.facingCenter(blueprint, lot.get(), center)));
        repository.save(village);
        return Outcome.STARTED;
    }

    /**
     * Port: the lands a lot is looked for on in turn ({@link com.devscafe.citymustgrow.core.cartography.Siting}:
     * the governor's orders); {@link #ANYWHERE}, the village's land alone.
     */
    @FunctionalInterface
    public interface Sites {

        List<Land> lands(Village village, ResourceId building, int width, int depth, Land land);

        Sites ANYWHERE = (village, building, width, depth, land) -> List.of(land);
    }

    private Sites sites = Sites.ANYWHERE;

    /** Lots are looked for on the lands {@code by} gives (decision mao-do-cartografo). */
    public ConstructionService sitedBy(Sites by) {
        this.sites = Objects.requireNonNull(by, "sites");
        return this;
    }

    /** The first lot the planner finds on the lands the sites give, tried in turn. */
    private Optional<Lot> sited(Village village, ResourceId building, Blueprint blueprint, Terrain terrain, Placement placement) {
        for (var land : sites.lands(village, building, blueprint.width(), blueprint.depth(), lands.apply(village))) {
            var lot = planner.plan(building, blueprint.width(), blueprint.depth(), land, village.plan(), terrain, placement);
            if (lot.isPresent()) {
                return lot;
            }
        }
        return Optional.empty();
    }

    /** The lot of {@code blueprint} in the middle of {@code plot}. */
    private static Lot centred(Lot plot, ResourceId building, Blueprint blueprint) {
        return new Lot(building, new Position(plot.origin().x() + (plot.width() - blueprint.width()) / 2, plot.origin().y(),
                plot.origin().z() + (plot.depth() - blueprint.depth()) / 2), blueprint.width(), blueprint.depth());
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
     *
     * <p>A building with {@link Grounds}, or one that holds the village's center (its town hall,
     * where the bell is), grows where it stands instead ({@link #inPlace}): turned to face as it
     * faced, its door on the old door's line, over its grounds (which then go round the new lot).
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
        var grounds = Grounds.area(village.plan(), old);
        var placed = grounds.isPresent() || old.distanceSquaredTo(center) == 0
                ? Optional.of(inPlace(old, oldBlueprint, oldRotation, building, blueprint))
                        .filter(grown -> planner.fitsGrown(grown.lot(), old, grounds, village.plan(), terrain))
                : Optional.<Placed>empty();
        // Where it cannot grow as it faces, its grounds are given up and it grows as any building
        // does, turned if need be (fourth playtest: a hall between a farm and a house had room for
        // its manor only turned); they are set aside again round it if that finds no room either.
        if (placed.isEmpty()) {
            grounds.ifPresent(area -> Grounds.release(village.plan(), old));
        }
        var lot = placed.map(Placed::lot)
                .or(() -> planner.enlarge(old, building, blueprint.width(), blueprint.depth(), center, village.plan(), terrain))
                .or(() -> blueprint.isSquare() ? Optional.empty()
                        : planner.enlarge(old, building, blueprint.depth(), blueprint.width(), center, village.plan(), terrain));
        if (lot.isEmpty()) {
            grounds.filter(area -> placed.isEmpty()).ifPresent(area -> Grounds.setAside(village.plan(), old, area));
            return Outcome.NO_ROOM;
        }
        if (!Payment.tryPay(village.stockpile(), cost, groups)) {
            grounds.filter(area -> placed.isEmpty()).ifPresent(area -> Grounds.setAside(village.plan(), old, area));
            return Outcome.CANNOT_AFFORD;
        }
        if (placed.isPresent()) {
            Grounds.release(village.plan(), old);
        }
        village.plan().replace(old, lot.get());
        // Grounds the building has outgrown are given up; what is left of them goes round it.
        grounds.filter(area -> placed.isPresent() && Grounds.holds(area, lot.get()))
                .ifPresent(area -> Grounds.setAside(village.plan(), lot.get(), area));
        int rotation = placed.map(Placed::rotation).orElseGet(() -> Orientation.facingCenter(blueprint, lot.get(), center));
        village.startConstruction(Construction.upgrade(lot.get(), blueprint.id(), rotation,
                new Construction.Replaced(old, oldBlueprint.id(), oldRotation)));
        repository.save(village);
        return Outcome.STARTED;
    }

    /** A building's lot and the quarter turns it is raised with. */
    record Placed(Lot lot, int rotation) {
    }

    /**
     * Where the building on {@code old} (built from {@code oldBlueprint}, turned {@code oldRotation})
     * stands once grown into {@code blueprint} where it is: turned so its front faces where the old
     * front faced, its door (of a building the generator drew: its {@code ENTRANCE}) on the line of
     * the old door across that front, else in the middle of the old lot, and the old lot within it
     * as far as it is the larger. Whether the ground allows it is not asked here.
     */
    static Placed inPlace(Lot old, Blueprint oldBlueprint, int oldRotation, ResourceId building, Blueprint blueprint) {
        var facing = oldBlueprint.front().rotated(oldRotation);
        int rotation = java.util.stream.IntStream.range(0, 4)
                .filter(turns -> blueprint.front().rotated(turns) == facing)
                .findFirst().orElse(0);
        boolean sideways = rotation % 2 == 1;
        int width = sideways ? blueprint.depth() : blueprint.width();
        int depth = sideways ? blueprint.width() : blueprint.depth();
        int x = old.origin().x() + Math.floorDiv(old.width() - width, 2);
        int z = old.origin().z() + Math.floorDiv(old.depth() - depth, 2);
        var oldDoor = door(old, oldBlueprint.id(), oldRotation);
        var newDoor = door(new Lot(building, new Position(0, old.origin().y(), 0), width, depth), blueprint.id(), rotation);
        if (oldDoor.isPresent() && newDoor.isPresent()) {
            if (facing.dx() == 0) {
                x = oldDoor.get().x() - newDoor.get().x();
            } else {
                z = oldDoor.get().z() - newDoor.get().z();
            }
        }
        if (width >= old.width()) {
            x = Math.clamp(x, old.maxX() - width + 1, old.origin().x());
        }
        if (depth >= old.depth()) {
            z = Math.clamp(z, old.maxZ() - depth + 1, old.origin().z());
        }
        return new Placed(new Lot(building, new Position(x, old.origin().y(), z), width, depth), rotation);
    }

    /** Where the door of a building the generator drew stands on its lot; empty for a template's. */
    private static Optional<Position> door(Lot lot, ResourceId blueprint, int rotation) {
        return GeneratedPlaces.of(lot, blueprint, rotation, com.devscafe.citymustgrow.core.structure.Anchor.Kind.ENTRANCE)
                .stream().findFirst().map(GeneratedPlaces.Place::at);
    }

    /**
     * As {@link #upgrade}, the new building taking the ground of a {@code neighbour} too, which
     * comes down with the old one: two small lots become a large one
     * ({@link LotPlanner#enlargeOver}). Whoever lived in the neighbour is housed first: with fewer
     * free beds in the village than the neighbour has ({@link #beds}), nothing is joined. Its
     * material goes into the new building like the old one's, and what the new one does not use
     * goes back to the stock.
     */
    public Outcome join(Village village, BuildOrder.Standing old, BuildOrder.Standing neighbour, ResourceId building,
                        Blueprint blueprint, Terrain terrain) {
        if (village.construction().isPresent()) {
            return Outcome.BUSY;
        }
        var lots = village.plan().lots();
        if (!lots.contains(old.lot()) || !lots.contains(neighbour.lot()) || old.lot().equals(neighbour.lot())
                || village.homes() - village.population() < beds(neighbour.blueprint())) {
            return Outcome.NO_ROOM;
        }
        var olds = List.of(old.blueprint(), neighbour.blueprint());
        var cost = upgradeCost(blueprint, olds);
        if (!Payment.canPay(village.stockpile(), cost, groups)) {
            return Outcome.CANNOT_AFFORD;
        }
        var center = village.site().center();
        // Its grounds are given up for it to grow over (and set aside again if it cannot).
        var grounds = Grounds.release(village.plan(), old.lot());
        var lot = planner.enlargeOver(old.lot(), neighbour.lot(), building, blueprint.width(), blueprint.depth(), center,
                        village.plan(), terrain)
                .or(() -> blueprint.isSquare() ? Optional.empty()
                        : planner.enlargeOver(old.lot(), neighbour.lot(), building, blueprint.depth(), blueprint.width(),
                                center, village.plan(), terrain));
        if (lot.isEmpty() || !Payment.tryPay(village.stockpile(), cost, groups)) {
            grounds.ifPresent(area -> Grounds.setAside(village.plan(), old.lot(), area));
            return lot.isEmpty() ? Outcome.NO_ROOM : Outcome.CANNOT_AFFORD;
        }
        giveBack(village, spare(blueprint, olds), olds);
        village.plan().remove(neighbour.lot());
        village.plan().replace(old.lot(), lot.get());
        village.startConstruction(Construction.joining(lot.get(), blueprint.id(),
                Orientation.facingCenter(blueprint, lot.get(), center),
                new Construction.Replaced(old.lot(), old.blueprint().id(), old.rotation()),
                List.of(new Construction.Replaced(neighbour.lot(), neighbour.blueprint().id(), neighbour.rotation()))));
        repository.save(village);
        return Outcome.STARTED;
    }

    /**
     * Starts taking down the building on {@code lot} (built from {@code blueprint}, turned
     * {@code rotation}). Whoever lives there is housed first: with fewer free beds in the village
     * than the building has, it stays. The lot is the village's until the work is done
     * ({@link #demolished}).
     */
    public Outcome demolish(Village village, Lot lot, Blueprint blueprint, int rotation) {
        return demolish(village, lot, blueprint, rotation, false);
    }

    /**
     * As {@link #demolish(Village, Lot, Blueprint, int)}; with {@code whateverTheBeds} (debug) the
     * building comes down even if whoever sleeps in it has no other bed.
     */
    public Outcome demolish(Village village, Lot lot, Blueprint blueprint, int rotation, boolean whateverTheBeds) {
        if (village.construction().isPresent()) {
            return Outcome.BUSY;
        }
        if (!village.plan().lots().contains(lot)
                || (!whateverTheBeds && village.homes() - village.population() < beds(blueprint))) {
            return Outcome.NO_ROOM;
        }
        village.startConstruction(Construction.demolition(lot, blueprint.id(), rotation));
        repository.save(village);
        return Outcome.STARTED;
    }

    /**
     * The building of the village's demolition is down: its lot is free ground again and what it
     * was made of goes back to the stock. What went back; nothing if the village demolishes nothing.
     */
    public java.util.Map<ResourceId, Long> demolished(Village village, Blueprint blueprint) {
        var construction = village.construction().filter(Construction::demolition);
        if (construction.isEmpty()) {
            return java.util.Map.of();
        }
        var back = giveBack(village, costs.costOf(blueprint.bill()), List.of(blueprint));
        Grounds.release(village.plan(), construction.get().lot());
        village.plan().remove(construction.get().lot());
        village.finishConstruction();
        repository.save(village);
        return back;
    }

    /**
     * Debug: puts in the village's stock what {@code blueprint} costs. A cost by tag is given as
     * the member of the tag the village holds most of; if it holds none, as the member
     * {@code memberOf} names for the tag (nothing, if it names none). What was given.
     */
    public java.util.Map<ResourceId, Long> grant(Village village, Blueprint blueprint,
                                                 java.util.function.Function<ResourceId, java.util.Optional<ResourceId>> memberOf) {
        var given = new java.util.TreeMap<ResourceId, Long>();
        costs.costOf(blueprint.bill()).forEach((key, amount) -> {
            if (amount <= 0) {
                return;
            }
            switch (key) {
                case MaterialKey.Item item -> given.merge(item.id(), amount, Long::sum);
                case MaterialKey.Tag tag -> mostHeld(village, tag).or(() -> memberOf.apply(tag.id()))
                        .ifPresent(member -> given.merge(member, amount, Long::sum));
            }
        });
        given.forEach(village.stockpile()::deposit);
        repository.save(village);
        return java.util.Map.copyOf(given);
    }

    /** The member of {@code tag} the village holds most of, if it holds any. */
    private java.util.Optional<ResourceId> mostHeld(Village village, MaterialKey.Tag tag) {
        return village.stockpile().snapshot().entrySet().stream()
                .filter(held -> groups.contains(tag.id(), held.getKey()))
                .filter(held -> held.getValue() > 0)
                .max(java.util.Map.Entry.<ResourceId, Long>comparingByValue().thenComparing(
                        java.util.Map.Entry.comparingByKey(java.util.Comparator.reverseOrder())))
                .map(java.util.Map.Entry::getKey);
    }

    /**
     * The beds a building has: whoever sleeps in them needs another when it comes down. A bed is
     * two blocks, head and foot, each billed as a bed.
     */
    public static int beds(Blueprint blueprint) {
        long halves = blueprint.bill().entrySet().stream()
                .filter(entry -> entry.getKey().path().endsWith("_bed"))
                .mapToLong(java.util.Map.Entry::getValue)
                .sum();
        return (int) ((halves + 1) / 2);
    }

    /**
     * What improving a building from {@code old} into {@code blueprint} takes: the new one's
     * materials less the old one's, which come out of it and go back in (never below nothing).
     */
    public java.util.Map<MaterialKey, Long> upgradeCost(Blueprint blueprint, Blueprint old) {
        return upgradeCost(blueprint, List.of(old));
    }

    /** As above, with every building of {@code olds} coming out and going back in. */
    public java.util.Map<MaterialKey, Long> upgradeCost(Blueprint blueprint, List<Blueprint> olds) {
        var cost = new java.util.LinkedHashMap<MaterialKey, Long>(costs.costOf(blueprint.bill()));
        had(olds).forEach((key, had) -> cost.computeIfPresent(key, (same, owed) -> owed > had ? owed - had : null));
        return java.util.Map.copyOf(cost);
    }

    /** What comes out of {@code olds} and {@code blueprint} has no use for. */
    private java.util.Map<MaterialKey, Long> spare(Blueprint blueprint, List<Blueprint> olds) {
        var spare = had(olds);
        costs.costOf(blueprint.bill()).forEach((key, owed) -> spare.computeIfPresent(key, (same, had) -> had > owed ? had - owed : null));
        return spare;
    }

    private java.util.Map<MaterialKey, Long> had(List<Blueprint> olds) {
        var had = new java.util.LinkedHashMap<MaterialKey, Long>();
        olds.forEach(old -> costs.costOf(old.bill()).forEach((key, amount) -> had.merge(key, amount, Long::sum)));
        return had;
    }

    /**
     * Puts materials back in the village's stock: an item as itself, a cost by tag as the member of
     * the tag the village holds most of; if it holds none, as the first member of the tag among
     * {@code from}, the buildings the material comes out of (lost if they have none). What went back.
     */
    private java.util.Map<ResourceId, Long> giveBack(Village village, java.util.Map<MaterialKey, Long> materials,
                                                     List<Blueprint> from) {
        var back = new java.util.TreeMap<ResourceId, Long>();
        materials.forEach((key, amount) -> {
            if (amount <= 0) {
                return;
            }
            switch (key) {
                case MaterialKey.Item item -> back.merge(item.id(), amount, Long::sum);
                case MaterialKey.Tag tag -> mostHeld(village, tag)
                        .or(() -> from.stream().flatMap(blueprint -> blueprint.bill().keySet().stream())
                                .filter(item -> groups.contains(tag.id(), item))
                                .sorted()
                                .findFirst())
                        .ifPresent(member -> back.merge(member, amount, Long::sum));
            }
        });
        back.forEach(village.stockpile()::deposit);
        return java.util.Map.copyOf(back);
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
        if (construction.get().demolition()) {
            // What already came down goes back to the stock; what is left of the building is nobody's.
            int steps = Math.max(1, BuildOrder.demolition(blueprint).size());
            int done = Math.min(steps, construction.get().stepsDone());
            var share = new java.util.LinkedHashMap<MaterialKey, Long>();
            costs.costOf(blueprint.bill()).forEach((key, amount) -> share.put(key, amount * done / steps));
            var back = giveBack(village, share, List.of(blueprint));
            village.plan().remove(construction.get().lot());
            village.finishConstruction();
            repository.save(village);
            return back;
        }
        if (construction.get().repair() || construction.get().replaces().isPresent()) {
            // The building stays (as far as the improvement got); what was not put in is not refunded.
            village.finishConstruction();
            repository.save(village);
            return java.util.Map.of();
        }
        int total = Math.max(1, BuildOrder.steps(blueprint).size());
        int left = Math.max(0, total - construction.get().stepsDone());
        var unbuilt = new java.util.LinkedHashMap<MaterialKey, Long>();
        costs.costOf(blueprint.bill()).forEach((key, amount) -> unbuilt.put(key, amount * left / total));
        var refund = giveBack(village, unbuilt, List.of(blueprint));
        var lot = construction.get().lot();
        var grounds = Grounds.release(village.plan(), lot);
        village.plan().remove(lot);
        // The ground it kept to grow on is set aside for it again, as it was before it started.
        grounds.ifPresent(area -> village.plan().add(new Lot(Plots.of(lot.building()), area.origin(), area.width(),
                area.depth())));
        village.finishConstruction();
        repository.save(village);
        return refund;
    }

    public void finish(Village village) {
        village.finishConstruction();
        repository.save(village);
    }
}
