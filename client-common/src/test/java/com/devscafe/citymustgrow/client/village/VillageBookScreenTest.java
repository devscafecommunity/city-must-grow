package com.devscafe.citymustgrow.client.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.VillageBook;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.TreeView;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

class VillageBookScreenTest {

    private static VillageBook book(int level, int top, List<VillageBook.Goal> goals, List<VillageBook.Pressure> pressures,
                                    List<VillageBook.Branch> tree, List<VillageBook.Event> chronicle) {
        return new VillageBook("Pedra Alta", 12, level, top, 41, 8, 10, 37, goals, pressures, tree, List.of(), List.of(),
                List.of(), List.of(), "", 0, new VillageBook.Defense(2, 0, false, 0, 3, true), List.of(), 0, chronicle);
    }

    /** The translation key of a line, with the keys of its translated arguments in brackets. */
    private static String key(VillageBookScreen.Line line) {
        if (!(line.text().getContents() instanceof TranslatableContents contents)) {
            return line.text().getString();
        }
        var inner = java.util.Arrays.stream(contents.getArgs())
                .filter(net.minecraft.network.chat.Component.class::isInstance)
                .map(net.minecraft.network.chat.Component.class::cast)
                .map(argument -> argument.getContents() instanceof TranslatableContents nested ? nested.getKey()
                        : argument.getString())
                .toList();
        return inner.isEmpty() ? contents.getKey() : contents.getKey() + inner;
    }

    @Test
    void the_overview_lists_what_the_next_level_asks_met_or_not() {
        var book = book(2, 6, List.of(new VillageBook.Goal("population >= 8", "population", 8, 8, true),
                new VillageBook.Goal("built.citymustgrow:farm >= 2", "built.citymustgrow:farm", 1, 2, false),
                new VillageBook.Goal("food_days >= 3 or homes > 20", "", 0, 0, false)), List.of(), List.of(), List.of());

        var lines = VillageBookScreen.overview(book).stream().map(VillageBookScreenTest::key).toList();

        assertThat(lines).startsWith("citymustgrow.book.level[citymustgrow.level.2]", "citymustgrow.book.prosperity");
        assertThat(lines).endsWith("citymustgrow.book.goals[citymustgrow.level.3]",
                "citymustgrow.book.goal.met[citymustgrow.book.goal.counted]",
                "citymustgrow.book.goal.missing[citymustgrow.book.goal.counted]",
                "citymustgrow.book.goal.missing[food_days >= 3 or homes > 20]");
    }

    @Test
    void the_overview_says_how_the_village_fares_right_under_its_level() {
        var faring = book(3, 6, List.of(), List.of(), List.of(), List.of())
                .withFortune(new VillageBook.Fortune("flourishing", 3));

        var lines = VillageBookScreen.overview(faring);

        assertThat(lines.stream().map(VillageBookScreenTest::key).toList())
                .startsWith("citymustgrow.book.level[citymustgrow.level.3]", "citymustgrow.book.condition[citymustgrow.condition.flourishing]");
        assertThat(lines.get(1).tone()).isEqualTo(Tone.GOOD);
    }

    @Test
    void a_fallen_village_is_told_in_alarm_with_the_level_it_once_stood_at() {
        var fallen = book(2, 6, List.of(), List.of(), List.of(), List.of())
                .withFortune(new VillageBook.Fortune("declining", 5));

        var line = VillageBookScreen.condition(fallen);

        assertThat(key(line)).isEqualTo("citymustgrow.book.condition.fallen[citymustgrow.condition.declining, citymustgrow.level.5]");
        assertThat(line.tone()).isEqualTo(Tone.ALARM);
    }

    @Test
    void a_book_that_says_nothing_of_the_villages_fortune_shows_no_condition() {
        var lines = VillageBookScreen.overview(book(2, 6, List.of(), List.of(), List.of(), List.of())).stream()
                .map(VillageBookScreenTest::key).toList();

        assertThat(lines).noneMatch(line -> line.startsWith("citymustgrow.book.condition"));
    }

    @Test
    void a_village_at_the_top_is_told_so_instead_of_asked_for_more() {
        var lines = VillageBookScreen.overview(book(6, 6, List.of(), List.of(), List.of(), List.of())).stream()
                .map(VillageBookScreenTest::key).toList();

        assertThat(lines).endsWith("citymustgrow.book.goals.top").noneMatch(line -> line.startsWith("citymustgrow.book.goals["));
    }

