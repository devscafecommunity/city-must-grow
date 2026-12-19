package com.devscafe.citymustgrow.common.census;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Census;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.VillagerLife;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

/**
 * Keeps the village's {@link Census} and its people in the world in step, so the population is the
 * people one meets. Every villager is one of our people ({@link Townsfolk}, an {@link Actor}): the
 * "villagers" below are those:
 * <ul>
 *   <li>a villager of the village's land that belongs to no village is taken in: it is an
 *       inhabitant not yet in the world (at founding, the residents counted), or a child of the
 *       village (a vanilla baby, its parents the two grown villagers nearest to it), or a
 *       newcomer; a villager that carries the name of a dead inhabitant (a cured zombie villager)
 *       is that inhabitant again;</li>
 *   <li>an inhabitant whose villager is gone for good is dead;</li>
 *   <li>an inhabitant with no villager (born or come in the abstract simulation) gets one, a baby
 *       or grown, by a bed of the village;</li>
 *   <li>a departed inhabitant's villager goes away, and so does the villager of one away for some days
 *       (a couple that ran off), who gets a new one by a bed on coming back;</li>
 *   <li>a guard, spotter, cleric or builder actor serving the village that is no inhabitant yet
 *       (sent for before offices came from the people, or a builder sent for by a village with no
 *       one to spare) is taken in as one serving in its office.</li>
 * </ul>
 * An inhabitant serving in an office is an actor in the world ({@link Offices}); one who dies as
 * a guard dies in the census. Every villager and actor of the village wears its inhabitant's name. Runs only for villages near a player,
 * so the world changes where someone can see it.
 */
public final class LevelCensus {

    public static final long STEP_TICKS = 100;
    /** Villagers this close to the center are of the village's land. */
    static final int RADIUS = 48;
    /** A player this close to the center lets the census act in the world. */
    static final int WATCH_RADIUS = 128;
    /** A bound villager missing for this many steps in a ticking village is dead. */
    static final int MISSING_STEPS = 3;
    /** An inhabitant waits this many steps for a villager to be found before one is made for them. */
    static final int WAITING_STEPS = 2;
    /** At most this many villagers are made per village and step. */
    static final int BODIES_PER_STEP = 2;
    /** Parents of a vanilla baby are the grown villagers within this distance. */
    private static final double PARENT_REACH = 8;
    /** Chronicle key: inhabitants died. */
    public static final String DIED = "died";
    /** Chronicle key: babies of the village were born in the world (vanilla breeding). */
    public static final String BORN = "born";

    private final ServerLevel level;
    private final VillageRepository villages;
    private final int radius;
    /** Off: no player makes the census act in the world (GameTests' fake players stand among other tests). */
    private boolean watching = true;
    private final Map<InhabitantId, Integer> missing = new HashMap<>();
    private final Map<InhabitantId, Integer> waiting = new HashMap<>();
    /** Where each bound villager was last seen: one that walked off into unloaded land is not dead. */
    private final Map<InhabitantId, BlockPos> lastSeen = new HashMap<>();

    public LevelCensus(ServerLevel level, VillageRepository villages) {
        this(level, villages, RADIUS);
    }

    /** A census that takes in only the villagers within {@code radius} of the center (tests keep to their plot). */
    public LevelCensus(ServerLevel level, VillageRepository villages, int radius) {
        this.level = level;
        this.villages = villages;
        this.radius = radius;
    }

    /** Scheduler job: every village near a player and ticking is reconciled with its villagers. */
    public void step() {
        if (!watching) {
            return;
        }
        for (var village : villages.all()) {
            var center = center(village);
            if (level.isPositionEntityTicking(center) && watched(center)) {
                reconcile(village);
            }
        }
    }

    /**
     * Players no longer make the census act ({@link #reconcile} still does). For GameTests: a fake
     * player would have it give villagers to, and take in the villagers of, every test village around.
     */
    public void stopWatching() {
        watching = false;
    }

