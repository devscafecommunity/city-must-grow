package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Optional;

/**
 * Looks for a colony site around a village without loading a chunk (R2.25, R2.26): candidates on
 * rings around the origin, each judged from a 5x5 grid of samples the {@link SiteProbe} reads off
 * the world generator. Candidate {@code n} of a village is always the same place (the jitter comes
 * from a stream seeded by the world, the village and {@code n}), so a search resumes after a
 * restart from the number of candidates it already tried.
 */
public final class SiteSearch {

    /** Why a candidate is out. */
    public enum Rejection {
        LANDSCAPE, OCEAN, RIVER, PEAK, STEEP, UNEVEN, NO_WATER, NO_WOOD, NO_STONE, NO_SOIL, CROWDED, STRUCTURE,
        ROUTE
    }

    /** The judgement of one candidate: its site, or the reason it is out. */
    public record Verdict(Optional<ColonyBook.Site> site, Optional<Rejection> rejection) {

        static Verdict accepted(ColonyBook.Site site) {
            return new Verdict(Optional.of(site), Optional.empty());
        }

        static Verdict rejected(Rejection why) {
            return new Verdict(Optional.empty(), Optional.of(why));
        }
    }

    private static final int GRID = 5;

    private final ColonySettings settings;
    private final long worldSeed;

    public SiteSearch(ColonySettings settings, long worldSeed) {
        this.settings = settings;
        this.worldSeed = worldSeed;
    }

    /** Candidates a search tries, at most. */
    public int candidates() {
        return settings.maxCandidates();
    }

    /** Candidate number {@code index} of {@code origin}'s search, fixed by the seed. */
    public Position candidate(VillageId origin, Position center, int index) {
        int ring = 0;
        int first = 0;
        while (true) {
            double radius = settings.minDistance() + (double) ring * settings.spacing();
            int count = Math.max(6, (int) Math.ceil(2 * Math.PI * Math.max(radius, 1) / settings.spacing()));
            if (index < first + count || radius >= settings.maxDistance()) {
                int slot = Math.min(index - first, count - 1);
                var random = SimRandom.seeded(worldSeed).fork(origin.value().getMostSignificantBits())
                        .fork(origin.value().getLeastSignificantBits()).fork(index);
                double turn = (slot + random.nextDouble() * 0.5 + (ring % 2) * 0.25) / count * 2 * Math.PI;
                double reach = Math.min(radius, settings.maxDistance());
                return new Position(center.x() + (int) Math.round(Math.cos(turn) * reach), center.y(),
                        center.z() + (int) Math.round(Math.sin(turn) * reach));
            }
            first += count;
            ring++;
        }
    }

    /** Judges {@code spot} as a site for a colony of {@code origin}, a village at {@code center}. */
    public Verdict judge(SiteProbe probe, Position center, Position spot, List<Position> otherVillages) {
        var rules = settings.site();
        var middle = probe.column(spot.x(), spot.z());
        int flat = 0;
        int steepest = 0;
        int half = GRID / 2;
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                var sample = probe.column(spot.x() + dx * rules.sampleSpacing(), spot.z() + dz * rules.sampleSpacing());
                if (sample.ocean()) {
                    return Verdict.rejected(Rejection.OCEAN);
                }
                if (sample.river()) {
                    return Verdict.rejected(Rejection.RIVER);
                }
                if (sample.peak()) {
                    return Verdict.rejected(Rejection.PEAK);
                }
                int off = Math.abs(sample.height() - middle.height());
                steepest = Math.max(steepest, off);
                if (off <= rules.flatTolerance()) {
                    flat++;
                }
            }
        }
        if (!rules.landscapes().contains(middle.landscape())) {
            return Verdict.rejected(Rejection.LANDSCAPE);
        }
        if (steepest > rules.maxSlope()) {
            return Verdict.rejected(Rejection.STEEP);
        }
        int flatPercent = flat * 100 / (GRID * GRID);
        if (flatPercent < rules.minFlatPercent()) {
            return Verdict.rejected(Rejection.UNEVEN);
        }
        var site = new Position(spot.x(), middle.height(), spot.z());
        long minSquared = (long) rules.minVillageDistance() * rules.minVillageDistance();
        if (otherVillages.stream().anyMatch(other -> other.horizontalDistanceSquared(site) < minSquared)) {
            return Verdict.rejected(Rejection.CROWDED);
        }
        var near = probe.nearby(spot.x(), spot.z(), rules.resourceRadius());
        if (!near.water()) {
            return Verdict.rejected(Rejection.NO_WATER);
        }
        if (!near.wood()) {
            return Verdict.rejected(Rejection.NO_WOOD);
        }
        if (!near.stone()) {
            return Verdict.rejected(Rejection.NO_STONE);
        }
        if (!near.farmable()) {
            return Verdict.rejected(Rejection.NO_SOIL);
        }
        if (probe.structureNear(spot.x(), spot.z())) {
            return Verdict.rejected(Rejection.STRUCTURE);
        }
        if (!routeClear(probe, center, site)) {
            return Verdict.rejected(Rejection.ROUTE);
        }
        return Verdict.accepted(new ColonyBook.Site(site, middle.landscape(), score(center, site, flatPercent)));
    }

    /** Flat land counts 60, a site about midway between the nearest and farthest allowed counts 40. */
    private int score(Position center, Position site, int flatPercent) {
        double ideal = (settings.minDistance() + settings.maxDistance()) / 2.0;
        double span = Math.max(1.0, (settings.maxDistance() - settings.minDistance()) / 2.0);
        double distance = Math.sqrt(center.horizontalDistanceSquared(site));
        double closeness = Math.max(0.0, 1.0 - Math.abs(distance - ideal) / span);
        return (int) Math.round(flatPercent * 0.6 + closeness * 40);
    }

    /** No ocean, river or ravine on the straight way from the origin (bridges are not built yet). */
    private boolean routeClear(SiteProbe probe, Position from, Position to) {
        int step = settings.site().routeStep();
        double length = Math.sqrt(from.horizontalDistanceSquared(to));
        int steps = (int) Math.ceil(length / step);
        int before = probe.column(from.x(), from.z()).height();
        for (int i = 1; i <= steps; i++) {
            double t = Math.min(1.0, (double) i * step / length);
            var column = probe.column((int) Math.round(from.x() + (to.x() - from.x()) * t),
                    (int) Math.round(from.z() + (to.z() - from.z()) * t));
            if (column.ocean() || column.river() || Math.abs(column.height() - before) >= settings.site().ravineDrop()) {
                return false;
            }
            before = column.height();
        }
        return true;
    }
}
