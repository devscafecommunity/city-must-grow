package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import java.util.ArrayDeque;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Every vanilla villager that enters the world (generated with a village, born, cured, summoned, or
 * loaded with an old world) is replaced by one of our people ({@link Townsfolk}) the next tick
 * (decision vida-social-e-gente-propria §4.3): same place, same UUID (so the census, the village's
 * memory of them and anything else that knew the villager still knows them), same name, trade,
 * level, experience, offers, bed, workstation and bell. Done on the entity-load event of each
 * loader, never by a mixin into the villager, so other mods are not broken; they simply no longer
 * see villagers.
 */
public final class VillagerSwap {

    private final ArrayDeque<Villager> waiting = new ArrayDeque<>();
    private final Supplier<Persona> persona;

    public VillagerSwap(Supplier<Persona> persona) {
        this.persona = persona;
    }

    /** A loader's entity-load event: a villager waits for the next tick to be replaced. */
    public void entered(Entity entity) {
        if (entity instanceof Villager villager && !entity.level().isClientSide()) {
            waiting.add(villager);
        }
    }

    /** End of a server tick: the villagers that came in are replaced. */
    public void tick() {
        while (!waiting.isEmpty()) {
            var villager = waiting.poll();
            if (villager.isAlive() && !villager.isRemoved() && villager.level() instanceof ServerLevel level) {
                replace(level, villager, persona.get());
            }
        }
    }

    /** One of the people in {@code villager}'s place, already in the world; the villager is gone. */
    public static Actor replace(ServerLevel level, Villager villager, Persona persona) {
        var actor = new Actor(ActorType.get(), level);
        actor.snapTo(villager.getX(), villager.getY(), villager.getZ(), villager.getYRot(), villager.getXRot());
        actor.setYHeadRot(villager.getYHeadRot());
        actor.rememberLife(VillagerLife.of(villager));
        actor.applyPersona(persona);
        actor.setChild(villager.isBaby());
        if (villager.getCustomName() != null) {
            actor.setCustomName(villager.getCustomName());
        }
        actor.setHealth(Math.min(actor.getMaxHealth(), villager.getHealth() * actor.getMaxHealth() / villager.getMaxHealth()));
        var brain = villager.getBrain();
        actor.adoptLodgings(held(level, brain.getMemory(MemoryModuleType.HOME)),
                held(level, brain.getMemory(MemoryModuleType.JOB_SITE)),
                held(level, brain.getMemory(MemoryModuleType.MEETING_POINT)));
        villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
        UUID id = villager.getUUID();
        villager.discard();
        actor.setUUID(id);
        if (!level.addFreshEntity(actor)) {
            // The UUID is still taken (should not happen): a new one, and the census follows it.
            actor.setUUID(UUID.randomUUID());
            level.addFreshEntity(actor);
            rebind(level, id, actor.getUUID());
        }
        return actor;
    }

    private static Optional<BlockPos> held(ServerLevel level, Optional<GlobalPos> claim) {
        return claim.filter(pos -> pos.dimension().equals(level.dimension())).map(GlobalPos::pos);
    }

    private static void rebind(ServerLevel level, UUID from, UUID to) {
        var villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        for (var village : villages.all()) {
            village.census().byBody(from).ifPresent(person -> {
                village.census().bind(person.id(), to);
                villages.save(village);
            });
        }
    }
}
