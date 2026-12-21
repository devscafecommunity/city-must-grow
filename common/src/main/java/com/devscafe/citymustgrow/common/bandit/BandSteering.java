package com.devscafe.citymustgrow.common.bandit;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Foes;
import com.devscafe.citymustgrow.core.power.Disadvantage;
import com.devscafe.citymustgrow.core.power.Stance;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a band does each second (decision bandidos-e-desvantagem §2.5, §3.3, §4, §5): it comes at its
 * target and, close enough, weighs its disadvantage against the temptation of what it would take:
 * it calls for the purse, attacks or flees. Fighting, it weighs again every second and breaks when
 * it is losing. Fleeing, it runs from whoever is near and is gone once nobody sees it. A hideout's
 * band keeps its door and fights whoever comes too near; a raiding band goes for the village's
 * people and turns back at dawn.
 */
final class BandSteering {

    /** A road band decides this close to its player... */
    static final double DECIDE = 14;
    /** ...or after coming at them this long. */
    static final long APPROACH_FOR = 600;
    /** A demand gives the player this long before the blows. */
    static final long DEMAND_FOR = 100;
    /** A band is out this long at most before it gives up and goes. */
    static final long OUT_FOR = 6_000;
    /** Who is with a player in a fight: their followers this close. */
    static final double COMPANY = 24;
    /** Fled bandits are gone past this from every player... */
    static final double GONE = 64;
    /** ...or past this with nobody seeing them. */
    static final double UNSEEN = 24;
    /** A hideout's band fights whoever comes this near its door. */
    static final double HUT_GUARD = 16;
    /** A hideout's band goes back in when nobody is this near. */
    static final double HUT_CALM = 32;
    /** A raiding band takes on the people this near it. */
    static final double RAID_REACH = 16;
    /** What a village's goods tempt raiders by. */
    static final double VILLAGE_TEMPTATION = 0.5;
    /** A hideout's band brave more for their home. */
    static final double HOME = 1;
    private static final double RUN = 24;
    private static final double SPEED = 1.1;
    private static final double RUN_SPEED = 1.25;
    private static final long ORDERS = 40;

    /** Who {@code player} fights alongside: their followers' bodies. */
    private final Function<ServerPlayer, List<Actor>> company;

    BandSteering(Function<ServerPlayer, List<Actor>> company) {
        this.company = company;
    }

    /** One second of {@code band}; false once it is over (no body left). */
    boolean step(ServerLevel level, Band band, long now) {
        band.bodies().removeIf(body -> body.isRemoved() && !body.isAlive());
        if (band.members().isEmpty()) {
            return false;
        }
        switch (band.purpose()) {
            case ROAD -> road(level, band, now);
            case HUT -> hut(level, band, now);
            case RAID -> raid(level, band, now);
        }
        if (band.phase() == Band.Phase.FLEEING) {
            flee(level, band, now);
        }
        return !band.members().isEmpty();
    }

    // --- On the road ---

    private void road(ServerLevel level, Band band, long now) {
        var player = band.player().map(level.getServer().getPlayerList()::getPlayer)
                .filter(found -> found.level() == level && found.isAlive() && !found.isSpectator());
        if (player.isEmpty() || now - band.born() > OUT_FOR) {
            band.phase(Band.Phase.FLEEING, now);
            return;
        }
        var target = player.get();
        switch (band.phase()) {
            case APPROACH -> approach(band, target, now);
            case DEMANDED -> {
                if (now - band.since() >= DEMAND_FOR || struckBy(band, target)) {
                    band.phase(Band.Phase.FIGHTING, now);
                }
            }
            case FIGHTING -> fight(band, target, now);
            case FLEEING -> { }
        }
    }

