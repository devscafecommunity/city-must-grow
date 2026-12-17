package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StorageTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId LOG = ResourceId.parse("oak_log");
    private static final ResourceId WHEAT = ResourceId.parse("wheat");

    private final Village village = Village.found(new VillageId(new UUID(0, 3)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Celeiro", 1L, 0L);

    private Lot lot(ResourceId building, int x) {
        var lot = new Lot(building, new Position(x, 64, 20), 7, 7);
        village.plan().add(lot);
        return lot;
    }

    @Test
    void a_village_has_room_for_the_base_of_each_good() {
        assertThat(Storage.capacity(village)).isEqualTo(Storage.BASE);
        assertThat(village.stockpile().capacity(BREAD)).isEqualTo(Storage.BASE);
        assertThat(village.stockpile().room(BREAD)).isEqualTo(Storage.BASE);
    }

    @Test
    void the_town_hall_and_every_storehouse_add_room() {
        lot(VillageLevel.TOWN_HALL, 0);
        lot(Storage.STOREHOUSE, 10);
        lot(Storage.STOREHOUSE, 20);

        assertThat(Storage.capacity(village)).isEqualTo(Storage.BASE + Storage.TOWN_HALL + 2 * Storage.PER_STOREHOUSE);
        assertThat(village.stockpile().capacity(LOG)).isEqualTo(Storage.capacity(village));
    }

    @Test
    void a_storehouse_still_going_up_adds_nothing_yet() {
        var rising = lot(Storage.STOREHOUSE, 10);
        village.startConstruction(new Construction(rising, ResourceId.parse("citymustgrow:test"), 0));

        assertThat(Storage.capacity(village)).isEqualTo(Storage.BASE);

        village.finishConstruction();
        assertThat(Storage.capacity(village)).isEqualTo(Storage.BASE + Storage.PER_STOREHOUSE);
    }

    @Test
    void what_is_brought_is_stored_as_far_as_there_is_room() {
        assertThat(village.stockpile().store(BREAD, Storage.BASE - 4)).isEqualTo(Storage.BASE - 4);
        assertThat(village.stockpile().store(BREAD, 10)).isEqualTo(4);
        assertThat(village.stockpile().store(BREAD, 10)).isZero();
        assertThat(village.stockpile().amount(BREAD)).isEqualTo(Storage.BASE);
        // One good being full leaves the others their room.
        assertThat(village.stockpile().store(LOG, 10)).isEqualTo(10);
    }

    @Test
    void what_the_village_is_owed_is_never_turned_away() {
        village.stockpile().deposit(BREAD, Storage.BASE + 500);

        assertThat(village.stockpile().amount(BREAD)).isEqualTo(Storage.BASE + 500);
        assertThat(village.stockpile().room(BREAD)).isZero();
    }

    @Test
    void emeralds_have_no_limit() {
        assertThat(village.stockpile().store(Storage.MONEY, 1_000_000)).isEqualTo(1_000_000);
        assertThat(village.stockpile().capacity(Storage.MONEY)).isEqualTo(Stockpile.UNLIMITED);
    }

    @Test
    void goods_close_to_the_limit_press_for_a_storehouse() {
        village.stockpile().deposit(BREAD, Storage.BASE);
        village.stockpile().deposit(LOG, (Storage.BASE * Storage.NEARLY_FULL_PERCENT + 99) / 100);
        village.stockpile().deposit(WHEAT, Storage.BASE / 2);
        village.stockpile().deposit(Storage.MONEY, 1_000_000);

        assertThat(Storage.pressed(village)).isEqualTo(2);

        lot(Storage.STOREHOUSE, 10);
        assertThat(Storage.pressed(village)).isZero();
    }
}
