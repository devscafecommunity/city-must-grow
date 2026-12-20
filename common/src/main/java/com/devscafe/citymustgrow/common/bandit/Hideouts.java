package com.devscafe.citymustgrow.common.bandit;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.bandit.BanditBand;
import com.devscafe.citymustgrow.core.bandit.HutPlan;
import com.devscafe.citymustgrow.core.bandit.HutRaids;
import com.devscafe.citymustgrow.core.bandit.HutSites;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * The bandits' hideouts (decision bandidos-e-desvantagem §4, §5): raised on the world's sites
 * ({@link HutSites}) when a player comes near, kept by their chief and two more while a player is
 * about, cleared for good when the chief falls; and each night the villages round a standing one
 * roll for a raid ({@link HutRaids}).
 */
public final class Hideouts {

    /** A site is looked at when a player comes this near. */
    static final double RAISE_FROM = 128;
    /** No hideout this near a village's center. */
    static final double FROM_VILLAGES = 160;
    /** Its keepers are about while a player is this near... */
    static final double KEPT_WITHIN = 64;
    /** ...and gone when none is this near. */
    static final double LEFT_BEYOND = 96;
    /** Raiders come at a village from this far from its center. */
    static final int RAID_FROM = 40;
    private static final int NIGHT_FROM = 13_000;
    private static final int NIGHT_UNTIL = 22_000;

    private final Bandits bandits;

    Hideouts(Bandits bandits) {
        this.bandits = bandits;
    }

