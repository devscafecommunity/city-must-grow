package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.census.Offices;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.work.BuilderLeash;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

/**
 * The village's builder: an actor of the {@code citymustgrow:builder} persona that works on the
 * village's construction. Villagers with a trade keep it (vanilla jobs matter), so without a
 * builder of its own a natural village, where nearly everyone has a trade, never built anything
 * (second playtest: works stayed at 0%). One is found whenever the village builds, or one of its
 * people takes up the office (decision {@code villagers-oficios-e-governacao} §3: the builder
 * works with tools, so it is an actor, and one of the people); a village that can spare no one
 * sends for a builder from outside, who comes to live in it (the census takes it in).
 */
final class LevelBuilders {

    static final ResourceId BUILDER = ResourceId.parse("citymustgrow:builder");
    /** A builder of the village this close to its center counts as present ({@link BuilderLeash}). */
    private static final int LOOK_AROUND = BuilderLeash.LENGTH;
    /** Between works the builder strolls this close to the center. */
    private static final int HOME_RADIUS = 24;
    /** One of the people takes up the office only if this many could: another always stays a villager. */
    static final int SPARE_RECRUITS = 2;

    private final ServerLevel level;
    private final Personas personas;
    private final Consumer<Village> save;
    private final Map<VillageId, UUID> known = new HashMap<>();
    /** The builders of the works beside the first, by village (decision oficinas-vivas §3). */
    private final Map<VillageId, java.util.List<UUID>> crews = new HashMap<>();

    LevelBuilders(ServerLevel level, Personas personas, Consumer<Village> save) {
        this.level = level;
        this.personas = personas;
        this.save = save;
    }

