package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MarketDemandTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId CARROT = ResourceId.parse("carrot");
    private static final ResourceId COBBLE = ResourceId.parse("cobblestone");
    private static final ResourceId OAK = ResourceId.parse("oak_log");
    private static final ResourceId LOGS = ResourceId.parse("logs");
    private static final Diet DIET = new Diet(Map.of(BREAD, 5, CARROT, 3), 6);

    private static Village village(int population) {
        var village = Village.found(new VillageId(new UUID(0, 3)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Procura", 1L, 0L);
        village.growPopulation(population);
        return village;
    }

    @Test
    void the_building_it_cannot_afford_yet_is_wanted_item_by_item_and_by_tag() {
        var wanted = Map.<MaterialKey, Long>of(new MaterialKey.Item(COBBLE), 72L, new MaterialKey.Tag(LOGS), 40L);

        assertThat(MarketDemand.of(village(4), COBBLE, wanted, DIET, (group, item) -> false)).isEqualTo(72);
        assertThat(MarketDemand.of(village(4), OAK, wanted, DIET, (group, item) -> group.equals(LOGS) && item.equals(OAK)))
                .isEqualTo(40);
        assertThat(MarketDemand.of(village(4), COBBLE, Map.of(), DIET, (group, item) -> false)).isZero();
    }

    @Test
    void each_food_is_wanted_for_its_share_of_three_days_of_eating() {
        // 10 villagers × 6 points × 3 days = 180 points, shared by 2 foods: 90 points each.
        assertThat(MarketDemand.of(village(10), BREAD, Map.of(), DIET, (group, item) -> false)).isEqualTo(18);
        assertThat(MarketDemand.of(village(10), CARROT, Map.of(), DIET, (group, item) -> false)).isEqualTo(30);
        assertThat(MarketDemand.of(village(10), COBBLE, Map.of(), DIET, (group, item) -> false)).isZero();
    }

    @Test
    void a_wanted_good_is_dearer_at_the_same_stock() {
        var good = new TradeGood(COBBLE, 0.05, 64, 0);

        assertThat(good.curve(4, 72).unitPrice(64)).isGreaterThan(good.curve(4, 0).unitPrice(64));
    }
}