    /** Every five seconds in a level: sites near players raised, keepers given or let go, raids sent. */
    void step(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) {
            return;
        }
        var seed = level.getSeed();
        for (var player : level.players()) {
            // Sites come to light round players past their first days (and never round a test's fake player).
            if (player.isSpectator() || Bandits.playedDays(player) < bandits.settings().graceDays()) {
                continue;
            }
            for (var site : HutSites.near(seed, player.getX(), player.getZ(), RAISE_FROM)) {
                if (Bandits.data(level).hut(site.key()).isEmpty()) {
                    raise(level, site);
                }
            }
        }
        keep(level);
        raids(level);
    }

    // --- Raising ---

    private void raise(ServerLevel level, HutSites.Site site) {
        var surface = Ground.surface(level, site.x(), site.z());
        if (surface.isEmpty()) {
            return;
        }
        var ground = surface.get();
        boolean wet = !level.getFluidState(ground).isEmpty() || !level.getFluidState(ground.above()).isEmpty();
        boolean crowded = nearestVillage(level, ground).map(found -> distance(found, ground) < FROM_VILLAGES).orElse(false);
        if (wet || crowded || level.getBlockState(ground).getCollisionShape(level, ground).isEmpty()) {
            Bandits.data(level).put(new BanditSavedData.Hut(site.key(), ground, "plains", BanditSavedData.HutState.UNSUITABLE,
                    level.getGameTime()));
            return;
        }
        raise(level, ground, site.key());
    }

    /** A hideout raised with its middle at {@code ground} (the surface block), under {@code key}. */
    public BanditSavedData.Hut raise(ServerLevel level, BlockPos ground, long key) {
        var landscape = Bandits.landscape(level, ground);
        var plan = HutPlan.of(level.getSeed() ^ key, landscape);
        var origin = ground.offset(-plan.width() / 2, 0, -plan.depth() / 2);
        HutBuilder.build(level, origin, plan);
        var hut = new BanditSavedData.Hut(key, origin, landscape.name().toLowerCase(Locale.ROOT), BanditSavedData.HutState.STANDING,
                level.getGameTime());
        Bandits.data(level).put(hut);
        return hut;
    }

    /** Where the keepers of {@code hut} stand: inside its doorway. */
    public static BlockPos door(ServerLevel level, BanditSavedData.Hut hut) {
        var plan = plan(level, hut);
        var post = plan.post();
        return hut.pos().offset(post.x(), post.y(), post.z());
    }

    static HutPlan plan(ServerLevel level, BanditSavedData.Hut hut) {
        return HutPlan.of(level.getSeed() ^ hut.key(), landscape(hut));
    }

    static Landscape landscape(BanditSavedData.Hut hut) {
        try {
            return Landscape.valueOf(hut.landscape().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return Landscape.PLAINS;
        }
    }

    // --- Keepers ---

    private void keep(ServerLevel level) {
        for (var hut : Bandits.data(level).standing()) {
            var door = door(level, hut);
            var keepers = bandits.bands().stream()
                    .filter(band -> band.purpose() == Band.Purpose.HUT && band.hut() == hut.key()).findFirst();
            double nearest = level.players().stream().filter(player -> !player.isSpectator())
                    .mapToDouble(player -> Math.sqrt(player.distanceToSqr(door.getX() + 0.5, door.getY(), door.getZ() + 0.5)))
                    .min().orElse(Double.MAX_VALUE);
            if (keepers.isPresent() && nearest > LEFT_BEYOND) {
                bandits.dismiss(keepers.get());
            } else if (keepers.isEmpty() && nearest <= KEPT_WITHIN && level.isPositionEntityTicking(door)) {
                garrison(level, hut);
            }
        }
    }

    /** The keepers of {@code hut}: its chief and two more, at its door. */
    public Optional<Band> garrison(ServerLevel level, BanditSavedData.Hut hut) {
        var random = SimRandom.seeded(level.getSeed()).fork(hut.key()).fork(level.getGameTime());
        return bandits.spawn(level, Band.Purpose.HUT, Optional.empty(), hut.key(), Optional.empty(), door(level, hut),
                BanditBand.garrison(landscape(hut), random), true);
    }

    /** If {@code band} keeps a hideout and its chief was killed, the hideout is cleared and the rest run. */
    void chiefFell(Band band) {
        var chief = band.chief();
        if (band.purpose() != Band.Purpose.HUT || chief.isEmpty() || chief.get().getRemovalReason() != Entity.RemovalReason.KILLED) {
            return;
        }
        var level = (ServerLevel) chief.get().level();
        var data = Bandits.data(level);
        data.hut(band.hut()).filter(hut -> hut.state() == BanditSavedData.HutState.STANDING).ifPresent(hut -> {
            data.put(hut.with(BanditSavedData.HutState.CLEARED));
            level.players().stream().filter(player -> player.distanceToSqr(chief.get()) < LEFT_BEYOND * LEFT_BEYOND)
                    .forEach(player -> player.displayClientMessage(Component.translatable("citymustgrow.bandits.hut.cleared"), false));
        });
        band.phase(Band.Phase.FLEEING, level.getGameTime());
    }

    // --- Raids ---

    private void raids(ServerLevel level) {
        long time = Math.floorMod(level.getDayTime(), 24_000L);
        if (time < NIGHT_FROM || time >= NIGHT_UNTIL) {
            return;
        }
        var settings = bandits.settings();
        long day = Bandits.today(level);
        long age = GameTime.day(level.getGameTime());
        var data = Bandits.data(level);
        for (var hut : data.standing()) {
            for (var village : level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all()) {
                double distance = distance(village, hut.pos());
                var center = center(village);
                long founded = village.life().fortune().founded().orElse(Long.MIN_VALUE / 2);
                if (distance >= settings.raidRadius() || data.lastRaid(village.id().value().toString()).filter(last -> last == day).isPresent()
                        || !level.isPositionEntityTicking(center)
                        || !HutRaids.raids(level.getSeed(), hut.key(), villageKey(village), day, distance, age - founded, settings)) {
                    continue;
                }
                raid(level, hut, village);
            }
        }
    }

    /** {@code hut} sends a raiding party at {@code village} now, from {@link #RAID_FROM} blocks off, on the hideout's side. */
    public Optional<Band> raid(ServerLevel level, BanditSavedData.Hut hut, Village village) {
        var center = center(village);
        double dx = hut.pos().getX() - center.getX();
        double dz = hut.pos().getZ() - center.getZ();
        double length = Math.max(1, Math.hypot(dx, dz));
        int x = (int) Math.round(center.getX() + dx / length * RAID_FROM);
        int z = (int) Math.round(center.getZ() + dz / length * RAID_FROM);
        return raid(level, hut, village, Ground.stand(level, x, center.getY(), z).orElse(center));
    }

    /** {@code hut} sends a raiding party at {@code village} now, from {@code spot}. */
    public Optional<Band> raid(ServerLevel level, BanditSavedData.Hut hut, Village village, BlockPos spot) {
        var center = center(village);
        var random = SimRandom.seeded(level.getSeed()).fork(hut.key()).fork(villageKey(village)).fork(level.getGameTime());
        var band = bandits.spawn(level, Band.Purpose.RAID, Optional.empty(), hut.key(), Optional.of(village.id()), center, spot,
                BanditBand.raiders(landscape(hut), random), false);
        band.ifPresent(made -> {
            Bandits.data(level).raided(village.id().value().toString(), Bandits.today(level));
            level.players().stream().filter(player -> player.distanceToSqr(center.getX(), center.getY(), center.getZ()) < 96 * 96)
                    .forEach(player -> player.displayClientMessage(Component.translatable("citymustgrow.bandits.raid", village.name()),
                            false));
        });
        return band;
    }

    private static BlockPos center(Village village) {
        var c = village.site().center();
        return new BlockPos(c.x(), c.y(), c.z());
    }

    private static double distance(Village village, BlockPos pos) {
        return Math.hypot(village.site().center().x() - pos.getX(), village.site().center().z() - pos.getZ());
    }

    private static Optional<Village> nearestVillage(ServerLevel level, BlockPos pos) {
        return level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream()
                .min(java.util.Comparator.comparingDouble((Village village) -> distance(village, pos)));
    }

    static long villageKey(Village village) {
        return village.id().value().getMostSignificantBits() ^ village.id().value().getLeastSignificantBits();
    }
}
