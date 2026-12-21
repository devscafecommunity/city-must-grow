package com.devscafe.citymustgrow.common.formation;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.tavern.RetinueBodies;
import com.devscafe.citymustgrow.core.formation.Deployment;
import com.devscafe.citymustgrow.core.formation.Formations;
import com.devscafe.citymustgrow.core.formation.Ground;
import com.devscafe.citymustgrow.core.formation.Point;
import com.devscafe.citymustgrow.core.formation.Soldier;
import com.devscafe.citymustgrow.core.formation.TroopClass;
import com.devscafe.citymustgrow.protocol.FormationCommand;
import com.devscafe.citymustgrow.protocol.FormationState;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * The troops under each player's command and the orders standing for them (decision formacoes): an
 * order from the menu changes them; every step of the retinue ({@link RetinueBodies.Steering}) lays the
 * men out ({@link Deployment}) and drills each to his post ({@link Drillmaster}); the HUD is told of
 * the standing orders when they change.
 *
 * <p>Orders live as long as the player is on the server: a player who comes back finds his men
 * following in line, as Mount &amp; Blade's troops start every battle.
 */
public final class Warband implements RetinueBodies.Steering {

    /** How often the HUD of a player with no one left to command is cleared, in ticks. */
    static final int LOOK_EVERY = 20;

    private final Personas personas;
    private final Function<UUID, List<Actor>> commanded;
    private final Map<UUID, Formations> orders = new LinkedHashMap<>();
    private final Map<UUID, FormationState> told = new LinkedHashMap<>();
    private final Map<UUID, Map<TroopClass, Integer>> counts = new LinkedHashMap<>();

    /**
     * @param personas  to tell each soldier's class
     * @param commanded the living bodies under a player's command (their retinue)
     */
    public Warband(Personas personas, Function<UUID, List<Actor>> commanded) {
        this.personas = personas;
        this.commanded = commanded;
    }

    /** The orders standing for {@code player}'s troops. */
    public Formations orders(UUID player) {
        return orders.getOrDefault(player, Formations.NEW);
    }

    /** Where {@code player} stands and looks. */
    static Ground ground(ServerPlayer player) {
        return new Ground(new Point(player.getX(), player.getY(), player.getZ()), player.getYRot());
    }

    /** Loader hook: an order from {@code player}'s menu; shouted on their action bar. */
    public void onCommand(ServerPlayer player, FormationCommand command) {
        var bodies = commanded.apply(player.getUUID());
        if (bodies.isEmpty()) {
            player.displayClientMessage(Component.translatable("citymustgrow.formation.nobody"), true);
            return;
        }
        orders.put(player.getUUID(), orders(player.getUUID()).order(FormationWire.group(command.group()),
                FormationWire.order(command.order()), ground(player)));
        player.displayClientMessage(Component.translatable("citymustgrow.formation.shout",
                Component.translatable("citymustgrow.formation.group." + command.group().name().toLowerCase(java.util.Locale.ROOT)),
                Component.translatable("citymustgrow.formation.order." + command.order().name().toLowerCase(java.util.Locale.ROOT))), true);
        counts.put(player.getUUID(), count(bodies));
        tell(player);
    }

    /** Every step of the retinue: each man to his post. */
    @Override
    public void steer(ServerPlayer player, List<RetinueBodies.Follower> followers) {
        // WAVE2-DIREITO-DE-REINAR: the garrison a governing player commands joins here, as more followers.
        var soldiers = followers.stream().map(follower -> new Soldier(follower.member().id(), TroopClasses.of(personas, follower.body())))
                .toList();
        var posts = Deployment.of(orders(player.getUUID()), soldiers, ground(player));
        for (int i = 0; i < posts.size(); i++) {
            Drillmaster.drill(followers.get(i).body(), player, posts.get(i));
        }
        var byClass = new EnumMap<TroopClass, Integer>(TroopClass.class);
        soldiers.forEach(soldier -> byClass.merge(soldier.troopClass(), 1, Integer::sum));
        counts.put(player.getUUID(), byClass);
        tell(player);
    }

    /** Server tick: players gone are forgotten; one with no one left to command has his HUD cleared. */
    public void tick(MinecraftServer server) {
        if (server.getTickCount() % LOOK_EVERY != 0) {
            return;
        }
        Set<UUID> online = server.getPlayerList().getPlayers().stream().map(Entity::getUUID).collect(java.util.stream.Collectors.toSet());
        orders.keySet().retainAll(online);
        told.keySet().retainAll(online);
        counts.keySet().retainAll(online);
        for (var player : server.getPlayerList().getPlayers()) {
            if (commanded.apply(player.getUUID()).isEmpty()) {
                counts.remove(player.getUUID());
                tell(player);
            }
        }
    }

    private Map<TroopClass, Integer> count(List<Actor> bodies) {
        var byClass = new EnumMap<TroopClass, Integer>(TroopClass.class);
        bodies.forEach(body -> byClass.merge(TroopClasses.of(personas, body), 1, Integer::sum));
        return byClass;
    }

    /** Sends {@code player} the standing orders if they changed since last told. */
    private void tell(ServerPlayer player) {
        var state = FormationWire.state(orders(player.getUUID()), counts.getOrDefault(player.getUUID(), Map.of()));
        if (state.equals(told.getOrDefault(player.getUUID(), FormationState.NONE))) {
            return;
        }
        if (ClientPayloads.send(player, state)) {
            told.put(player.getUUID(), state);
        }
    }
}
