package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.kernel.Ordered;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Warnings passed by word of mouth. Whoever sees a hostile warns everyone within relay reach, who
 * warn their own neighbours, and so on; a hostile is reported when its warning reaches a guard
 * (or a guard sees it). A villager who sees danger alone still knows of it and runs, but the
 * guards do not hear of it: villages with a chain of villagers between the edge and the guards
 * react sooner.
 *
 * <p>A watchtower sees much farther and needs no relay: a hostile within its reach warns the whole
 * village at once (every civilian and guard), as if it rang the bell.
 */
public final class AlertNetwork {

    private final DefenseSettings settings;

    public AlertNetwork(DefenseSettings settings) {
        this.settings = settings;
    }

    /** No watchtowers. */
    public Alert propagate(List<Actor> civilians, List<Actor> guards, List<Actor> hostiles) {
        return propagate(civilians, guards, hostiles, List.of());
    }

    public Alert propagate(List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                           List<Position> watchtowers) {
        Set<UUID> guardIds = guards.stream().map(Actor::id).collect(Ordered.toSet());
        var unvisited = new ArrayList<>(Actor.byId(Stream.concat(civilians.stream(), guards.stream()).toList()));
        var alertedCivilians = new TreeSet<UUID>();
        var alertedGuards = new TreeSet<UUID>();
        var reported = new TreeSet<Actor>(Comparator.comparing(Actor::id));
        var spotted = hostiles.stream().filter(hostile -> spottedByAWatchtower(hostile, watchtowers)).toList();
        if (!spotted.isEmpty()) {
            civilians.forEach(civilian -> alertedCivilians.add(civilian.id()));
            guards.forEach(guard -> alertedGuards.add(guard.id()));
            reported.addAll(spotted);
        }
        while (!unvisited.isEmpty()) {
            var group = linkedTo(unvisited.removeFirst(), unvisited);
            var seen = hostiles.stream().filter(hostile -> group.stream().anyMatch(member -> sees(member, hostile))).toList();
            if (seen.isEmpty()) {
                continue;
            }
            var reached = withinHops(group, seen);
            reached.stream().map(Actor::id).filter(id -> !guardIds.contains(id)).forEach(alertedCivilians::add);
            var groupGuards = reached.stream().map(Actor::id).filter(guardIds::contains).toList();
            alertedGuards.addAll(groupGuards);
            if (!groupGuards.isEmpty()) {
                reported.addAll(seen);
            }
        }
        return new Alert(alertedCivilians, alertedGuards, List.copyOf(reported));
    }

    /**
     * Who the news reaches: those who saw a hostile themselves, and whoever is at most
     * {@code maxRelayHops} relays away from them (R3.2: a warning does not cross a whole region).
     */
    private List<Actor> withinHops(List<Actor> group, List<Actor> seen) {
        var reached = new LinkedHashSet<UUID>();
        var frontier = new ArrayList<Actor>();
        for (var member : group) {
            if (seen.stream().anyMatch(hostile -> sees(member, hostile))) {
                reached.add(member.id());
                frontier.add(member);
            }
        }
        for (int hop = 0; hop < settings.limits().maxRelayHops() && !frontier.isEmpty(); hop++) {
            var next = new ArrayList<Actor>();
            for (var member : group) {
                if (!reached.contains(member.id())
                        && frontier.stream().anyMatch(from -> from.isWithin(member.position(), settings.relayRadius()))) {
                    next.add(member);
                }
            }
            next.forEach(member -> reached.add(member.id()));
            frontier = next;
        }
        return group.stream().filter(member -> reached.contains(member.id())).toList();
    }

    /** Everyone a warning from {@code start} reaches, removed from {@code unvisited}. */
    private List<Actor> linkedTo(Actor start, List<Actor> unvisited) {
        var group = new ArrayList<Actor>();
        var queue = new ArrayDeque<Actor>(List.of(start));
        var queued = new LinkedHashSet<UUID>(Set.of(start.id()));
        while (!queue.isEmpty()) {
            var current = queue.removeFirst();
            group.add(current);
            var neighbours = unvisited.stream()
                    .filter(other -> !queued.contains(other.id()))
                    .filter(other -> current.isWithin(other.position(), settings.relayRadius()))
                    .toList();
            neighbours.forEach(other -> queued.add(other.id()));
            queue.addAll(neighbours);
        }
        unvisited.removeIf(actor -> queued.contains(actor.id()));
        return group;
    }

    private boolean sees(Actor watcher, Actor hostile) {
        return watcher.isWithin(hostile.position(), settings.sightRadius());
    }

    private boolean spottedByAWatchtower(Actor hostile, List<Position> watchtowers) {
        long reach = (long) settings.watchtowerSightRadius() * settings.watchtowerSightRadius();
        return watchtowers.stream().anyMatch(tower -> tower.distanceSquared(hostile.position()) <= reach);
    }
}
