package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Optional;
import java.util.UUID;

/**
 * Whose side someone is on, for who may fight whom and whose blow is held back (playtest
 * 2026-12-20: mercenaries hit by their comrades' stray arrows turned on each other).
 *
 * <p>The realm is one side: a village's soldiers ({@link #garrison}), the people of the villages
 * ({@link #PEOPLE}) and the followers of the players ({@link #follower}) never take one another as a
 * target, and the realm's arms never hurt one of their own. A follower is also on the side of the
 * player who leads them ({@link #player}); a player is otherwise on no one's side here: a player
 * answers for what they hit (the villages' grievances read it), and their blows are never held
 * back. Someone of no side ({@link #NONE}: a monster, a bandit) is nobody's ally.
 *
 * @param village the village whose soldier this is, if any
 * @param leader the player this one follows, if any
 * @param player the player this is, if it is one
 * @param people whether this is one of the villages' people (who carry no arms)
 */
public record Allegiance(Optional<VillageId> village, Optional<UUID> leader, Optional<UUID> player, boolean people) {

    /** Of no side. */
    public static final Allegiance NONE = new Allegiance(Optional.empty(), Optional.empty(), Optional.empty(), false);
    /** One of the villages' people. */
    public static final Allegiance PEOPLE = new Allegiance(Optional.empty(), Optional.empty(), Optional.empty(), true);

    /** A soldier (guard, escort, keeper...) of {@code village}. */
    public static Allegiance garrison(VillageId village) {
        return new Allegiance(Optional.of(village), Optional.empty(), Optional.empty(), false);
    }

    /** One who follows the player {@code leader} (a mercenary, a companion). */
    public static Allegiance follower(UUID leader) {
        return new Allegiance(Optional.empty(), Optional.of(leader), Optional.empty(), false);
    }

    /** The player {@code id}. */
    public static Allegiance player(UUID id) {
        return new Allegiance(Optional.empty(), Optional.empty(), Optional.of(id), false);
    }

    /** Whether this one bears the realm's arms: a village's soldier or a player's follower. */
    public boolean armed() {
        return village.isPresent() || leader.isPresent();
    }

    /** Whether this one is of the realm: armed, or one of its people. */
    public boolean realm() {
        return armed() || people;
    }

    /** Whether this is the player {@code other} follows. */
    public boolean leads(Allegiance other) {
        return player.isPresent() && player.equals(other.leader);
    }

    /** Whether this one and {@code other} are on one side: neither takes the other as a target. */
    public boolean allies(Allegiance other) {
        return realm() && other.realm() || leads(other) || other.leads(this);
    }

    /** Whether a blow (a stray arrow, a swing) from this one to {@code victim} is held back: the realm's arms never hurt their own. */
    public boolean spares(Allegiance victim) {
        return armed() && allies(victim);
    }
}
