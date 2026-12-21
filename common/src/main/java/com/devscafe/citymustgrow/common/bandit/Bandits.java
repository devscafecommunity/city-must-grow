package com.devscafe.citymustgrow.common.bandit;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Foes;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.world.LandscapeClassifier;
import com.devscafe.citymustgrow.core.bandit.BanditBand;
import com.devscafe.citymustgrow.core.bandit.BanditKind;
import com.devscafe.citymustgrow.core.bandit.BanditSettings;
import com.devscafe.citymustgrow.core.bandit.EncounterOdds;
import com.devscafe.citymustgrow.core.bandit.Traveller;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;

/**
 * Bandits (decision bandidos-e-desvantagem): the server side. Every thirty seconds each player on
 * the road is checked for an encounter ({@link EncounterOdds}, never constant, sparing the new and
 * those on a village's land); a band met comes from out of their sight and decides, by the
 * disadvantage, whether to demand, attack or flee ({@link BandSteering}). The hideouts
 * ({@link Hideouts}) stand on the world's sites, are kept by their chief and raid the villages round
 * them. The rules are the core's ({@code core.power}, {@code core.bandit}); the world's state is
 * {@link BanditSavedData}. With the {@code bandits} system or its section off, nothing happens.
 */
public final class Bandits {

    /** Every bandit's body carries this tag, and the outlaw's ({@link Foes#OUTLAW}). */
    public static final String TAG = "citymustgrow.bandit";
    /** The kinds of party the bandits put on the map. */
    public static final String HUT_PARTY = "bandit_hut";
    public static final String BAND_PARTY = "bandits";
    private static final long DAY = 24_000L;
    private static final int STEER_EVERY = 20;
    private static final int HIDEOUTS_EVERY = 100;

    private final Personas personas;
    private final BandSteering steering;
    private final Hideouts hideouts;
    private final List<Band> bands = new ArrayList<>();
    private final Map<UUID, Long> checked = new LinkedHashMap<>();
    private volatile Predicate<ServerLevel> enabled = level -> true;
    private volatile Supplier<BanditSettings> settings = () -> BanditSettings.DEFAULT;
    private long ticks;
    private int nextBand;

    public Bandits(Personas personas, Function<ServerPlayer, List<Actor>> company) {
        this.personas = personas;
        this.steering = new BandSteering(company);
        this.hideouts = new Hideouts(this);
    }

    /** Set once by the composition root: whether bandits roam a level (the {@code bandits} switch), and their numbers. */
    public void configuredBy(Predicate<ServerLevel> switchedOn, Supplier<BanditSettings> numbers) {
        enabled = switchedOn;
        settings = numbers;
    }

    /** Whether bandits roam {@code level} now. */
    public boolean on(ServerLevel level) {
        return enabled.test(level) && settings.get().enabled();
    }

    public BanditSettings settings() {
        return settings.get();
    }

    public Hideouts hideouts() {
        return hideouts;
    }

