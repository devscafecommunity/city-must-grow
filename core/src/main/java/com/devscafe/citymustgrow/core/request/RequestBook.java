package com.devscafe.citymustgrow.core.request;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The villagers' queues and weekly counts: every request placed and not yet collected, and how
 * many each villager and each player have had made this week (a week is seven game days; the
 * counts start again when it turns). Pure bookkeeping: checking is separate from placing so the
 * caller can take the payment between them without ever taking it for a refused request.
 */
public final class RequestBook {

    /** Game days in a week of caps. */
    public static final long WEEK_DAYS = 7;

    /** Whether a request may be placed now. */
    public enum Status {
        OK,
        /** The villager's queue is full. */
        QUEUE_FULL,
        /** The player already has as many in this villager's queue as it allows. */
        PLAYER_QUEUE_FULL,
        /** The villager has made all it will this week. */
        VILLAGER_WEEK,
        /** The player has had all they may this week. */
        PLAYER_WEEK
    }

    private final TreeMap<Long, Request> requests = new TreeMap<>();
    private final TreeMap<UUID, Integer> villagerWeek = new TreeMap<>();
    private final TreeMap<UUID, Integer> playerWeek = new TreeMap<>();
    private long nextId = 1;
    private long week = -1;

    public RequestBook() {
    }

    /** Restores a saved book. */
    public RequestBook(Collection<Request> requests, long nextId, long week, Map<UUID, Integer> villagerWeek,
                       Map<UUID, Integer> playerWeek) {
        requests.forEach(request -> this.requests.put(request.id(), request));
        this.nextId = Math.max(nextId, this.requests.isEmpty() ? 1 : this.requests.lastKey() + 1);
        this.week = week;
        this.villagerWeek.putAll(villagerWeek);
        this.playerWeek.putAll(playerWeek);
    }

    public Status check(UUID villager, UUID player, long now, RequestRules.Limits limits) {
        turn(now);
        var queue = queue(villager);
        if (queue.size() >= limits.queuePerVillager()) {
            return Status.QUEUE_FULL;
        }
        if (queue.stream().filter(request -> request.player().equals(player)).count() >= limits.queuePerPlayer()) {
            return Status.PLAYER_QUEUE_FULL;
        }
        if (villagerWeek.getOrDefault(villager, 0) >= limits.weeklyPerVillager()) {
            return Status.VILLAGER_WEEK;
        }
        return playerWeek.getOrDefault(player, 0) >= limits.weeklyPerPlayer() ? Status.PLAYER_WEEK : Status.OK;
    }

    /** Places a request; the caller checked {@link #check} in the same tick. */
    public Request place(UUID villager, UUID player, ResourceId item, int grade, int levels, long seed,
                         Optional<ResourceId> rare, int rareLevel, long now, long workTicks, RequestRules.Limits limits) {
        var status = check(villager, player, now, limits);
        if (status != Status.OK) {
            throw new IllegalStateException("cannot place a request: " + status);
        }
        var request = new Request(nextId++, villager, player, item, grade, levels, seed, rare, rareLevel, now, now + workTicks);
        requests.put(request.id(), request);
        villagerWeek.merge(villager, 1, Integer::sum);
        playerWeek.merge(player, 1, Integer::sum);
        return request;
    }

    public Optional<Request> find(long id) {
        return Optional.ofNullable(requests.get(id));
    }

    /** Takes the request out of the queue if it is this player's, for this villager, and made. */
    public Optional<Request> collect(long id, UUID villager, UUID player, long now) {
        var request = requests.get(id);
        if (request == null || !request.villager().equals(villager) || !request.player().equals(player) || !request.ready(now)) {
            return Optional.empty();
        }
        requests.remove(id);
        return Optional.of(request);
    }

    /** Everything waiting with this villager, oldest first. */
    public List<Request> queue(UUID villager) {
        return requests.values().stream().filter(request -> request.villager().equals(villager)).toList();
    }

    /** What this player has waiting with this villager. */
    public List<Request> of(UUID villager, UUID player) {
        return queue(villager).stream().filter(request -> request.player().equals(player)).toList();
    }

    public int villagerWeek(UUID villager, long now) {
        turn(now);
        return villagerWeek.getOrDefault(villager, 0);
    }

    public int playerWeek(UUID player, long now) {
        turn(now);
        return playerWeek.getOrDefault(player, 0);
    }

    /** Sorted by id, for a stable file. */
    public List<Request> all() {
        return List.copyOf(requests.values());
    }

    public long nextId() {
        return nextId;
    }

    public long week() {
        return week;
    }

    public Map<UUID, Integer> villagerWeeks() {
        return Map.copyOf(villagerWeek);
    }

    public Map<UUID, Integer> playerWeeks() {
        return Map.copyOf(playerWeek);
    }

    /** The counts start again when the week turns. */
    private void turn(long now) {
        long current = GameTime.day(now) / WEEK_DAYS;
        if (current != week) {
            week = current;
            villagerWeek.clear();
            playerWeek.clear();
        }
    }
}
