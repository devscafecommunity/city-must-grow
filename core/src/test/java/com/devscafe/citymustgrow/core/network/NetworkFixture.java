package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Villages on a line and the default economy, for network tests. */
public final class NetworkFixture {

    public static final ResourceId BREAD = ResourceId.parse("bread");
    public static final ResourceId CARROT = ResourceId.parse("carrot");
    public static final ResourceId LOG = ResourceId.parse("oak_log");
    public static final ResourceId COBBLE = ResourceId.parse("cobblestone");
    public static final ResourceId DIAMOND = ResourceId.parse("diamond");
    public static final Economy ECONOMY = DefaultEconomy.create();
    public static final NetworkSettings SETTINGS = NetworkSettings.defaults();

    private NetworkFixture() {
    }

    /** A village at {@code (x, 64, 0)} with {@code population} villagers and the given goods. */
    public static Village village(long idBits, int x, int population, Map<ResourceId, Long> goods) {
        var village = Village.found(new VillageId(new UUID(7, idBits)),
                VillageSite.at(new Position(x, 64, 0), Landscape.PLAINS), "V" + idBits, 42L, 0L);
        village.growPopulation(population);
        village.updateHomes(population + 10);
        goods.forEach(village.stockpile()::deposit);
        return village;
    }

    public static TradeNeeds needs() {
        return TradeNeeds.of(ECONOMY, SETTINGS);
    }

    public static TreeMap<VillageId, Village> byId(List<Village> villages) {
        var map = new TreeMap<VillageId, Village>();
        villages.forEach(village -> map.put(village.id(), village));
        return map;
    }

    /** A store that keeps the network in memory and counts the changes. */
    public static NetworkStore store(VillageNetwork network) {
        return new NetworkStore() {
            @Override
            public VillageNetwork network() {
                return network;
            }

            @Override
            public void changed() {
                // nothing to persist in memory
            }
        };
    }

    /** Every unit of every good held by the villages or carried by caravans. */
    public static Map<ResourceId, Long> totalGoods(List<Village> villages, VillageNetwork network) {
        var total = new TreeMap<ResourceId, Long>();
        villages.forEach(village -> village.stockpile().snapshot().forEach((good, n) -> total.merge(good, n, Long::sum)));
        network.caravans().forEach(caravan -> caravan.goods().forEach((good, n) -> total.merge(good, n, Long::sum)));
        return total;
    }
}
