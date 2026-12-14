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