    private void approach(Band band, ServerPlayer target, long now) {
        double distance = band.centre().distanceTo(target.position());
        if (distance > DECIDE && now - band.since() < APPROACH_FOR && !struckBy(band, target)) {
            band.members().forEach(member -> {
                member.followOrdersUntil(now + ORDERS);
                member.getNavigation().moveTo(target, SPEED);
            });
            return;
        }
        var stance = stance(band, target);
        band.phase(switch (stance) {
            case DEMAND -> Band.Phase.DEMANDED;
            case ATTACK -> Band.Phase.FIGHTING;
            case FLEE -> Band.Phase.FLEEING;
        }, now);
        var leader = band.members().getFirst();
        target.displayClientMessage(switch (stance) {
            case DEMAND -> Component.translatable("citymustgrow.bandits.demand", leader.getDisplayName());
            case ATTACK -> Component.translatable("citymustgrow.bandits.attack");
            case FLEE -> Component.translatable("citymustgrow.bandits.flee");
        }, stance != Stance.DEMAND);
        band.members().forEach(member -> member.getNavigation().stop());
    }

    /** The band's stance against {@code target} and their company, tempted by what the player carries. */
    Stance stance(Band band, ServerPlayer target) {
        return Stance.of(disadvantage(band, side(target)), PlayerValuables.of(target).temptation());
    }

    private void fight(Band band, ServerPlayer target, long now) {
        var foes = side(target);
        if (!Stance.holds(disadvantage(band, foes), PlayerValuables.of(target).temptation())) {
            band.phase(Band.Phase.FLEEING, now);
            target.displayClientMessage(Component.translatable("citymustgrow.bandits.rout"), true);
            return;
        }
        engage(band, foes, now);
    }

    /** The player and their followers near them. */
    List<LivingEntity> side(ServerPlayer player) {
        var side = new ArrayList<LivingEntity>();
        side.add(player);
        company.apply(player).stream().filter(body -> body.isAlive() && body.distanceTo(player) <= COMPANY).forEach(side::add);
        return side;
    }

    private static double disadvantage(Band band, List<? extends LivingEntity> foes) {
        return Disadvantage.of(FighterOf.strength(band.members()), FighterOf.strength(foes));
    }

    private static boolean struckBy(Band band, Entity attacker) {
        return band.members().stream().anyMatch(member -> member.getLastHurtByMob() == attacker
                && member.tickCount - member.getLastHurtByMobTimestamp() < DEMAND_FOR);
    }

    /** Each member without a live foe takes the nearest of {@code foes}. */
    private static void engage(Band band, List<? extends LivingEntity> foes, long now) {
        for (var member : band.members()) {
            member.followOrdersUntil(now + ORDERS);
            var current = member.getTarget();
            if (current != null && current.isAlive() && foes.contains(current)) {
                continue;
            }
            foes.stream().filter(LivingEntity::isAlive).min(Comparator.comparingDouble(member::distanceToSqr))
                    .ifPresent(member::setTarget);
        }
    }

    // --- Fleeing ---

    private static void flee(ServerLevel level, Band band, long now) {
        for (var member : band.members()) {
            if (band.purpose() == Band.Purpose.HUT && band.chief().filter(member::equals).isPresent()) {
                continue;
            }
            if (unseen(level, member)) {
                member.discard();
                continue;
            }
            var cornered = member.getLastHurtByMob();
            if (cornered != null && cornered.isAlive() && member.tickCount - member.getLastHurtByMobTimestamp() < 40
                    && member.distanceTo(cornered) < 4) {
                // Caught: it fights for its life.
                member.setTarget(cornered);
                continue;
            }
            member.setTarget(null);
            member.followOrdersUntil(now + ORDERS);
            var from = nearestPlayer(level, member.position()).map(Entity::position).orElse(Vec3.atBottomCenterOf(band.home()));
            var away = member.position().subtract(from).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : away.normalize();
            var to = member.position().add(away.scale(RUN));
            member.getNavigation().moveTo(to.x, member.getY(), to.z, RUN_SPEED);
        }
    }

    /** Whether no player sees {@code member}: every one far off, or out of their line of sight and not near. */
    static boolean unseen(ServerLevel level, Entity member) {
        return level.players().stream().filter(player -> !player.isSpectator()).allMatch(player -> {
            double distance = player.distanceTo(member);
            return distance > GONE || distance > UNSEEN && !player.hasLineOfSight(member);
        });
    }

