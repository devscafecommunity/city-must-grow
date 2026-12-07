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

    /** Game days a suspended contract is remembered before its id is forgotten. */
    public static final long SUSPENDED_DAYS = 28;

    public enum Claim {
        /** Registered, or already registered at this place. */
        OK,
        /** It was elsewhere, where it no longer is: now it is here. */
        MOVED,
        /** It was suspended (its block broken) and is placed again: it keeps its XP and its lease. */
        RECOVERED,
        /** Another one with this id stands elsewhere: this one is a copy. */
        DUPLICATE,
        TOO_MANY_FOR_OWNER,
        TOO_MANY_FOR_VILLAGE,
        TOO_MANY_IN_CHUNK;

        public boolean accepted() {
            return this == OK || this == MOVED || this == RECOVERED;
        }
    }

    private final TreeMap<UUID, Site> sites = new TreeMap<>();
    private final TreeMap<UUID, ContractTerms> terms = new TreeMap<>();
    private Limits limits;

    public ContractBook(Limits limits) {
        this.limits = Objects.requireNonNull(limits, "limits");
    }

    /** The limits to hold contracts to from now on (contracts already registered stay). */
    public void limits(Limits replacement) {
        this.limits = Objects.requireNonNull(replacement, "limits");
    }

    /**
     * Registers the contract {@code id} at {@code site} on game day {@code day}, or confirms it.
     *
     * @param stillThere whether a contract really stands at a recorded site (the adapter looks at the world)
     */
    public Claim claim(UUID id, Site site, long day, Predicate<Site> stillThere) {
        forgetStale(day);
        var known = sites.get(id);
        if (known != null) {
            var kept = terms.getOrDefault(id, ContractTerms.fresh(day));
            if (kept.suspended()) {
                var refused = tooMany(id, site);
                if (refused != null) {
                    return refused;
                }
                sites.put(id, site);
                terms.put(id, kept.resumed());
                return Claim.RECOVERED;
            }
            if (known.dimension().equals(site.dimension()) && known.pos().equals(site.pos())) {
                return Claim.OK;
            }
            if (stillThere.test(known)) {
                return Claim.DUPLICATE;
            }
            sites.put(id, site);
            return Claim.MOVED;
        }
        var refused = tooMany(id, site);
        if (refused != null) {
            return refused;
        }
        sites.put(id, site);
        terms.put(id, ContractTerms.fresh(day));
        return Claim.OK;
    }

    /** Over a limit, counting only the contracts that stand (not suspended ones, not this one). */
    private Claim tooMany(UUID id, Site site) {
        var standing = sites.entrySet().stream()
                .filter(entry -> !entry.getKey().equals(id) && !terms(entry.getKey()).suspended())
                .map(java.util.Map.Entry::getValue)
                .toList();
        if (standing.stream().filter(other -> other.owner().equals(site.owner())).count() >= limits.perOwner()) {
            return Claim.TOO_MANY_FOR_OWNER;
        }
        if (site.village().isPresent()
                && standing.stream().filter(other -> other.village().equals(site.village())).count() >= limits.perVillage()) {
            return Claim.TOO_MANY_FOR_VILLAGE;
        }
        if (standing.stream().filter(site::sameChunk).count() >= limits.perChunk()) {
            return Claim.TOO_MANY_IN_CHUNK;
        }
        return null;
    }

    /**
     * The contract's block is gone (broken, blown up) on {@code day}: it is suspended, out of the
     * limits, and keeps its XP and lease for when its item is placed again. Nothing changes when
     * {@code where} is not where it is registered (a copy was broken, not the contract).
     */
    public void suspend(UUID id, Site where, long day) {
        var known = sites.get(id);
        if (known != null && known.dimension().equals(where.dimension()) && known.pos().equals(where.pos())) {
            terms.put(id, terms(id).suspendedOn(day));
        }
    }

    /** Forgets the contract for good: its id is free. */
    public void forget(UUID id) {
        sites.remove(id);
        terms.remove(id);
    }

    /** Forgets contracts suspended for more than {@link #SUSPENDED_DAYS}; their items are inert from then on. */
    public void forgetStale(long day) {
        var stale = terms.entrySet().stream()
                .filter(entry -> entry.getValue().suspended() && day - entry.getValue().suspendedSinceDay() > SUSPENDED_DAYS)
                .map(java.util.Map.Entry::getKey)
                .toList();
        stale.forEach(this::forget);
    }

    /** The contract's XP and lease; fresh terms for an id the book does not know. */
    public ContractTerms terms(UUID id) {
        return terms.getOrDefault(id, ContractTerms.fresh(0));
    }

    /** Replaces the terms of a registered contract (after a trade, after paying the rent). */
    public void update(UUID id, ContractTerms replacement) {
        if (sites.containsKey(id)) {
            terms.put(id, Objects.requireNonNull(replacement, "terms"));
        }
    }

    public Optional<Site> find(UUID id) {
        return Optional.ofNullable(sites.get(id));
    }

    public NavigableMap<UUID, Site> sites() {
        return Collections.unmodifiableNavigableMap(new TreeMap<>(sites));
    }

    public NavigableMap<UUID, ContractTerms> terms() {
        return Collections.unmodifiableNavigableMap(new TreeMap<>(terms));
    }

    public void restore(NavigableMap<UUID, Site> saved, NavigableMap<UUID, ContractTerms> savedTerms) {
        sites.clear();
        sites.putAll(saved);
        terms.clear();
        saved.keySet().forEach(id -> terms.put(id, savedTerms.getOrDefault(id, ContractTerms.fresh(0))));
    }

    public List<UUID> ids() {
        return new ArrayList<>(sites.keySet());
    }
}
