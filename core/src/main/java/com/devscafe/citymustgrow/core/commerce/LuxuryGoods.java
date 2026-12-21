package com.devscafe.citymustgrow.core.commerce;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The table of goods of no use but their worth (decision comercios §3), by item. Every landscape
 * makes one or two and wants the rest, so a trader always has somewhere to buy cheap and somewhere
 * to sell dear. Their prices are the market's ({@code price/goods.json}).
 */
public final class LuxuryGoods {

    /** A villager of a good's landscape makes this many a day: a village of twenty, two. */
    public static final double PER_VILLAGER = 0.1;
    /** A village keeps at most this many of each good it makes. */
    public static final long CAP = 96;

    public static final LuxuryGoods NONE = new LuxuryGoods(List.of());

    /** The goods the mod ships, and where each is made. */
    public static final LuxuryGoods STANDARD = new LuxuryGoods(List.of(
            good("silk", Landscape.JUNGLE, Landscape.CHERRY),
            good("spices", Landscape.DESERT, Landscape.SAVANNA),
            good("indigo", Landscape.SWAMP, Landscape.JUNGLE),
            good("wine", Landscape.PLAINS, Landscape.FOREST),
            good("salt", Landscape.COAST, Landscape.BADLANDS),
            good("furs", Landscape.TAIGA, Landscape.SNOWY),
            good("jewelry", Landscape.MOUNTAIN, Landscape.BADLANDS),
            good("incense", Landscape.DESERT, Landscape.SWAMP),
            good("porcelain", Landscape.CHERRY, Landscape.MOUNTAIN),
            good("amber", Landscape.COAST, Landscape.TAIGA)));

    private final TreeMap<ResourceId, LuxuryGood> goods = new TreeMap<>();

    public LuxuryGoods(Collection<LuxuryGood> entries) {
        entries.forEach(good -> goods.put(good.item(), good));
    }

    private static LuxuryGood good(String name, Landscape first, Landscape... more) {
        return new LuxuryGood(ResourceId.of("citymustgrow", name), EnumSet.of(first, more), PER_VILLAGER, CAP);
    }

    /** Every good, by item id. */
    public List<LuxuryGood> goods() {
        return List.copyOf(goods.values());
    }

    public Optional<LuxuryGood> find(ResourceId item) {
        return Optional.ofNullable(goods.get(item));
    }

    /** The goods the villages of {@code landscape} make. */
    public List<LuxuryGood> madeIn(Landscape landscape) {
        return goods.values().stream().filter(good -> good.madeIn(landscape)).toList();
    }

    /** The goods the villages of {@code landscape} do not make, and so want. */
    public List<LuxuryGood> wantedIn(Landscape landscape) {
        return goods.values().stream().filter(good -> !good.madeIn(landscape)).toList();
    }

    /** Whether {@code item} is a good the villages of {@code landscape} make (a sale there is no trade run). */
    public boolean isFrom(ResourceId item, Landscape landscape) {
        return find(item).filter(good -> good.madeIn(landscape)).isPresent();
    }
}
