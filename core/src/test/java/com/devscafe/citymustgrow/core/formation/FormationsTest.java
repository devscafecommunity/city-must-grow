package com.devscafe.citymustgrow.core.formation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Orders given to a group, Mount &amp; Blade's way: each changes one thing of what each class of troops does. */
class FormationsTest {

    private static final Ground HERE = new Ground(new Point(0, 64, 0), 0);
    private static final Ground THERE = new Ground(new Point(30, 70, -12), 90);

    @Test
    void troops_start_following_in_line_shooting_at_will_and_riding() {
        for (var troopClass : TroopClass.values()) {
            var stance = Formations.NEW.of(troopClass);
            assertThat(stance).isEqualTo(Stance.DEFAULT);
            assertThat(stance.standing()).containsExactly(Order.FOLLOW, Order.LINE, Order.FIRE_AT_WILL, Order.MOUNT);
        }
    }

    @Test
    void hold_this_position_holds_where_the_player_stands_facing_where_they_look() {
        var held = Formations.NEW.order(Group.ALL, Order.HOLD, THERE);
        for (var troopClass : TroopClass.values()) {
            assertThat(held.of(troopClass).movement()).isEqualTo(Movement.HOLD);
            assertThat(held.of(troopClass).held()).contains(THERE);
        }
    }

    @Test
    void an_order_to_one_group_leaves_the_others_as_they_were() {
        var formations = Formations.NEW.order(Group.RANGED, Order.HOLD_FIRE, HERE).order(Group.INFANTRY, Order.SHIELD_WALL, HERE);
        assertThat(formations.of(TroopClass.RANGED).fireAtWill()).isFalse();
        assertThat(formations.of(TroopClass.RANGED).shape()).isEqualTo(Shape.LINE);
        assertThat(formations.of(TroopClass.INFANTRY).shape()).isEqualTo(Shape.SHIELD_WALL);
        assertThat(formations.of(TroopClass.INFANTRY).fireAtWill()).isTrue();
        assertThat(formations.of(TroopClass.CAVALRY)).isEqualTo(Stance.DEFAULT);
    }

    @Test
    void follow_me_and_charge_forget_the_place_held() {
        var held = Formations.NEW.order(Group.CAVALRY, Order.HOLD, THERE);
        assertThat(held.order(Group.CAVALRY, Order.FOLLOW, HERE).of(TroopClass.CAVALRY).movement()).isEqualTo(Movement.FOLLOW);
        assertThat(held.order(Group.CAVALRY, Order.CHARGE, HERE).of(TroopClass.CAVALRY).movement()).isEqualTo(Movement.CHARGE);
        assertThat(held.order(Group.CAVALRY, Order.CHARGE, HERE).of(TroopClass.CAVALRY).held()).isEmpty();
    }

    @Test
    void advance_moves_the_place_held_ahead_and_fall_back_behind_it() {
        var held = Formations.NEW.order(Group.ALL, Order.HOLD, THERE);
        var advanced = held.order(Group.ALL, Order.ADVANCE, HERE).of(TroopClass.INFANTRY);
        assertThat(advanced.movement()).isEqualTo(Movement.HOLD);
        // Facing west (90): ahead is -x, whatever way the player looks now.
        assertThat(advanced.held().orElseThrow().at().x()).isCloseTo(30 - Order.STEP, within(1e-9));
        assertThat(advanced.held().orElseThrow().facing()).isEqualTo(90);
        var back = held.order(Group.ALL, Order.FALL_BACK, HERE).order(Group.ALL, Order.FALL_BACK, HERE).of(TroopClass.RANGED);
        assertThat(back.held().orElseThrow().at().x()).isCloseTo(30 + 2 * Order.STEP, within(1e-9));
    }

