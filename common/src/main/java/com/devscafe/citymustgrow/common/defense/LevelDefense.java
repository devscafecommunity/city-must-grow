package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.Actor;
import com.devscafe.citymustgrow.core.defense.CivilianOrder;
import com.devscafe.citymustgrow.core.defense.GuardOrder;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.defense.GuardTactics;
import com.devscafe.citymustgrow.core.defense.Reinforcements;
import com.devscafe.citymustgrow.core.defense.Routes;
import com.devscafe.citymustgrow.core.defense.Squad;
import com.devscafe.citymustgrow.core.defense.Threat;
import com.devscafe.citymustgrow.core.defense.VillageDefense;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.SpawnUtil;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;

/**
 * Defense of the villages of one dimension (scheduler job). Each step it reads every active
 * village's surroundings ({@link DefenseScan}), lets the village's {@link VillageDefense} decide,
 * and carries the orders out on vanilla golems and villagers. Villagers following an order are off
 * duty, so physical work does not send them back to their trees meanwhile. Villages short of
 * guards hire one with iron from their stock: an actor of the guard persona (R3.23), or an iron golem
 * if that persona is not loaded, at a cost and pace tuned by data pack
 * ({@code citymustgrow/defense}, see {@link com.devscafe.citymustgrow.common.content.ContentCodecs.DefenseSpec}).
 *
 * <p>Threat memory, alarms and squads are transient (rebuilt in seconds after a restart); hired
 * guards are persisted in {@link DefenseSavedData}. A village's tuning is read once, the first time
 * it is seen: a {@code /reload} tunes newly founded or reloaded villages, not ones already tracked.
 */
public final class LevelDefense {

    /** Defense acts every half second, like physical work. */
    public static final int STEP_TICKS = 10;
    private static final int GOLEM_SPAWN_ATTEMPTS = 10;
    private static final int GOLEM_SPAWN_RANGE = 8;
    private static final int GOLEM_SPAWN_HEIGHT = 6;
    /** The founding garrison comes half a minute after the village is found. */
    public static final long GARRISON_DELAY_TICKS = 600;
    public static final ResourceId SPOTTER = ResourceId.parse("citymustgrow:spotter");
    private static final double SPOTTER_FLEE_RANGE = 10;
    /** The spotter moves on to the next lookout every half minute. */
    private static final long SPOTTER_WATCH_TICKS = 600;
    private static final int SPOTTER_LOOKOUTS = 4;
    private static final int SPOTTER_RING = 24;
    private static final int SPOTTER_RING_POINTS = 8;
    private static final int SPOTTER_ARRIVED = 2;
    private static final int ACTOR_HOME_RADIUS = 32;

    /** The last decision for one village, for debug commands and tests. */
    public record Report(long time, boolean alarm, Squad.Phase squad, List<Threat> threats, List<GuardOrder> guards,
                         List<CivilianOrder> civilians, List<UUID> borrowed, int shelters) {
    }

    private final ServerLevel level;
    private final VillageRepository villages;
    private final DefenseSavedData rosters;
    private final DefenseScan scan;
    private final Supplier<WorldContent> content;
    private final Personas personas;
    private final Allies allies;
    private final Map<VillageId, VillageDefense> defenses = new HashMap<>();
    private final Map<VillageId, Report> reports = new HashMap<>();
    /** When each village was first watched since the server started: its garrison comes half a minute later. */
    private final Map<VillageId, Long> firstSeen = new HashMap<>();
    /** Since when each garrisoned village has been without its spotter. */
    private final Map<VillageId, Long> spotterMissed = new HashMap<>();
    /** The watch period in which each village's spotter last looked for dark spots: once per stop. */
    private final Map<VillageId, Long> lookedForDark = new HashMap<>();
    private final LevelLighting lighting;
    private final ClericWard ward;
    /** Since when each garrisoned village has been without its cleric. */
    private final Map<VillageId, Long> clericMissed = new HashMap<>();
    private final Map<VillageId, Integer> kitTaken = new HashMap<>();
    private Set<UUID> offDuty = Set.of();
    /** This step's loans: lent guard → village it helps. */
    private Map<UUID, VillageId> loans = Map.of();

    public LevelDefense(ServerLevel level, VillageRepository villages, Supplier<WorldContent> content,
                        Personas personas) {
        this(level, villages, content, personas, Allies.NONE);
    }

