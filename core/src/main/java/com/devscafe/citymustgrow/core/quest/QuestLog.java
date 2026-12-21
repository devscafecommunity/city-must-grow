package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/**
 * Every mission of a world: who took what, the steps done, how each ended, and which problems rest
 * before they give a mission again. A problem gives one mission at a time; settled, it rests
 * {@link #REST_DAYS} days (forever if the choice {@link Effect.Settled settled} it); failed, the same.
 * A player holds at most {@link #MOST_ACTIVE} missions at once. Finished missions are kept
 * {@link #KEPT_DAYS} days, for the journal.
 */
public final class QuestLog {

    public static final int MOST_ACTIVE = 5;
    public static final int REST_DAYS = 6;
    public static final int KEPT_DAYS = 10;

    /** Why a mission was not taken. */
    public enum Refusal {
        /** The player already holds {@link #MOST_ACTIVE}. */
        TOO_MANY,
        /** Someone took it, or it rests. */
        TAKEN
    }

    /** A step done by talking to someone: the mission, now, and the step. */
    public record Talked(Quest quest, QuestPlan.Step step) {
    }

    /** A step moved on by a deed: the mission, now, the step's index, and whether that finished it. */
    public record Advanced(Quest quest, int index, QuestPlan.Step step, boolean finished) {
    }

    /** A mission settled: as it now is, and the choice it was settled by. */
    public record Settled(Quest quest, QuestPlan.Choice choice) {
    }

    /** What is saved. */
    public record State(List<Quest> quests, Map<String, Long> resting, long next) {
        public State {
            quests = List.copyOf(quests);
            resting = Map.copyOf(resting);
        }
    }

    private final Map<Long, Quest> quests = new LinkedHashMap<>();
    /** Origin to the first day it may give a mission again. */
    private final TreeMap<String, Long> resting = new TreeMap<>();
    private long next = 1;

    public static QuestLog restore(State state) {
        var log = new QuestLog();
        state.quests().stream().sorted(Comparator.comparingLong(Quest::id)).forEach(quest -> log.quests.put(quest.id(), quest));
        log.resting.putAll(state.resting());
        log.next = Math.max(state.next(), state.quests().stream().mapToLong(Quest::id).max().orElse(0) + 1);
        return log;
    }

    public State state() {
        return new State(List.copyOf(quests.values()), resting, next);
    }

    public Optional<Quest> find(long id) {
        return Optional.ofNullable(quests.get(id));
    }

    /** The player's missions, the newest first. */
    public List<Quest> of(UUID player) {
        return quests.values().stream().filter(quest -> quest.player().equals(player))
                .sorted(Comparator.comparingLong(Quest::id).reversed()).toList();
    }

    public List<Quest> active(UUID player) {
        return of(player).stream().filter(Quest::active).toList();
    }

    /** Every mission being done in {@code village}. */
    public List<Quest> active(VillageId village) {
        return quests.values().stream().filter(quest -> quest.active() && quest.village().equals(village)).toList();
    }

    /** Whether {@code origin} may give a mission on {@code day}: none being done of it, and not resting. */
    public boolean open(String origin, long day) {
        return quests.values().stream().noneMatch(quest -> quest.active() && quest.origin().equals(origin))
                && resting.getOrDefault(origin, Long.MIN_VALUE) <= day;
    }

    /** The people of {@code village} who play a part in a mission being done: they are in no other. */
    public Set<InhabitantId> busy(VillageId village) {
        var busy = new LinkedHashSet<InhabitantId>();
        active(village).forEach(quest -> busy.addAll(quest.roles().values()));
        return busy;
    }

    /** Why {@code player} may not take {@code offer} on {@code day}, if they may not. */
    public Optional<Refusal> refusal(UUID player, QuestOffer offer, long day) {
        if (active(player).size() >= MOST_ACTIVE) {
            return Optional.of(Refusal.TOO_MANY);
        }
        return open(offer.origin(), day) ? Optional.empty() : Optional.of(Refusal.TAKEN);
    }

    /** {@code player} takes {@code offer} on {@code day}, with {@code days} to settle it; check {@link #refusal} first. */
    public Quest accept(UUID player, QuestOffer offer, long day, int days) {
        refusal(player, offer, day).ifPresent(refused -> {
            throw new IllegalStateException(refused + ": " + offer.origin());
        });
        var quest = new Quest(next++, offer.source(), offer.village(), offer.origin(), player, offer.roles(), offer.twist(), day,
                day + days, List.of(), Quest.State.ACTIVE, "", offer.places(), Map.of());
        quests.put(quest.id(), quest);
        return quest;
    }