    @Test
    void advance_while_following_holds_a_step_ahead_of_the_player() {
        var advanced = Formations.NEW.order(Group.INFANTRY, Order.ADVANCE, HERE).of(TroopClass.INFANTRY);
        assertThat(advanced.movement()).isEqualTo(Movement.HOLD);
        assertThat(advanced.held()).contains(new Ground(new Point(0, 64, Order.STEP), 0));
    }

    @Test
    void fire_and_saddle_orders_switch_what_they_name() {
        var formations = Formations.NEW.order(Group.ALL, Order.HOLD_FIRE, HERE).order(Group.ALL, Order.DISMOUNT, HERE);
        assertThat(formations.of(TroopClass.CAVALRY).standing()).containsExactly(Order.FOLLOW, Order.LINE, Order.HOLD_FIRE, Order.DISMOUNT);
        var again = formations.order(Group.ALL, Order.FIRE_AT_WILL, HERE).order(Group.ALL, Order.MOUNT, HERE);
        assertThat(again.of(TroopClass.CAVALRY).standing()).containsExactly(Order.FOLLOW, Order.LINE, Order.FIRE_AT_WILL, Order.MOUNT);
    }

    @ParameterizedTest
    @EnumSource(value = Order.class, names = {"LINE", "SHIELD_WALL", "LOOSE", "COLUMN", "WEDGE", "CIRCLE"})
    void each_formation_order_forms_its_shape_and_keeps_the_movement(Order order) {
        var stance = Formations.NEW.order(Group.ALL, Order.HOLD, THERE).order(Group.ALL, order, HERE).of(TroopClass.INFANTRY);
        assertThat(stance.shape().name()).isEqualTo(order.name());
        assertThat(stance.movement()).isEqualTo(Movement.HOLD);
        assertThat(stance.held()).contains(THERE);
        assertThat(stance.standing().get(1)).isEqualTo(order);
    }

    @Test
    void every_order_has_a_category_and_the_standing_orders_are_one_of_each() {
        for (var order : Order.values()) {
            assertThat(order.category()).isNotNull();
        }
        var standing = Formations.NEW.of(TroopClass.INFANTRY).standing();
        assertThat(standing.stream().map(Order::category))
                .containsExactly(Order.Category.MOVEMENT, Order.Category.FORMATION, Order.Category.FIRE, Order.Category.RIDING);
        // Advance and fall back are never standing orders: they leave the troops holding.
        assertThat(Formations.NEW.order(Group.ALL, Order.ADVANCE, HERE).of(TroopClass.RANGED).standing().getFirst()).isEqualTo(Order.HOLD);
    }

    @Test
    void groups_take_in_their_classes() {
        assertThat(Group.ALL.includes(TroopClass.CAVALRY)).isTrue();
        assertThat(Group.INFANTRY.includes(TroopClass.INFANTRY)).isTrue();
        assertThat(Group.INFANTRY.includes(TroopClass.RANGED)).isFalse();
        assertThat(Group.RANGED.includes(TroopClass.RANGED)).isTrue();
        assertThat(Group.CAVALRY.includes(TroopClass.INFANTRY)).isFalse();
    }

    @Test
    void a_troop_is_cavalry_when_it_rides_ranged_when_it_shoots_on_foot_else_infantry() {
        assertThat(TroopClass.of(true, true)).isEqualTo(TroopClass.CAVALRY);
        assertThat(TroopClass.of(true, false)).isEqualTo(TroopClass.CAVALRY);
        assertThat(TroopClass.of(false, true)).isEqualTo(TroopClass.RANGED);
        assertThat(TroopClass.of(false, false)).isEqualTo(TroopClass.INFANTRY);
    }

    @Test
    void a_stance_holding_names_where_and_one_not_holding_names_nowhere() {
        assertThatThrownBy(() -> new Stance(Movement.HOLD, Shape.LINE, true, true, Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Stance(Movement.FOLLOW, Shape.LINE, true, true, Optional.of(HERE)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Formations(Map.of(TroopClass.INFANTRY, Stance.DEFAULT)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