    @Test
    void needs_are_listed_with_their_answer_or_the_lack_of_one() {
        var book = book(2, 6, List.of(), List.of(new VillageBook.Pressure("citymustgrow:shelter", 34, "citymustgrow:house", false),
                new VillageBook.Pressure("citymustgrow:food", 40, "citymustgrow:farm", true),
                new VillageBook.Pressure("citymustgrow:security", 20, "", false)), List.of(), List.of());

        assertThat(VillageBookScreen.needs(book)).extracting(VillageBookScreenTest::key).containsExactly(
                "citymustgrow.book.pressures",
                "citymustgrow.book.pressure[citymustgrow.need.shelter, citymustgrow.building.house]",
                "citymustgrow.book.pressure.saving[citymustgrow.need.food, citymustgrow.building.farm]",
                "citymustgrow.book.pressure.unanswered[citymustgrow.need.security]");
        assertThat(VillageBookScreen.needs(book(2, 6, List.of(), List.of(), List.of(), List.of())))
                .extracting(VillageBookScreenTest::key).containsExactly("citymustgrow.book.pressures.none");
    }

    @Test
    void works_that_are_no_building_are_listed_with_the_need_they_answer() {
        var book = book(3, 6, List.of(), List.of(
                new VillageBook.Pressure("citymustgrow:security", 26, "citymustgrow:watchtower", false,
                        List.of("citymustgrow:lamps", "citymustgrow:wall")),
                new VillageBook.Pressure("citymustgrow:connection", 18, "", false, List.of("citymustgrow:paths"))),
                List.of(), List.of());

        var lines = VillageBookScreen.needs(book);

        assertThat(lines).extracting(VillageBookScreenTest::key).containsExactly(
                "citymustgrow.book.pressures",
                "citymustgrow.book.pressure[citymustgrow.need.security, citymustgrow.building.watchtower]",
                "citymustgrow.book.pressure.also[Lamps, Wall]",
                "citymustgrow.book.pressure[citymustgrow.need.connection, Paths]");
    }

    @Test
    void the_defense_page_tells_what_threatened_the_village_lately() {
        var quiet = book(3, 6, List.of(), List.of(), List.of(), List.of());
        var attacked = new VillageBook("Pedra Alta", 12, 3, 6, 41, 8, 10, 37, List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), "", 0,
                new VillageBook.Defense(2, 0, false, 0, 3, true, new VillageBook.Lately(9, 4, 1, 0)), List.of(), 0, List.of());

