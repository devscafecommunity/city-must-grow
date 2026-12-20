package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.arms.ArmsEffect;
import com.devscafe.citymustgrow.core.arms.Drilling;
import com.devscafe.citymustgrow.core.arms.Grip;
import com.devscafe.citymustgrow.core.arms.OffHand;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;

/**
 * The weapons in the players' hands (decision armas-e-maos §3, §4): once a second the
 * proficiencies of the weapons wielded (and an encumbrance's cost) are set as transient attribute
 * modifiers, and the damage the player's shield stopped teaches it; every tick a two-handed weapon
 * keeps an off-hand shield from blocking, and the off hand's strikes fall due. A blow of a monster
 * teaches the weapon's proficiency, a kill more, and a shot flies faster by its weapon's.
 */
public final class ArmsBody {

    /** How often (ticks) the body is brought in line with the proficiencies. */
    public static final int STEP_TICKS = 20;
    /** The mark of a shot already made faster: never twice. */
    public static final String SHOT_TAG = "citymustgrow.arms_shot";
    private static final double PERCENT = 100.0;
    /** The vanilla statistic counts blocked damage in tenths. */
    private static final int BLOCKED_TENTHS = 10;

    /** One effect on one attribute, and how a value of it becomes an amount. */
    record Boost(ArmsEffect effect, Holder<Attribute> attribute, AttributeModifier.Operation operation, double scale) {

        Identifier id() {
            return Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "arms/" + effect.key());
        }

