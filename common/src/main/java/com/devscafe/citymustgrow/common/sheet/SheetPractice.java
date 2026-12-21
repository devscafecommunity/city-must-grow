package com.devscafe.citymustgrow.common.sheet;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.core.progression.Practice;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;

/**
 * Fighting teaches (decision ficha-do-jogador §2): a blow a player deals a monster teaches combat
 * (in melee) or archery (by arrow), a point a point of damage, and the kill teaches more; a monster a
 * soldier kills teaches leadership to every player close by. Only monsters: hurting villagers,
 * animals or players teaches nothing.
 */
public final class SheetPractice {

    /** A player this close to a soldier's kill led it. */
    public static final double LEAD_RADIUS = 32;

    /** How a player struck: in melee or with an arrow, and what a blow and a kill of that kind teach. */
    enum Blow {
        MELEE(Practice.MELEE_HIT, Practice.MELEE_KILL),
        ARROW(Practice.ARROW_HIT, Practice.ARROW_KILL);

        final Practice hit;
        final Practice kill;

        Blow(Practice hit, Practice kill) {
            this.hit = hit;
            this.kill = kill;
        }

        /** The kind of a blow {@code player} dealt by {@code source}, if it is one that teaches. */
        static Optional<Blow> of(DamageSource source, ServerPlayer player) {
            if (source.getDirectEntity() instanceof AbstractArrow) {
                return Optional.of(ARROW);
            }
            return source.getDirectEntity() == player ? Optional.of(MELEE) : Optional.empty();
        }
    }

    private SheetPractice() {
    }

    /** Loader hook: {@code victim} took {@code damage} from {@code source}. */
    public static void hurt(LivingEntity victim, DamageSource source, float damage) {
        if (victim instanceof Enemy && source.getEntity() instanceof ServerPlayer player) {
            Blow.of(source, player).ifPresent(blow -> Sheets.practise(player, blow.hit, Math.round(damage)));
        }
    }

    /** Loader hook: {@code victim} died of {@code source}. */
    public static void died(LivingEntity victim, DamageSource source) {
        if (!(victim instanceof Enemy) || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        if (source.getEntity() instanceof ServerPlayer player) {
            Blow.of(source, player).ifPresent(blow -> Sheets.practise(player, blow.kill, 1));
            return;
        }
        if (source.getEntity() instanceof Actor soldier && soldier.combatant()) {
            level.players().stream().filter(player -> !player.isSpectator() && player.position().closerThan(victim.position(), LEAD_RADIUS))
                    .forEach(player -> Sheets.practise(player, Practice.TROOP_KILL, 1));
        }
    }
}