        assertThat(VillageBookScreen.defense(quiet)).extracting(VillageBookScreenTest::key)
                .endsWith("citymustgrow.book.lately.quiet");
        assertThat(VillageBookScreen.defense(attacked)).extracting(VillageBookScreenTest::key)
                .endsWith("citymustgrow.book.lately.hostiles", "citymustgrow.book.lately.losses");
    }

    @Test
    void the_tree_puts_each_level_in_a_column_and_marks_what_stands_what_can_and_what_cannot() {
        var book = book(2, 6, List.of(), List.of(), List.of(new VillageBook.Branch("citymustgrow:town_hall", 1, 1),
                new VillageBook.Branch("citymustgrow:farm", 2, 2), new VillageBook.Branch("citymustgrow:house", 2, 0),
                new VillageBook.Branch("citymustgrow:market", 4, 0)), List.of());

        var columns = VillageBookScreen.treeColumns(book);
        var entries = VillageBookScreen.treeEntries(book);

        assertThat(columns).extracting(TreeView.Column::reached).containsExactly(true, true, false);
        assertThat(entries).extracting(TreeView.Entry::column).containsExactly(0, 1, 1, 2);
        assertThat(entries).extracting(TreeView.Entry::state).containsExactly(TreeView.State.DONE, TreeView.State.DONE,
                TreeView.State.OPEN, TreeView.State.LOCKED);
        assertThat(entries.get(1).count()).contains("2");
        assertThat(entries.get(2).count()).isEmpty();
        assertThat(key(new VillageBookScreen.Line(entries.get(3).tooltip().getLast(), Tone.INK)))
                .isEqualTo("citymustgrow.book.tree.state.locked[citymustgrow.level.4]");
        // The book opens on the village's own level.
        assertThat(VillageBookScreen.reachedColumn(book)).isEqualTo(1);
    }

    @Test
    void the_tree_links_a_building_to_the_one_it_is_improved_from() {
        var book = book(3, 6, List.of(), List.of(), List.of(new VillageBook.Branch("citymustgrow:house", 2, 3),
                new VillageBook.Branch("citymustgrow:improved_house", 3, 1, "citymustgrow:house"),
                new VillageBook.Branch("citymustgrow:two_storey_house", 5, 0, "citymustgrow:improved_house")), List.of());

        var entries = VillageBookScreen.treeEntries(book);

        assertThat(entries).extracting(TreeView.Entry::parent).containsExactly(Optional.empty(),
                Optional.of("citymustgrow:house"), Optional.of("citymustgrow:improved_house"));
        assertThat(entries.get(1).tooltip()).extracting(line -> ((TranslatableContents) line.getContents()).getKey())
                .contains("citymustgrow.book.tree.from");
    }

    @Test
    void every_building_has_an_icon_and_a_workshop_shares_its_first_grade_s() {
        assertThat(BuildingIcons.iconOf("citymustgrow:farm")).isEqualTo("minecraft:wheat");
        assertThat(BuildingIcons.iconOf("citymustgrow:forge_3")).isEqualTo(BuildingIcons.iconOf("citymustgrow:forge"));
        assertThat(BuildingIcons.iconOf("otherpack:windmill")).isEqualTo("minecraft:bricks");
    }

    @Test
    void the_chronicle_reads_latest_first_and_says_so_when_it_is_empty() {
        var book = book(2, 6, List.of(), List.of(), List.of(),
                List.of(new VillageBook.Event(11, "level_up", 2), new VillageBook.Event(4, "rationing_begins", 8)));

        assertThat(VillageBookScreen.chronicle(book)).extracting(VillageBookScreenTest::key).containsExactly(
                "citymustgrow.book.event[citymustgrow.chronicle.level_up]",
                "citymustgrow.book.event[citymustgrow.chronicle.rationing_begins]");
        assertThat(VillageBookScreen.chronicle(book(2, 6, List.of(), List.of(), List.of(), List.of())))
                .extracting(VillageBookScreenTest::key).containsExactly("citymustgrow.book.chronicle.none");
    }

    @Test
    void what_a_level_counts_is_named_for_the_player() {
        assertThat(VillageNames.metric("built.citymustgrow:farm").getContents())
                .isEqualTo(VillageNames.building("citymustgrow:farm").getContents());
        assertThat(VillageNames.metric("buildings.citymustgrow:well").getContents())
                .isEqualTo(VillageNames.building("citymustgrow:well").getContents());
        assertThat(((TranslatableContents) VillageNames.metric("population").getContents()).getKey())
                .isEqualTo("citymustgrow.metric.population");
        assertThat(((TranslatableContents) VillageNames.event("level_up", 3).getContents()).getArgs()).containsExactly(3L);
    }

    private static VillageBook realm(VillageBook.Kingdom kingdom, boolean demolishing) {
        return new VillageBook("Pedra Alta", 12, 6, 6, 90, 52, 60, 370, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "citymustgrow:house", 40, new VillageBook.Defense(6, 0, false, 0, 3, true), List.of(), 0,
                List.of(), kingdom, demolishing);
    }

    @Test
    void the_overview_says_whose_kingdom_the_village_is_of_and_what_it_takes_down() {
        var seat = VillageBookScreen.overview(realm(new VillageBook.Kingdom("Pedra Alta", true, 3), true)).stream()
                .map(VillageBookScreenTest::key).toList();
        var subject = VillageBookScreen.overview(realm(new VillageBook.Kingdom("Vale Fundo", false, 3), false)).stream()
                .map(VillageBookScreenTest::key).toList();
        var alone = VillageBookScreen.overview(realm(VillageBook.Kingdom.NONE, false)).stream()
                .map(VillageBookScreenTest::key).toList();

        assertThat(seat).contains("citymustgrow.book.kingdom.seat").anyMatch(line -> line.startsWith("citymustgrow.book.demolishing"));
        assertThat(subject).contains("citymustgrow.book.kingdom").anyMatch(line -> line.startsWith("citymustgrow.hud.building"));
        assertThat(alone).noneMatch(line -> line.startsWith("citymustgrow.book.kingdom"));
        assertThat(VillageBookScreen.works(realm(VillageBook.Kingdom.NONE, true))).extracting(VillageBookScreenTest::key)
                .anyMatch(line -> line.startsWith("citymustgrow.book.demolishing"));
    }
}
