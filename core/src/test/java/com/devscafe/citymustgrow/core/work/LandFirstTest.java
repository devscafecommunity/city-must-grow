package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.work.LandFirst.Craftsman;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LandFirstTest {

    private static final ResourceId FARMER = ResourceId.parse("farmer");
    private static final ResourceId WOODCUTTER = ResourceId.parse("citymustgrow:woodcutter");
    private static final ResourceId MINER = ResourceId.parse("citymustgrow:miner");
    private static final ResourceId FISHERMAN = ResourceId.parse("fisherman");
    private static final ResourceId CLERIC = ResourceId.parse("cleric");
    private static final ResourceId LIBRARIAN = ResourceId.parse("librarian");
    private static final ResourceId CARTOGRAPHER = ResourceId.parse("cartographer");

    private static Map<ResourceId, Integer> wanted(int farmers, int woodcutters, int miners) {
        var wanted = new LinkedHashMap<ResourceId, Integer>();
        wanted.put(FARMER, farmers);
        wanted.put(WOODCUTTER, woodcutters);
        wanted.put(MINER, miners);
        return wanted;
    }

    private static Craftsman<String> at(String who, ResourceId trade) {
        return new Craftsman<>(who, trade);
    }

    @Test
    void a_village_of_craftsmen_sends_one_to_each_land_trade_nobody_holds() {
        // Vale do Sol, as found in a playtest: six grown-ups, every one at a stall, nobody at the land,
        // nearest the center first. Its cartographer and librarian stay: without them it builds nothing.
        var craftsmen = List.of(at("maria", CARTOGRAPHER), at("alice", LIBRARIAN), at("leonor", CLERIC),
                at("artur", FARMER), at("francisco", FISHERMAN), at("andre", FISHERMAN));

        var drafted = LandFirst.draft(wanted(6, 4, 2), Map.of(), craftsmen, java.util.Set.of(LIBRARIAN, CARTOGRAPHER));

        assertThat(drafted).containsOnlyKeys("artur", "francisco", "leonor");
        assertThat(drafted.values()).containsExactlyInAnyOrder(FARMER, WOODCUTTER, MINER);
    }

    @Test
    void someone_of_the_trade_itself_goes_first() {
        var drafted = LandFirst.draft(wanted(1, 0, 0), Map.of(),
                List.of(at("leonor", CLERIC), at("artur", FARMER)));

        assertThat(drafted).containsExactly(Map.entry("artur", FARMER));
    }

    @Test
    void a_trade_held_twice_spares_one_before_a_trade_held_once() {
        var drafted = LandFirst.draft(wanted(0, 1, 0), Map.of(),
                List.of(at("leonor", CLERIC), at("francisco", FISHERMAN), at("andre", FISHERMAN)));

        assertThat(drafted).containsExactly(Map.entry("francisco", WOODCUTTER));
    }

    @Test
    void the_last_of_each_trade_still_goes_when_there_is_nobody_else() {
        var drafted = LandFirst.draft(wanted(0, 1, 1), Map.of(),
                List.of(at("leonor", CLERIC), at("alice", LIBRARIAN)));

        assertThat(drafted).containsExactly(Map.entry("leonor", WOODCUTTER), Map.entry("alice", MINER));
    }

    @Test
    void a_land_trade_someone_holds_takes_nobody_from_the_stalls() {
        var drafted = LandFirst.draft(wanted(3, 4, 2), Map.of(FARMER, 1, WOODCUTTER, 2, MINER, 1),
                List.of(at("andre", FISHERMAN), at("artur", FARMER)));

        assertThat(drafted).isEmpty();
    }

    @Test
    void a_land_trade_the_village_does_not_want_takes_nobody() {
        var drafted = LandFirst.draft(wanted(0, 0, 0), Map.of(), List.of(at("andre", FISHERMAN)));

        assertThat(drafted).isEmpty();
    }

    @Test
    void with_fewer_craftsmen_than_empty_trades_the_first_trades_are_filled() {
        var drafted = LandFirst.draft(wanted(1, 1, 1), Map.of(), List.of(at("leonor", CLERIC)));

        assertThat(drafted).containsExactly(Map.entry("leonor", FARMER));
    }

    @Test
    void the_last_librarian_and_cartographer_keep_their_posts_the_village_needs_them_to_build() {
        // Playtest: Maria, the only cartographer, went to the mine, and the village could site nothing.
        var kept = java.util.Set.of(LIBRARIAN, CARTOGRAPHER);
        var drafted = LandFirst.draft(wanted(0, 1, 1), Map.of(),
                List.of(at("maria", CARTOGRAPHER), at("alice", LIBRARIAN), at("leonor", CLERIC)), kept);

        assertThat(drafted).containsExactly(Map.entry("leonor", WOODCUTTER));
    }

    @Test
    void a_second_cartographer_may_still_go() {
        var drafted = LandFirst.draft(wanted(0, 1, 0), Map.of(),
                List.of(at("maria", CARTOGRAPHER), at("rui", CARTOGRAPHER)), java.util.Set.of(CARTOGRAPHER));

        assertThat(drafted).containsExactly(Map.entry("maria", WOODCUTTER));
    }

    @Test
    void the_draft_is_in_the_order_the_craftsmen_came() {
        var drafted = LandFirst.draft(wanted(1, 1, 0), Map.of(),
                List.of(at("leonor", CLERIC), at("artur", FARMER)));

        assertThat(drafted).containsExactly(Map.entry("leonor", WOODCUTTER), Map.entry("artur", FARMER));
    }
}
