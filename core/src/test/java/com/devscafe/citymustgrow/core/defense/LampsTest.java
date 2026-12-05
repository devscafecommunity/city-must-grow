package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.Lamps.Style;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageTier;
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
        assertThat(Lamps.styleFor(VillageTier.HAMLET)).isEqualTo(Style.TORCH_POST);
        assertThat(Lamps.styleFor(VillageTier.VILLAGE)).isEqualTo(Style.LANTERN_POST);
        assertThat(Lamps.styleFor(VillageTier.TOWN)).isEqualTo(Style.TALL_LANTERN);
        assertThat(Lamps.styleFor(VillageTier.CITY)).isEqualTo(Style.TALL_LANTERN);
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
        assertThat(Lamps.affordable(VillageTier.TOWN, noIron)).contains(Style.TORCH_POST);
        assertThat(Lamps.affordable(VillageTier.TOWN, withIron)).contains(Style.TALL_LANTERN);
        assertThat(Lamps.affordable(VillageTier.HAMLET, withIron)).contains(Style.TORCH_POST);
        assertThat(Lamps.affordable(VillageTier.VILLAGE, stock(COAL, 2))).isEmpty();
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
        assertThat(Lamps.marksMore(0, 0, VillageTier.HAMLET)).isTrue();
        assertThat(Lamps.marksMore(Lamps.MOST_PENDING, 0, VillageTier.HAMLET)).isFalse();
        assertThat(Lamps.marksMore(0, Lamps.most(VillageTier.HAMLET), VillageTier.HAMLET)).isFalse();
        assertThat(Lamps.most(VillageTier.CITY)).isGreaterThan(Lamps.most(VillageTier.HAMLET));
    }
}