    private static Optional<ServerPlayer> nearestPlayer(ServerLevel level, Vec3 at) {
        return level.players().stream().filter(player -> !player.isSpectator())
                .min(Comparator.comparingDouble(player -> player.distanceToSqr(at)));
    }

    // --- A hideout's band ---

    private void hut(ServerLevel level, Band band, long now) {
        var door = Vec3.atBottomCenterOf(band.home());
        var intruder = level.players().stream().filter(player -> preyed(player) && player.position().distanceTo(door) <= HUT_GUARD)
                .min(Comparator.comparingDouble(player -> player.distanceToSqr(door)));
        if (intruder.isPresent()) {
            var foes = side(intruder.get());
            double d = disadvantage(band, foes);
            double tempted = PlayerValuables.of(intruder.get()).temptation() + HOME;
            boolean fights = band.phase() == Band.Phase.FIGHTING ? Stance.holds(d, tempted) : Stance.of(d, tempted) != Stance.FLEE;
            if (fights) {
                band.phase(Band.Phase.FIGHTING, now);
                engage(band, foes, now);
            } else {
                // The chief stands his ground; the rest run.
                band.phase(Band.Phase.FLEEING, now);
                band.chief().filter(Entity::isAlive).ifPresent(chief -> chief.setTarget(intruder.get()));
            }
            return;
        }
        if (band.phase() == Band.Phase.FLEEING) {
            return;
        }
        boolean calm = level.players().stream().noneMatch(player -> preyed(player) && player.position().distanceTo(door) <= HUT_CALM);
        if (calm) {
            band.phase(Band.Phase.APPROACH, now);
            for (var member : band.members()) {
                member.setTarget(null);
                if (member.position().distanceTo(door) > 6) {
                    member.followOrdersUntil(now + ORDERS);
                    member.getNavigation().moveTo(door.x, door.y, door.z, SPEED);
                }
            }
        }
    }

    static boolean preyed(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    // --- A raid ---

    private static void raid(ServerLevel level, Band band, long now) {
        long time = Math.floorMod(level.getDayTime(), 24_000L);
        boolean dawn = time < 12_000 && now - band.born() > ORDERS;
        if (band.phase() == Band.Phase.FLEEING) {
            return;
        }
        if (dawn || now - band.born() > OUT_FOR) {
            band.phase(Band.Phase.FLEEING, now);
            return;
        }
        var centre = band.centre();
        var box = new AABB(centre, centre).inflate(RAID_REACH, 6, RAID_REACH);
        var foes = new ArrayList<LivingEntity>(level.getEntitiesOfClass(Actor.class, box,
                actor -> actor.isAlive() && !Foes.outlaw(actor)));
        level.players().stream().filter(player -> preyed(player) && player.position().distanceTo(centre) <= RAID_REACH)
                .forEach(foes::add);
        if (foes.isEmpty()) {
            var home = band.home();
            band.members().forEach(member -> {
                member.followOrdersUntil(now + ORDERS);
                if (member.getTarget() == null || !member.getTarget().isAlive()) {
                    member.getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, SPEED);
                }
            });
            return;
        }
        var defenders = foes.stream().filter(foe -> foe instanceof ServerPlayer || foe instanceof Actor actor && actor.combatant()).toList();
        double d = disadvantage(band, defenders);
        boolean fights = band.phase() == Band.Phase.FIGHTING ? Stance.holds(d, VILLAGE_TEMPTATION)
                : Stance.of(d, VILLAGE_TEMPTATION) != Stance.FLEE;
        band.phase(fights ? Band.Phase.FIGHTING : Band.Phase.FLEEING, now);
        if (fights) {
            engage(band, foes, now);
        }
    }

    /** Where {@code band}'s fight is, for a message to those round it. */
    static BlockPos at(Band band) {
        return BlockPos.containing(band.centre());
    }
}
