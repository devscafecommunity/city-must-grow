package com.devscafe.citymustgrow.common.cavalry;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.Steed;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.cavalry.Charge;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Beast;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Purpose;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Situation;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Way;
import com.devscafe.citymustgrow.core.defense.cavalry.SteedLink;
import com.devscafe.citymustgrow.core.village.Position;
import com.mojang.serialization.Codec;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A mounted troop and its horse in the world (decision arvores-de-tropas §11): every half second it
 * looks for its horse, sees where it is going and asks {@link Saddle} what to do, then does it. The
 * horse is steered by vanilla (the mob riding first steers; its navigation is the horse's), so the
 * defense's orders, strolls and melee all ride with it; this only gets it on, off, a horse, or another.
 *
 * <p>What it keeps of its horse is a {@link SteedLink}, saved with the soldier; the horse's vanilla
 * owner is the soldier.
 */
public final class Cavalry {

    /** It looks every half second, each soldier on its own tick. */
    static final int CHECK_EVERY = 10;
    /** Close enough to get on. */
    static final double BESIDE = 3.0;
    /** Farther than this, it does not go back for the horse. */
    static final double NEAR = 48;
    /** How many steps ahead of the horse a low roof is looked for. */
    static final int LOOK_AHEAD = 3;
    /**
     * A horse at the end of a way that stopped this close to where it goes stands at a wall or a
     * door in between: on foot it may get there. Farther, it had only not planned that far (a horse
     * looks so many steps ahead), and is sent on again.
     */
    static final double SHORT_OF = 8;
    /** Closer than this it is there, as the defense's orders count it. */
    static final double THERE = 3;
    static final double ON_FOOT = 0.8;
    /** The pace a horse is sent on at when it had stopped short (the defense's run). */
    static final double RIDE_ON = 0.9;
    /** A horse called comes at a trot. */
    static final double COMING = 1.2;
    private static final Identifier CHARGE = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "charge");

    private SteedLink link = SteedLink.NONE;
    /** The horse as last found, while loaded (never saved). */
    private Mob horse;
    private Saddle.Decision last = new Saddle.Decision(Saddle.Action.STAY, "not looked yet");
    /** The way to {@link #footTarget} on foot, as a horse would find it: worked out once per target. */
    private BlockPos footTarget;
    private Way footWay = Way.OPEN;
    /**
     * Where the horse it rides last set out for and could not get to (watched every tick): a horse
     * at the end of a path that stops short of a door is done with it between two looks.
     */
    private BlockPos shortOf;

    /** Its horse, if it has one. */
    public Optional<java.util.UUID> steed() {
        return link.steed();
    }

    public SteedLink link() {
        return link;
    }

    /** The last decision and why, for the debug commands and the tests. */
    public Saddle.Decision lastDecision() {
        return last;
    }

    /** From {@code rider}'s {@code aiStep}, on the server. */
    public void tick(Actor rider, ServerLevel level) {
        if (horse != null && rider.getVehicle() == horse) {
            var path = horse.getNavigation().getPath();
            if (path != null) {
                shortOf = path.canReach() ? null : path.getTarget();
            }
        }
        if (rider.isNoAi() || (rider.tickCount + rider.getId()) % CHECK_EVERY != 0) {
            return;
        }
        var steed = steedOf(rider);
        if (steed.isEmpty() && link.equals(SteedLink.NONE)) {
            return;
        }
        if (rider.isPassenger() && (horse == null || rider.getVehicle() != horse) && !ridesItsOwn(rider)) {
            return; // in a boat, on someone else's horse: none of its business
        }
        long now = level.getGameTime();
        var found = find(level, now);
        if (found.isPresent() && steed.isPresent() && found.get().getType() != steed.get().entity()) {
            // Its troop rides another beast now: this one goes back, the right one comes.
            release(rider, level);
            return;
        }
        found.ifPresent(beast -> steed.ifPresent(wanted -> Steeds.harness(beast, wanted)));
        last = Saddle.decide(situation(rider, steed.isPresent(), found, now));
        act(rider, level, steed, found, now);
    }

    private boolean ridesItsOwn(Actor rider) {
        if (rider.getVehicle() instanceof Mob ridden && link.is(ridden.getUUID())) {
            horse = ridden;
            return true;
        }
        return false;
    }

    private Situation situation(Actor rider, boolean wanted, Optional<Mob> found, long now) {
        boolean riding = found.isPresent() && rider.getVehicle() == found.get();
        boolean settled = link.settled(now);
        var target = rider.getTarget();
        var purpose = rider.underOrders() || target != null && target.isAlive() ? Purpose.DUTY : Purpose.IDLE;
        var way = found.map(beast -> riding ? riddenWay(rider, beast, purpose) : settled ? footWay(rider, beast) : Way.OPEN)
                .orElse(Way.OPEN);
        var sighting = found.map(beast -> sight(rider, beast, riding, settled && way == Way.OPEN));
        // Ordered to dismount (decision formacoes) it gets off and stays off, as one going to rest.
        boolean resting = rider.isSleeping() || rider.drill().onFoot(now);
        return new Situation(wanted, link.beast(sighting), riding, way, purpose, resting, settled);
    }

    /** Where the horse is from it; whether they can walk to each other is only worked out when it matters. */
    private static Beast sight(Actor rider, Mob beast, boolean riding, boolean wouldGo) {
        double distance = rider.distanceTo(beast);
        if (riding || distance <= BESIDE) {
            return Beast.BESIDE;
        }
        if (!wouldGo || distance > NEAR) {
            return Beast.CUT_OFF;
        }
        return reaches(beast.getNavigation().createPath(rider.blockPosition(), 1)) ? Beast.NEAR : Beast.CUT_OFF;
    }

    /**
     * Where the horse it rides is going: open if nowhere or the horse gets there; cramped if a roof
     * ahead is too low for its head; else whether it would get there on foot.
     */
    private Way riddenWay(Actor rider, Mob beast, Purpose purpose) {
        if (rider.isInWall()) {
            return Way.CRAMPED;
        }
        var navigation = beast.getNavigation();
        var path = navigation.getPath();
        if (path != null && !navigation.isDone()) {
            // On its way: it plans again as it goes, unless a roof ahead is too low.
            return lowRoofAhead(rider, beast, path) ? Way.CRAMPED : Way.OPEN;
        }
        if (shortOf == null || purpose == Purpose.IDLE) {
            return Way.OPEN;
        }
        // At the end of a way that stopped short of where duty sends it: at a door, or only as far
        // as a horse plans at once (its follow range). From here it plans again: a way that gets
        // there now is taken; one that still stops short has a wall or a door in between.
        double left = Math.sqrt(beast.blockPosition().distSqr(shortOf));
        if (left <= THERE || left > SHORT_OF) {
            return Way.OPEN;
        }
        var again = navigation.createPath(shortOf, 1);
        if (reaches(again)) {
            navigation.moveTo(again, RIDE_ON);
            shortOf = null;
            return Way.OPEN;
        }
        return onFoot(rider, shortOf);
    }

    /** Whether it would get to {@code target} on its own feet (the horse does not). */
    private static Way onFoot(Actor rider, BlockPos target) {
        return reaches(rider.footNavigation().createPath(target, 1)) ? Way.FOOT_ONLY : Way.BARRED;
    }

    /** Where it walks on foot: open if nowhere or a horse gets there too, else only on foot. */
    private Way footWay(Actor rider, Mob beast) {
        var navigation = rider.footNavigation();
        var path = navigation.getPath();
        if (path == null || navigation.isDone()) {
            footTarget = null;
            return Way.OPEN;
        }
        if (!path.getTarget().equals(footTarget)) {
            footTarget = path.getTarget();
            footWay = reaches(beast.getNavigation().createPath(footTarget, 1)) ? Way.OPEN : Way.FOOT_ONLY;
        }
        return footWay;
    }

    /** Whether, on the next steps of the horse's path, a block would be where the rider's head goes. */
    private static boolean lowRoofAhead(Actor rider, Mob beast, Path path) {
        double head = beast.getPassengerRidingPosition(rider).y - beast.getY() + rider.getBbHeight();
        int top = (int) Math.ceil(head);
        int from = (int) Math.ceil(beast.getBbHeight());
        var level = beast.level();
        int end = Math.min(path.getNextNodeIndex() + LOOK_AHEAD, path.getNodeCount());
        for (int index = path.getNextNodeIndex(); index < end; index++) {
            var node = path.getNodePos(index);
            if (!level.getBlockState(node).getCollisionShape(level, node).isEmpty()) {
                continue; // not a step a horse stands on
            }
            for (int up = from; up < top; up++) {
                var above = node.above(up);
                if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean reaches(Path path) {
        return path != null && path.canReach();
    }

    private void act(Actor rider, ServerLevel level, Optional<Steed> steed, Optional<Mob> found, long now) {
        switch (last.action()) {
            case STAY -> {
            }
            case RELEASE -> release(rider, level);
            case CALL -> steed.ifPresent(wanted -> bring(rider, level, wanted, now));
            case REPLACE -> steed.ifPresent(wanted -> replace(rider, level, wanted, now));
            case DISMOUNT -> found.ifPresent(beast -> dismount(rider, beast, now));
            case DROP_WAY -> found.ifPresent(beast -> beast.getNavigation().stop());
            case MOUNT -> found.ifPresent(beast -> mount(rider, beast, now));
            case FETCH -> found.ifPresent(beast -> fetch(rider, beast));
        }
    }

    private void bring(Actor rider, ServerLevel level, Steed steed, long now) {
        Steeds.bring(level, steed, rider).ifPresent(beast -> {
            horse = beast;
            link = link.given(beast.getUUID(), position(beast.blockPosition()), now);
            rider.startRiding(beast, true, true);
        });
    }

    /** A day after it was lost, its village pays for another horse, brought to it; no village, no horse. */
    private void replace(Actor rider, ServerLevel level, Steed steed, long now) {
        if (!link.replacementDue(now) || rider.village().isEmpty()) {
            return;
        }
        var villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        var village = villages.find(rider.village().get());
        if (village.isPresent() && SteedLink.payForReplacement(village.get().stockpile())) {
            villages.save(village.get());
            bring(rider, level, steed, now);
        } else {
            link = link.retry(now);
        }
    }

    /** Off, the horse left tied where it stands; on foot it goes on to where it was riding. */
    private void dismount(Actor rider, Mob beast, long now) {
        var path = beast.getNavigation().getPath();
        var going = path == null || beast.getNavigation().isDone() ? shortOf : path.getTarget();
        shortOf = null;
        rider.stopRiding();
        Steeds.tie(beast);
        link = link.changed(now);
        if (going != null) {
            rider.footNavigation().moveTo(rider.footNavigation().createPath(going, 1), ON_FOOT);
        }
    }

    private void mount(Actor rider, Mob beast, long now) {
        if (rider.startRiding(beast, false, true)) {
            shortOf = null;
            Steeds.untie(beast);
            rider.footNavigation().stop();
            link = link.changed(now);
        }
    }

    /** The horse comes to it; standing about, it also goes to the horse. */
    private static void fetch(Actor rider, Mob beast) {
        beast.getNavigation().moveTo(rider, COMING);
        if (rider.footNavigation().isDone()) {
            rider.footNavigation().moveTo(beast, ON_FOOT);
        }
    }

    private void release(Actor rider, ServerLevel level) {
        var beast = horse != null && !horse.isRemoved() ? Optional.of(horse) : link.steed().map(level::getEntity)
                .filter(Mob.class::isInstance).map(Mob.class::cast);
        beast.ifPresentOrElse(Steeds::sendBack, () -> link.steed()
                .ifPresent(id -> level.getDataStorage().computeIfAbsent(SteedsSavedData.TYPE).release(id)));
        if (rider.isPassenger() && beast.isPresent() && rider.getVehicle() == beast.get()) {
            rider.stopRiding();
        }
        horse = null;
        link = link.released();
    }

    /**
     * Its horse, if loaded and alive. One killed, or missing from where it was last seen with that
     * part of the world loaded (and round it), is lost; one in a part not loaded is unseen, not lost.
     */
    private Optional<Mob> find(ServerLevel level, long now) {
        if (link.steed().isEmpty()) {
            horse = null;
            return Optional.empty();
        }
        var id = link.steed().get();
        if (horse != null && (!horse.getUUID().equals(id) || horse.isRemoved())) {
            var reason = horse.getRemovalReason();
            boolean died = horse.getUUID().equals(id) && reason != null && reason.shouldDestroy();
            horse = null;
            if (died) {
                link = link.lost(now);
                return Optional.empty();
            }
        }
        if (horse == null && level.getEntity(id) instanceof Mob loaded) {
            horse = loaded;
        }
        if (horse != null) {
            if (horse.isDeadOrDying()) {
                horse = null;
                link = link.lost(now);
                return Optional.empty();
            }
            link = link.seen(position(horse.blockPosition()));
            return Optional.of(horse);
        }
        if (link.lastSeen().map(seen -> loadedAround(level, seen)).orElse(true)) {
            link = link.lost(now);
        }
        return Optional.empty();
    }

    private static boolean loadedAround(ServerLevel level, Position seen) {
        var chunk = new ChunkPos(new BlockPos(seen.x(), seen.y(), seen.z()));
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!level.areEntitiesLoaded(ChunkPos.asLong(chunk.x + dx, chunk.z + dz))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** A blow struck from its horse on the move hits harder ({@link Charge}). */
    public boolean strike(Actor rider, BooleanSupplier blow) {
        double bonus = rider.getVehicle() instanceof Mob ridden && link.is(ridden.getUUID())
                ? Charge.bonus(ridden.getDeltaMovement().horizontalDistance()) : 0;
        var damage = rider.getAttribute(Attributes.ATTACK_DAMAGE);
        if (bonus <= 0 || damage == null) {
            return blow.getAsBoolean();
        }
        damage.addOrUpdateTransientModifier(new AttributeModifier(CHARGE, bonus, AttributeModifier.Operation.ADD_VALUE));
        try {
            return blow.getAsBoolean();
        } finally {
            damage.removeModifier(CHARGE);
        }
    }

    /** It is gone for good (fell, discarded): its horse goes back to the stables, now or when next loaded. */
    public void removed(Actor rider, ServerLevel level, Entity.RemovalReason reason) {
        if (reason.shouldDestroy() && link.steed().isPresent()) {
            release(rider, level);
        }
    }

    public void save(ValueOutput output) {
        link.steed().ifPresent(id -> output.store("steed", UUIDUtil.CODEC, id));
        link.lastSeen().ifPresent(seen -> output.store("steed_seen", BlockPos.CODEC, new BlockPos(seen.x(), seen.y(), seen.z())));
        link.lostAt().ifPresent(at -> output.putLong("steed_lost_at", at));
        output.putLong("steed_changed_at", link.changedAt());
    }

    public void load(ValueInput input) {
        var lostAt = input.read("steed_lost_at", Codec.LONG);
        link = new SteedLink(input.read("steed", UUIDUtil.CODEC), input.read("steed_seen", BlockPos.CODEC).map(Cavalry::position),
                lostAt.map(OptionalLong::of).orElse(OptionalLong.empty()),
                input.getLongOr("steed_changed_at", SteedLink.NONE.changedAt()));
        horse = null;
    }

    private static Optional<Steed> steedOf(Actor rider) {
        return rider.persona().flatMap(id -> CityMustGrow.running().flatMap(mod -> mod.personas().get(id)))
                .flatMap(Persona::steed);
    }

    private static Position position(BlockPos pos) {
        return SettlementScanner.position(pos);
    }
}
