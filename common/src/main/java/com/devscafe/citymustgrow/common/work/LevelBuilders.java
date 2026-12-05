package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

/**
 * The village's builder: an actor of the {@code citymustgrow:builder} persona that works on the
 * village's construction. Villagers with a trade keep it (vanilla jobs matter), so without a
 * builder of its own a natural village, where nearly everyone has a trade, never built anything
 * (second playtest: works stayed at 0%). One is found, or sent for, whenever the village builds.
 */
final class LevelBuilders {

    static final ResourceId BUILDER = ResourceId.parse("citymustgrow:builder");
    /** A builder of the village this close to its center counts as present. */
    private static final int LOOK_AROUND = 64;

    private final ServerLevel level;
    private final Personas personas;

    LevelBuilders(ServerLevel level, Personas personas) {
        this.level = level;
        this.personas = personas;
    }

    /** The village's builder, sent for (at its center) if it has none around; empty without the persona. */
    Optional<Actor> builder(Village village) {
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        var present = level.getEntitiesOfClass(Actor.class, new AABB(centerPos).inflate(LOOK_AROUND),
                        actor -> actor.isAlive() && actor.village().filter(village.id()::equals).isPresent()
                                && actor.persona().filter(BUILDER::equals).isPresent())
                .stream().findFirst();
        if (present.isPresent()) {
            return present;
        }
        return personas.get(BUILDER).map(persona -> {
            var builder = Actor.spawn(level, persona, centerPos.above());
            builder.serve(village.id(), village.name(), persona);
            return builder;
        });
    }
}
