package com.devscafe.citymustgrow.core.colony;

import java.util.Objects;

/**
 * Tunables of colonization. Distances in blocks, time in game days.
 *
 * @param enabled             colonization runs at all (off by default: nothing founds colonies yet)
 * @param isolationRadius     a root village is isolated if no other line's village is within this
 * @param rampStartGeneration first generation (0 = A) whose requirements grow, by one step per generation
 * @param lineageBudget       villages a line may have, at most
 * @param regionSize          side of a world region (a square of this many blocks)
 * @param regionBudget        villages of lines a region may hold, at most
 * @param maxChildren         colonies a village may found, at most
 * @param settlers            villagers a colony takes from its origin
 * @param originMinimum       villagers an origin keeps after sending the settlers
 * @param base                requirements of the generations before the ramp
 * @param step                what each generation from the ramp on adds
 * @param site                the site rules
 * @param spacing             blocks between candidate sites
 * @param minDistance         nearest a candidate may be to the origin
 * @param maxDistance         farthest a candidate may be from the origin (within the neighbour radius, so the network links)
 * @param maxCandidates       candidates tried before a search ends
 * @param composition         what the expedition carries besides its settlers
 * @param lossPermille        chance (in 1/1000) that an expedition meets disaster on the road
 * @param minLots             house lots the land must take before a colony is built (R2.32)
 * @param shiftRadius         how far the center may move to find them
 * @param shiftStep           blocks between the centers tried
 * @param returnAfterDays     days a colony with unfit land waits before its people go home
 * @param pace                limits on how fast the world fills (R2.39)
 */
public record ColonySettings(boolean enabled, int isolationRadius, int rampStartGeneration, int lineageBudget,
                             int regionSize, int regionBudget, int maxChildren, int settlers, int originMinimum,
                             Requirements base, Requirements step, SiteRules site, int spacing, int minDistance,
                             int maxDistance, int maxCandidates, Composition composition, int lossPermille,
                             int minLots, int shiftRadius, int shiftStep, int returnAfterDays, Pace pace) {

    /**
     * How fast colonies may appear (R2.39).
     *
     * @param maxColonies         colonies the world may hold, at most (0 = none)
     * @param minSpawnDistance    blocks a site must be from the world spawn
     * @param foundingCooldownDays days between two foundings of the same line
     * @param supportDays         days the origin feeds its new colony with priority (R2.35)
     */
    public record Pace(int maxColonies, int minSpawnDistance, int foundingCooldownDays, int supportDays) {

        public static final Pace DEFAULT = new Pace(32, 128, 3, 5);

        public Pace {
            if (maxColonies < 0 || minSpawnDistance < 0 || foundingCooldownDays < 0 || supportDays < 0) {
                throw new IllegalArgumentException("bad colonization pace");
            }
        }
    }

    public static final ColonySettings DEFAULT = new ColonySettings(false, 512, 2, 8, 1024, 4, 2, 4, 6,
            new Requirements(14, 50, 2, 6, 10), new Requirements(4, 5, 1, 2, 10), SiteRules.DEFAULT,
            32, 128, 480, 64, Composition.DEFAULT, 50, 4, 48, 8, 3, Pace.DEFAULT);

    /** The settings before the pace limits: the default pace. */
    public ColonySettings(boolean enabled, int isolationRadius, int rampStartGeneration, int lineageBudget,
                          int regionSize, int regionBudget, int maxChildren, int settlers, int originMinimum,
                          Requirements base, Requirements step, SiteRules site, int spacing, int minDistance,
                          int maxDistance, int maxCandidates, Composition composition, int lossPermille,
                          int minLots, int shiftRadius, int shiftStep, int returnAfterDays) {
        this(enabled, isolationRadius, rampStartGeneration, lineageBudget, regionSize, regionBudget, maxChildren,
                settlers, originMinimum, base, step, site, spacing, minDistance, maxDistance, maxCandidates,
                composition, lossPermille, minLots, shiftRadius, shiftStep, returnAfterDays, Pace.DEFAULT);
    }

    /** The settings before the foundation existed: defaults for the expedition and the building of colonies. */
    public ColonySettings(boolean enabled, int isolationRadius, int rampStartGeneration, int lineageBudget,
                          int regionSize, int regionBudget, int maxChildren, int settlers, int originMinimum,
                          Requirements base, Requirements step, SiteRules site, int spacing, int minDistance,
                          int maxDistance, int maxCandidates) {
        this(enabled, isolationRadius, rampStartGeneration, lineageBudget, regionSize, regionBudget, maxChildren,
                settlers, originMinimum, base, step, site, spacing, minDistance, maxDistance, maxCandidates,
                Composition.DEFAULT, 50, 4, 48, 8, 3, Pace.DEFAULT);
    }

    public ColonySettings {
        Objects.requireNonNull(composition, "composition");
        Objects.requireNonNull(pace, "pace");
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(step, "step");
        Objects.requireNonNull(site, "site");
        if (isolationRadius < 0 || rampStartGeneration < 0 || lineageBudget < 1 || regionSize < 1 || regionBudget < 1
                || maxChildren < 0 || settlers < 1 || originMinimum < 0 || spacing < 1 || minDistance < 0
                || maxDistance < minDistance || maxCandidates < 1 || lossPermille < 0 || lossPermille > 1000 || minLots < 1
                || shiftRadius < 0 || shiftStep < 1 || returnAfterDays < 0) {
            throw new IllegalArgumentException("bad colonization settings");
        }
    }

    /** What a village of {@code generation} needs: the base rules, raised once the ramp starts. */
    public Requirements requirements(int generation) {
        return generation < rampStartGeneration ? base : base.raised(step, generation - rampStartGeneration + 1);
    }

    public ColonySettings withEnabled(boolean on) {
        return new ColonySettings(on, isolationRadius, rampStartGeneration, lineageBudget, regionSize, regionBudget,
                maxChildren, settlers, originMinimum, base, step, site, spacing, minDistance, maxDistance,
                maxCandidates, composition, lossPermille, minLots, shiftRadius, shiftStep, returnAfterDays, pace);
    }

    public ColonySettings withPace(Pace limits) {
        return new ColonySettings(enabled, isolationRadius, rampStartGeneration, lineageBudget, regionSize, regionBudget,
                maxChildren, settlers, originMinimum, base, step, site, spacing, minDistance, maxDistance,
                maxCandidates, composition, lossPermille, minLots, shiftRadius, shiftStep, returnAfterDays, limits);
    }

    /** Villagers an expedition takes from its origin: the settlers and their guards. */
    public int people() {
        return settlers + composition.guards();
    }
}
