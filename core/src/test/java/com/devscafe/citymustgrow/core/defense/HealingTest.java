package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.List;
import java.util.UUID;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

class HealingTest {

    private static final Healing HEALING = Healing.defaults();
    private static final Position RALLY = new Position(0, 64, 0);
    private static final UUID GUARD = new UUID(0, 1);
    private static final UUID VILLAGER = new UUID(0, 2);

    private static Healing.Wounded guard(int percent, int x) {
        return new Healing.Wounded(GUARD, new Position(x, 64, 0), percent, Healing.Kind.GUARD);
    }

    private static Healing.Wounded villager(int percent, int x) {
        return new Healing.Wounded(VILLAGER, new Position(x, 64, 0), percent, Healing.Kind.CIVILIAN);
    }

    @Test
    void the_worst_hurt_goes_first_and_guards_before_villagers_on_a_tie() {
        var order = HEALING.decide(RALLY, List.of(villager(50, 1), guard(50, 2), villager(80, 1)), List.of(), false, RALLY, 0, true);

        assertThat(order).isEqualTo(new Healing.Order.Heal(GUARD));
    }

    @Test
    void it_walks_to_the_wounded_who_is_out_of_reach() {
        var order = HEALING.decide(RALLY, List.of(villager(40, 20)), List.of(), false, RALLY, 0, true);

        assertThat(order).isEqualTo(new Healing.Order.Go(new Position(20, 64, 0), VILLAGER));
    }

    @Test
    void it_does_not_approach_a_wounded_with_a_threat_beside_them() {
        var order = HEALING.decide(RALLY, List.of(villager(40, 2)), List.of(new Position(6, 64, 0)), false, RALLY, 0, true);

        assertThat(order).isEqualTo(new Healing.Order.Rest(Healing.Reason.UNSAFE));
    }

    @Test
    void a_safe_one_is_healed_even_if_a_worse_one_is_in_danger() {
        var wounded = List.of(new Healing.Wounded(GUARD, new Position(30, 64, 0), 10, Healing.Kind.GUARD), villager(60, 1));
        var order = HEALING.decide(RALLY, wounded, List.of(new Position(30, 64, 3)), false, RALLY, 0, true);

        assertThat(order).isEqualTo(new Healing.Order.Heal(VILLAGER));
    }

    @Test
    void under_alarm_it_never_leaves_the_rally_point() {
        var far = HEALING.decide(new Position(30, 64, 0), List.of(villager(40, 1)), List.of(), true, RALLY, 0, true);
        assertThat(far).isEqualTo(new Healing.Order.Go(RALLY, new UUID(0, 0)));

        var outside = HEALING.decide(RALLY, List.of(villager(40, 25)), List.of(), true, RALLY, 0, true);
        assertThat(outside).isEqualTo(new Healing.Order.Rest(Healing.Reason.ALARM_HOLD));

        var near = HEALING.decide(RALLY, List.of(villager(40, 2)), List.of(), true, RALLY, 0, true);
        assertThat(near).isEqualTo(new Healing.Order.Heal(VILLAGER));
    }

    @Test
    void without_material_or_during_cooldown_it_waits() {
        assertThat(HEALING.decide(RALLY, List.of(villager(40, 1)), List.of(), false, RALLY, 0, false))
                .isEqualTo(new Healing.Order.Rest(Healing.Reason.NO_MATERIAL));
        assertThat(HEALING.decide(RALLY, List.of(villager(40, 1)), List.of(), false, RALLY, 30, true))
                .isEqualTo(new Healing.Order.Rest(Healing.Reason.COOLDOWN));
        assertThat(HEALING.decide(RALLY, List.of(villager(95, 1)), List.of(), false, RALLY, 0, true))
                .isEqualTo(new Healing.Order.Rest(Healing.Reason.NOBODY_HURT));
    }

    @Test
    void paying_takes_the_ingredient_and_names_what_is_missing() {
        var stock = new Stockpile();
        assertThat(HEALING.charge(stock)).isFalse();
        assertThat(HEALING.missing(stock)).contains(Healing.GLISTERING_MELON);
        stock.deposit(Healing.GLISTERING_MELON, 2);

        assertThat(HEALING.charge(stock)).isTrue();
        assertThat(stock.amount(Healing.GLISTERING_MELON)).isEqualTo(1);
    }

    @Property
    void the_stock_never_goes_negative(@ForAll @IntRange(min = 0, max = 20) int stocked,
                                       @ForAll @IntRange(min = 0, max = 60) int heals) {
        var stock = new Stockpile();
        stock.deposit(Healing.GLISTERING_MELON, stocked);
        int done = 0;
        for (int i = 0; i < heals; i++) {
            done += HEALING.charge(stock) ? 1 : 0;
        }

        assertThat(stock.amount(Healing.GLISTERING_MELON)).isGreaterThanOrEqualTo(0);
        assertThat(done).isEqualTo(Math.min(stocked, heals));
    }
}