        /** Sets the modifier for {@code value} (none for 0) on {@code body}. */
        void set(LivingEntity body, int value) {
            var instance = body.getAttribute(attribute);
            if (instance == null) {
                return;
            }
            if (value == 0) {
                instance.removeModifier(id());
                return;
            }
            var modifier = new AttributeModifier(id(), value * scale, operation);
            if (!modifier.equals(instance.getModifier(id()))) {
                instance.addOrUpdateTransientModifier(modifier);
            }
        }
    }

    static final List<Boost> BOOSTS = List.of(
            new Boost(ArmsEffect.ATTACK_SPEED, Attributes.ATTACK_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 1 / PERCENT),
            new Boost(ArmsEffect.MELEE_DAMAGE, Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, 1 / PERCENT),
            new Boost(ArmsEffect.ARMOR, Attributes.ARMOR, AttributeModifier.Operation.ADD_VALUE, 1),
            new Boost(ArmsEffect.KNOCKBACK_RESISTANCE, Attributes.KNOCKBACK_RESISTANCE, AttributeModifier.Operation.ADD_VALUE, 1 / PERCENT));

    /** A strike of the off hand that falls due at {@code due}. */
    private record Strike(UUID player, UUID target, long due) {
    }

    private final List<Strike> strikes = new ArrayList<>();
    /** When each player's off hand last struck (or was set to). */
    private final Map<UUID, Long> lastStrike = new HashMap<>();
    /** The players whose off hand is striking now: its blow never calls another. */
    private final Set<UUID> striking = new HashSet<>();
    /** The blocked damage (tenths) each player's statistic showed a step ago. */
    private final Map<UUID, Integer> blocked = new HashMap<>();

    /** Server tick: shields kept down, strikes due, and every {@link #STEP_TICKS} the bodies. */
    public void tick(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(this::keepShieldDown);
        long now = server.overworld().getGameTime();
        var due = strikes.stream().filter(strike -> strike.due() <= now).toList();
        strikes.removeAll(due);
        due.forEach(strike -> Optional.ofNullable(server.getPlayerList().getPlayer(strike.player()))
                .ifPresent(player -> strike(player, strike.target())));
        if (server.getTickCount() % STEP_TICKS != 0) {
            return;
        }
        var online = new HashSet<UUID>();
        server.getPlayerList().getPlayers().forEach(player -> {
            online.add(player.getUUID());
            follow(player);
        });
        lastStrike.keySet().retainAll(online);
        blocked.keySet().retainAll(online);
    }

    /** Brings {@code player}'s body in line with their proficiencies and hands now, and counts what their shield stopped. */
    public void follow(ServerPlayer player) {
        var level = player.level();
        boolean on = Armouries.on(level);
        var effects = on ? Armouries.of(level, player.getUUID()).effects(Armouries.stance(player)) : Map.<ArmsEffect, Integer>of();
        BOOSTS.forEach(boost -> boost.set(player, effects.getOrDefault(boost.effect(), 0)));
        int now = player.getStats().getValue(Stats.CUSTOM.get(Stats.DAMAGE_BLOCKED_BY_SHIELD));
        Integer before = blocked.put(player.getUUID(), now);
        if (on && before != null && now > before) {
            int points = now / BLOCKED_TENTHS - before / BLOCKED_TENTHS;
            Armouries.practise(player, Proficiency.SHIELD, Drilling.BLOCKED, points);
        }
    }

    /** A two-handed weapon with a shield in the off hand: the shield does not block. */
    private void keepShieldDown(ServerPlayer player) {
        if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.OFF_HAND
                && player.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS) && Armouries.on(player.level())
                && WeaponTags.hold(player.getMainHandItem()).grip() == Grip.TWO_HANDS) {
            player.stopUsingItem();
        }
    }

    /** Loader hook: {@code victim} took {@code damage} from {@code source}: a blow teaches, and the off hand may follow it. */
    public void hurt(LivingEntity victim, DamageSource source, float damage) {
        if (!(source.getEntity() instanceof ServerPlayer player) || !Armouries.on(player.level())) {
            return;
        }
        var proficiency = blowOf(source, player);
        if (victim instanceof Enemy) {
            proficiency.ifPresent(drilled -> Armouries.practise(player, drilled, Drilling.HIT, Math.round(damage)));
        }
        if (source.getDirectEntity() == player && source.is(DamageTypes.PLAYER_ATTACK) && !striking.contains(player.getUUID())) {
            follow(player, victim);
        }
    }

    /** Loader hook: {@code victim} died of {@code source}: a monster killed teaches its weapon's proficiency more. */
    public void died(LivingEntity victim, DamageSource source) {
        if (victim instanceof Enemy && source.getEntity() instanceof ServerPlayer player && Armouries.on(player.level())) {
            blowOf(source, player).ifPresent(drilled -> Armouries.practise(player, drilled, Drilling.KILL, 1));
        }
    }

    /** The proficiency a blow drills: a shot's weapon's, the off hand's when it strikes, else the main hand's melee weapon's. */
    private Optional<Proficiency> blowOf(DamageSource source, ServerPlayer player) {
        if (source.getDirectEntity() instanceof AbstractArrow shot) {
            return WeaponTags.shotFrom(shot);
        }
        if (source.getDirectEntity() != player) {
            return Optional.empty();
        }
        if (striking.contains(player.getUUID())) {
            return Optional.of(Proficiency.ONE_HANDED);
        }
        var main = WeaponTags.hold(player.getMainHandItem());
        return main.grip() == Grip.ONE_HAND || main.grip() == Grip.TWO_HANDS ? main.proficiency() : Optional.empty();
    }

    /** The main hand struck {@code victim}: the off hand follows, if it holds a one-handed weapon and is ready. */
    private void follow(ServerPlayer player, LivingEntity victim) {
        if (!Armouries.stance(player).offHandStrike()) {
            return;
        }
        long now = player.level().getServer().overworld().getGameTime();
        int interval = OffHand.interval(WeaponStats.speed(player.getOffhandItem()));
        if (!OffHand.ready(lastStrike.getOrDefault(player.getUUID(), Long.MIN_VALUE), now, interval)) {
            return;
        }
        lastStrike.put(player.getUUID(), now);
        strikes.add(new Strike(player.getUUID(), victim.getUUID(), now + OffHand.DELAY_TICKS));
    }

    /** The off hand strikes {@code target}, if it is still alive, close, and the hands still make the stance. */
    private void strike(ServerPlayer player, UUID target) {
        ServerLevel level = player.level();
        Entity entity = level.getEntity(target);
        if (!(entity instanceof LivingEntity victim) || !victim.isAlive() || !player.isAlive()
                || player.distanceTo(victim) > OffHand.REACH || !Armouries.stance(player).offHandStrike()) {
            return;
        }
        var weapon = player.getOffhandItem();
        int share = Armouries.of(level, player.getUUID()).value(Proficiency.ONE_HANDED, ArmsEffect.OFF_HAND_SHARE);
        float damage = OffHand.damage(WeaponStats.damage(weapon), share);
        player.swing(InteractionHand.OFF_HAND, true);
        striking.add(player.getUUID());
        try {
            victim.invulnerableTime = 0;
            if (victim.hurtServer(level, player.damageSources().playerAttack(player), damage)) {
                weapon.hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
            }
        } finally {
            striking.remove(player.getUUID());
        }
    }

    /** Strikes of the off hand still to fall (GameTests). */
    public int strikesPending() {
        return strikes.size();
    }

    /** An entity entered a level: a shot a player just loosed flies faster by its weapon's proficiency. */
    public static void loaded(Entity entity) {
        if (!(entity instanceof AbstractArrow shot) || !(shot.level() instanceof ServerLevel level) || !Armouries.on(level)
                || !(shot.getOwner() instanceof ServerPlayer player) || shot.getTags().contains(SHOT_TAG)) {
            return;
        }
        shot.addTag(SHOT_TAG);
        int bonus = WeaponTags.shotFrom(shot).map(proficiency -> Armouries.of(level, player.getUUID())
                .value(proficiency, ArmsEffect.PROJECTILE_SPEED)).orElse(0);
        if (bonus > 0) {
            shot.setDeltaMovement(shot.getDeltaMovement().scale(1 + bonus / PERCENT));
        }
    }
}
