package com.devscafe.citymustgrow.core.bandit;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.power.Fighter;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The bandits' troops (decision bandidos-e-desvantagem §3.3): each is a persona of the data pack
 * ({@code persona/bandit/<name>.json}), a tier, the landscapes it haunts and the fighter its persona
 * makes (its health, armour points and the blow of its weapon), for the odds' typical band.
 */
public enum BanditKind {
    LOOTER("looter", 1, EnumSet.allOf(Landscape.class), new Fighter(16, 4, 4, 1)),
    FOREST_BANDIT("forest_bandit", 2, EnumSet.of(Landscape.FOREST, Landscape.TAIGA, Landscape.JUNGLE, Landscape.CHERRY,
            Landscape.SWAMP, Landscape.PLAINS), new Fighter(20, 6, 6, 1)),
    DESERT_RAIDER("desert_raider", 2, EnumSet.of(Landscape.DESERT, Landscape.SAVANNA, Landscape.BADLANDS),
            new Fighter(20, 6, 6, 1)),
    MOUNTAIN_BANDIT("mountain_bandit", 3, EnumSet.of(Landscape.MOUNTAIN, Landscape.SNOWY, Landscape.TAIGA, Landscape.BADLANDS),
            new Fighter(24, 9, 9, 1)),
    SEA_RAIDER("sea_raider", 3, EnumSet.of(Landscape.COAST), new Fighter(24, 7, 9, 1)),
    /** The hideout's chief: found only there. */
    CHIEF("chief", 4, EnumSet.noneOf(Landscape.class), new Fighter(36, 12, 6, 1));

    private final String name;
    private final int tier;
    private final Set<Landscape> haunts;
    private final Fighter fighter;

    BanditKind(String name, int tier, Set<Landscape> haunts, Fighter fighter) {
        this.name = name;
        this.tier = tier;
        this.haunts = Set.copyOf(haunts);
        this.fighter = fighter;
    }

    /** Its persona: {@code citymustgrow:bandit/<name>}. */
    public ResourceId persona() {
        return ResourceId.of("citymustgrow", "bandit/" + name);
    }

    public int tier() {
        return tier;
    }

    public boolean haunts(Landscape landscape) {
        return haunts.contains(landscape);
    }

    public Fighter fighter() {
        return fighter;
    }

    /** The troops of {@code landscape} other than the looters (who are everywhere) and the chief, in tier order. */
    public static List<BanditKind> local(Landscape landscape) {
        return java.util.Arrays.stream(values()).filter(kind -> kind != LOOTER && kind.haunts(landscape)).toList();
    }
}
