package com.devscafe.citymustgrow.common.care;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Care;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.AABB;

/**
 * The village's care in the world ({@link Care}): in the morning a worn golem and the blacksmith
 * (an armorer, weaponsmith or toolsmith) walk to each other, and the smith mends it whole with the
 * village's iron, and wounded
 * villagers go to the cleric to be healed. Only in villages near a player and with no threat about.
 */
public final class LevelCare {

    public static final long STEP_TICKS = 20;
    /** Villagers and golems this close to the center belong to the village. */
    static final int RADIUS = 48;
    /** Close enough to mend or heal. */
    static final double REACH = 3;
    private static final double GOLEM_SPEED = 0.6;
    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final Set<ResourceKey<VillagerProfession>> SMITHS = Set.of(VillagerProfession.ARMORER,
            VillagerProfession.WEAPONSMITH, VillagerProfession.TOOLSMITH);

    private final ServerLevel level;
    private final VillageRepository villages;
    private final Predicate<VillageId> calm;
    /** The day each golem was last mended, and each villager last healed. */
    private final Map<UUID, Long> caredOn = new HashMap<>();

    public LevelCare(ServerLevel level, VillageRepository villages, Predicate<VillageId> calm) {
        this.level = level;
        this.villages = villages;
        this.calm = calm;
    }

    /** Scheduler job: every calm village near a player tends to its golems and its wounded. */
    public void step() {
        boolean morning = Care.isMorning(level.getDayTime());
        villages.all().stream()
                .filter(village -> level.isPositionEntityTicking(center(village)))
                .filter(village -> calm.test(village.id()))
                .forEach(village -> tend(village, morning));
    }

    /** One round of care in the village: mending (in the morning) and healing. */
    public void tend(Village village, boolean morning) {
        var box = new AABB(center(village)).inflate(RADIUS);
        var villagers = Townsfolk.around(level, box, villager -> villager.isAlive() && !villager.child());
        long today = level.getGameTime() / GameTime.TICKS_PER_DAY;
        if (morning) {
            mendGolems(village, box, of(villagers, SMITHS), today);
        }
        healWounded(villagers, of(villagers, Set.of(VillagerProfession.CLERIC)), today);
    }

    private void mendGolems(Village village, AABB box, List<Actor> smiths, long today) {
        if (smiths.isEmpty()) {
            return;
        }
        level.getEntitiesOfClass(IronGolem.class, box, golem -> golem.isAlive()
                        && Care.needsRepair(golem.getHealth(), golem.getMaxHealth())
                        && Care.due(caredOn.getOrDefault(golem.getUUID(), -1L), today))
                .forEach(golem -> {
                    if (village.stockpile().amount(IRON) < 1) {
                        return;
                    }
                    var smith = nearest(smiths, golem).orElseThrow();
                    if (golem.distanceTo(smith) > REACH) {
                        // They meet half way: the golem comes, the smith goes looking for it.
                        golem.getNavigation().moveTo(smith, GOLEM_SPEED);
                        new com.devscafe.citymustgrow.common.work.ActorBody(smith).walkTo(SettlementScanner.position(golem.blockPosition()));
                        return;
                    }
                    int ingots = (int) Math.min(village.stockpile().amount(IRON),
                            Care.ingotsToMend(golem.getHealth(), golem.getMaxHealth()));
                    village.stockpile().withdrawUpTo(IRON, ingots);
                    villages.save(village);
                    golem.heal(Care.REPAIR_HEALTH * ingots);
                    smith.getLookControl().setLookAt(golem);
                    level.playSound(null, golem.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR, SoundSource.NEUTRAL, 1, 1);
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER, golem.getX(), golem.getY() + 1.5, golem.getZ(),
                            8, 0.5, 0.5, 0.5, 0);
                    caredOn.put(golem.getUUID(), today);
                });
    }

    private void healWounded(List<Actor> villagers, List<Actor> clerics, long today) {
        if (clerics.isEmpty()) {
            return;
        }
        villagers.stream()
                .filter(villager -> Care.isWounded(villager.getHealth(), villager.getMaxHealth()))
                .filter(villager -> Care.due(caredOn.getOrDefault(villager.getUUID(), -1L), today))
                .forEach(wounded -> {
                    var cleric = nearest(clerics.stream().filter(other -> other != wounded).toList(), wounded);
                    if (cleric.isEmpty()) {
                        return;
                    }
                    if (wounded.distanceTo(cleric.get()) > REACH) {
                        new com.devscafe.citymustgrow.common.work.ActorBody(wounded).walkTo(SettlementScanner.position(cleric.get().blockPosition()));
                        return;
                    }
                    wounded.heal(wounded.getMaxHealth());
                    cleric.get().getLookControl().setLookAt(wounded);
                    level.sendParticles(ParticleTypes.HEART, wounded.getX(), wounded.getY() + 2, wounded.getZ(),
                            4, 0.3, 0.3, 0.3, 0);
                    caredOn.put(wounded.getUUID(), today);
                });
    }

    private static List<Actor> of(List<Actor> villagers, Set<ResourceKey<VillagerProfession>> professions) {
        return villagers.stream()
                .filter(villager -> professions.stream().anyMatch(villager.getVillagerData().profession()::is))
                .toList();
    }

    private static Optional<Actor> nearest(List<Actor> villagers, Entity to) {
        return villagers.stream().min(Comparator.comparingDouble((Actor villager) -> villager.distanceToSqr(to))
                .thenComparing(Actor::getUUID));
    }

    private static BlockPos center(Village village) {
        var center = village.site().center();
        return new BlockPos(center.x(), center.y(), center.z());
    }
}
