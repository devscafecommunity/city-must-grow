package com.devscafe.citymustgrow.common.bandit;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * A band of bandits in the world (decision bandidos-e-desvantagem §3-§5): what it is out for, the
 * bodies it still has and how far it has got. Never saved: its bodies are ephemeral, and a band
 * whose bodies are all gone is over.
 */
public final class Band {

    /** What a band is out for. */
    public enum Purpose {
        /** Met on the road: after one player. */
        ROAD,
        /** Keeping a hideout. */
        HUT,
        /** Sent from a hideout at a village. */
        RAID
    }

    /** How far it has got. */
    public enum Phase {
        /** Coming at its target, not yet decided. */
        APPROACH,
        /** Called for the purse; strikes soon. */
        DEMANDED,
        /** Fighting. */
        FIGHTING,
        /** Running, gone once unseen. */
        FLEEING
    }

    private final int id;
    private final Purpose purpose;
    private final Optional<UUID> player;
    private final long hut;
    private final Optional<VillageId> village;
    private final BlockPos home;
    private final List<Actor> members;
    private final Optional<Actor> chief;
    private final long born;
    private Phase phase = Phase.APPROACH;
    private long since;

    Band(int id, Purpose purpose, Optional<UUID> player, long hut, Optional<VillageId> village, BlockPos home, List<Actor> members,
         Optional<Actor> chief, long born) {
        this.id = id;
        this.purpose = purpose;
        this.player = player;
        this.hut = hut;
        this.village = village;
        this.home = home;
        this.members = new ArrayList<>(members);
        this.chief = chief;
        this.born = born;
        this.since = born;
    }

    public int id() {
        return id;
    }

    public Purpose purpose() {
        return purpose;
    }

    /** The player a road band is after. */
    public Optional<UUID> player() {
        return player;
    }

    /** The hideout a hut's or raiding band comes from (0 for a road band). */
    public long hut() {
        return hut;
    }

    /** The village a raiding band is sent at. */
    public Optional<VillageId> village() {
        return village;
    }

    /** Where it belongs: the hideout's door, the raided village's center, where it was met. */
    public BlockPos home() {
        return home;
    }

    /** Its living bodies. */
    public List<Actor> members() {
        return members.stream().filter(Entity::isAlive).toList();
    }

    /** Every body it was given, dead or alive, still known. */
    List<Actor> bodies() {
        return members;
    }

    /** A hideout's chief. */
    public Optional<Actor> chief() {
        return chief;
    }

    public long born() {
        return born;
    }

    public Phase phase() {
        return phase;
    }

    /** The tick it got to its phase. */
    public long since() {
        return since;
    }

    void phase(Phase next, long now) {
        if (next != phase) {
            phase = next;
            since = now;
        }
    }

    /** Where its living bodies are, about. */
    public Vec3 centre() {
        var alive = members();
        if (alive.isEmpty()) {
            return Vec3.atBottomCenterOf(home);
        }
        double x = alive.stream().mapToDouble(Entity::getX).average().orElse(home.getX());
        double y = alive.stream().mapToDouble(Entity::getY).average().orElse(home.getY());
        double z = alive.stream().mapToDouble(Entity::getZ).average().orElse(home.getZ());
        return new Vec3(x, y, z);
    }
}