    public LevelDefense(ServerLevel level, VillageRepository villages, Supplier<WorldContent> content,
                        Personas personas, Allies allies) {
        this.allies = allies;
        this.level = level;
        this.villages = villages;
        this.content = content;
        this.personas = personas;
        this.rosters = level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);
        this.scan = new DefenseScan(level, rosters, content);
        this.lighting = new LevelLighting(level);
        this.ward = new ClericWard(level);
    }

    /** Scheduler job. */
    public void step() {
        long now = level.getGameTime();
        var busy = new HashSet<UUID>();
        var watches = reinforce(scan.watch(villages.all()), now);
        watches.forEach(watch -> defend(watch, now, busy));
        var active = watches.stream().map(watch -> watch.village().id()).toList();
        defenses.keySet().retainAll(active);
        reports.keySet().retainAll(active);
        offDuty = busy;
    }

    /**
     * Neighbours lend hired guards to villages in trouble ({@link Reinforcements}, recomputed every
     * step): a lent guard leaves its village's watch for the one it helps, where it takes that
     * village's orders; when the trouble is over it is back in its own watch and walks home.
     */
    private List<VillageWatch> reinforce(List<VillageWatch> watches, long now) {
        var posts = watches.stream().map(watch -> {
            var defense = defense(watch.village().id());
            var hired = Set.copyOf(rosters.hired(watch.village().id()));
            var lendable = watch.guards().stream()
                    .filter(guard -> hired.contains(guard.getUUID()))
                    .map(guard -> new Actor(guard.getUUID(), SettlementScanner.position(guard.blockPosition())))
                    .toList();
            return new Reinforcements.Post(watch.village().id(), SettlementScanner.position(watch.center()), lendable,
                    watch.guards().size(), defense.threats().size(),
                    defense.alarmed(now) || watch.raid() || watch.bellRinging());
        }).toList();
        var loans = Reinforcements.plan(posts, content.get().defense().reinforceRadius(), allies::affinity,
                allies.mutualDefenseAffinity());
        var lenders = new HashMap<UUID, VillageId>();
        posts.forEach(post -> post.hired().forEach(guard -> lenders.put(guard.id(), post.village())));
        loans.forEach((guard, helped) -> {
            if (!helped.equals(this.loans.get(guard))) {
                allies.helped(lenders.get(guard), helped);
            }
        });
        this.loans = loans;
        if (loans.isEmpty()) {
            return watches;
        }
        var lentGuards = new HashMap<UUID, PathfinderMob>();
        watches.forEach(watch -> watch.guards().stream().filter(guard -> loans.containsKey(guard.getUUID()))
                .forEach(guard -> lentGuards.put(guard.getUUID(), guard)));
        return watches.stream().map(watch -> {
            var guards = new ArrayList<PathfinderMob>(watch.guards().stream()
                    .filter(guard -> !loans.containsKey(guard.getUUID())).toList());
            loans.forEach((guard, helped) -> {
                if (helped.equals(watch.village().id())) {
                    guards.add(lentGuards.get(guard));
                }
            });
            return watch.withGuards(guards);
        }).toList();
    }

    /** Whether the villager is following a defense order (fleeing, sheltering) right now. */
    public boolean isOffDuty(UUID villager) {
        return offDuty.contains(villager);
    }

    /** Sounds the alarm in the village, as its bell would. */
    public void soundAlarm(Village village) {
        defense(village.id()).soundAlarm(level.getGameTime());
    }

    /** Whether the village is at peace: no alarm and no threat seen on its last watch. */
    /** Whether the village is calm enough to start a work (no alarm, no threat known). */
    public boolean calmFor(com.devscafe.citymustgrow.core.village.Village village) {
        return calm(village.id());
    }

    public boolean calm(VillageId village) {
        return report(village).map(last -> !last.alarm() && last.threats().isEmpty()).orElse(true);
    }

    public Optional<Report> report(VillageId village) {
        return Optional.ofNullable(reports.get(village));
    }

    /** Guards neighbours lent to the village this step. */
    public List<UUID> borrowedBy(VillageId village) {
        return loans.entrySet().stream().filter(loan -> loan.getValue().equals(village)).map(Map.Entry::getKey)
                .sorted().toList();
    }

    /** Why a guard of the village does what it does (last step): its order and what it was held against. */
    public Optional<String> why(VillageId village, UUID guard) {
        return Optional.ofNullable(defenses.get(village)).flatMap(defense -> defense.why(guard));
    }

    public List<UUID> hiredGuards(VillageId village) {
        return rosters.hired(village);
    }

    private void defend(VillageWatch watch, long now, Set<UUID> busy) {
        var defense = defense(watch.village().id());
        if (watch.bellRinging()) {
            defense.soundAlarm(now);
        }
        var orders = defense.step(watch.situation(now));
        var guards = watch.guardsById();
        var civilians = watch.civiliansById();
        orders.guards().forEach(order -> GuardCommands.carryOut(order, guards.get(order.guard()), level));
        orders.civilians().forEach(order -> CivilianCommands.carryOut(order, civilians.get(order.civilian())));
        orders.civilians().forEach(order -> busy.add(order.civilian()));
        reports.put(watch.village().id(), new Report(now, defense.alarmed(now), defense.squadPhase(), defense.threats(),
                orders.guards(), orders.civilians(), borrowedBy(watch.village().id()), watch.shelters().size()));
        lookOut(watch, now);
        if (ward.step(watch, content.get().defense().healing(),
                defense.alarmed(now) || watch.raid() || watch.bellRinging(), now)) {
            villages.save(watch.village());
        }
        recruit(watch, now);
    }

    /**
     * The spotter keeps a lookout: calm, it walks from one high point of the perimeter to the next
     * (it stands where it sees far, and the village hears what it sees, like from a watchtower),
     * and between two lookouts it walks the perimeter, marking the dark spots it finds with a post
     * for the builder to light ({@link LevelLighting}). With a hostile close to it, it is no fighter
     * and runs to the rally point.
     */
    private void lookOut(VillageWatch watch, long now) {
        watch.spotter().ifPresent(spotter -> {
            if (spotter instanceof com.devscafe.citymustgrow.common.actor.Actor actor) {
                actor.followOrdersUntil(now + 2L * STEP_TICKS);
            }
            boolean threatened = watch.hostiles().stream().anyMatch(hostile -> hostile.distanceTo(spotter) < SPOTTER_FLEE_RANGE);
            var route = watch.perimeter().isEmpty()
                    ? Routes.ring(watch.rally(), SPOTTER_RING, SPOTTER_RING_POINTS)
                    : watch.perimeter();
            var lookouts = route.stream()
                    .sorted(Comparator.comparingInt((Position point) -> -point.y()).thenComparing(Comparator.naturalOrder()))
                    .limit(SPOTTER_LOOKOUTS)
                    .toList();
            long period = now / SPOTTER_WATCH_TICKS;
            int leg = (int) (period / 2);
            var target = threatened ? watch.rally()
                    : period % 2 == 0 ? lookouts.get(leg % lookouts.size()) : route.get(leg % route.size());
            if (spotter.blockPosition().distSqr(DefenseScan.blockPos(target)) > SPOTTER_ARRIVED * SPOTTER_ARRIVED) {
                spotter.getNavigation().moveTo(target.x() + 0.5, target.y(), target.z() + 0.5, threatened ? 0.9 : 0.6);
            } else if (!threatened && !Long.valueOf(period).equals(lookedForDark.put(watch.village().id(), period))) {
                lighting.markDarkSpot(watch.village(), spotter.blockPosition());
            }
        });
    }

    private void recruit(VillageWatch watch, long now) {
        var village = watch.village();
        if (!rosters.garrisoned(village.id())) {
            long seen = firstSeen.computeIfAbsent(village.id(), id -> now);
            if (now - seen >= GARRISON_DELAY_TICKS && village.population() >= GuardRecruitment.SETTLED_POPULATION) {
                garrison(watch, now);
            }
            return;
        }
        keepSpotter(watch, now);
        keepCleric(watch, now);
        var recruitment = content.get().recruitment();
        var lastHire = rosters.lastHire(village.id());
        long sinceLastHire = lastHire.stream().map(last -> now - last).findFirst().orElse(Long.MAX_VALUE);
        var paid = recruitment.tryHire(village, watch.guards().size(), sinceLastHire, lastHire.isPresent());
        if (paid.isEmpty()) {
            return;
        }
        guardPersona(recruitment, watch.guards().size())
                .<PathfinderMob>flatMap(persona -> hireActor(watch, persona))
                .or(() -> spawnNear(EntityType.IRON_GOLEM, watch).map(PathfinderMob.class::cast))
                .ifPresentOrElse(guard -> rosters.hire(village.id(), guard.getUUID(), now),
                        () -> village.stockpile().deposit(paid.get().item(), paid.get().amount()));
        villages.save(village);
    }

    /**
     * Half a minute after the village is first watched (found, or first seen since this update), it
     * gets its founding garrison, free: a guard for each round and a spotter. Guards it already
     * has count towards it.
     */
    private void garrison(VillageWatch watch, long now) {
        var village = watch.village();
        var recruitment = content.get().recruitment();
        int missing = Math.max(0, Math.min(recruitment.maxGuards(), GuardTactics.ROUND_GUARDS) - watch.guards().size());
        for (int i = 0; i < missing; i++) {
            guardPersona(recruitment, watch.guards().size() + i)
                    .<PathfinderMob>flatMap(persona -> hireActor(watch, persona))
                    .or(() -> spawnNear(EntityType.IRON_GOLEM, watch).map(PathfinderMob.class::cast))
                    .ifPresent(guard -> rosters.hire(village.id(), guard.getUUID(), now));
        }
        if (watch.spotter().isEmpty()) {
            sendSpotter(watch);
        }
        sendCleric(watch);
        rosters.markGarrisoned(village.id(), now);
        CityMustGrow.LOG.info("{} gets its garrison: {} guards and a spotter", village.name(), missing);
    }

    /** A lost spotter is replaced, free, a day after it was missed. */
    private void keepSpotter(VillageWatch watch, long now) {
        var village = watch.village().id();
        if (watch.spotter().isPresent()) {
            spotterMissed.remove(village);
            return;
        }
        long missed = spotterMissed.computeIfAbsent(village, id -> now);
        if (now - missed >= content.get().recruitment().cooldownTicks()) {
            sendSpotter(watch);
            spotterMissed.remove(village);
        }
    }

    /** A lost cleric is replaced, free, a day after it was missed (R3.21): till then the village heals nobody. */
    private void keepCleric(VillageWatch watch, long now) {
        var village = watch.village().id();
        if (ward.clericOf(watch.village()).isPresent()) {
            clericMissed.remove(village);
            return;
        }
        long missed = clericMissed.computeIfAbsent(village, id -> now);
        if (now - missed >= content.get().recruitment().cooldownTicks()) {
            sendCleric(watch);
            clericMissed.remove(village);
        }
    }

    private void sendCleric(VillageWatch watch) {
        personas.get(ClericWard.CLERIC).flatMap(persona -> hireActor(watch, persona));
    }

    /** What the cleric did last in the village, and the coverage of its care. */
    public Optional<String> care(VillageId village) {
        return ward.care(village).map(care -> "cleric %s; %s; %d hurt, %d villagers".formatted(
                care.clericPresent() ? "present" : "missing", care.doing(), care.wounded(), care.population()));
    }

    private void sendSpotter(VillageWatch watch) {
        personas.get(SPOTTER).flatMap(persona -> hireActor(watch, persona))
                .ifPresent(spotter -> rosters.setSpotter(watch.village().id(), Optional.of(spotter.getUUID())));
    }

    /** The archetype of the next guard (R3.26); the plain guard persona if that archetype is not loaded. */
    private Optional<Persona> guardPersona(GuardRecruitment recruitment, int guards) {
        return personas.get(recruitment.personaFor(guards)).or(() -> personas.get(recruitment.persona()));
    }

    /**
     * A combatant's kit comes from the village's stock where it has it (R3.27): each piece of the
     * persona's equipment the stock holds is taken from it; a piece it lacks is part of what the hire
     * paid for. Never dropped (drop chance 0), so a fallen guard is no source of free gear.
     */
    private void kitFromStock(Persona persona, Village village) {
        if (!persona.combatant()) {
            return;
        }
        persona.equipment().forEach((slot, item) -> {
            var id = com.devscafe.citymustgrow.common.trade.Goods.id(item);
            if (village.stockpile().tryWithdraw(id, 1)) {
                kitTaken.merge(village.id(), 1, Integer::sum);
            }
        });
        if (kitTaken.containsKey(village.id())) {
            villages.save(village);
        }
    }

    /** Pieces of kit each village's guards took from its stock since the server started (debug, tests). */
    public int kitTaken(VillageId village) {
        return kitTaken.getOrDefault(village, 0);
    }

    /** A new actor of the persona near the center, named after the village it serves. */
    private Optional<PathfinderMob> hireActor(VillageWatch watch, Persona persona) {
        return spawnNear(ActorType.get(), watch).map(actor -> {
            actor.applyPersona(persona);
            kitFromStock(persona, watch.village());
            actor.serve(watch.village().id(), watch.village().name(), persona);
            // Off duty it strolls about the village, not off into the world.
            actor.setHomeTo(watch.center(), ACTOR_HOME_RADIUS);
            return actor;
        });
    }

    private <T extends PathfinderMob> Optional<T> spawnNear(EntityType<T> type, VillageWatch watch) {
        return SpawnUtil.trySpawnMob(type, EntitySpawnReason.MOB_SUMMONED, level, watch.center(),
                GOLEM_SPAWN_ATTEMPTS, GOLEM_SPAWN_RANGE, GOLEM_SPAWN_HEIGHT, SpawnUtil.Strategy.ON_TOP_OF_COLLIDER, false);
    }

    private VillageDefense defense(VillageId village) {
        return defenses.computeIfAbsent(village, id -> new VillageDefense(content.get().defense()));
    }
}
