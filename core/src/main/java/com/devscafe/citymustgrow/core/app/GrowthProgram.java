package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * How a village raises the building it decided on (docs/decisions/formula-das-vilas.md, step 1):
 * one program for the village living in the world and for one grown in a dry run, so a generated
 * village is what that village would have built. Pure: the blueprints, what the village built and
 * who may work come in through ports.
 *
 * <p>A building is raised ({@link #raise}) by improving one that stands into it where the type is
 * what another turns into ({@link #improve}: the oldest that can grow, else over a neighbour,
 * {@link #join}); else on a lot of its own, a generated building at its smallest where its first
 * size has no room. Of two town halls standing, the old one comes down ({@link #retireOldSeat}).
 */
public final class GrowthProgram {

    /** A building the village built: on which lot, from which blueprint, turned how. */
    public record Built(Lot lot, ResourceId blueprint, int rotation) {
    }

    /** Port: the blueprints a village builds from. */
    public interface Designs {

        /** The blueprint with this id, as it was built (dressed already). */
        Optional<Blueprint> find(ResourceId blueprint);

        /** The blueprint of {@code template} dressed in the village's style and colour. */
        Optional<Blueprint> dressed(ResourceId template, Village village);
    }

    /** Port: what each village built and how (an improvement must know what it replaces). */
    public interface Works {

        List<Built> of(VillageId village);

        /** The building on {@code lot} is no more (taken down, or replaced by what goes up there). */
        void forget(VillageId village, Lot lot);
    }

    /** Port: who may work, and what the world allows. */
    public interface Hands {

        /** Whether the village may start a work now (R2.11: calm, and the server not at its most works). */
        boolean mayStart(Village village);

        /** The village's librarian level (RP.5): it decides what is built; {@link VillageGrowth#ANY_LEVEL} if the rule is off. */
        int librarian(Village village);

        /** The village's cartographer level (R2.21): it chooses the site; {@link VillageGrowth#ANY_LEVEL} if the rule is off. */
        int cartographer(Village village);

        /** Whether the village's people may change blocks (the {@code mob_griefing} rule): else no house is taken in. */
        boolean mayTakeDown();

        /** Everyone may always do everything: a dry run. */
        Hands ALWAYS = new Hands() {
            @Override
            public boolean mayStart(Village village) {
                return true;
            }

            @Override
            public int librarian(Village village) {
                return VillageGrowth.ANY_LEVEL.applyAsInt(village);
            }

            @Override
            public int cartographer(Village village) {
                return VillageGrowth.ANY_LEVEL.applyAsInt(village);
            }

            @Override
            public boolean mayTakeDown() {
                return true;
            }
        };
    }

    private final Progression progression;
    private final ConstructionService service;
    private final Designs designs;
    private final Works works;
    private final Hands hands;

    public GrowthProgram(Progression progression, ConstructionService service, Designs designs, Works works, Hands hands) {
        this.progression = progression;
        this.service = service;
        this.designs = designs;
        this.works = works;
        this.hands = hands;
    }

    /** The village's buildings that stand: no plot set aside, nothing under way. */
    public static Stream<Lot> standing(Village village) {
        return village.plan().lots().stream()
                .filter(lot -> !Plots.isPlot(lot) && !village.isUnderway(lot));
    }

    /**
     * What holds a building of {@code type} back before any room is looked for: no work may start now
     * ({@link Outcome#NOT_NOW}: not calm, or the server has its most works going and this village none),
     * or, for anything but the town hall, the village has no librarian to decide it or no cartographer
     * to site it. Empty if nothing does.
     */
    public Optional<Outcome> held(Village village, BuildingType type) {
        if (!hands.mayStart(village)) {
            return Optional.of(Outcome.NOT_NOW);
        }
        if (type.id().equals(VillageLevel.TOWN_HALL)) {
            return Optional.empty();
        }
        if (hands.librarian(village) < 1) {
            return Optional.of(Outcome.NO_LIBRARIAN);
        }
        if (hands.cartographer(village) < 1) {
            return Optional.of(Outcome.NO_CARTOGRAPHER);
        }
        return Optional.empty();
    }

    /**
     * Starts a building of {@code type} from {@code template}: where the type is what another turns
     * into, by improving one that stands; else on a lot of its own, a generated building at its
     * smallest where its first size has no room.
     */
    public Outcome raise(Village village, BuildingType type, ResourceId template, Terrain ground) {
        return raise(village, type, template, ground, Optional.empty());
    }

    /**
     * As {@link #raise(Village, BuildingType, ResourceId, Terrain)}; an improvement tries the
     * building on the lot whose origin is {@code preferred} first (a governor's order to improve it,
     * decision mao-do-cartografo).
     */
    public Outcome raise(Village village, BuildingType type, ResourceId template, Terrain ground,
                         Optional<com.devscafe.citymustgrow.core.village.Position> preferred) {
        var improved = progression.improvedFrom(type.id());
        if (!improved.isEmpty()) {
            var outcome = improve(village, type, template, improved, ground, preferred);
            // Fourth playtest: a capital never had a church to grow into a cathedral, and its manor,
            // between a river and a house, no room to grow into a castle. What none of the village's
            // buildings can grow into, even taking in a neighbour, is built on a lot of its own: the
            // old one stays as it is, but for the town hall, taken down once the new one stands
            // ({@link #retireOldSeat}).
            if (outcome != Outcome.NO_ROOM) {
                return outcome;
            }
        }
        // A building that grows where it stands (the town hall) keeps the rest of its plot to grow on.
        boolean grounds = type.upgradesTo().isPresent();
        var outcome = designs.dressed(template, village)
                .map(found -> service.start(village, type.id(), found, ground, type.placement(), grounds))
                .orElse(Outcome.NO_TEMPLATE);
        if (outcome == Outcome.NO_ROOM) {
            // A generated building is made to fit: where its first size has no room, its smallest may.
            outcome = VillageDesigns.smallest(village, type)
                    .flatMap(small -> designs.dressed(small, village))
                    .map(found -> service.start(village, type.id(), found, ground, type.placement(), grounds))
                    .orElse(outcome);
        }
        return outcome;
    }

    /**
     * A village whose town hall of a higher grade was built on a lot of its own (the old one had no
     * room to grow) takes the old one down, its ground the plaza's again: of two halls standing, the
     * lower grade comes down ({@link ConstructionService#demolish}: only with free beds for whoever
     * sleeps in it). The old hall's lot if its demolition started.
     */
    public Optional<Lot> retireOldSeat(Village village) {
        if (village.construction().isPresent()) {
            return Optional.empty();
        }
        var seats = standing(village).filter(lot -> VillageLevel.isTownHall(lot.building()))
                .sorted(Comparator.comparingInt((Lot lot) -> VillageLevel.SEATS.indexOf(lot.building())))
                .toList();
        if (seats.size() < 2) {
            return Optional.empty();
        }
        var old = seats.getFirst();
        var work = known(village, old);
        var blueprint = work.flatMap(built -> designs.find(built.blueprint()));
        if (blueprint.isEmpty() || service.demolish(village, old, blueprint.get(), work.get().rotation()) != Outcome.STARTED) {
            return Optional.empty();
        }
        works.forget(village.id(), old);
        return Optional.of(old);
    }

    /**
     * Improves one of the village's buildings into a {@code type} where it stands
     * ({@link ConstructionService#upgrade}): the oldest of the kinds that turn into it
     * ({@code from}) whose lot can take one of the type's templates, the village's choice
     * ({@code first}) tried first. Only buildings the village built itself are improved (it knows
     * what they are made of). Else one may grow over a neighbour ({@link #join}).
     * {@link Outcome#NO_ROOM} if none can grow.
     */
    private Outcome improve(Village village, BuildingType type, ResourceId first, List<ResourceId> from, Terrain ground,
                            Optional<com.devscafe.citymustgrow.core.village.Position> preferred) {
        var templates = new ArrayList<>(type.templatesFor(village.site().landscape()));
        Collections.rotate(templates, -Math.max(0, templates.indexOf(first)));
        var growing = standing(village).filter(standing -> from.contains(standing.building()))
                .sorted(Comparator.comparing((Lot lot) -> preferred.filter(lot.origin()::equals).isEmpty()))
                .toList();
        for (var lot : growing) {
            var old = known(village, lot);
            var oldBlueprint = old.flatMap(built -> designs.find(built.blueprint()));
            if (oldBlueprint.isEmpty()) {
                continue;
            }
            // What the generator makes of the building as it stands comes first: the same house, grown.
            var candidates = new ArrayList<>(VillageDesigns.grown(village, type, lot, old.get().blueprint()));
            candidates.addAll(templates);
            for (var template : candidates) {
                var found = designs.dressed(template, village);
                if (found.isEmpty()) {
                    continue;
                }
                var outcome = service.upgrade(village, lot, oldBlueprint.get(), old.get().rotation(), type.id(), found.get(), ground);
                if (outcome == Outcome.STARTED) {
                    // The old building is no more: nothing of it is repaired while the new one goes up.
                    works.forget(village.id(), lot);
                    return outcome;
                }
                if (outcome != Outcome.NO_ROOM) {
                    return outcome;
                }
            }
        }
        return join(village, type, templates, ground);
    }

    /**
     * No building of the village can grow into a {@code type} on free ground: one may grow over a
     * neighbour, the two lots joined into one ({@link ConstructionService#join}). The neighbour is
     * a building of a kind that grows into the type too (a house, for a house), or for the town hall
     * any building but another hall; one the village built itself, the one with the fewest beds
     * first; whoever lives in it must have a free bed elsewhere. {@link Outcome#NO_ROOM} if nothing
     * can be joined, or if the village's people may change no block.
     */
    private Outcome join(Village village, BuildingType type, List<ResourceId> templates, Terrain ground) {
        if (!hands.mayTakeDown()) {
            return Outcome.NO_ROOM;
        }
        var from = progression.improvedFrom(type.id());
        var kinds = progression.grownFrom(type.id());
        // The town hall, of any grade, may take in any building of the village's beside it (fourth
        // playtest: a manor between a farm and a house could never become a castle); others only one
        // of their own kind (a house, for a house).
        boolean seat = VillageLevel.isTownHall(type.id());
        var standings = new ArrayList<BuildOrder.Standing>();
        for (var lot : standing(village).filter(standing -> kinds.contains(standing.building())
                || seat && !VillageLevel.isTownHall(standing.building())).toList()) {
            known(village, lot).flatMap(built -> designs.find(built.blueprint())
                            .map(found -> new BuildOrder.Standing(found, lot, built.rotation())))
                    .ifPresent(standings::add);
        }
        for (var old : standings.stream().filter(standing -> from.contains(standing.lot().building())).toList()) {
            var candidates = new ArrayList<>(VillageDesigns.grown(village, type, old.lot(), old.blueprint().id()));
            candidates.addAll(templates);
            for (var template : candidates) {
                var found = designs.dressed(template, village);
                if (found.isEmpty()) {
                    continue;
                }
                int reach = Math.max(found.get().width(), found.get().depth());
                var neighbours = standings.stream()
                        .filter(other -> !other.lot().equals(old.lot()) && other.lot().overlaps(old.lot(), reach))
                        .sorted(Comparator.comparingInt((BuildOrder.Standing other) -> ConstructionService.beds(other.blueprint())))
                        .toList();
                for (var neighbour : neighbours) {
                    var outcome = service.join(village, old, neighbour, type.id(), found.get(), ground);
                    if (outcome == Outcome.STARTED) {
                        works.forget(village.id(), old.lot());
                        works.forget(village.id(), neighbour.lot());
                        return outcome;
                    }
                    if (outcome != Outcome.NO_ROOM) {
                        return outcome;
                    }
                }
            }
        }
        return Outcome.NO_ROOM;
    }

    /**
     * The longest side the generator draws any building {@code kind} is improved into, grade after
     * grade: a town hall's plot is set aside that wide, so the hall grows where it stands.
     */
    public static int grownSide(List<BuildingType> buildings, ResourceId kind) {
        int side = 0;
        var seen = new java.util.TreeSet<ResourceId>();
        var next = Optional.of(kind);
        while (next.isPresent() && seen.add(next.get())) {
            var id = next.get();
            var type = buildings.stream().filter(known -> known.id().equals(id)).findFirst();
            side = Math.max(side, type.flatMap(BuildingType::generated).map(BuildingType.Generated::maxSize).orElse(0));
            next = type.flatMap(BuildingType::upgradesTo);
        }
        return side;
    }

    private Optional<Built> known(Village village, Lot lot) {
        return works.of(village.id()).stream().filter(built -> built.lot().equals(lot)).findFirst();
    }
}
