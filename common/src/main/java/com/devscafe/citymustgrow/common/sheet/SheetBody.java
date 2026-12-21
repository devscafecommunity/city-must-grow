package com.devscafe.citymustgrow.common.sheet;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.progression.Effect;
import com.devscafe.citymustgrow.core.progression.Practice;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.Vec3;

/**
 * The sheet in the player's body (decision ficha-do-jogador §4): once a second the perks' effects
 * are set as transient attribute modifiers on the player and on the living mount they ride (taken off
 * the mount when they get off, and off everyone when the system is off), and the distance ridden
 * teaches riding. An arrow a player shoots flies faster, and so hits harder, by their arrow damage.
 */
public final class SheetBody {

    /** How often (ticks) the body is brought in line with the sheet. */
    public static final int STEP_TICKS = 20;
    /** Ridden farther than this in one step is a teleport, not a ride. */
    static final double MAX_RIDE_STEP = 40;
    /** The mark of an arrow already made faster: never twice. */
    public static final String ARROW_TAG = "citymustgrow.sheet_arrow";
    private static final double PERCENT = 100.0;

    /** One effect on one attribute: how it is added, and how a value of the effect becomes an amount. */
    record Boost(Effect effect, Holder<Attribute> attribute, AttributeModifier.Operation operation, double scale) {

        Identifier id() {
            return Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "sheet/" + effect.key());
        }

        /** Sets the modifier for {@code value} (none for 0) on {@code body}; whether anything changed. */
        boolean set(LivingEntity body, int value) {
            var instance = body.getAttribute(attribute);
            if (instance == null) {
                return false;
            }
            if (value == 0) {
                return instance.removeModifier(id());
            }
            var modifier = new AttributeModifier(id(), value * scale, operation);
            var old = instance.getModifier(id());
            if (modifier.equals(old)) {
                return false;
            }
            instance.addOrUpdateTransientModifier(modifier);
            return true;
        }
    }

    static final List<Boost> PLAYER = List.of(
            new Boost(Effect.MELEE_DAMAGE, Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 1 / PERCENT),
            new Boost(Effect.ATTACK_SPEED, Attributes.ATTACK_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 1 / PERCENT),
            new Boost(Effect.MAX_HEALTH, Attributes.MAX_HEALTH, AttributeModifier.Operation.ADD_VALUE, 1),
            new Boost(Effect.MOVEMENT_SPEED, Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 1 / PERCENT));
    static final List<Boost> MOUNT = List.of(
            new Boost(Effect.MOUNT_SPEED, Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 1 / PERCENT),
            new Boost(Effect.MOUNT_JUMP, Attributes.JUMP_STRENGTH, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 1 / PERCENT));

    /** Where each riding player was a step ago, on what. */
    private record Ride(UUID mount, ServerLevel level, Vec3 at) {
    }

    private final Map<UUID, Ride> rides = new HashMap<>();
    /** Fractions of a block ridden, carried to the next step. */
    private final Map<UUID, Double> carried = new HashMap<>();

    /** Server tick: every {@link #STEP_TICKS}, each player's body and mount follow their sheet. */
    public void tick(MinecraftServer server) {
        if (server.getTickCount() % STEP_TICKS != 0) {
            return;
        }
        var online = new java.util.HashSet<UUID>();
        for (var player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
            follow(player);
        }
        rides.keySet().retainAll(online);
        carried.keySet().retainAll(online);
    }

    /** Brings {@code player}'s body and mount in line with their sheet now, and counts what they rode. */
    public void follow(ServerPlayer player) {
        var level = player.level();
        boolean on = Sheets.on(level);
        PLAYER.forEach(boost -> {
            if (boost.set(player, on ? Sheets.modifier(level, player.getUUID(), boost.effect()) : 0)
                    && boost.effect() == Effect.MAX_HEALTH && player.getHealth() > player.getMaxHealth()) {
                player.setHealth(player.getMaxHealth());
            }
        });
        var mount = player.getVehicle() instanceof LivingEntity living ? living : null;
        var before = rides.get(player.getUUID());
        if (before != null && (mount == null || !mount.getUUID().equals(before.mount()))
                && before.level().getEntity(before.mount()) instanceof LivingEntity left) {
            MOUNT.forEach(boost -> boost.set(left, 0));
        }
        if (mount == null) {
            rides.remove(player.getUUID());
            return;
        }
        MOUNT.forEach(boost -> boost.set(mount, on ? Sheets.modifier(level, player.getUUID(), boost.effect()) : 0));
        var now = mount.position();
        if (before != null && before.mount().equals(mount.getUUID()) && before.level() == level) {
            double step = Math.hypot(now.x - before.at().x, now.z - before.at().z);
            if (step <= MAX_RIDE_STEP) {
                double total = carried.getOrDefault(player.getUUID(), 0.0) + step;
                long blocks = (long) total;
                carried.put(player.getUUID(), total - blocks);
                Sheets.practise(player, Practice.RIDDEN_BLOCK, blocks);
            }
        }
        rides.put(player.getUUID(), new Ride(mount.getUUID(), level, now));
    }

    /** An entity entered a level: an arrow a player just shot flies faster by their arrow damage. */
    public static void loaded(Entity entity) {
        if (!(entity instanceof AbstractArrow arrow) || !(arrow.level() instanceof ServerLevel level)
                || !(arrow.getOwner() instanceof ServerPlayer player) || arrow.getTags().contains(ARROW_TAG)) {
            return;
        }
        arrow.addTag(ARROW_TAG);
        int bonus = Sheets.modifier(level, player.getUUID(), Effect.ARROW_DAMAGE);
        if (bonus > 0) {
            arrow.setDeltaMovement(arrow.getDeltaMovement().scale(1 + bonus / PERCENT));
        }
    }
}
