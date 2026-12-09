package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class KingdomsTest {

    private final InMemoryVillageRepository villages = new InMemoryVillageRepository();
    private final ColonyBook book = new ColonyBook();
    private final Village mother = village(1, "Mãe");
    private final Village colony = village(2, "Colónia");
    private final Village hermit = village(3, "Ermo");

    private Village village(int number, String name) {
        var village = Village.found(new VillageId(new UUID(7, number)),
                VillageSite.at(new Position(number * 200, 64, 0), Landscape.PLAINS), name, 1L, 0L);
        villages.save(village);
        return village;
    }

    private static List<String> chronicle(Village village) {
        return village.life().chronicle().entries().stream().map(Chronicle.Entry::key).toList();
    }

    @Test
    void the_first_of_a_line_to_become_a_capital_is_crowned_and_the_others_are_of_its_kingdom() {
        book.enroll(mother.id());
        book.adopt(colony.id(), mother.id());
        colony.raiseLevel(VillageLevel.CITY);

        assertThat(Kingdoms.crown(colony, villages, book)).isEmpty();
        assertThat(book.capitalOf(mother.id())).isEmpty();
        assertThat(Kingdoms.size(mother, villages, book)).isZero();

        colony.raiseLevel(VillageLevel.CAPITAL);
        assertThat(Kingdoms.crown(colony, villages, book)).hasValueSatisfying(others ->
                assertThat(others).extracting(Village::id).containsExactly(mother.id()));

        assertThat(book.capitalOf(mother.id())).contains(colony.id());
        assertThat(book.capitalOf(colony.id())).contains(colony.id());
        assertThat(book.capitalOf(hermit.id())).isEmpty();
        assertThat(Kingdoms.size(mother, villages, book)).isEqualTo(2);
        assertThat(chronicle(colony)).contains(VillageProgress.CROWNED);
        assertThat(chronicle(mother)).contains(VillageProgress.JOINED_KINGDOM);
        assertThat(colony.life().chronicle().entries().getLast().amount()).isEqualTo(2);

        // The crown is kept: the mother village, a capital later, is of the colony's kingdom still.
        mother.raiseLevel(VillageLevel.CAPITAL);
        assertThat(Kingdoms.crown(mother, villages, book)).isEmpty();
        assertThat(Kingdoms.crown(colony, villages, book)).isEmpty();
        assertThat(book.capitalOf(mother.id())).contains(colony.id());
    }

    @Test
    void a_village_of_no_line_is_a_kingdom_of_one() {
        hermit.raiseLevel(VillageLevel.CAPITAL);

        assertThat(Kingdoms.crown(hermit, villages, book)).hasValueSatisfying(others -> assertThat(others).isEmpty());

        assertThat(book.capitalOf(hermit.id())).contains(hermit.id());
        assertThat(book.line(book.lineOf(hermit.id()))).containsExactly(hermit.id());
        assertThat(Kingdoms.size(hermit, villages, book)).isEqualTo(1);
        assertThat(hermit.life().chronicle().entries().getLast().amount()).isEqualTo(1);
    }

    @Test
    void a_kingdom_whose_capital_is_gone_may_crown_another_and_the_crown_is_saved() {
        book.enroll(mother.id());
        book.adopt(colony.id(), mother.id());
        colony.raiseLevel(VillageLevel.CAPITAL);
        mother.raiseLevel(VillageLevel.CAPITAL);
        Kingdoms.crown(colony, villages, book);

        assertThat(ColonyBook.restore(book.state()).capitalOf(mother.id())).contains(colony.id());
        assertThat(ColonyBook.restore(book.state()).state()).isEqualTo(book.state());

        book.forget(colony.id());
        assertThat(book.capitalOf(mother.id())).isEmpty();
        assertThat(Kingdoms.crown(mother, villages, book)).isPresent();
        assertThat(book.capitalOf(mother.id())).contains(mother.id());

        book.uncrownAllBut(List.of(hermit.id()));
        assertThat(book.capitalOf(mother.id())).isEmpty();
    }

    @Test
    void a_village_looks_out_to_its_colonies_and_to_the_villages_a_road_joins_it_to() {
        var network = new VillageNetwork();
        network.colonies().enroll(mother.id());
        network.colonies().adopt(colony.id(), mother.id());
        var road = new Road(List.of(new RoadPoint(0, 0), new RoadPoint(10, 10)));

        assertThat(network.allies(mother.id())).containsExactly(colony.id());
        assertThat(network.linked(mother.id())).isEmpty();
        assertThat(network.allies(colony.id())).isEmpty();

        network.addRoad(Link.between(mother.id(), colony.id()), road);
        network.addRoad(Link.between(mother.id(), hermit.id()), road);

        assertThat(network.colonies().coloniesOf(mother.id())).containsExactly(colony.id());
        assertThat(network.linked(mother.id())).containsExactlyInAnyOrder(colony.id(), hermit.id());
        // The colony the road goes to is counted once.
        assertThat(network.allies(mother.id())).hasSize(2);
        assertThat(network.allies(hermit.id())).containsExactly(mother.id());
    }
}
