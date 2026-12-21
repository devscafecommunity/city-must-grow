package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.protocol.ActorView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * The bodies of those who follow a player (decision tavernas-e-mercenarios §7): actors of their
 * troop's persona, fighting as the village's soldiers do (they pick fights with monsters, never
 * with players), that walk after their player and are put by them again when far behind. A body is
 * never saved with the world ({@link Actor#makeEphemeral}): the retinue is the truth, and a body is
 * given again near its player whenever one is missing (after a restart, a journey, a dimension).
 * One killed is told: the retinue loses them.
 */
public final class RetinueBodies {

    /** Every follower's body carries this tag. */
    public static final String TAG = "citymustgrow.retinue";
    /** Farther than this from their player, they walk after them. */
    static final double FOLLOW = 5;
    /** Farther than this they are put beside them. */
    public static final double CATCH_UP = 32;
    /** A fight farther than this from their player is dropped to follow. */
    static final double LEASH = 20;
    private static final double WALK_SPEED = 1.15;
    /** How long a walk after the player keeps them from strolling, in ticks. */
    private static final long ORDERS = 40;

    /** The body of each follower, by player and follower id. */
    private final Map<String, Actor> bodies = new LinkedHashMap<>();
    /** Where each follower told to wait holds their ground. */
    private final Map<String, BlockPos> spots = new LinkedHashMap<>();
    /** Farther than this from their spot, one holding walks back to it. */
    static final double HOLD = 3;
    /** How the living bodies are moved each step: after their player, unless orders say otherwise. */
    private Steering steering = (player, followers) -> followers.forEach(follower -> follow(follower.body(), player));

    /** One follower and their living body. */
    public record Follower(Retinue.Member member, Actor body) {
    }

    /** Moves a player's followers' living bodies each step (the formations' orders, decision formacoes). */
    @FunctionalInterface
    public interface Steering {
        void steer(ServerPlayer player, List<Follower> followers);
    }

    /** From now on the bodies are moved by {@code steering}. */
    public void steerWith(Steering steering) {
        this.steering = java.util.Objects.requireNonNull(steering, "steering");
    }

    private static String key(UUID player, String member) {
        return player + "/" + member;
    }

    /** The body of follower {@code member} of {@code player}, if they have one alive. */
    public Optional<Actor> body(UUID player, String member) {
        return Optional.ofNullable(bodies.get(key(player, member))).filter(Entity::isAlive);
    }

    /** Every living body of {@code player}'s followers. */
    public List<Actor> of(UUID player) {
        var prefix = player + "/";
        return bodies.entrySet().stream().filter(entry -> entry.getKey().startsWith(prefix)).map(Map.Entry::getValue)
                .filter(Entity::isAlive).toList();
    }

    /**
     * Sees to {@code player}'s followers: each without a body gets one beside them, each far behind
     * walks after them or is put by them. Returns the followers whose body was killed since.
     */
    public List<Retinue.Member> step(ServerPlayer player, Retinue retinue, Function<Retinue.Member, Optional<Look>> looks) {
        return step(player, retinue, looks, member -> false);
    }

    /**
     * The same, those {@code holding} their ground (told to wait by the caravan master: decision
     * mestre-da-caravana §2) kept where they stood rather than walked after the player. One holding
     * in another level is left there while its body lasts.
     */
    public List<Retinue.Member> step(ServerPlayer player, Retinue retinue, Function<Retinue.Member, Optional<Look>> looks,
                                     java.util.function.Predicate<Retinue.Member> holding) {
        var fallen = new ArrayList<Retinue.Member>();
        var living = new ArrayList<Follower>();
        var level = player.level();
        for (var member : retinue.members()) {
            var key = key(player.getUUID(), member.id());
            var body = bodies.get(key);
            if (body != null && body.getRemovalReason() == Entity.RemovalReason.KILLED) {
                bodies.remove(key);
                fallen.add(member);
                continue;
            }
            boolean holds = holding.test(member);
            if (body != null && !body.isRemoved() && holds) {
                hold(key, body);
                continue;
            }
            spots.remove(key);
            if (body != null && (body.isRemoved() || body.level() != level)) {
                body.discard();
                bodies.remove(key);
                body = null;
            }
            if (body == null) {
                looks.apply(member).map(look -> give(level, player, look)).ifPresent(made -> bodies.put(key, made));
                continue;
            }
            living.add(new Follower(member, body));
        }
        steering.steer(player, living);
        return fallen;
    }

    /** Keeps {@code body} at the spot it was first told to hold; it fights what comes near and walks back after. */
    private void hold(String key, Actor body) {
        var spot = spots.computeIfAbsent(key, held -> body.blockPosition());
        body.followOrdersUntil(body.level().getGameTime() + ORDERS);
        var target = body.getTarget();
        if (target != null && target.isAlive()) {
            return;
        }
        if (body.blockPosition().distSqr(spot) > HOLD * HOLD) {
            body.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, WALK_SPEED);
        } else {
            body.getNavigation().stop();
        }
    }

    /** The follower id of {@code body} among {@code player}'s followers, if it is one of theirs. */
    public Optional<String> member(UUID player, Entity body) {
        var prefix = player + "/";
        return bodies.entrySet().stream().filter(entry -> entry.getKey().startsWith(prefix) && entry.getValue() == body)
                .map(entry -> entry.getKey().substring(prefix.length())).findFirst();
    }

    /** The follower {@code member} of {@code player} leaves: their body goes. */
    public void dismiss(UUID player, String member) {
        spots.remove(key(player, member));
        var body = bodies.remove(key(player, member));
        if (body != null) {
            body.discard();
        }
    }

    /**
     * The follower {@code member} of {@code player} is handed to another duty (a village's garrison,
     * decision guarnicao-doacao-de-tropas): their bookkeeping here is forgotten (they stop walking
     * after {@code player} and holding any spot) but their body stays in the world, alive.
     */
    public Optional<Actor> handOver(UUID player, String member) {
        spots.remove(key(player, member));
        return Optional.ofNullable(bodies.remove(key(player, member)));
    }

    /** The bodies of the followers of players not in {@code online} go (they logged out: the bodies come back with them). */
    public void keepOnly(java.util.Set<UUID> online) {
        bodies.entrySet().removeIf(entry -> {
            var player = UUID.fromString(entry.getKey().substring(0, entry.getKey().indexOf('/')));
            if (online.contains(player)) {
                return false;
            }
            entry.getValue().discard();
            return true;
        });
        spots.keySet().removeIf(key -> !bodies.containsKey(key));
    }

    /** How a follower's body is made: their troop's persona, the name over them, and for a companion who they are. */
    public record Look(Persona persona, Component name, Optional<UUID> who, Optional<ActorView.Sex> sex) {
    }

    private static Actor give(ServerLevel level, ServerPlayer player, Look look) {
        var body = new Actor(com.devscafe.citymustgrow.common.actor.ActorType.get(), level);
        // A companion's own body: the same face on the tavern's card and in the world.
        look.who().ifPresent(body::setUUID);
        var at = beside(level, player.blockPosition());
        body.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(), 0);
        body.applyPersona(look.persona());
        body.makeEphemeral();
        body.addTag(TAG);
        // On their player's side: no comrade's stray arrow sets them on one another, nor on the player.
        body.leadBy(player.getUUID());
        body.setCustomName(look.name());
        body.setCustomNameVisible(true);
        look.sex().ifPresent(body::sex);
        level.addFreshEntity(body);
        return body;
    }

    /** Walks {@code body} after {@code player}, or puts it beside them when far behind; a fight far from them is dropped. */
    public static void follow(Actor body, ServerPlayer player) {
        double distance = body.distanceTo(player);
        if (distance > CATCH_UP) {
            var at = beside(player.level(), player.blockPosition());
            body.getNavigation().stop();
            body.setTarget(null);
            body.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(), 0);
            return;
        }
        var target = body.getTarget();
        if (target != null && target.isAlive() && target.distanceTo(player) <= LEASH) {
            return;
        }
        if (target != null) {
            body.setTarget(null);
        }
        if (distance > FOLLOW) {
            body.followOrdersUntil(body.level().getGameTime() + ORDERS);
            body.getNavigation().moveTo(player, WALK_SPEED);
        }
    }

    /** A spot to stand on a step or two from {@code center}; the centre itself if none. */
    public static BlockPos beside(ServerLevel level, BlockPos center) {
        for (int ring = 2; ring <= 3; ring++) {
            for (var side : Direction.Plane.HORIZONTAL) {
                for (int dy = 1; dy >= -2; dy--) {
                    var spot = center.relative(side, ring).above(dy);
                    if (level.getBlockState(spot).isAir() && level.getBlockState(spot.above()).isAir()
                            && level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP)) {
                        return spot;
                    }
                }
            }
        }
        return center;
    }

    /** Whether {@code entity} is someone's follower. */
    public static boolean follower(Entity entity) {
        return entity instanceof Actor && entity.getTags().contains(TAG);
    }
}
