package com.devscafe.citymustgrow.core.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.troop.Culture;
import com.devscafe.citymustgrow.core.defense.troop.Troop;
import com.devscafe.citymustgrow.core.defense.troop.TroopTree;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Who sits in a tavern for hire this week (decision tavernas-e-mercenarios §4), as Mount &amp;
 * Blade's taverns hold a band or two of mercenaries: {@link #BANDS} bands, the first of the
 * village's own culture, the second from a culture of elsewhere, the third of either. Each band is
 * soldiers of one troop of that culture's tree, of a tier from {@link #LOWEST_TIER} up to what the
 * village's level allows (a richer town draws better swords, never the cultures' elites of the top
 * tier), the fewer the better they are.
 *
 * <p>Drawn from the world's seed, the village and the week alone: the same tavern shows the same
 * bands all week to every player, and others the next.
 */
public final class TavernRoster {

    /** Bands in a tavern each week. */
    public static final int BANDS = 3;
    /** Tavern bands are drilled men: never fresh recruits. */
    public static final int LOWEST_TIER = 2;
    /** The best a tavern ever offers: the tier under the cultures' elites. */
    public static final int HIGHEST_TIER = Troop.MAX_TIER - 1;
    /** How many soldiers a band of each tier has: at least, and at most. */
    private static final int[] FEWEST = {0, 4, 3, 2, 2, 1, 1};
    private static final int[] MOST = {0, 6, 5, 4, 3, 2, 1};
    private static final long ROSTER = 0x524F5354L;

    private TavernRoster() {
    }

    /** The highest tier a tavern of a village of {@code level} offers. */
    public static int highestTier(int level) {
        return Math.clamp(level, LOWEST_TIER, HIGHEST_TIER);
    }

    /**
     * This week's bands in the tavern of {@code village} (of culture {@code home}, at {@code level}):
     * none if the tree has no troops to hire.
     */
    public static List<MercenaryBand> bands(TroopTree tree, Optional<Culture> home, int level, long worldSeed,
                                            VillageId village, long week) {
        var cultures = tree.cultures().stream().sorted(Comparator.comparing(culture -> culture.id().toString())).toList();
        if (cultures.isEmpty()) {
            return List.of();
        }
        var random = random(worldSeed, village, week);
        var own = home.map(Culture::id).orElse(cultures.getFirst().id());
        var foreign = cultures.stream().map(Culture::id).filter(id -> !id.equals(own)).toList();
        var bands = new ArrayList<MercenaryBand>();
        for (int index = 0; index < BANDS; index++) {
            var culture = cultureOf(index, own, foreign, random);
            pick(tree, culture, highestTier(level), random)
                    .map(troop -> new MercenaryBand(bands.size(), troop.id(), troop.tier(),
                            FEWEST[troop.tier()] + random.nextInt(MOST[troop.tier()] - FEWEST[troop.tier()] + 1)))
                    .ifPresent(bands::add);
        }
        return List.copyOf(bands);
    }

    /** The band's culture: the village's first, one of elsewhere second, either after. */
    private static ResourceId cultureOf(int index, ResourceId own, List<ResourceId> foreign, SimRandom random) {
        boolean abroad = !foreign.isEmpty() && (index == 1 || (index > 1 && random.nextInt(2) == 0));
        return abroad ? foreign.get(random.nextInt(foreign.size())) : own;
    }

    /** One troop of the culture within the tiers a tavern offers, drawn evenly. */
    private static Optional<Troop> pick(TroopTree tree, ResourceId culture, int highest, SimRandom random) {
        var troops = tree.of(culture).stream()
                .filter(troop -> troop.tier() >= LOWEST_TIER && troop.tier() <= highest)
                .sorted(Comparator.comparing(troop -> troop.id().toString()))
                .toList();
        return troops.isEmpty() ? Optional.empty() : Optional.of(troops.get(random.nextInt(troops.size())));
    }

    /** The stream a week of a tavern draws from. */
    static SimRandom random(long worldSeed, VillageId village, long week) {
        return SimRandom.seeded(worldSeed ^ ROSTER).fork(village.value().getMostSignificantBits())
                .fork(village.value().getLeastSignificantBits()).fork(week);
    }
}