    /**
     * The steps of {@code player}'s missions that wait on {@code person}: what talking to them would
     * do. {@code plans} makes a mission's plan.
     */
    public List<Talked> waiting(UUID player, InhabitantId person, Function<Quest, QuestPlan> plans) {
        var found = new ArrayList<Talked>();
        for (var quest : active(player)) {
            var steps = plans.apply(quest).steps();
            IntStream.range(0, steps.size())
                    .filter(index -> waitsOn(quest, steps.get(index), index, person))
                    .forEach(index -> found.add(new Talked(quest, steps.get(index))));
        }
        return found;
    }

    /** {@code player} asks {@code person} about mission {@code id}: the step that waited on them is done. */
    public Optional<Talked> talk(UUID player, long id, InhabitantId person, Function<Quest, QuestPlan> plans) {
        var quest = find(id).filter(found -> found.active() && found.player().equals(player));
        if (quest.isEmpty()) {
            return Optional.empty();
        }
        var steps = plans.apply(quest.get()).steps();
        var index = IntStream.range(0, steps.size())
                .filter(each -> waitsOn(quest.get(), steps.get(each), each, person))
                .findFirst();
        if (index.isEmpty()) {
            return Optional.empty();
        }
        var now = quest.get().withDone(index.getAsInt());
        quests.put(now.id(), now);
        return Optional.of(new Talked(now, steps.get(index.getAsInt())));
    }

    /** Whether step {@code index} of {@code quest} is still to do by talking to {@code person}. */
    private static boolean waitsOn(Quest quest, QuestPlan.Step step, int index, InhabitantId person) {
        return !quest.done(index) && step.objective().byTalk() && person.equals(quest.roles().get(step.role()));
    }

    /**
     * {@code player} did {@code deed} in the world: every step of their missions it gets further is
     * counted on, and done once it reaches what its objective needs. The steps moved on, for the
     * server to tell.
     */
    public List<Advanced> advance(UUID player, Deed deed, Function<Quest, QuestPlan> plans) {
        var moved = new ArrayList<Advanced>();
        for (var quest : active(player)) {
            var now = quest;
            var steps = plans.apply(quest).steps();
            for (int index = 0; index < steps.size(); index++) {
                var objective = steps.get(index).objective();
                int credit = now.done(index) ? 0 : objective.credit(deed, now);
                if (credit <= 0) {
                    continue;
                }
                int tally = Math.min(objective.needed(), now.tally(index) + credit);
                boolean finished = tally >= objective.needed();
                now = finished ? now.withTally(index, tally).withDone(index) : now.withTally(index, tally);
                moved.add(new Advanced(now, index, steps.get(index), finished));
            }
            quests.put(now.id(), now);
        }
        return moved;
    }

    /** Whether every required step of {@code quest} is done: it may be settled. */
    public static boolean ripe(Quest quest, QuestPlan plan) {
        return IntStream.range(0, plan.steps().size()).allMatch(index -> !plan.steps().get(index).required() || quest.done(index));
    }

    /**
     * {@code player} settles mission {@code id} by {@code choice}, with {@code at}, on {@code day}:
     * only with the giver, once ripe, by one of its plan's choices.
     */
    public Optional<Settled> choose(UUID player, long id, String choice, InhabitantId at, QuestPlan plan, long day) {
        var quest = find(id).filter(found -> found.active() && found.player().equals(player) && found.giver().equals(at)
                && ripe(found, plan));
        var picked = plan.choices().stream().filter(each -> each.key().equals(choice)).findFirst();
        if (quest.isEmpty() || picked.isEmpty()) {
            return Optional.empty();
        }
        var now = quest.get().ended(Quest.State.DONE, choice);
        quests.put(now.id(), now);
        boolean settled = picked.get().effects().stream().anyMatch(Effect.Settled.class::isInstance);
        resting.put(now.origin(), settled ? Long.MAX_VALUE : day + REST_DAYS);
        return Optional.of(new Settled(now, picked.get()));
    }

    /** {@code player} gives mission {@code id} up on {@code day}. */
    public Optional<Quest> abandon(UUID player, long id, long day) {
        return find(id).filter(found -> found.active() && found.player().equals(player)).map(found -> fail(found, day));
    }

    /**
     * On {@code day}, fails every mission past its deadline or that {@code possible} says can no
     * longer be done (one of its people died or left, its village is gone), and forgets finished ones
     * kept long enough. The failed ones, for the server to tell.
     */
    public List<Quest> lapse(long day, Predicate<Quest> possible) {
        var failed = quests.values().stream().filter(Quest::active)
                .filter(quest -> day > quest.deadline() || !possible.test(quest)).toList()
                .stream().map(quest -> fail(quest, day)).toList();
        quests.values().removeIf(quest -> !quest.active() && day - Math.max(quest.accepted(), quest.deadline()) > KEPT_DAYS);
        resting.values().removeIf(until -> until != Long.MAX_VALUE && until < day);
        return failed;
    }

    private Quest fail(Quest quest, long day) {
        var now = quest.ended(Quest.State.FAILED, "");
        quests.put(now.id(), now);
        resting.put(now.origin(), day + REST_DAYS);
        return now;
    }
}
