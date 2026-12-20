package com.devscafe.citymustgrow.client.formation;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.FormationCommand;
import com.devscafe.citymustgrow.protocol.FormationCommand.Category;
import com.devscafe.citymustgrow.protocol.FormationCommand.Group;
import com.devscafe.citymustgrow.protocol.FormationCommand.Order;
import com.devscafe.citymustgrow.protocol.FormationState;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The orders' menu (decision formacoes §4): the key opens it on the groups, number keys pick a group,
 * a page and an order, which is given and closes it; the key goes back a page; left alone it closes.
 */
class OrderMenuTest {

    private static Optional<FormationCommand> keys(OrderMenu menu, int... numbers) {
        Optional<FormationCommand> last = Optional.empty();
        for (int number : numbers) {
            last = menu.press(number);
        }
        return last;
    }

    @Test
    void three_numbers_after_the_key_give_an_order_and_close_the_menu() {
        var menu = new OrderMenu();
        assertThat(menu.page()).isEqualTo(OrderMenu.Page.CLOSED);
        menu.key();
        assertThat(menu.page()).isEqualTo(OrderMenu.Page.GROUPS);
        // Infantry, formation, shield wall.
        assertThat(keys(menu, 2, 2, 2)).contains(new FormationCommand(Group.INFANTRY, Order.SHIELD_WALL));
        assertThat(menu.open()).isFalse();
        menu.key();
        assertThat(keys(menu, 1, 1, 2)).contains(new FormationCommand(Group.ALL, Order.HOLD));
        menu.key();
        assertThat(keys(menu, 3, 3, 2)).contains(new FormationCommand(Group.RANGED, Order.HOLD_FIRE));
        menu.key();
        assertThat(keys(menu, 4, 4, 2)).contains(new FormationCommand(Group.CAVALRY, Order.DISMOUNT));
    }

    @Test
    void every_order_of_every_page_is_reached_by_its_number() {
        for (int g = 0; g < Group.values().length; g++) {
            for (int c = 0; c < Category.values().length; c++) {
                var orders = Order.of(Category.values()[c]);
                for (int o = 0; o < orders.size(); o++) {
                    var menu = new OrderMenu();
                    menu.key();
                    assertThat(keys(menu, g + 1, c + 1, o + 1)).contains(new FormationCommand(Group.values()[g], orders.get(o)));
                }
            }
        }
    }

    @Test
    void the_key_goes_back_a_page_and_closes_from_the_groups() {
        var menu = new OrderMenu();
        menu.key();
        menu.press(3);
        menu.press(1);
        assertThat(menu.page()).isEqualTo(OrderMenu.Page.ORDERS);
        menu.key();
        assertThat(menu.page()).isEqualTo(OrderMenu.Page.CATEGORIES);
        assertThat(menu.group()).isEqualTo(Group.RANGED);
        menu.key();
        assertThat(menu.page()).isEqualTo(OrderMenu.Page.GROUPS);
        menu.key();
        assertThat(menu.page()).isEqualTo(OrderMenu.Page.CLOSED);
    }

    @Test
    void numbers_with_no_line_and_numbers_while_closed_do_nothing() {
        var menu = new OrderMenu();
        assertThat(menu.press(1)).isEmpty();
        assertThat(menu.page()).isEqualTo(OrderMenu.Page.CLOSED);
        menu.key();
        assertThat(menu.press(5)).isEmpty();
        assertThat(menu.press(0)).isEmpty();
        assertThat(menu.page()).isEqualTo(OrderMenu.Page.GROUPS);
        menu.press(1);
        menu.press(3);
        // The fire page has two lines.
        assertThat(menu.press(3)).isEmpty();
        assertThat(menu.page()).isEqualTo(OrderMenu.Page.ORDERS);
    }