    /** The world's bandit state. */
    public static BanditSavedData data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(BanditSavedData.TYPE);
    }

    /** The bands about now. */
    public List<Band> bands() {
        return Collections.unmodifiableList(bands);
    }

    /** The road band after {@code player}, if one is about. */
    public Optional<Band> bandOf(UUID player) {
        return bands.stream().filter(band -> band.player().filter(player::equals).isPresent()).findFirst();
    }

    // --- Every tick ---

    /** Loader hook, every server tick: bands are steered, hideouts kept, players checked. */
    public void tick(MinecraftServer server) {
        ticks++;
        if (ticks % STEER_EVERY == 0) {
            steer(server);
        }
        if (ticks % HIDEOUTS_EVERY == 0) {
            server.getAllLevels().forEach(level -> {
                if (on(level)) {
                    hideouts.step(level);
                }
            });
        }
        for (var player : server.getPlayerList().getPlayers()) {
            long check = Math.floorDiv(player.level().getGameTime(), EncounterOdds.CHECK_EVERY);
            if (!Long.valueOf(check).equals(checked.put(player.getUUID(), check))) {
                check(player);
            }
        }
    }

    /** One second of every band: those over are let go, and a hideout whose chief fell is cleared. */
    public void steer(MinecraftServer server) {
        var over = new ArrayList<Band>();
        for (var band : bands) {
            var level = band.members().stream().findFirst().map(member -> (ServerLevel) member.level()).orElse(null);
            hideouts.chiefFell(band);
            if (level == null || !steering.step(level, band, level.getGameTime())) {
                over.add(band);
            }
        }
        bands.removeAll(over);
    }

    // --- Encounters ---

    /** The check of {@code player} now: a band if the odds say so. */
    public Optional<Band> check(ServerPlayer player) {
        var level = player.level();
        if (!on(level)) {
            return Optional.empty();
        }
        var odds = odds(player);
        long tick = level.getGameTime();
        if (!EncounterOdds.roll(odds, level.getServer().overworld().getSeed(), playerKey(player.getUUID()), tick)) {
            return Optional.empty();
        }
        return encounter(player);
    }

    /** A band met by {@code player} now, from out of their sight (the odds aside); it counts in their ledger. */
    public Optional<Band> encounter(ServerPlayer player) {
        return Ground.behind(player).flatMap(spot -> encounter(player, spot));
    }

    /** A band met by {@code player}, starting at {@code spot}; it counts in their ledger. */
    public Optional<Band> encounter(ServerPlayer player, BlockPos spot) {
        var level = player.level();
        long tick = level.getGameTime();
        var random = SimRandom.seeded(level.getServer().overworld().getSeed()).fork(playerKey(player.getUUID())).fork(tick);
        var landscape = LandscapeClassifier.classify(level.getBiome(spot));
        int party = steering.side(player).size();
        var kinds = BanditBand.compose(landscape, party, random);
        var band = spawn(level, Band.Purpose.ROAD, Optional.of(player.getUUID()), 0, Optional.empty(), spot, kinds, false);
        band.ifPresent(made -> {
            var data = data(level);
            data.put(player.getUUID(), data.ledger(player.getUUID()).met(tick, today(level)));
        });
        return band;
    }

    /** The odds of {@code player} meeting a band at their next check. */
    public EncounterOdds.Odds odds(ServerPlayer player) {
        return EncounterOdds.of(traveller(player), data(player.level()).ledger(player.getUUID()), on(player.level())
                ? settings.get() : off());
    }

    private BanditSettings off() {
        var on = settings.get();
        return new BanditSettings(false, on.graceDays(), on.cooldownTicks(), on.mostPerDay(), on.basePermille(),
                on.maxChancePermille(), on.hutRadius(), on.raidRadius(), on.raidPermille(), on.villageGraceDays());
    }

    /** {@code player} as the odds see them. */
    public Traveller traveller(ServerPlayer player) {
        var level = player.level();
        long played = playedDays(player);
        boolean prey = BandSteering.preyed(player);
        var villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all();
        boolean onLand = villages.stream().anyMatch(village -> Land.around(village.site().center())
                .contains(player.getBlockX(), player.getBlockZ()));
        var nearestVillage = villages.stream().mapToDouble(village -> Math.hypot(village.site().center().x() - player.getX(),
                village.site().center().z() - player.getZ())).min();
        var nearestHut = level.dimension() == net.minecraft.world.level.Level.OVERWORLD
                ? data(level).standing().stream().mapToDouble(hut -> Math.hypot(hut.pos().getX() - player.getX(),
                hut.pos().getZ() - player.getZ())).min() : OptionalDouble.empty();
        long time = Math.floorMod(level.getDayTime(), DAY);
        boolean night = time >= 13_000 && time < 23_000;
        return new Traveller(level.getGameTime(), today(level), played, prey, onLand, FighterOf.strength(steering.side(player)),
                PlayerValuables.of(player), night, nearestHut, nearestVillage, bandOf(player.getUUID()).isPresent());
    }

    /** Whole days {@code player} has played. */
    static long playedDays(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) / DAY;
    }

    static long today(ServerLevel level) {
        return level.getServer().overworld().getDayTime() / DAY;
    }

    static long playerKey(UUID player) {
        return player.getMostSignificantBits() ^ Long.rotateLeft(player.getLeastSignificantBits(), 17);
    }

    // --- Bodies ---

    /** A band of {@code kinds} at {@code spot}, its bodies in the world; empty if no persona of theirs is known. */
    Optional<Band> spawn(ServerLevel level, Band.Purpose purpose, Optional<UUID> player, long hut, Optional<VillageId> village,
                         BlockPos spot, List<BanditKind> kinds, boolean firstIsChief) {
        return spawn(level, purpose, player, hut, village, spot, spot, kinds, firstIsChief);
    }

    /** A band of {@code kinds} whose home is {@code home}, its bodies in the world round {@code at}. */
    Optional<Band> spawn(ServerLevel level, Band.Purpose purpose, Optional<UUID> player, long hut, Optional<VillageId> village,
                         BlockPos home, BlockPos at, List<BanditKind> kinds, boolean firstIsChief) {
        var members = new ArrayList<Actor>();
        for (int i = 0; i < kinds.size(); i++) {
            var persona = personas.get(kinds.get(i).persona());
            if (persona.isEmpty()) {
                continue;
            }
            var body = Actor.spawn(level, persona.get(), Ground.beside(level, at, i));
            body.makeEphemeral();
            body.addTag(Foes.OUTLAW);
            body.addTag(TAG);
            members.add(body);
        }
        if (members.isEmpty()) {
            return Optional.empty();
        }
        var chief = firstIsChief ? Optional.of(members.getFirst()) : Optional.<Actor>empty();
        var band = new Band(nextBand++, purpose, player, hut, village, home, members, chief, level.getGameTime());
        bands.add(band);
        return Optional.of(band);
    }

    /** The band {@code band} is let go: its bodies leave the world. */
    void dismiss(Band band) {
        band.bodies().forEach(Entity::discard);
        bands.remove(band);
    }

    /** Whether {@code entity} is a bandit. */
    public static boolean bandit(Entity entity) {
        return entity instanceof Actor && entity.getTags().contains(TAG);
    }

    // --- The map ---

    /**
     * What the bandits put on the kingdom's map (decision mapa-do-reino §7): each standing hideout
     * ({@code bandit_hut}) and each band on the road ({@code bandits}, how many).
     */
    public List<KingdomMap.Party> parties(ServerLevel level) {
        if (!on(level)) {
            return List.of();
        }
        var parties = new ArrayList<KingdomMap.Party>();
        if (level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            for (var hut : data(level).standing()) {
                parties.add(new KingdomMap.Party(HUT_PARTY, "citymustgrow.bandits.hut.name", hut.pos().getX(), hut.pos().getZ(), ""));
            }
        }
        for (var band : bands) {
            var alive = band.members();
            if (band.purpose() == Band.Purpose.HUT || alive.isEmpty() || alive.getFirst().level() != level) {
                continue;
            }
            var centre = band.centre();
            parties.add(new KingdomMap.Party(BAND_PARTY, "citymustgrow.bandits.band.name", (int) Math.floor(centre.x),
                    (int) Math.floor(centre.z), Integer.toString(alive.size())));
        }
        return parties;
    }

    /** The landscape at {@code pos}. */
    static Landscape landscape(ServerLevel level, BlockPos pos) {
        return LandscapeClassifier.classify(level.getBiome(pos));
    }
}
