package com.devscafe.citymustgrow.common.map;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillagePlacesTest {

    private static Lot lot(String building, int x, int z, int side) {
        return new Lot(ResourceId.parse(building), new Position(x, 64, z), side, side);
    }

    private static Village village() {
        return Village.found(new VillageId(new UUID(7, 7)), VillageSite.at(new Position(100, 65, 200), Landscape.PLAINS),
                "Pedra Alta", 1L, 0L);
    }

    @Test
    void aVillagesCenterAndEveryStandingPlaceAreMarkedAtTheMiddleOfTheirLots() {
        var village = village();
        village.plan().add(lot("citymustgrow:town_hall", 94, 194, 13));
        village.plan().add(lot("citymustgrow:chapel", 120, 180, 9));
        village.plan().add(lot("citymustgrow:archer_tower", 60, 230, 5));
        village.plan().add(lot("citymustgrow:forge_2", 130, 230, 7));
        village.plan().add(lot("citymustgrow:well", 80, 170, 5));
        village.plan().add(lot("citymustgrow:house", 140, 200, 7));
        // A plot set aside and a market still going up are no places yet.
        village.plan().add(new Lot(Plots.of(ResourceId.parse("citymustgrow:storehouse")), new Position(60, 64, 160), 11, 11));
        var market = lot("citymustgrow:market", 150, 150, 11);
        village.plan().add(market);
        village.startConstruction(new Construction(market, ResourceId.parse("citymustgrow:generated/market"), 0));

        var places = VillagePlaces.of(village);

        assertThat(places).extracting(KingdomMap.Party::kind).containsExactly("place/center", "place/church", "place/guard",
                "place/forge", "place/well");
        assertThat(places.getFirst()).isEqualTo(new KingdomMap.Party("place/center", "Pedra Alta", 100, 200, "town_hall"));
        assertThat(places.get(1)).isEqualTo(new KingdomMap.Party("place/church", "Pedra Alta", 124, 184, "chapel"));
        assertThat(places).allMatch(place -> place.name().equals("Pedra Alta"));
    }

    @Test
    void aSeatStandingApartFromTheCenterIsAPlaceOfItsOwn() {
        var village = village();
        village.plan().add(lot("citymustgrow:manor", 40, 40, 21));

        var places = VillagePlaces.of(village);

        assertThat(places).extracting(KingdomMap.Party::kind).containsExactly("place/center", "place/seat");
        assertThat(places.getFirst().detail()).isEqualTo("manor");
        assertThat(places.get(1)).isEqualTo(new KingdomMap.Party("place/seat", "Pedra Alta", 50, 50, "manor"));
    }

    @Test
    void aVillageWithNoSeatStillHasItsCenter() {
        var places = VillagePlaces.of(village());

        assertThat(places).containsExactly(new KingdomMap.Party("place/center", "Pedra Alta", 100, 200, ""));
    }

    @Test
    void everyKindOfPlaceIsInTheTable() {
        assertThat(VillagePlaces.KINDS.values()).containsOnly("place/seat", "place/guard", "place/church", "place/tavern",
                "place/market", "place/well", "place/storehouse", "place/forge");
        assertThat(VillagePlaces.kind(ResourceId.parse("citymustgrow:inn_3"))).contains("place/tavern");
        assertThat(VillagePlaces.kind(ResourceId.parse("citymustgrow:farm"))).isEmpty();
    }
}
