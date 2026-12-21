package com.devscafe.citymustgrow.core.bandit;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Where the bandits' hideouts are (decision bandidos-e-desvantagem §4): the world cut in regions
 * of {@link #REGION} blocks a side, half of them with a site drawn from the world's seed and the
 * region, {@link #MARGIN} blocks clear of its edges. None near the world's origin, where players
 * start. The same for everyone, in every run: a site is a fact of the world, the hut is built on it
 * when a player comes near.
 */
public final class HutSites {

    public static final int REGION = 768;
    static final int MARGIN = 64;
    /**
     * No hideout this near the world's origin, where players start. Kept at or under the "Covil"
     * bounty's own farthest reach ({@code QuestLeads.HIDEOUT_WITHIN}, 400): a capital born close to
     * the origin (commonly the case) must still have the whole lead band free of the exclusion, or
     * no hideout can ever stand in reach of it and the mission can never truly be given (fix
     * bandidos-nao-nascem).
     */
    public static final int FROM_ORIGIN = 256;
    static final double SHARE = 0.5;
    private static final long SALT = 0x6A75_7473L;

    /** A hideout's site: its region and its column. */
    public record Site(int regionX, int regionZ, int x, int z) {

        /** One number for the region, to key rolls and saves by. */
        public long key() {
            return HutSites.key(regionX, regionZ);
        }

        public double distanceTo(double fromX, double fromZ) {
            return Math.hypot(x + 0.5 - fromX, z + 0.5 - fromZ);
        }
    }

    private HutSites() {
    }

    /** One number for region ({@code rx}, {@code rz}). */
    public static long key(int rx, int rz) {
        return ((long) rx << 32) ^ (rz & 0xFFFF_FFFFL);
    }

    /** The site of region ({@code rx}, {@code rz}) in the world of {@code seed}, if it has one. */
    public static Optional<Site> in(long seed, int rx, int rz) {
        var random = SimRandom.seeded(seed ^ SALT).fork(key(rx, rz));
        if (!random.chance(SHARE)) {
            return Optional.empty();
        }
        int span = REGION - 2 * MARGIN;
        int x = rx * REGION + MARGIN + random.nextInt(span);
        int z = rz * REGION + MARGIN + random.nextInt(span);
        return Math.hypot(x, z) < FROM_ORIGIN ? Optional.empty() : Optional.of(new Site(rx, rz, x, z));
    }

    /** Every site within {@code radius} blocks of ({@code x}, {@code z}), nearest first. */
    public static List<Site> near(long seed, double x, double z, double radius) {
        var sites = new ArrayList<Site>();
        int fromX = Math.floorDiv((int) Math.floor(x - radius), REGION);
        int toX = Math.floorDiv((int) Math.ceil(x + radius), REGION);
        int fromZ = Math.floorDiv((int) Math.floor(z - radius), REGION);
        int toZ = Math.floorDiv((int) Math.ceil(z + radius), REGION);
        for (int rx = fromX; rx <= toX; rx++) {
            for (int rz = fromZ; rz <= toZ; rz++) {
                in(seed, rx, rz).filter(site -> site.distanceTo(x, z) <= radius).ifPresent(sites::add);
            }
        }
        sites.sort(java.util.Comparator.comparingDouble((Site site) -> site.distanceTo(x, z)).thenComparingLong(Site::key));
        return List.copyOf(sites);
    }
}