    /** One reconciliation of {@code village}'s census with its villagers; saves the village if it changed. */
    public Report reconcile(Village village) {
        var owners = owners();
        var census = village.census();
        long day = village.day();
        var report = new Report();
        tendTheLiving(village, census, day, report);
        sendAwayTheDeparted(census, owners, report);
        takeIn(village, census, owners, day, report);
        giveBodies(village, census, report);
        dress(census);
        if (report.changed()) {
            if (report.died > 0) {
                village.life().chronicle().record(day, DIED, report.died);
            }
            if (report.born > 0) {
                village.life().chronicle().record(day, BORN, report.born);
            }
            villages.save(village);
        }
        return report;
    }

    /** What one reconciliation did. */
    public static final class Report {
        int adopted;
        int born;
        int arrived;
        int died;
        int bodies;
        int sentAway;

        public boolean changed() {
            return adopted + born + arrived + died + bodies + sentAway > 0;
        }

        @Override
        public String toString() {
            return "adopted %d, born %d, newcomers %d, died %d, given a body %d, sent away %d".formatted(
                    adopted, born, arrived, died, bodies, sentAway);
        }
    }

    private void tendTheLiving(Village village, Census census, long day, Report report) {
        for (var person : census.livingPeople()) {
            if (person.body().isEmpty()) {
                continue;
            }
            Entity body = level.getEntity(person.body().get());
            if (body instanceof LivingEntity living && living.isAlive()) {
                missing.remove(person.id());
                lastSeen.put(person.id(), living.blockPosition());
                if (living instanceof Actor villager && villager.townsfolk()) {
                    wearName(villager, person);
                    // Children grow up when the census says so (it counts their days).
                    villager.setChild(!person.adult(day));
                } else if (living instanceof Actor actor) {
                    var named = Offices.name(person, actor.getCustomName());
                    if (named != actor.getCustomName()) {
                        actor.setCustomName(named);
                    }
                }
                continue;
            }
            if (body == null && mayBeOutOfSight(village, person)) {
                continue;
            }
            int steps = missing.merge(person.id(), 1, Integer::sum);
            if ((body != null && !body.isAlive()) || steps >= MISSING_STEPS) {
                missing.remove(person.id());
                lastSeen.remove(person.id());
                census.die(person.id(), day);
                report.died++;
            }
        }
    }