    @Test
    void a_menu_left_alone_closes_and_a_key_keeps_it_open() {
        var menu = new OrderMenu();
        menu.key();
        for (int i = 0; i < OrderMenu.IDLE_TICKS - 1; i++) {
            menu.tick();
        }
        assertThat(menu.open()).isTrue();
        menu.press(1);
        for (int i = 0; i < OrderMenu.IDLE_TICKS - 1; i++) {
            menu.tick();
        }
        assertThat(menu.open()).isTrue();
        menu.tick();
        assertThat(menu.open()).isFalse();
    }

    @Test
    void the_pages_are_numbered_lines_under_a_title_that_says_whom_and_what() {
        var menu = new OrderMenu();
        assertThat(menu.entries()).isEmpty();
        assertThat(menu.title()).isEmpty();
        menu.key();
        assertThat(menu.title()).containsExactly("citymustgrow.formation.menu");
        assertThat(menu.hint()).isEqualTo("citymustgrow.formation.hint_close");
        assertThat(menu.entries()).containsExactly(new OrderMenu.Entry(1, "citymustgrow.formation.group.all"),
                new OrderMenu.Entry(2, "citymustgrow.formation.group.infantry"), new OrderMenu.Entry(3, "citymustgrow.formation.group.ranged"),
                new OrderMenu.Entry(4, "citymustgrow.formation.group.cavalry"));
        menu.press(2);
        assertThat(menu.hint()).isEqualTo("citymustgrow.formation.hint");
        assertThat(menu.title()).containsExactly("citymustgrow.formation.group.infantry");
        assertThat(menu.entries()).extracting(OrderMenu.Entry::words).containsExactly("citymustgrow.formation.category.movement",
                "citymustgrow.formation.category.formation", "citymustgrow.formation.category.fire", "citymustgrow.formation.category.riding");
        menu.press(1);
        assertThat(menu.title()).containsExactly("citymustgrow.formation.group.infantry", "citymustgrow.formation.category.movement");
        assertThat(menu.entries()).extracting(OrderMenu.Entry::key).containsExactly(1, 2, 3, 4, 5);
        assertThat(menu.entries().get(4).words()).isEqualTo("citymustgrow.formation.order.fall_back");
    }

    @Test
    void the_hud_line_names_the_class_its_men_and_its_standing_orders() {
        var line = FormationHud.line(new FormationState.Line(Group.INFANTRY, 4,
                List.of(Order.HOLD, Order.SHIELD_WALL, Order.HOLD_FIRE, Order.DISMOUNT))).getString();
        assertThat(line).isEqualTo("citymustgrow.formation.line citymustgrow.formation.standing.hold" + FormationHud.SEPARATOR
                + "citymustgrow.formation.standing.shield_wall" + FormationHud.SEPARATOR + "citymustgrow.formation.standing.hold_fire"
                + FormationHud.SEPARATOR + "citymustgrow.formation.standing.dismount");
    }

    @Test
    void every_word_of_the_menu_and_the_hud_is_in_both_languages() throws IOException {
        var keys = new ArrayList<String>(List.of("key.citymustgrow.formations", "citymustgrow.formation.menu", "citymustgrow.formation.hint",
                "citymustgrow.formation.hint_close",
                "citymustgrow.formation.line", "citymustgrow.formation.shout", "citymustgrow.formation.nobody"));
        Stream.of(Group.values()).map(FormationWords::group).forEach(keys::add);
        Stream.of(Category.values()).map(FormationWords::category).forEach(keys::add);
        Stream.of(Order.values()).map(FormationWords::order).forEach(keys::add);
        Stream.of(Order.values()).map(FormationWords::standing).forEach(keys::add);
        for (var language : List.of("en_us", "pt_pt")) {
            var text = Files.readString(Path.of("src/main/resources/assets/citymustgrow/lang/" + language + ".json"), StandardCharsets.UTF_8);
            for (var key : keys) {
                assertThat(text).as("%s in %s", key, language).contains("\"" + key + "\":");
            }
            // No word of the formations the menu never says.
            var said = java.util.regex.Pattern.compile("\"(citymustgrow\\.formation\\.[a-z_.]+)\":").matcher(text).results()
                    .map(match -> match.group(1)).toList();
            assertThat(keys).containsAll(said);
        }
    }
}
