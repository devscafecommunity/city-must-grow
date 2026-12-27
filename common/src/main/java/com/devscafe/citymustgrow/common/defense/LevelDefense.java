package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.core.weapon.Arming;
import com.devscafe.citymustgrow.core.weapon.SmithOrders;
import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.census.Offices;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.Actor;
import com.devscafe.citymustgrow.core.defense.CivilianOrder;
import com.devscafe.citymustgrow.core.defense.GuardOrder;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.defense.GuardTactics;
import com.devscafe.citymustgrow.core.defense.Reinforcements;
import com.devscafe.citymustgrow.core.defense.Rounds;
import com.devscafe.citymustgrow.core.defense.Routes;
import com.devscafe.citymustgrow.core.defense.Squad;
import com.devscafe.citymustgrow.core.defense.Threat;
import com.devscafe.citymustgrow.core.defense.VillageDefense;
import com.devscafe.citymustgrow.core.defense.troop.Experience;
import com.devscafe.citymustgrow.core.defense.troop.TroopLine;
import com.devscafe.citymustgrow.core.defense.troop.Upgrades;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import com.devscafe.citymustgrow.core.trade.TraderId;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.phys.AABB;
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
    /**
     * After its garrison delay a village waits this long for grown villagers to enlist (its people
     * may not all be in the world yet); then it settles for the guards it has.
     */
    public static final long GARRISON_WAIT_TICKS = 2_400;
    public static final ResourceId SPOTTER = ResourceId.parse("citymustgrow:spotter");
    private static final double SPOTTER_FLEE_RANGE = 10;
    /** The spotter stops this long (three seconds) at every point of its round to look round. */
    private static final long SPOTTER_LOOK_TICKS = 60;
    /** At the highest points of its round it looks longer (eight seconds): from there it sees far. */
    private static final long SPOTTER_LOOKOUT_TICKS = 160;
    private static final int SPOTTER_LOOKOUTS = 4;
    /** A brisk walk, faster than the guards on their rounds: it stops at every point and still gets round. */
    private static final double SPOTTER_WALK = 0.85;
    /** A guard's home reaches this far beyond its village's round, and never farther than this. */
    private static final int HOME_MARGIN = 12;
    private static final int MAX_HOME_RADIUS = 96;
    /** At most this many "no way" notes a village for as long as the server runs. */
    private static final int MAX_NOTES = 64;
    private static final int SPOTTER_RING = 24;
    private static final int SPOTTER_RING_POINTS = 8;
    private static final int SPOTTER_ARRIVED = 2;
    private static final int ACTOR_HOME_RADIUS = 32;
    /** Iron heals a golem this much, as when a player repairs one (R3.5). */
    static final float IRON_REPAIR = 25f;
    /** A village repairs one golem at most this often. */
    static final long REPAIR_TICKS = 100;
    /** After a raid the village rests this long (a quarter of a day) before it builds again (R3.11). */
    public static final long RECOVERY_TICKS = 6_000;
    /** Players near a village are told it is under attack at most this often (R3.13). */
    static final long WARNING_TICKS = 1_200;
    /** Standing a player earns with a village for each hostile it kills there (R3.13). */
    public static final long DEFENSE_POINTS = 1;
    /** A dark spot the spotter saw and has not looked at again is forgotten after a day. */
    static final long DARK_REMEMBERED_TICKS = 24_000;

    /** A raid on the village, from its start: how many guards the village had lost by then. */
    private record RaidLog(Raid raid, int lostBefore) {
    }

    /** The point of its round a spotter is making for; looking round from the one before it while {@code now < until}. */
    private record SpotterStop(Position target, long since, long until) {
    }

    /**
     * The last decision for one village, for debug commands and tests.
     *
     * @param shelters   the houses its villagers can hide in
     * @param indoors    the villagers inside one of them right now
     * @param noWay      points of its rounds left out for now: no guard found a way to them
     * @param outOfReach known threats no guard is sent after for now: one found no way to it
     */
    public record Report(long time, boolean alarm, Squad.Phase squad, List<Threat> threats, List<GuardOrder> guards,
                         List<CivilianOrder> civilians, List<UUID> borrowed, int shelters, int indoors,
                         List<Position> noWay, Set<UUID> outOfReach) {

        /**
         * The threats that hold the village: those its guards can get to. One they found no way to
         * (a slime beyond the moat, a spider on a cliff) cannot get to the village either; it is
         * left alone, and must not keep the village from ever building (playtest 2026-12-19).
         */
        public List<Threat> pressing() {
            return threats.stream().filter(threat -> !outOfReach.contains(threat.id())).toList();
        }

        /** No alarm and nothing pressing: the village may go on with its works. */
        public boolean calm() {
            return calm(position -> true);
        }

        /**
         * No alarm and nothing pressing on the village's own land ({@code onLand}): a slime in the
         * fields beyond, that the guards hold back from, does not stop the masons (playtest
         * 2026-12-19, a superflat world, where slimes are always somewhere round).
         */
        public boolean calm(java.util.function.Predicate<Position> onLand) {
            return !alarm && pressing().stream().map(Threat::position).noneMatch(onLand);
        }
    }

    private final ServerLevel level;
    private final VillageRepository villages;
    private final DefenseSavedData rosters;
    private final DefenseScan scan;
    private final Supplier<WorldContent> content;
    private final Personas personas;
    private final StrategistTables tables;
    private final Allies allies;
    private final TroopsSavedData troops;
    private final Map<VillageId, VillageDefense> defenses = new HashMap<>();
    private final Map<VillageId, Report> reports = new HashMap<>();
    /** The gaps of each village's wall, for {@code GateDuty}: unlimited until wired by {@link #gatedBy}. */
    private java.util.function.Function<Village, List<Position>> gatesFor = village -> List.of();
    /** When each village was first watched since the server started: its garrison comes half a minute later. */
    private final Map<VillageId, Long> firstSeen = new HashMap<>();
    /** Since when each garrisoned village has been without its spotter. */
    private final Map<VillageId, Long> spotterMissed = new HashMap<>();
    /** Where each village's spotter is going, and while it stands looking round, until when. */
    private final Map<VillageId, SpotterStop> spotterStops = new HashMap<>();
    /** What each village's guards could not get to, already said in the log (points of rounds, threats). */
    private final Map<VillageId, Set<Object>> noWay = new HashMap<>();
    private final LevelLighting lighting;
    private final ClericWard ward;
    /** Since when each garrisoned village has been without its cleric. */
    private final Map<VillageId, Long> clericMissed = new HashMap<>();
    private final Map<VillageId, Integer> kitTaken = new HashMap<>();
    private Set<UUID> offDuty = Set.of();
    /** The villagers told to stay in their house at the last step, and the middle of that house. */
    private Map<UUID, Position> stayingIn = Map.of();
    /** Villages a raid is on right now. */
    private final Set<VillageId> raided = new HashSet<>();
    private final Map<VillageId, RaidLog> raids = new HashMap<>();
    /** Until when each village rests after a raid. */
    private final Map<VillageId, Long> recoverUntil = new HashMap<>();
    private final Map<VillageId, Long> repairedAt = new HashMap<>();
    private final Map<VillageId, Long> warnedAt = new HashMap<>();
    /** The hostiles each village watched last step, to see who killed them. */
    private final Map<VillageId, List<Mob>> watched = new HashMap<>();
    /** The villagers each village watched last step, to count those that are killed. */
    private final Map<VillageId, List<com.devscafe.citymustgrow.common.actor.Actor>> watchedCivilians = new HashMap<>();
    /** The dark spots each village's spotter saw and could not mark, and when ({@link #DARK_REMEMBERED_TICKS}). */
    private final Map<VillageId, Map<BlockPos, Long>> darkSeen = new HashMap<>();
    /** Whether a need of the village asks for a work now (lamps, more guards); everything, till someone says. */
    private BiPredicate<Village, VillageWork> ordered = (village, work) -> true;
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
        this.tables = new StrategistTables(level);
        this.villages = villages;
        this.content = content;
        this.personas = personas;
        this.rosters = level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);
        this.troops = level.getDataStorage().computeIfAbsent(TroopsSavedData.TYPE);
        com.devscafe.citymustgrow.common.smith.SmithWork.garrison(level, this::wanted);
        this.scan = new DefenseScan(level, rosters, content);
        this.lighting = new LevelLighting(level);
        this.ward = new ClericWard(level);
    }

    /**
     * Where the archers stand besides the archer towers: the walk on the village's wall, as its
     * cartographer built it.
     */
    public LevelDefense mannedOn(java.util.function.Function<Village, WallWalk> walls) {
        scan.wallsFrom(walls);
        return this;
    }

    /**
     * The gaps of each village's wall ("muralhas e guardas"): each gets a sentinel ({@code GateDuty},
     * wired at every step so an opening left for its people is never left unwatched). None until
     * this is called.
     */
    public LevelDefense gatedBy(java.util.function.Function<Village, List<Position>> gatesFor) {
        this.gatesFor = gatesFor;
        return this;
    }

    /**
     * Lamps and guards beyond the garrison are answers of the village's needs
     * ({@link VillageWork#LAMPS}, {@link VillageWork#GUARDS}): the spotter marks dark spots and the
     * village hires only while {@code ordered} says a need asks for it.
     */
    public LevelDefense orderedBy(BiPredicate<Village, VillageWork> ordered) {
        this.ordered = ordered;
        return this;
    }

    /**
     * Dark spots the village knows of: the posts waiting for a light, and the spots its spotter saw
     * on its last rounds and did not mark (no need asked for lamps, or enough posts were waiting).
     */
    public int darkSpots(Village village) {
        long now = level.getGameTime();
        var seen = darkSeen.getOrDefault(village.id(), Map.of());
        return lighting.marks(village).size()
                + (int) seen.values().stream().filter(when -> now - when < DARK_REMEMBERED_TICKS && now >= when).count();
    }

    /** The village's lamps, lit or waiting for their light. */
    public int lamps(Village village) {
        return lighting.lamps(village);
    }

    /** Scheduler job. */
    public void step() {
        long now = level.getGameTime();
        var busy = new HashSet<UUID>();
        var staying = new HashMap<UUID, Position>();
        var watches = reinforce(scan.watch(villages.all()), now);
        watches.forEach(watch -> defend(watch, now, busy, staying));
        var active = watches.stream().map(watch -> watch.village().id()).toList();
        defenses.keySet().retainAll(active);
        reports.keySet().retainAll(active);
        offDuty = busy;
        stayingIn = staying;
    }

    /**
     * Scheduler job, every tick: the villagers told to stay in their house at the last step are
     * held there ({@link CivilianCommands#stayIn}). Their own minds set them walking between two
     * steps, and half a second is enough to be out of the door.
     */
    public void holdIndoors() {
        stayingIn.forEach((id, spot) -> {
            if (level.getEntity(id) instanceof com.devscafe.citymustgrow.common.actor.Actor villager && villager.isAlive()) {
                CivilianCommands.stayIn(villager, spot);
            }
        });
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

    /**
     * Whether the village is calm enough to start a work: no alarm, no threat known, and not
     * resting after a raid (R3.11).
     */
    public boolean calmFor(com.devscafe.citymustgrow.core.village.Village village) {
        return calmFor(village, position -> true);
    }

    /** Whether the village may build: no alarm nor threat on its land ({@code onLand}), and not resting from a raid. */
    public boolean calmFor(com.devscafe.citymustgrow.core.village.Village village, java.util.function.Predicate<Position> onLand) {
        return report(village.id()).map(last -> last.calm(onLand)).orElse(true)
                && recoverUntil.getOrDefault(village.id(), Long.MIN_VALUE) <= level.getGameTime();
    }

    /** Whether the village is under attack: alarm, threats known or a raid on (R3.12 waits for it to end). */
    public boolean underAttack(VillageId village) {
        return !calm(village) || raided.contains(village);
    }

    /** Until when the village rests after its last raid, if it is resting. */
    public Optional<Long> recoveringUntil(VillageId village) {
        return Optional.ofNullable(recoverUntil.get(village)).filter(until -> until > level.getGameTime());
    }

    public boolean calm(VillageId village) {
        return report(village).map(Report::calm).orElse(true);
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

    private void defend(VillageWatch watch, long now, Set<UUID> busy, Map<UUID, Position> staying) {
        var defense = defense(watch.village().id());
        if (watch.bellRinging()) {
            defense.soundAlarm(now);
        }
        var orders = defense.step(watch.situation(now), gatesFor.apply(watch.village()));
        var raid = Optional.ofNullable(level.getRaidAt(watch.center())).filter(Raid::isActive);
        // R3.11: between two waves, with nothing left to fight, the guards regroup at the rally
        // point (the archers keep their posts) and wait for the next wave together.
        boolean regroup = raid.filter(Raid::isBetweenWaves).isPresent() && defense.threats().isEmpty();
        var guardOrders = !regroup ? orders.guards() : orders.guards().stream()
                .map(order -> order instanceof GuardOrder.Post ? order : new GuardOrder.HoldRally(order.guard(), watch.rally()))
                .toList();
        var guards = watch.guardsById();
        var civilians = watch.civiliansById();
        guardOrders.forEach(order -> GuardCommands.carryOut(order, guards.get(order.guard()), level, watch.wall()));
        orders.civilians().forEach(order -> {
            boolean stayingIn = order instanceof CivilianOrder.Shelter shelter
                    && shelter.rally().equals(watch.indoors().get(order.civilian()));
            CivilianCommands.carryOut(order, civilians.get(order.civilian()), stayingIn);
            if (stayingIn) {
                staying.put(order.civilian(), watch.indoors().get(order.civilian()));
            }
        });
        orders.civilians().forEach(order -> busy.add(order.civilian()));
        reports.put(watch.village().id(), new Report(now, defense.alarmed(now), defense.squadPhase(), defense.threats(),
                guardOrders, orders.civilians(), borrowedBy(watch.village().id()), watch.shelters().size(),
                watch.indoors().size(), defense.blockedWaypoints(), defense.outOfReach()));
        followRaid(watch, raid, now);
        warn(watch, defense.alarmed(now) || raid.isPresent(), now);
        thankDefenders(watch);
        repairGolems(watch, now);
        adoptOrphans(watch);
        lookOut(watch, defense, now);
        keepHome(watch);
        noteNoWay(watch, defense);
        if (ward.step(watch, content.get().defense().healing(),
                defense.alarmed(now) || watch.raid() || watch.bellRinging(), now, gathering(watch, orders.civilians()))) {
            villages.save(watch.village());
        }
        recruit(watch, now);
        serve(watch);
    }

    /**
     * The spotter keeps a lookout, and it keeps moving (sixth playtest: it stood half the time and
     * crossed to one point a minute). Calm, it walks the perimeter round without end, the same
     * rounds the guards walk ({@link VillageDefense#round}: a point nobody has a way to is left
     * out), and at every point it stops a few seconds to look round: there it marks the dark spot
     * it finds with a post for the builder to light ({@link LevelLighting}), and the village hears
     * what it sees from there, like from a watchtower. At the highest points of the round it
     * looks longer. With a hostile close to it, it is no fighter and runs to the rally point,
     * where the guards gather.
     */
    private void lookOut(VillageWatch watch, VillageDefense defense, long now) {
        watch.spotter().ifPresent(spotter -> {
            var village = watch.village().id();
            boolean threatened = watch.hostiles().stream().anyMatch(hostile -> hostile.distanceTo(spotter) < SPOTTER_FLEE_RANGE);
            var here = SettlementScanner.position(spotter.blockPosition());
            if (threatened) {
                underOrders(spotter, now);
                spotterStops.remove(village);
                if (spotter.blockPosition().distSqr(DefenseScan.blockPos(watch.rally())) > SPOTTER_ARRIVED * SPOTTER_ARRIVED) {
                    spotter.getNavigation().moveTo(watch.rally().x() + 0.5, watch.rally().y(), watch.rally().z() + 0.5, 0.9);
                }
                return;
            }
            var stop = spotterStops.get(village);
            if (stop != null && now >= stop.since() && now < stop.until()) {
                // Looking round from where it stopped: out of the village, where threats come from.
                underOrders(spotter, now);
                spotter.getLookControl().setLookAt(2.0 * spotter.getX() - watch.center().getX(), spotter.getEyeY(),
                        2.0 * spotter.getZ() - watch.center().getZ());
                return;
            }
            var route = watch.perimeter().isEmpty()
                    ? Routes.ring(watch.rally(), SPOTTER_RING, SPOTTER_RING_POINTS)
                    : watch.perimeter();
            var next = defense.round(spotter.getUUID(), here, route, 1, now);
            if (next.isEmpty()) {
                // No way along its round right now: it strolls about a while, as the guards do.
                spotterStops.remove(village);
                return;
            }
            underOrders(spotter, now);
            var target = next.get();
            if (stop != null && !stop.target().equals(target)
                    && stop.target().horizontalDistanceSquared(here) <= (long) (Rounds.ARRIVED + 1) * (Rounds.ARRIVED + 1)) {
                // It has just reached a point of its round: it stops there and looks round before walking on.
                var lookouts = route.stream()
                        .sorted(Comparator.comparingInt((Position point) -> -point.y()).thenComparing(Comparator.naturalOrder()))
                        .limit(SPOTTER_LOOKOUTS)
                        .toList();
                spotterStops.put(village, new SpotterStop(target, now,
                        now + (lookouts.contains(stop.target()) ? SPOTTER_LOOKOUT_TICKS : SPOTTER_LOOK_TICKS)));
                spotter.getNavigation().stop();
                lookForDark(watch.village(), spotter.blockPosition(), now);
                return;
            }
            spotterStops.put(village, new SpotterStop(target, now, now));
            spotter.getNavigation().moveTo(target.x() + 0.5, target.y(), target.z() + 0.5, SPOTTER_WALK);
        });
    }

    /** Where most of the village's villagers hide right now (ties: nearest the rally point); the rally point if nobody does. */
    private static Position gathering(VillageWatch watch, List<CivilianOrder> civilians) {
        var hiding = new HashMap<Position, Integer>();
        civilians.forEach(order -> {
            if (order instanceof CivilianOrder.Shelter shelter) {
                hiding.merge(shelter.rally(), 1, Integer::sum);
            }
        });
        return hiding.entrySet().stream()
                .max(Comparator.comparingInt((Map.Entry<Position, Integer> refuge) -> refuge.getValue())
                        .thenComparingLong(refuge -> -refuge.getKey().distanceSquared(watch.rally()))
                        .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
                .map(Map.Entry::getKey)
                .orElse(watch.rally());
    }

    private static void underOrders(PathfinderMob mob, long now) {
        if (mob instanceof com.devscafe.citymustgrow.common.actor.Actor actor) {
            actor.followOrdersUntil(now + 2L * STEP_TICKS);
        }
    }

    /**
     * A guard's home is its village, as far as its rounds go: off duty it strolls inside it. (Under
     * orders the home does not hold it: {@link com.devscafe.citymustgrow.common.actor.Actor#isWithinHome}.)
     */
    private static void keepHome(VillageWatch watch) {
        long farthest = watch.perimeter().stream()
                .mapToLong(point -> point.horizontalDistanceSquared(watch.village().site().center()))
                .max().orElse(0);
        int radius = Math.clamp((int) Math.ceil(Math.sqrt(farthest)) + HOME_MARGIN, ACTOR_HOME_RADIUS, MAX_HOME_RADIUS);
        watch.guards().forEach(guard -> {
            if (guard instanceof com.devscafe.citymustgrow.common.actor.Actor actor && actor.getHomeRadius() != radius) {
                actor.setHomeTo(watch.center(), radius);
            }
        });
    }

    /**
     * Says once, in the log, what the guards could not get to: every point of a round left out
     * for the first time, and every threat given up. What a playtest needs to tell a guard that is
     * stuck from one that has nowhere to go.
     */
    private void noteNoWay(VillageWatch watch, VillageDefense defense) {
        var village = watch.village();
        var known = noWay.computeIfAbsent(village.id(), fresh -> new HashSet<>());
        if (known.size() >= MAX_NOTES) {
            return;
        }
        defense.blockedWaypoints().stream().filter(known::add).forEach(point -> CityMustGrow.LOG.info(
                "{}: no way to the round's point at {} {} {}; the rounds leave it out for now", village.name(),
                point.x(), point.y(), point.z()));
        defense.outOfReach().stream().filter(known::add).forEach(threat -> CityMustGrow.LOG.info(
                "{}: its guards found no way to {}; they leave it alone for now", village.name(),
                Optional.ofNullable(level.getEntity(threat)).map(entity -> entity.getName().getString() + " at "
                        + entity.blockPosition().toShortString()).orElse("a threat that is gone")));
    }

    /**
     * The spotter looks round for a dark spot. What it sees is what the village's need for light
     * reads ({@link #darkSpots}); it marks the spot for the builder only while a need asks for
     * lamps, else it remembers it for a day, or until it looks there again.
     */
    private void lookForDark(Village village, BlockPos around, long now) {
        var seen = darkSeen.computeIfAbsent(village.id(), fresh -> new HashMap<>());
        seen.entrySet().removeIf(spot -> now - spot.getValue() >= DARK_REMEMBERED_TICKS || now < spot.getValue()
                || (Math.abs(spot.getKey().getX() - around.getX()) <= LevelLighting.LOOK_AROUND
                && Math.abs(spot.getKey().getZ() - around.getZ()) <= LevelLighting.LOOK_AROUND));
        lighting.darkSpot(village, around).ifPresent(spot -> {
            if (!ordered.test(village, VillageWork.LAMPS) || !lighting.mark(village, spot)) {
                seen.put(spot.immutable(), now);
            }
        });
    }

    /**
     * A raid on the village is followed from its first wave to its end (R3.11). When it ends, the
     * village counts the guards it lost, tells the players near it, and rests a while
     * ({@link #RECOVERY_TICKS}: no new work starts) while its lost guards are replaced first.
     */
    private void followRaid(VillageWatch watch, Optional<Raid> raid, long now) {
        var village = watch.village();
        if (raid.isPresent()) {
            raided.add(village.id());
            raids.putIfAbsent(village.id(), new RaidLog(raid.get(), rosters.lost(village.id())));
            return;
        }
        raided.remove(village.id());
        var log = raids.remove(village.id());
        if (log == null) {
            return;
        }
        int lost = rosters.lost(village.id()) - log.lostBefore();
        recoverUntil.put(village.id(), now + RECOVERY_TICKS);
        boolean fell = log.raid().isLoss();
        tell(watch, Component.translatable(fell ? "citymustgrow.news.raid_lost" : "citymustgrow.news.raid_over",
                village.name(), lost).withStyle(fell ? ChatFormatting.RED : ChatFormatting.GOLD), false);
        CityMustGrow.LOG.info("{} {} a raid; {} guards lost", village.name(), fell ? "fell to" : "held out against", lost);
    }

    /** Players near a village under attack are told so on their action bar, once a minute at most (R3.13). */
    private void warn(VillageWatch watch, boolean attacked, long now) {
        var village = watch.village().id();
        if (!attacked || now - warnedAt.getOrDefault(village, Long.MIN_VALUE / 2) < WARNING_TICKS) {
            return;
        }
        warnedAt.put(village, now);
        tell(watch, Component.translatable("citymustgrow.news.under_attack", watch.village().name())
                .withStyle(ChatFormatting.RED), true);
    }

    /**
     * A player who killed a hostile the village was watching helped defend it (R3.13): it earns
     * {@link #DEFENSE_POINTS} of standing with the village, as fair trade would, and is thanked.
     * The village also counts what threatened it this step ({@link Incidents}): the hostiles that
     * came into its sight, those its guards killed and the villagers that were killed.
     */
    private void thankDefenders(VillageWatch watch) {
        var village = watch.village();
        long today = level.getGameTime() / com.devscafe.citymustgrow.core.kernel.GameTime.TICKS_PER_DAY;
        var before = watched.getOrDefault(village.id(), List.of());
        var now = Set.copyOf(watch.hostiles());
        var known = Set.copyOf(before);
        // What threatened the village today, for its need for security (Incidents).
        long seen = watch.hostiles().stream().filter(hostile -> !known.contains(hostile)).count();
        long killedByGuards = 0;
        for (var hostile : before) {
            // Counted once: the step its body leaves the watch.
            if (hostile.isAlive() || now.contains(hostile)) {
                continue;
            }
            var killer = hostile.getKillCredit();
            if (killer instanceof ServerPlayer player) {
                com.devscafe.citymustgrow.common.trade.Markets.ledger(level)
                        .credit(village.id(), new TraderId(player.getUUID()), DEFENSE_POINTS, today);
                player.displayClientMessage(Component.translatable("citymustgrow.news.defended", village.name())
                        .withStyle(ChatFormatting.GREEN), true);
            } else if (killer != null && watch.guards().contains(killer)) {
                killedByGuards++;
                // A soldier learns from every hostile it kills, more from a stronger one (arvores-de-tropas §4).
                troops.earn(killer.getUUID(), Experience.forKill(hostile.getMaxHealth()));
            }
        }
        watched.put(village.id(), List.copyOf(watch.hostiles()));
        var living = Set.copyOf(watch.civilians());
        long killed = watchedCivilians.getOrDefault(village.id(), List.of()).stream()
                .filter(villager -> villager.isDeadOrDying() && !living.contains(villager))
                .count();
        watchedCivilians.put(village.id(), List.copyOf(watch.civilians()));
        // The day's ledger, for the chronicle's prose: which foes came, and how many the guards struck down.
        com.devscafe.citymustgrow.common.chronicle.DayWitness.sighted(level, village,
                watch.hostiles().stream().filter(hostile -> !known.contains(hostile)).toList(), killedByGuards);
        if (seen + killedByGuards + killed > 0) {
            village.witness(Incidents.Kind.HOSTILES_SEEN, seen);
            village.witness(Incidents.Kind.HOSTILES_KILLED, killedByGuards);
            village.witness(Incidents.Kind.VILLAGERS_KILLED, killed);
            villages.save(village);
        }
    }

    /**
     * Upkeep (R3.5): out of danger, a hurt iron golem guard is repaired with an iron ingot from the
     * stock, as a player would, one golem every {@link #REPAIR_TICKS}.
     */
    private void repairGolems(VillageWatch watch, long now) {
        var village = watch.village();
        if (underAttack(village.id()) || now - repairedAt.getOrDefault(village.id(), Long.MIN_VALUE / 2) < REPAIR_TICKS) {
            return;
        }
        watch.guards().stream()
                .filter(IronGolem.class::isInstance)
                .filter(golem -> golem.getHealth() <= golem.getMaxHealth() - IRON_REPAIR)
                .findFirst()
                .filter(golem -> village.stockpile().tryWithdraw(GuardRecruitment.IRON, 1))
                .ifPresent(golem -> {
                    golem.heal(IRON_REPAIR);
                    level.playSound(null, golem.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR, SoundSource.NEUTRAL, 1f, 1f);
                    repairedAt.put(village.id(), now);
                    villages.save(village);
                });
    }

    /**
     * Guards that served a village and are on no roster now (R3.6): one whose village still stands
     * goes back on its roster; one whose village is gone is taken in by the village it is in. An
     * actor that never served a village (a debug one) is nobody's orphan.
     */
    private void adoptOrphans(VillageWatch watch) {
        var box = new AABB(watch.center()).inflate(DefenseScan.MEMBER_RADIUS, 16, DefenseScan.MEMBER_RADIUS);
        level.getEntitiesOfClass(com.devscafe.citymustgrow.common.actor.Actor.class, box,
                        actor -> actor.isAlive() && actor.combatant() && actor.village().isPresent()
                                && !rosters.hiredAnywhere(actor.getUUID()))
                .forEach(actor -> {
                    var home = actor.village().flatMap(villages::find);
                    if (home.isPresent()) {
                        rosters.takeBack(home.get().id(), actor.getUUID());
                        return;
                    }
                    var village = watch.village();
                    actor.persona().flatMap(personas::get).ifPresent(persona -> {
                        actor.serve(village.id(), village.name(), persona);
                        actor.setHomeTo(watch.center(), ACTOR_HOME_RADIUS);
                        rosters.takeBack(village.id(), actor.getUUID());
                        CityMustGrow.LOG.info("{} takes in a guard whose village is gone", village.name());
                    });
                });
    }

    private void tell(VillageWatch watch, Component message, boolean actionBar) {
        var center = watch.village().site().center();
        for (var player : level.players()) {
            if (SettlementScanner.position(player.blockPosition()).horizontalDistanceSquared(center)
                    <= (long) com.devscafe.citymustgrow.common.info.VillageInfo.RADIUS
                    * com.devscafe.citymustgrow.common.info.VillageInfo.RADIUS) {
                player.displayClientMessage(message, actionBar);
            }
        }
    }

    private void recruit(VillageWatch watch, long now) {
        var village = watch.village();
        if (!rosters.garrisoned(village.id())) {
            long seen = firstSeen.computeIfAbsent(village.id(), id -> now);
            if (now - seen >= GARRISON_DELAY_TICKS && village.population() >= GuardRecruitment.SETTLED_POPULATION) {
                garrison(watch, now, now - seen >= GARRISON_DELAY_TICKS + GARRISON_WAIT_TICKS);
            }
            return;
        }
        keepSpotter(watch, now);
        keepCleric(watch, now);
        var recruitment = content.get().recruitment();
        if (dischargeExtra(watch, recruitment)) {
            return;
        }
        // A king keeps the garrison where he set it (decision direito-de-reinar §7).
        if (watch.guards().size() >= kept.applyAsInt(village)) {
            return;
        }
        var lastHire = rosters.lastHire(village.id());
        // R3.5: a guard that fell is replaced first, without waiting for the hiring pace (out of danger).
        boolean replacing = rosters.unreplaced(village.id()) > 0 && !underAttack(village.id());
        long sinceLastHire = replacing ? Long.MAX_VALUE
                : lastHire.stream().map(last -> now - last).findFirst().orElse(Long.MAX_VALUE);
        // Guards come from the village's people: no grown villager free to take up the office, no guard.
        if (!canRaise(watch, recruitment)) {
            return;
        }
        // Past its garrison, the defense as a whole (guards, spotter, cleric) takes at most half the people.
        if (watch.guards().size() >= recruitment.garrison(village.population())
                && watch.guards().size() + support(village) >= recruitment.serving(village.population(), leadership(village))) {
            return;
        }
        // Beyond its garrison a village hires only while its need for security asks for more guards.
        var paid = recruitment.tryHire(village, watch.guards().size(), () -> ordered.test(village, VillageWork.GUARDS),
                sinceLastHire, lastHire.isPresent(), tables.has(village), leadership(village));
        if (paid.isEmpty()) {
            return;
        }
        raiseGuard(watch, recruitment, watch.guards().size(), false)
                .ifPresentOrElse(guard -> {
                    rosters.hire(village.id(), guard.getUUID(), now);
                    if (replacing) {
                        rosters.replaced(village.id());
                    }
                }, () -> village.stockpile().deposit(paid.get().item(), paid.get().amount()));
        villages.save(village);
    }

    /**
     * Half a minute after the village is first watched (found, or first seen since this update), it
     * gets its founding garrison, free: a guard for each round, as far as its people allow, enlisted
     * from its grown villagers, and a spotter. Guards it already has count towards it. While its
     * villagers are not all in the world yet it waits for them, up to {@link #GARRISON_WAIT_TICKS}
     * ({@code giveUp}): then it settles for the guards it has.
     */
    private void garrison(VillageWatch watch, long now, boolean giveUp) {
        var village = watch.village();
        var recruitment = content.get().recruitment();
        int missing = Math.max(0, recruitment.garrison(village.population()) - watch.guards().size());
        int raised = 0;
        for (int i = 0; i < missing; i++) {
            var guard = raiseGuard(watch, recruitment, watch.guards().size() + i, true);
            if (guard.isEmpty()) {
                break;
            }
            rosters.hire(village.id(), guard.get().getUUID(), now);
            raised++;
        }
        if (watch.spotter().isEmpty() && rosters.spotter(village.id()).isEmpty()) {
            sendSpotter(watch);
        }
        if (ward.clericOf(village).isEmpty()) {
            sendCleric(watch);
        }
        if (raised > 0) {
            villages.save(village);
        }
        if (raised == missing || giveUp) {
            rosters.markGarrisoned(village.id(), now);
            CityMustGrow.LOG.info("{} gets its garrison: {} guards enlisted of {} wanted, and a spotter",
                    village.name(), raised, missing);
        }
    }

    /**
     * The next guard: a grown villager of the village takes up the office of its troop ({@link #guardPersona}).
     * An iron golem only when no guard persona is loaded (a data pack without them).
     */
    private Optional<PathfinderMob> raiseGuard(VillageWatch watch, GuardRecruitment recruitment, int guards, boolean founding) {
        var persona = guardPersona(watch.village(), recruitment, guards, founding);
        if (persona.isEmpty()) {
            return spawnNear(EntityType.IRON_GOLEM, watch).map(PathfinderMob.class::cast);
        }
        return enlist(watch, persona.get());
    }

    /** Whether a guard can be raised now: a grown villager is free to enlist, or guards are golems. */
    private boolean canRaise(VillageWatch watch, GuardRecruitment recruitment) {
        return guardPersona(watch.village(), recruitment, watch.guards().size(), false).isEmpty()
                || !Offices.recruits(level, watch.village()).isEmpty();
    }

    /** A grown villager of the village (unemployed first) becomes a guard actor of {@code persona}. */
    private Optional<PathfinderMob> enlist(VillageWatch watch, Persona persona) {
        return enlist(watch.village(), watch.center(), persona);
    }

    /** As above, without a watch: anywhere a guard may be hired for a village directly (a player's emeralds, not a watch step). */
    private Optional<PathfinderMob> enlist(Village village, BlockPos center, Persona persona) {
        return Offices.recruits(level, village).stream().findFirst().map(recruit -> {
            var actor = Offices.enlist(level, village, recruit, persona);
            kitFromStock(persona, village);
            actor.serve(village.id(), village.name(), persona);
            actor.setCustomName(Offices.name(village.census().find(recruit.person().id()).orElseThrow(),
                    actor.getCustomName()));
            actor.setHomeTo(center, ACTOR_HOME_RADIUS);
            CityMustGrow.LOG.info("{} enlists {} as {}", village.name(), recruit.person().fullName(), persona.id());
            return actor;
        });
    }

    /**
     * The player pays emeralds, out of their own purse, to hire a guard of {@code archetype}
     * outright for the village a strategist's table at {@code pos} stands in, when it has room for
     * one more and the player can pay ("muralhas e guardas"): any troop the village could field may
     * be hired this way, at its own price ({@link GuardRecruitment#emeraldPrice}), paid for the kit
     * it already wears. Returns why it failed ({@code no_village}, {@code full}, {@code poor},
     * {@code no_recruit}), or empty once hired.
     */
    public Optional<String> hireForEmeralds(ServerPlayer player, BlockPos pos, ResourceId archetype) {
        var found = tableVillage(pos);
        if (found.isEmpty()) {
            return Optional.of("no_village");
        }
        var village = found.get();
        if (rosters.hired(village.id()).size() >= guardCap(village)) {
            return Optional.of("full");
        }
        var persona = personas.get(archetype);
        if (persona.isEmpty() || !Offices.recruits(level, village).stream().findAny().isPresent()) {
            return Optional.of("no_recruit");
        }
        long price = GuardRecruitment.emeraldPrice(archetype);
        if (!com.devscafe.citymustgrow.common.tavern.Purse.take(player, (int) Math.min(Integer.MAX_VALUE, price))) {
            return Optional.of("poor");
        }
        var center = village.site().center();
        var guard = enlist(village, new BlockPos(center.x(), center.y(), center.z()), persona.get());
        if (guard.isEmpty()) {
            player.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD,
                    (int) price));
            return Optional.of("no_recruit");
        }
        rosters.hire(village.id(), guard.get().getUUID(), level.getGameTime());
        villages.save(village);
        CityMustGrow.LOG.info("{} hires a guard of {} for {} emeralds, paid by a player", village.name(), archetype, price);
        return Optional.empty();
    }

    /**
     * A village whose people shrank below what its guards need (one in {@link GuardRecruitment#SHARE})
     * discharges one guard, out of danger: the last enlisted goes back to being a villager. Guards
     * that are no inhabitant (golems, actors from before the census took them in) are never
     * discharged. Returns whether one was.
     */
    private boolean dischargeExtra(VillageWatch watch, GuardRecruitment recruitment) {
        var village = watch.village();
        if (underAttack(village.id()) || watch.guards().size() <= recruitment.serving(village.population(), leadership(village))) {
            return false;
        }
        var guards = new ArrayList<>(watch.guards());
        java.util.Collections.reverse(guards);
        for (var guard : guards) {
            if (guard instanceof com.devscafe.citymustgrow.common.actor.Actor actor
                    && Offices.discharge(level, village, actor).isPresent()) {
                rosters.dismiss(village.id(), actor.getUUID());
                villages.save(village);
                CityMustGrow.LOG.info("{} discharges a guard: too few people", village.name());
                return true;
            }
        }
        return false;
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

    /**
     * The most guards the village may field now ({@link GuardRecruitment#cap}): past its founding
     * garrison only with a strategist's table in its land, up to what its level and people allow.
     */
    public int guardCap(Village village) {
        return content.get().recruitment().cap(village.population(), VillageLevel.of(village), tables.has(village), leadership(village));
    }

    /** The guards {@code village}'s commander adds to its caps (decision ficha-do-jogador §4). */
    private int leadership(Village village) {
        return com.devscafe.citymustgrow.common.sheet.Sheets.leadership(level, village.id());
    }

    /** The village a strategist's table at {@code pos} stands in: the nearest whose center is within its reach. */
    public Optional<Village> tableVillage(BlockPos pos) {
        var here = com.devscafe.citymustgrow.common.world.SettlementScanner.position(pos);
        return villages.all().stream()
                .filter(village -> village.site().center().horizontalDistanceSquared(here)
                        <= (long) StrategistTables.RADIUS * StrategistTables.RADIUS)
                .min(Comparator.comparingLong(village -> village.site().center().horizontalDistanceSquared(here)));
    }

    /** The personas the village's people serve as, troops among them (what they wear and ride). */
    public Personas personas() {
        return personas;
    }

    /**
     * The garrison panel of the village a strategist's table at {@code pos} stands in: who defends
     * it, with what, doing what, and what threatens it. Empty if it stands in no village's land.
     */
    public Optional<com.devscafe.citymustgrow.protocol.GarrisonPanel> garrison(BlockPos pos) {
        return tableVillage(pos)
                .map(village -> {
                    tables.forget(village.id());
                    var anchor = new com.devscafe.citymustgrow.protocol.MarketOffer.Anchor(pos.getX() + 0.5, pos.getY() + 0.5,
                            pos.getZ() + 0.5, StrategistTables.REACH);
                    return Garrisons.of(level, village, guardCap(village), report(village.id()), borrowedBy(village.id()), anchor,
                            personas, troops, content.get().recruitment());
                });
    }

    /** How many of the village's people serve as its spotter or its cleric. */
    private static int support(Village village) {
        return (int) village.census().serving().stream()
                .filter(person -> person.office().filter(office -> office.equals(com.devscafe.citymustgrow.core.village.Inhabitant.SPOTTER)
                        || office.equals(com.devscafe.citymustgrow.core.village.Inhabitant.CLERIC)).isPresent())
                .count();
    }

    /** The village's cleric: one of its grown villagers takes up the office, if one can be spared. */
    private void sendCleric(VillageWatch watch) {
        personas.get(ClericWard.CLERIC).filter(persona -> canSpare(watch)).flatMap(persona -> enlist(watch, persona));
    }

    /**
     * Whether the village can spare one of its grown villagers for an office besides its guards (its
     * spotter, its cleric): the defense as a whole takes at most one in {@link GuardRecruitment#SHARE}
     * of its people, guards first, and another always stays a villager.
     */
    private boolean canSpare(VillageWatch watch) {
        var village = watch.village();
        return village.census().inDefense() < content.get().recruitment().serving(village.population())
                && Offices.recruits(level, village).size() >= 2;
    }

    /** What the cleric did last in the village, and the coverage of its care. */
    public Optional<String> care(VillageId village) {
        return ward.care(village).map(care -> "cleric %s; %s; %d hurt, %d villagers".formatted(
                care.clericPresent() ? "present" : "missing", care.doing(), care.wounded(), care.population()));
    }

    /** The village's spotter: one of its grown villagers takes up the office, if one can be spared. */
    private void sendSpotter(VillageWatch watch) {
        personas.get(SPOTTER).filter(persona -> canSpare(watch)).flatMap(persona -> enlist(watch, persona))
                .ifPresent(spotter -> rosters.setSpotter(watch.village().id(), Optional.of(spotter.getUUID())));
    }

    /**
     * The troop of the village's next guard (decision arvores-de-tropas §5): a recruit of its culture
     * (by its landscape), or for its founding garrison ({@code founding}) the troops its culture fields
     * first, so a new village is not defenceless. A data pack without troops, or one that names its
     * own guard persona, gets the archetypes of old (R3.26); the plain guard persona if that archetype
     * is not loaded.
     */
    private Optional<Persona> guardPersona(Village village, GuardRecruitment recruitment, int guards, boolean founding) {
        if (recruitment.persona().equals(GuardRecruitment.GUARD_PERSONA)) {
            var troop = personas.tree().cultureOf(village.site().landscape())
                    .map(culture -> founding ? culture.founding(guards) : culture.recruit())
                    .flatMap(personas::get);
            if (troop.isPresent()) {
                return troop;
            }
        }
        return personas.get(recruitment.personaFor(guards)).or(() -> personas.get(recruitment.persona()));
    }

    /** The persona of the village's next guard when it has {@code guards} ({@link #guardPersona}), for debug and tests. */
    public Optional<Persona> nextTroop(Village village, int guards, boolean founding) {
        return guardPersona(village, content.get().recruitment(), guards, founding);
    }

    /** What the village's soldiers have learned and the branches chosen for them. */
    public TroopsSavedData troops() {
        return troops;
    }

    /**
     * Once a day each soldier of the village (its own, not those lent to it) earns a day's service,
     * and a day's drill if the village has a strategist's table; then those with enough experience
     * are upgraded ({@link #upgrade}). The first day a village is watched only starts the count.
     */
    private void serve(VillageWatch watch) {
        var village = watch.village();
        long day = village.day();
        var counted = troops.countedDay(village.id());
        if (counted.isPresent() && day <= counted.getAsLong()) {
            return;
        }
        troops.counted(village.id(), day);
        if (counted.isEmpty()) {
            return;
        }
        long xp = Experience.forDays(day - counted.getAsLong(), tables.has(village));
        rosters.hired(village.id()).forEach(soldier -> troops.earn(soldier, xp));
        upgrade(village);
    }

    /**
     * The village makes its soldiers with enough experience into the next troop of their line, each
     * paid from its stock, all or nothing (decision arvores-de-tropas §4): into the branch the player
     * chose for them at the strategist's table, else the one its garrison lacks most. Out of danger
     * only. The same body takes the new troop's persona, kit and name; the census office follows.
     * Returns the upgrades made.
     */
    public List<Upgrades.Upgrade> upgrade(Village village) {
        var tree = personas.tree();
        if (tree.isEmpty() || underAttack(village.id())) {
            return List.of();
        }
        var soldiers = rosters.hired(village.id()).stream()
                .map(level::getEntity)
                .filter(entity -> entity instanceof com.devscafe.citymustgrow.common.actor.Actor actor && actor.isAlive()
                        && actor.persona().isPresent())
                .map(com.devscafe.citymustgrow.common.actor.Actor.class::cast)
                .toList();
        var lines = new java.util.EnumMap<TroopLine, Integer>(TroopLine.class);
        lines.putAll(tree.lines(soldiers.stream().map(actor -> actor.persona().orElseThrow()).toList()));
        var made = new ArrayList<Upgrades.Upgrade>();
        for (var soldier : soldiers) {
            var troop = tree.troop(soldier.persona().orElseThrow());
            if (troop.isEmpty()) {
                continue;
            }
            var upgrade = Upgrades.upgrade(tree, troop.get(), troops.xp(soldier.getUUID()), lines,
                    troops.choice(soldier.getUUID()), village.stockpile(), next -> fromTheArmoury(village, next.id()).isPresent());
            if (upgrade.isEmpty()) {
                continue;
            }
            var persona = personas.get(upgrade.get().to().id());
            if (persona.isEmpty()) {
                upgrade.get().paid().forEach(price -> village.stockpile().deposit(price.item(), price.amount()));
                continue;
            }
            // Looked up before the body changes: the weapon the kit was paid without.
            var weapon = upgrade.get().armed() ? fromTheArmoury(village, persona.get().id()) : Optional.<WeaponRecipe>empty();
            promote(village, soldier, persona.get());
            weapon.filter(forged -> armoury().take(village.id(), forged))
                    .map(forged -> {
                        // A weapon a player made and left at the armoury: its maker hears who carries it now.
                        com.devscafe.citymustgrow.common.apprentice.Delivered.carried(level, forged);
                        return forged;
                    })
                    .flatMap(com.devscafe.citymustgrow.common.weapon.WeaponItem::stack)
                    .ifPresent(stack -> soldier.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, stack));
            troops.upgraded(soldier.getUUID(), upgrade.get().xpLeft());
            lines.merge(upgrade.get().from().line(), -1, Integer::sum);
            lines.merge(upgrade.get().to().line(), 1, Integer::sum);
            made.add(upgrade.get());
            CityMustGrow.LOG.info("{} makes {} a {} (was {})", village.name(), soldier.getName().getString(),
                    upgrade.get().to().id(), upgrade.get().from().id());
        }
        if (!made.isEmpty()) {
            villages.save(village);
        }
        return made;
    }

    private com.devscafe.citymustgrow.common.smith.ArmourySavedData armoury() {
        return com.devscafe.citymustgrow.common.smith.ArmourySavedData.of(level);
    }

    /** The weapon a troop's main hand calls for, if it is one of ours. */
    private Optional<Arming> armOf(ResourceId troop) {
        return personas.get(troop).map(persona -> persona.arms().get(net.minecraft.world.entity.EquipmentSlot.MAINHAND));
    }

    /** The weapon in the village's armoury that arms a soldier made into {@code troop}, the best made of them. */
    private Optional<WeaponRecipe> fromTheArmoury(Village village, ResourceId troop) {
        return armOf(troop).flatMap(arm -> SmithOrders.serving(arm, armoury().weapons(village.id())));
    }

    /**
     * What the village's garrison calls for from its smith (decision forja-e-armas §5), most pressing
     * first: the weapon of each soldier's next upgrade (the branch chosen for it, else its first), the
     * nearest to its upgrade first; then one of each soldier's own troop, a reserve for those enlisted next.
     */
    public List<Arming> wanted(Village village) {
        var tree = personas.tree();
        record Need(long lacking, Arming arm) {
        }
        var next = new ArrayList<Need>();
        var reserve = new ArrayList<Arming>();
        for (var id : rosters.hired(village.id())) {
            if (!(level.getEntity(id) instanceof com.devscafe.citymustgrow.common.actor.Actor soldier) || !soldier.isAlive()) {
                continue;
            }
            var troop = soldier.persona().flatMap(tree::troop);
            if (troop.isEmpty()) {
                continue;
            }
            var branch = troops.choice(id).filter(troop.get().upgradesTo()::contains)
                    .or(() -> troop.get().upgradesTo().stream().filter(to -> armOf(to).isPresent()).findFirst());
            branch.flatMap(this::armOf).ifPresent(arm -> next.add(new Need(Math.max(0, troop.get().xp() - troops.xp(id)), arm)));
            armOf(troop.get().id()).ifPresent(reserve::add);
        }
        next.sort(java.util.Comparator.comparingLong(Need::lacking));
        var wanted = new ArrayList<Arming>(next.stream().map(Need::arm).toList());
        wanted.addAll(reserve);
        return wanted;
    }

    /** The same body takes up the new troop: its persona and kit, its name, and the office in the census. */
    private void promote(Village village, com.devscafe.citymustgrow.common.actor.Actor soldier, Persona persona) {
        soldier.applyPersona(persona);
        soldier.serve(village.id(), village.name(), persona);
        var census = village.census();
        census.byBody(soldier.getUUID()).filter(person -> person.serving()).ifPresent(person -> {
            var now = census.changeOffice(person.id(), persona.id());
            soldier.setCustomName(Offices.name(now, soldier.getCustomName()));
        });
        soldier.setHomeTo(DefenseScan.blockPos(village.site().center()), ACTOR_HOME_RADIUS);
    }

    /**
     * From the garrison panel, a player at the village's strategist's table chooses the branch a
     * soldier is upgraded into ({@code branch}; empty: the village chooses). Only one of the soldier's
     * branches, only for a soldier of a village whose table the player stands by. Whether it was taken.
     */
    public boolean choose(net.minecraft.server.level.ServerPlayer player, int entity, String branch) {
        if (!(level.getEntity(entity) instanceof com.devscafe.citymustgrow.common.actor.Actor soldier)
                || soldier.village().isEmpty() || soldier.persona().isEmpty()) {
            return false;
        }
        var village = soldier.village().flatMap(villages::find);
        var here = SettlementScanner.position(player.blockPosition());
        if (village.isEmpty() || !rosters.hired(village.get().id()).contains(soldier.getUUID())
                || village.get().site().center().horizontalDistanceSquared(here) > (long) StrategistTables.RADIUS * StrategistTables.RADIUS
                || !tables.has(village.get())) {
            return false;
        }
        var troop = personas.tree().troop(soldier.persona().get());
        if (troop.isEmpty()) {
            return false;
        }
        if (branch.isEmpty()) {
            troops.choose(soldier.getUUID(), Optional.empty());
            return true;
        }
        var chosen = ResourceId.parse(branch);
        if (!troop.get().upgradesTo().contains(chosen)) {
            return false;
        }
        troops.choose(soldier.getUUID(), Optional.of(chosen));
        return true;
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
        persona.bows().forEach((slot, bow) -> com.devscafe.citymustgrow.common.arms.BowItems.find(bow.wood()).ifPresent(item -> {
            var id = com.devscafe.citymustgrow.common.trade.Goods.id(item);
            if (village.stockpile().tryWithdraw(id, 1)) {
                kitTaken.merge(village.id(), 1, Integer::sum);
            }
        }));
        if (kitTaken.containsKey(village.id())) {
            villages.save(village);
        }
    }

    /** Pieces of kit each village's guards took from its stock since the server started (debug, tests). */
    public int kitTaken(VillageId village) {
        return kitTaken.getOrDefault(village, 0);
    }

    private <T extends PathfinderMob> Optional<T> spawnNear(EntityType<T> type, VillageWatch watch) {
        return SpawnUtil.trySpawnMob(type, EntitySpawnReason.MOB_SUMMONED, level, watch.center(),
                GOLEM_SPAWN_ATTEMPTS, GOLEM_SPAWN_RANGE, GOLEM_SPAWN_HEIGHT, SpawnUtil.Strategy.ON_TOP_OF_COLLIDER, false);
    }

    private VillageDefense defense(VillageId village) {
        return defenses.computeIfAbsent(village, id -> new VillageDefense(content.get().defense()));
    }

    // --- The king's hand on the garrison (decision direito-de-reinar §7) ---

    /** The most guards each village is kept at by its king ({@code Integer.MAX_VALUE}: the village decides). */
    private static volatile java.util.function.ToIntFunction<Village> kept = village -> Integer.MAX_VALUE;

    /** Set once by the governance: the most guards each village's king keeps in it. */
    public static void keptBy(java.util.function.ToIntFunction<Village> most) {
        kept = most;
    }

    /** How many guards defend {@code village} now (its watch's guards; none if it is not watched now). */
    public int guards(Village village) {
        return scan.watch(List.of(village)).stream().findFirst().map(watch -> watch.guards().size()).orElse(0);
    }

    /**
     * A king raises a guard now: past the hiring pace, but within the village's cap, from its people
     * and paid from its stock at the first price it can afford. Whether one was raised.
     */
    public boolean raiseNow(Village village) {
        var watch = scan.watch(List.of(village)).stream().findFirst();
        var recruitment = content.get().recruitment();
        if (watch.isEmpty() || watch.get().guards().size() >= guardCap(village) || !canRaise(watch.get(), recruitment)) {
            return false;
        }
        var paid = recruitment.prices().stream()
                .filter(price -> village.stockpile().tryWithdraw(price.item(), price.amount()))
                .findFirst();
        if (paid.isEmpty()) {
            return false;
        }
        var guard = raiseGuard(watch.get(), recruitment, watch.get().guards().size(), false);
        guard.ifPresentOrElse(raised -> rosters.hire(village.id(), raised.getUUID(), level.getGameTime()),
                () -> village.stockpile().deposit(paid.get().item(), paid.get().amount()));
        villages.save(village);
        return guard.isPresent();
    }

    /** A king dismisses a guard now, out of danger: the last enlisted goes back to being a villager. Whether one was. */
    public boolean dismissNow(Village village) {
        var watch = scan.watch(List.of(village)).stream().findFirst();
        if (watch.isEmpty() || underAttack(village.id())) {
            return false;
        }
        var guards = new ArrayList<>(watch.get().guards());
        java.util.Collections.reverse(guards);
        for (var guard : guards) {
            if (guard instanceof com.devscafe.citymustgrow.common.actor.Actor actor && Offices.discharge(level, village, actor).isPresent()) {
                rosters.dismiss(village.id(), actor.getUUID());
                villages.save(village);
                CityMustGrow.LOG.info("{} discharges a guard: its king's order", village.name());
                return true;
            }
        }
        return false;
    }

    /** The garrison panel of {@code village}, kept open while the player stays by {@code anchor}. */
    public com.devscafe.citymustgrow.protocol.GarrisonPanel garrisonOf(Village village, com.devscafe.citymustgrow.protocol.MarketOffer.Anchor anchor) {
        return Garrisons.of(level, village, guardCap(village), report(village.id()), borrowedBy(village.id()), anchor, personas, troops,
                content.get().recruitment());
    }
}