    /**
     * Whether a body that is not in the world may only be out of sight: where it was last seen is
     * not loaded, or, for one not seen since the server started, some of the village's land is not
     * (a village is reconciled as soon as its center ticks, well before the far side of it loads:
     * its people there were counted dead half a minute after every restart).
     */
    private boolean mayBeOutOfSight(Village village, Inhabitant person) {
        var seen = lastSeen.get(person.id());
        if (seen != null) {
            return !level.areEntitiesLoaded(ChunkPos.asLong(seen));
        }
        var center = center(village);
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
            for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) {
                if (!level.areEntitiesLoaded(ChunkPos.asLong(x, z))) {
                    return true;
                }
            }
        }
        return false;
    }

    private void sendAwayTheDeparted(Census census, Map<UUID, Village> owners, Report report) {
        for (var person : census.people()) {
            if (person.away() && person.body().isPresent()) {
                // Run off for some days (decision vida-social-e-gente-propria §8.7): the body goes, and a
                // new one is given by a bed when they come back. One out of reach goes when it is seen.
                Entity body = level.getEntity(person.body().get());
                if (body != null) {
                    body.discard();
                    census.unbind(person.id());
                    report.sentAway++;
                }
                continue;
            }
            if (person.state() != Inhabitant.State.LEFT || person.body().isEmpty()) {
                continue;
            }
            var uuid = person.body().get();
            if (!owners.containsKey(uuid)) {
                Entity body = level.getEntity(uuid);
                if (body != null) {
                    body.discard();
                }
            }
            census.unbind(person.id());
            report.sentAway++;
        }
    }

    private void takeIn(Village village, Census census, Map<UUID, Village> owners, long day, Report report) {
        var strangers = level.getEntitiesOfClass(Actor.class, new AABB(center(village)).inflate(radius),
                        villager -> villager.townsfolk() && villager.isAlive() && !owners.containsKey(villager.getUUID())
                                && nearestVillageTo(villager.blockPosition()).filter(village::equals).isPresent())
                .stream().sorted(Comparator.comparing(Entity::getUUID)).toList();
        for (var villager : strangers) {
            var person = cured(census, villager)
                    .or(() -> waitingFor(census, villager, day))
                    .orElse(null);
            if (person != null && !person.living()) {
                census.revive(person.id(), villager.getUUID(), day);
                report.adopted++;
            } else if (person != null) {
                census.bind(person.id(), villager.getUUID());
                report.adopted++;
            } else if (villager.child()) {
                person = census.bornTo(parentsOf(villager, census), day);
                census.bind(person.id(), villager.getUUID());
                report.born++;
            } else {
                person = census.arrive(day);
                census.bind(person.id(), villager.getUUID());
                report.arrived++;
            }
            waiting.remove(person.id());
            owners.put(villager.getUUID(), village);
            wearName(villager, census.find(person.id()).orElseThrow());
        }
        takeInGuards(village, census, owners, day, report);
    }

    /** Guard, spotter, cleric, gatherer and builder actors serving the village that are no inhabitant of any village become ones serving in their office. */
    private void takeInGuards(Village village, Census census, Map<UUID, Village> owners, long day, Report report) {
        var guards = level.getEntitiesOfClass(Actor.class, new AABB(center(village)).inflate(radius),
                        actor -> actor.isAlive() && Offices.ofThePeople(actor) && actor.persona().isPresent()
                                && actor.village().filter(village.id()::equals).isPresent()
                                && !owners.containsKey(actor.getUUID()))
                .stream().sorted(Comparator.comparing(Entity::getUUID)).toList();
        for (var actor : guards) {
            var person = census.arrive(day);
            census.enlist(person.id(), actor.persona().get(), Optional.empty());
            census.bind(person.id(), actor.getUUID());
            owners.put(actor.getUUID(), village);
            actor.setCustomName(Offices.name(census.find(person.id()).orElseThrow(), actor.getCustomName()));
            report.adopted++;
        }
    }

    /** Gives villagers to the inhabitants still with none, while the village has beds no villager of it takes. */
    private void giveBodies(Village village, Census census, Report report) {
        var beds = beds(village);
        long inTheWorld = census.livingPeople().stream().filter(person -> person.body().isPresent()).count();
        int room = (int) Math.max(0, beds.size() - inTheWorld);
        int made = 0;
        for (var person : census.unbound()) {
            if (waiting.merge(person.id(), 1, Integer::sum) <= WAITING_STEPS || made >= Math.min(BODIES_PER_STEP, room)) {
                continue;
            }
            var villager = new Actor(ActorType.get(), level);
            var at = beds.get((int) ((inTheWorld + made) % beds.size())).above();
            villager.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
            var life = Townsfolk.noTrade();
            var kin = kinOf(census, person);
            if (kin.isPresent()) {
                life = new VillagerLife(life.data().withType(kin.get().getVillagerData().type()), 0, life.offers());
            }
            villager.rememberLife(life);
            villager.applyPersona(Townsfolk.persona());
            villager.setChild(!person.adult(village.day()));
            wearName(villager, person);
            level.addFreshEntity(villager);
            census.bind(person.id(), villager.getUUID());
            waiting.remove(person.id());
            made++;
            report.bodies++;
        }
    }

    /**
     * A dead or departed inhabitant of this village whose name the villager wears: cured zombie
     * villagers keep theirs, and a departed one whose villager was out of reach comes back.
     */
    private static Optional<Inhabitant> cured(Census census, Actor villager) {
        var name = villager.getCustomName();
        if (name == null) {
            return Optional.empty();
        }
        String worn = name.getString();
        return census.people().stream()
                .filter(person -> !person.living() && !person.away() && person.fullName().equals(worn))
                .findFirst();
    }

    /** The first inhabitant still with no villager that this one can be: a child for a baby, grown for a grown one. */
    private static Optional<Inhabitant> waitingFor(Census census, Actor villager, long day) {
        return census.unbound().stream()
                .filter(person -> person.adult(day) != villager.child())
                .findFirst();
    }

    /**
     * A villager whose looks a new one takes (the biome's villager type): a parent's, else any of
     * the village's.
     */
    private Optional<Actor> kinOf(Census census, Inhabitant person) {
        var bodies = new ArrayList<UUID>();
        person.parents().forEach(parent -> census.find(parent).flatMap(Inhabitant::body).ifPresent(bodies::add));
        census.livingPeople().forEach(other -> other.body().ifPresent(bodies::add));
        return bodies.stream()
                .map(level::getEntity)
                .filter(entity -> entity instanceof Actor villager && villager.townsfolk() && villager.isAlive())
                .map(Actor.class::cast)
                .findFirst();
    }

    /** The two grown villagers of the village nearest to a baby (vanilla parents stay by it), if close. */
    private List<InhabitantId> parentsOf(Actor baby, Census census) {
        var parents = new ArrayList<InhabitantId>();
        level.getEntitiesOfClass(Actor.class, baby.getBoundingBox().inflate(PARENT_REACH),
                        villager -> villager != baby && Townsfolk.grown(villager))
                .stream()
                .sorted(Comparator.comparingDouble((Actor villager) -> villager.distanceToSqr(baby))
                        .thenComparing(Entity::getUUID))
                .map(villager -> census.byBody(villager.getUUID()))
                .flatMap(Optional::stream)
                .filter(Inhabitant::living)
                .limit(2)
                .forEach(parent -> parents.add(parent.id()));
        if (parents.size() == 2) {
            var first = census.find(parents.get(0)).orElseThrow();
            var second = census.find(parents.get(1)).orElseThrow();
            if (first.spouse().isEmpty() && second.spouse().isEmpty() && !census.kin(first, second)) {
                census.marry(first.id(), second.id());
            }
        }
        return parents;
    }

    /** The village whose center is nearest to {@code pos}: a villager between two villages is of the nearer. */
    private Optional<Village> nearestVillageTo(BlockPos pos) {
        return villages.all().stream().min(Comparator.comparingDouble((Village village) -> center(village).distSqr(pos))
                .thenComparing(village -> village.id().value()));
    }

    /** Every living villager bound in some village of this dimension, and its village. */
    private Map<UUID, Village> owners() {
        var owners = new HashMap<UUID, Village>();
        for (var village : villages.all()) {
            for (var person : village.census().livingPeople()) {
                person.body().ifPresent(body -> owners.put(body, village));
            }
        }
        return owners;
    }

    private List<BlockPos> beds(Village village) {
        return level.getPoiManager().findAll(type -> type.is(PoiTypes.HOME), pos -> true, center(village), radius,
                        PoiManager.Occupancy.ANY)
                .sorted(Comparator.comparingLong(BlockPos::asLong))
                .toList();
    }

    private boolean watched(BlockPos center) {
        return level.players().stream().anyMatch(player -> !player.isSpectator()
                && player.blockPosition().distSqr(center) <= (double) WATCH_RADIUS * WATCH_RADIUS);
    }

    /**
     * Each of the people with a body in the world wears a face of their sex, as their given name
     * says (playtest 2026-12-19: women's names on men's faces). Their outfit is their office's or
     * trade's; this only picks which of its people they look like.
     */
    private void dress(Census census) {
        for (var person : census.livingPeople()) {
            person.body().map(level::getEntity).filter(Actor.class::isInstance).map(Actor.class::cast)
                    .ifPresent(actor -> actor.sex(sexOf(person)));
        }
    }

    /** How {@code person} is drawn: by their given name. */
    public static com.devscafe.citymustgrow.protocol.ActorView.Sex sexOf(Inhabitant person) {
        return person.feminine() ? com.devscafe.citymustgrow.protocol.ActorView.Sex.WOMAN
                : com.devscafe.citymustgrow.protocol.ActorView.Sex.MAN;
    }

    private static void wearName(Actor villager, Inhabitant person) {
        if (villager.getCustomName() != null && villager.getCustomName().getContents()
                instanceof net.minecraft.network.chat.contents.TranslatableContents) {
            // Still the persona's name ("Villager"): the person's own replaces it.
            villager.setCustomName(Component.literal(person.fullName()));
            return;
        }
        if (villager.getCustomName() == null) {
            villager.setCustomName(Component.literal(person.fullName()));
        }
    }

    private static BlockPos center(Village village) {
        var center = village.site().center();
        return new BlockPos(center.x(), center.y(), center.z());
    }
}
