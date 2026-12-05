package com.devscafe.citymustgrow.core.contract;

import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Every trade contract in the world, by its unique id (R1.17, R1.22). A contract keeps its id in its
 * block entity; a second block entity with the id of one that stands elsewhere (a copy of the block,
 * a dupe) is refused ({@link Claim#DUPLICATE}) and does nothing. A contract that was moved (pistons)
 * is the same one: its old place no longer holds it, so its record follows it.
 *
 * <p>It also keeps the numbers of contracts down: per owner, per village and per chunk, so contracts
 * cannot be a way to lag or to farm. Pure and deterministic; the adapter saves {@link #sites()}.
 */
public final class ContractBook {

    /** Most contracts an owner, a village and a chunk may hold at once. */
    public record Limits(int perOwner, int perVillage, int perChunk) {

        public static final Limits DEFAULT = new Limits(3, 6, 2);
    }

    /** Where a contract is and whose it is. {@code village} is the village whose market it trades with, if any. */
    public record Site(String dimension, Position pos, UUID owner, Optional<VillageId> village) {

        public Site {
            Objects.requireNonNull(dimension, "dimension");
            Objects.requireNonNull(pos, "pos");
            Objects.requireNonNull(owner, "owner");
            Objects.requireNonNull(village, "village");
        }

        boolean sameChunk(Site other) {
            return dimension.equals(other.dimension) && Math.floorDiv(pos.x(), 16) == Math.floorDiv(other.pos.x(), 16)
                    && Math.floorDiv(pos.z(), 16) == Math.floorDiv(other.pos.z(), 16);
        }
    }

    public enum Claim {
        /** Registered, or already registered at this place. */
        OK,
        /** It was elsewhere, where it no longer is: now it is here. */
        MOVED,
        /** Another one with this id stands elsewhere: this one is a copy. */
        DUPLICATE,
        TOO_MANY_FOR_OWNER,
        TOO_MANY_FOR_VILLAGE,
        TOO_MANY_IN_CHUNK;

        public boolean accepted() {
            return this == OK || this == MOVED;
        }
    }

    private final TreeMap<UUID, Site> sites = new TreeMap<>();
    private Limits limits;

    public ContractBook(Limits limits) {
        this.limits = Objects.requireNonNull(limits, "limits");
    }

    /** The limits to hold contracts to from now on (contracts already registered stay). */
    public void limits(Limits replacement) {
        this.limits = Objects.requireNonNull(replacement, "limits");
    }

    /**
     * Registers the contract {@code id} at {@code site}, or confirms it.
     *
     * @param stillThere whether a contract really stands at a recorded site (the adapter looks at the world)
     */
    public Claim claim(UUID id, Site site, Predicate<Site> stillThere) {
        var known = sites.get(id);
        if (known != null) {
            if (known.dimension().equals(site.dimension()) && known.pos().equals(site.pos())) {
                return Claim.OK;
            }
            if (stillThere.test(known)) {
                return Claim.DUPLICATE;
            }
            sites.put(id, site);
            return Claim.MOVED;
        }
        var refused = tooMany(site);
        if (refused != null) {
            return refused;
        }
        sites.put(id, site);
        return Claim.OK;
    }

    private Claim tooMany(Site site) {
        var all = sites.values();
        if (all.stream().filter(other -> other.owner().equals(site.owner())).count() >= limits.perOwner()) {
            return Claim.TOO_MANY_FOR_OWNER;
        }
        if (site.village().isPresent()
                && all.stream().filter(other -> other.village().equals(site.village())).count() >= limits.perVillage()) {
            return Claim.TOO_MANY_FOR_VILLAGE;
        }
        if (all.stream().filter(site::sameChunk).count() >= limits.perChunk()) {
            return Claim.TOO_MANY_IN_CHUNK;
        }
        return null;
    }

    /** The contract is gone (broken): its id is free, and so is its place under the limits. */
    public void release(UUID id, Site where) {
        var known = sites.get(id);
        if (known != null && known.dimension().equals(where.dimension()) && known.pos().equals(where.pos())) {
            sites.remove(id);
        }
    }

    public Optional<Site> find(UUID id) {
        return Optional.ofNullable(sites.get(id));
    }

    public NavigableMap<UUID, Site> sites() {
        return Collections.unmodifiableNavigableMap(new TreeMap<>(sites));
    }

    public void restore(NavigableMap<UUID, Site> saved) {
        sites.clear();
        sites.putAll(saved);
    }

    public List<UUID> ids() {
        return new ArrayList<>(sites.keySet());
    }
}
