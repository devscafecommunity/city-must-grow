package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.Lamps.Style;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LampsTest {

    private static final ResourceId OAK = ResourceId.parse("oak_log");
    private static final ResourceId COAL = ResourceId.parse("coal");
    private static final ResourceId TORCH = ResourceId.parse("torch");
    private static final ResourceId IRON = ResourceId.parse("iron_ingot");

    private static Stockpile stock(Object... items) {
        var stock = new Stockpile();
        for (int i = 0; i < items.length; i += 2) {
            stock.deposit((ResourceId) items[i], ((Number) items[i + 1]).longValue());
        }
        return stock;
    }

    @Test
    void lamps_grow_prettier_with_the_village() {
        assertThat(Lamps.styleFor(VillageLevel.VILLAGE)).isEqualTo(Style.TORCH_POST);
        assertThat(Lamps.styleFor(VillageLevel.TOWN)).isEqualTo(Style.LANTERN_POST);
        assertThat(Lamps.styleFor(VillageLevel.WALLED_TOWN)).isEqualTo(Style.TALL_LANTERN);
        assertThat(Lamps.styleFor(VillageLevel.CAPITAL)).isEqualTo(Style.TALL_LANTERN);
    }

    @Test
    void a_torch_post_takes_a_log_and_a_torch_or_coal() {
        assertThat(Lamps.cost(Style.TORCH_POST, stock(OAK, 1, TORCH, 1))).contains(Map.of(OAK, 1L, TORCH, 1L));
        assertThat(Lamps.cost(Style.TORCH_POST, stock(OAK, 1, COAL, 1))).contains(Map.of(OAK, 1L, COAL, 1L));
        assertThat(Lamps.cost(Style.TORCH_POST, stock(OAK, 1))).isEmpty();
        assertThat(Lamps.cost(Style.TORCH_POST, stock(COAL, 5))).isEmpty();
    }

    @Test
    void a_lantern_also_takes_iron_and_a_village_short_of_it_lights_with_torches() {
        var noIron = stock(OAK, 2, COAL, 2);
        var withIron = stock(OAK, 2, COAL, 2, IRON, 1);

        assertThat(Lamps.cost(Style.LANTERN_POST, noIron)).isEmpty();
        assertThat(Lamps.affordable(VillageLevel.WALLED_TOWN, noIron)).contains(Style.TORCH_POST);
        assertThat(Lamps.affordable(VillageLevel.WALLED_TOWN, withIron)).contains(Style.TALL_LANTERN);
        assertThat(Lamps.affordable(VillageLevel.TOWN, withIron)).contains(Style.LANTERN_POST);
        assertThat(Lamps.affordable(VillageLevel.VILLAGE, withIron)).contains(Style.TORCH_POST);
        assertThat(Lamps.affordable(VillageLevel.TOWN, stock(COAL, 2))).isEmpty();
    }

    @Test
    void paying_takes_exactly_the_bill_or_nothing() {
        var stock = stock(OAK, 2, COAL, 2, IRON, 1);

        assertThat(Lamps.pay(Style.LANTERN_POST, stock)).isTrue();
        assertThat(stock.amount(OAK)).isEqualTo(1);
        assertThat(stock.amount(COAL)).isEqualTo(1);
        assertThat(stock.amount(IRON)).isZero();
        assertThat(Lamps.pay(Style.LANTERN_POST, stock)).isFalse();
        assertThat(stock.amount(OAK)).isEqualTo(1);
    }

    @Test
    void the_spotter_marks_a_few_at_a_time_and_never_floods_the_village() {
        assertThat(Lamps.marksMore(0, 0, VillageLevel.VILLAGE)).isTrue();
        assertThat(Lamps.marksMore(Lamps.MOST_PENDING, 0, VillageLevel.VILLAGE)).isFalse();
        assertThat(Lamps.marksMore(0, Lamps.most(VillageLevel.VILLAGE), VillageLevel.VILLAGE)).isFalse();
        assertThat(Lamps.most(VillageLevel.CITY)).isGreaterThan(Lamps.most(VillageLevel.VILLAGE));
    }

    @Test
    void a_hamlet_puts_up_no_lamps_while_it_saves_for_its_town_hall() {
        assertThat(Lamps.most(VillageLevel.HAMLET)).isZero();
        assertThat(Lamps.marksMore(0, 0, VillageLevel.HAMLET)).isFalse();
    }
}