    /** The village's builder if it has one already (none is sent for). */
    Optional<Actor> existing(Village village) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        return Optional.ofNullable(known.get(village.id()))
                .map(level::getEntity)
                .filter(Actor.class::isInstance)
                .map(Actor.class::cast)
                .filter(Actor::isAlive)
                .or(() -> level.getEntitiesOfClass(Actor.class, new AABB(centerPos).inflate(LOOK_AROUND),
                                actor -> actor.isAlive() && actor.village().filter(village.id()::equals).isPresent()
                                        && actor.persona().filter(BUILDER::equals).isPresent())
                        .stream().findFirst());
    }

    /**
     * The village's builder: the one it had (wherever it wandered: one past everything the village
     * may have a work at is brought back), else one of its builders around, else one of its grown
     * villagers takes up the office where it stands (those with no trade first), else, in a village
     * with no one to spare, a new one sent for at its center. It strolls only near the center
     * between works (second playtest: the builder
     * wandered off into the world and the works stopped); a work far from the center it walks to
     * ({@link ActorBody} steps it over if it makes no headway), and one {@code atWork} is never
     * taken from what it is doing; nor is a villager {@code busy} with a job asked to take up the
     * office. Empty without the persona.
     */
    Optional<Actor> builder(Village village, Predicate<UUID> atWork, Predicate<UUID> busy) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        var builder = existing(village)
                .or(() -> personas.get(BUILDER).map(persona -> enlist(village, persona, busy).orElseGet(() -> {
                    var sent = Actor.spawn(level, persona, centerPos.above());
                    sent.serve(village.id(), village.name(), persona);
                    return sent;
                })));
        builder.ifPresent(actor -> {
            known.put(village.id(), actor.getUUID());
            if (BuilderLeash.strayed(actor.blockPosition().distSqr(centerPos), atWork.test(actor.getUUID()))) {
                actor.getNavigation().stop();
                actor.teleportTo(centerPos.getX() + 0.5, centerPos.getY() + 1, centerPos.getZ() + 0.5);
            }
            actor.setHomeTo(centerPos, HOME_RADIUS);
        });
        return builder;
    }

    /**
     * Builders for {@code works} works of the village, one each (decision oficinas-vivas §3): its
     * builder ({@link #builder}) first, then those named at its builder's tables ({@code named}: an
     * inhabitant already its builder, or one of its villagers, who takes up the office), then those
     * it had, then its other builders around, then a grown villager it can spare, else one sent for.
     * Each is kept near the center as the builder is.
     */
    java.util.List<Actor> crew(Village village, int works, java.util.List<com.devscafe.citymustgrow.core.village.InhabitantId> named,
                               Predicate<UUID> atWork, Predicate<UUID> busy) {
        var crew = new java.util.ArrayList<Actor>();
        builder(village, atWork, busy).ifPresent(crew::add);
        if (works <= 1 || crew.isEmpty()) {
            return crew;
        }
        var persona = personas.get(BUILDER);
        if (persona.isEmpty()) {
            return crew;
        }
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        Predicate<Actor> free = actor -> crew.stream().noneMatch(member -> member.getUUID().equals(actor.getUUID()));
        for (var person : named) {
            if (crew.size() >= works) {
                break;
            }
            village.census().find(person).filter(com.devscafe.citymustgrow.core.village.Inhabitant::living).ifPresent(inhabitant -> {
                var serving = inhabitant.body().map(level::getEntity).filter(Actor.class::isInstance).map(Actor.class::cast)
                        .filter(Actor::isAlive).filter(actor -> actor.persona().filter(BUILDER::equals).isPresent());
                if (serving.isPresent()) {
                    serving.filter(free).ifPresent(crew::add);
                    return;
                }
                if (inhabitant.serving()) {
                    return; // it holds another office: it is not taken from it
                }
                Offices.recruits(level, village).stream().filter(recruit -> recruit.person().id().equals(person)).findFirst()
                        .ifPresent(recruit -> crew.add(takeUp(village, recruit, persona.get())));
            });
        }
        for (var id : crews.getOrDefault(village.id(), java.util.List.of())) {
            if (crew.size() >= works) {
                break;
            }
            java.util.Optional.ofNullable(level.getEntity(id)).filter(Actor.class::isInstance).map(Actor.class::cast)
                    .filter(Actor::isAlive).filter(free).ifPresent(crew::add);
        }
        if (crew.size() < works) {
            level.getEntitiesOfClass(Actor.class, new AABB(centerPos).inflate(LOOK_AROUND),
                            actor -> actor.isAlive() && actor.village().filter(village.id()::equals).isPresent()
                                    && actor.persona().filter(BUILDER::equals).isPresent())
                    .stream().filter(free).limit(works - crew.size()).forEach(crew::add);
        }
        while (crew.size() < works) {
            var recruits = Offices.recruits(level, village);
            var recruit = recruits.size() < SPARE_RECRUITS ? java.util.Optional.<Offices.Recruit>empty()
                    : recruits.stream().filter(candidate -> !busy.test(candidate.villager().getUUID())).findFirst();
            if (recruit.isPresent()) {
                crew.add(takeUp(village, recruit.get(), persona.get()));
            } else {
                var sent = Actor.spawn(level, persona.get(), centerPos.above());
                sent.serve(village.id(), village.name(), persona.get());
                crew.add(sent);
            }
        }
        crews.put(village.id(), crew.stream().skip(1).map(Actor::getUUID).toList());
        crew.stream().skip(1).forEach(actor -> {
            if (BuilderLeash.strayed(actor.blockPosition().distSqr(centerPos), atWork.test(actor.getUUID()))) {
                actor.getNavigation().stop();
                actor.teleportTo(centerPos.getX() + 0.5, centerPos.getY() + 1, centerPos.getZ() + 0.5);
            }
            actor.setHomeTo(centerPos, HOME_RADIUS);
        });
        return crew;
    }

    /** One of the village's villagers takes up the builder's office. */
    private Actor takeUp(Village village, Offices.Recruit recruit, Persona persona) {
        var actor = Offices.enlist(level, village, recruit, persona);
        actor.serve(village.id(), village.name(), persona);
        actor.setCustomName(Offices.name(village.census().find(recruit.person().id()).orElseThrow(), actor.getCustomName()));
        save.accept(village);
        return actor;
    }

    /** A grown villager of the village takes up the builder's office, if the village can spare one. */
    private Optional<Actor> enlist(Village village, Persona persona, Predicate<UUID> busy) {
        var recruits = Offices.recruits(level, village);
        if (recruits.size() < SPARE_RECRUITS) {
            return Optional.empty();
        }
        return recruits.stream().filter(recruit -> !busy.test(recruit.villager().getUUID())).findFirst().map(recruit -> {
            var actor = Offices.enlist(level, village, recruit, persona);
            actor.serve(village.id(), village.name(), persona);
            actor.setCustomName(Offices.name(village.census().find(recruit.person().id()).orElseThrow(),
                    actor.getCustomName()));
            save.accept(village);
            return actor;
        });
    }
}
