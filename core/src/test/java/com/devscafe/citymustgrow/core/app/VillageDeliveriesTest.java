package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Recipe;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageDeliveriesTest {

    private static final ResourceId JOB = ResourceId.parse("citymustgrow:woodcutter");

    @Test
    void a_delivery_fills_the_stockpile_and_the_ledger_and_is_saved() {
        var repository = new InMemoryVillageRepository();
        var village = Village.found(new VillageId(new UUID(0, 1)), VillageSite.at(Position.ORIGIN, Landscape.FOREST),
                "Bosque", 1L, 0L);

        VillageDeliveries.forJob(village, JOB, repository)
                .accept(Map.of(ResourceId.parse("oak_log"), 3, ResourceId.parse("birch_log"), 2));

        assertThat(village.stockpile().amount(ResourceId.parse("oak_log"))).isEqualTo(3);
        assertThat(village.stockpile().amount(ResourceId.parse("birch_log"))).isEqualTo(2);
        assertThat(village.workLedger().delivered(JOB)).isEqualTo(5);
        assertThat(repository.find(village.id())).containsSame(village);
    }

    @Test
    void recipes_turn_raw_goods_into_finished_ones_and_the_ledger_counts_what_was_made() {
        var repository = new InMemoryVillageRepository();
        var village = Village.found(new VillageId(new UUID(0, 2)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Campo", 1L, 0L);
        var farmer = ResourceId.parse("farmer");
        var deliver = VillageDeliveries.forJob(village, farmer, repository, List.of(Recipe.BREAD));

        deliver.accept(Map.of(ResourceId.parse("wheat"), 4, ResourceId.parse("carrot"), 2));
        deliver.accept(Map.of(ResourceId.parse("wheat"), 2));

        assertThat(village.stockpile().amount(ResourceId.parse("bread"))).isEqualTo(2);
        assertThat(village.stockpile().amount(ResourceId.parse("wheat"))).isZero();
        assertThat(village.stockpile().amount(ResourceId.parse("carrot"))).isEqualTo(2);
        assertThat(village.workLedger().delivered(farmer)).isEqualTo(4); // 2 carrots + 2 bread
    }
}
