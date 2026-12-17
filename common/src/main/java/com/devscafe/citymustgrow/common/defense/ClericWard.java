package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.Healing;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.AABB;

/**
 * The village's cleric at work (R3.17-R3.19, R3.21): reads who is hurt, asks {@link Healing} what to
 * do and carries it out with vanilla effects and particles. Heals only villagers and the village's
 * own guards; never zombie villagers, players or other mobs (R3.20).
 */
final class ClericWard {

    static final ResourceId CLERIC = ResourceId.parse("citymustgrow:cleric");
    private static final double WALK = 0.7;
    private static final double RUN = 0.9;
    private static final int SEARCH_RADIUS = 48;
    private static final int HEAL_AMPLIFIER = 1;
    private static final long DAY_TICKS = 24_000;

    /** What the cleric did last, for {@code debug}: coverage (clerics vs. population) included. */
    record Care(boolean clericPresent, String doing, int wounded, int population) {
    }

    private final ServerLevel level;
    private final Map<VillageId, Long> nextHeal = new HashMap<>();
    private final Map<VillageId, Long> lackNoted = new HashMap<>();
    private final Map<VillageId, Care> cares = new HashMap<>();

    ClericWard(ServerLevel level) {
        this.level = level;
    }

    /** The village's cleric, if it is around. */
    Optional<PathfinderMob> clericOf(Village village) {
        var center = DefenseScan.blockPos(village.site().center());
        return level.getEntitiesOfClass(Actor.class, new AABB(center).inflate(SEARCH_RADIUS),
                        actor -> actor.isAlive() && actor.persona().filter(CLERIC::equals).isPresent()
                                && actor.village().filter(village.id()::equals).isPresent())
                .stream().findFirst().map(PathfinderMob.class::cast);
    }

    Optional<Care> care(VillageId village) {
        return Optional.ofNullable(cares.get(village));
    }

    /** One step of care for the village, the cleric holding the rally point under alarm. */
    boolean step(VillageWatch watch, Healing healing, boolean alarm, long now) {
        return step(watch, healing, alarm, now, watch.rally());
    }

    /**
     * One step of care for the village; true if its stock changed (the village must be saved).
     * Under alarm the cleric holds {@code gathering}, where the villagers are: the house most of
     * them hide in, or the rally point in a village with no house.
     */
    boolean step(VillageWatch watch, Healing healing, boolean alarm, long now, Position gathering) {
        var village = watch.village();
        var cleric = clericOf(village);
        var hurt = hurt(watch, healing);
        if (cleric.isEmpty()) {
            cares.put(village.id(), new Care(false, "no cleric: basic mode", hurt.size(), village.population()));
            return false;
        }
        if (cleric.get() instanceof Actor actor) {
            actor.followOrdersUntil(now + 2L * LevelDefense.STEP_TICKS);
        }
        var threats = watch.hostiles().stream().map(mob -> SettlementScanner.position(mob.blockPosition())).toList();
        var wounded = new ArrayList<Healing.Wounded>();
        hurt.forEach(entity -> wounded.add(new Healing.Wounded(entity.getUUID(),
                SettlementScanner.position(entity.blockPosition()), percent(entity),
                watch.guards().contains(entity) ? Healing.Kind.GUARD : Healing.Kind.CIVILIAN)));
        long left = Math.max(0, nextHeal.getOrDefault(village.id(), 0L) - now);
        var order = healing.decide(SettlementScanner.position(cleric.get().blockPosition()), wounded, threats, alarm,
                gathering, left, healing.canPay(village.stockpile()));
        boolean changed = false;
        switch (order) {
            case Healing.Order.Heal heal -> {
                var target = hurt.stream().filter(entity -> entity.getUUID().equals(heal.target())).findFirst();
                if (target.isPresent() && healing.charge(village.stockpile())) {
                    target.get().addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, HEAL_AMPLIFIER));
                    level.sendParticles(ParticleTypes.HEART, target.get().getX(), target.get().getY() + 1.0,
                            target.get().getZ(), 5, 0.3, 0.4, 0.3, 0);
                    nextHeal.put(village.id(), now + healing.cooldownTicks());
                    changed = true;
                }
                cares.put(village.id(), new Care(true, "healing", wounded.size(), village.population()));
            }
            case Healing.Order.Go go -> {
                cleric.get().getNavigation().moveTo(go.at().x() + 0.5, go.at().y(), go.at().z() + 0.5, alarm ? RUN : WALK);
                cares.put(village.id(), new Care(true, "walking to " + go.at(), wounded.size(), village.population()));
            }
            case Healing.Order.Rest rest -> {
                if (rest.reason() == Healing.Reason.NO_MATERIAL) {
                    noteLack(village, healing, now);
                }
                cares.put(village.id(), new Care(true, rest.reason().name().toLowerCase(java.util.Locale.ROOT),
                        wounded.size(), village.population()));
            }
        }
        return changed;
    }

    /** The village records, once a day, that its cleric lacks an ingredient (R3.18). */
    private void noteLack(Village village, Healing healing, long now) {
        long day = now / DAY_TICKS;
        if (lackNoted.get(village.id()) != null && lackNoted.get(village.id()) == day) {
            return;
        }
        lackNoted.put(village.id(), day);
        village.life().chronicle().record(day, "cleric_lacks_" + healing.missing(village.stockpile())
                .map(ResourceId::toString).orElse("material").replace(':', '_'), 1);
    }

    private List<LivingEntity> hurt(VillageWatch watch, Healing healing) {
        var all = new ArrayList<LivingEntity>();
        all.addAll(watch.civilians());
        all.addAll(watch.guards());
        return all.stream()
                .filter(LivingEntity::isAlive)
                .filter(entity -> percent(entity) < healing.below())
                .toList();
    }

    private static int percent(LivingEntity entity) {
        return Math.round(100f * entity.getHealth() / entity.getMaxHealth());
    }
}
