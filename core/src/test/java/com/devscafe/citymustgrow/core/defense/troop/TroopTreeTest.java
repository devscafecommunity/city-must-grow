package com.devscafe.citymustgrow.core.defense.troop;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TroopTreeTest {

    static final ResourceId PLAINS = ResourceId.of("citymustgrow", "plains");
    static final ResourceId DESERT = ResourceId.of("citymustgrow", "desert");
    static final ResourceId IRON = ResourceId.parse("iron_ingot");
    static final ResourceId BOW = ResourceId.parse("bow");

    static ResourceId id(String culture, String name) {
        return ResourceId.of("citymustgrow", "troop/" + culture + "/" + name);
    }

    static Troop troop(String culture, String name, int tier, TroopLine line, long xp, String... next) {
        return new Troop(id(culture, name), ResourceId.of("citymustgrow", culture), tier, line, line == TroopLine.ARCHER,
                java.util.Arrays.stream(next).map(n -> id(culture, n)).toList(), xp,
                tier == 1 ? List.of() : List.of(new Price(line == TroopLine.ARCHER ? BOW : IRON, tier)));
    }

    /** A small whole tree: recruit, militia, and one troop of each required line. */
    static List<Troop> small(String culture) {
        return List.of(
                troop(culture, "recruit", 1, TroopLine.RECRUIT, 40, "militia"),
                troop(culture, "militia", 2, TroopLine.MILITIA, 100, "footman", "spearman", "hunter", "scout"),
                troop(culture, "footman", 3, TroopLine.INFANTRY, 200, "man_at_arms"),
                troop(culture, "man_at_arms", 4, TroopLine.INFANTRY, 0),
                troop(culture, "spearman", 3, TroopLine.POLEARM, 0),
                troop(culture, "hunter", 3, TroopLine.ARCHER, 0),
                troop(culture, "scout", 3, TroopLine.SKIRMISHER, 0));
    }

    static Culture culture(String name, List<Landscape> landscapes, Map<TroopLine, Integer> mix) {
        return new Culture(ResourceId.of("citymustgrow", name), landscapes, id(name, "recruit"),
                List.of(id(name, "footman"), id(name, "hunter")), id(name, "man_at_arms"), mix,
                name.equals("plains") ? Map.of(ResourceId.parse("citymustgrow:guard"), id(name, "footman")) : Map.of(),
                0x3C5A8C, 0xD8B040);
    }

    static TroopTree tree() {
        var troops = new ArrayList<>(small("plains"));
        troops.addAll(small("desert"));
        return new TroopTree(troops, List.of(culture("plains", List.of(Landscape.PLAINS, Landscape.FOREST), Map.of()),
                culture("desert", List.of(Landscape.DESERT), Map.of(TroopLine.POLEARM, 3, TroopLine.ARCHER, 1))));
    }

    @Test
    void a_whole_tree_has_no_problems() {
        assertThat(tree().problems()).isEmpty();
    }

    @Test
    void the_problems_of_a_broken_tree_are_all_told() {
        var troops = new ArrayList<>(small("plains"));
        troops.removeIf(troop -> troop.line() == TroopLine.SKIRMISHER || troop.id().path().endsWith("man_at_arms"));
        troops.add(troop("plains", "scout", 3, TroopLine.SKIRMISHER, 50, "militia"));
        troops.add(new Troop(id("plains", "free"), PLAINS, 5, TroopLine.INFANTRY, false, List.of(), 0, List.of()));
        var problems = new TroopTree(troops, List.of(culture("plains", List.of(Landscape.PLAINS), Map.of()))).problems();
        assertThat(String.join("\n", problems))
                .contains("footman: upgrades to unknown citymustgrow:troop/plains/man_at_arms")
                .contains("scout: upgrades from tier 3 to tier 2")
                .contains("scout: its upgrades come back to it")
                .contains("free: costs nothing")
                .contains("not every troop is reached from its recruit")
                .contains("no signature troop");
    }

    @Test
    void a_tree_without_a_required_line_is_told() {
        var troops = new ArrayList<>(small("plains"));
        troops.removeIf(troop -> troop.line() == TroopLine.ARCHER);
        troops.replaceAll(troop -> troop.line() == TroopLine.MILITIA
                ? troop("plains", "militia", 2, TroopLine.MILITIA, 100, "footman", "spearman", "scout") : troop);
        var culture = new Culture(PLAINS, List.of(Landscape.PLAINS), id("plains", "recruit"), List.of(id("plains", "footman")),
                id("plains", "footman"), Map.of(), Map.of(), 0, 0);
        assertThat(new TroopTree(troops, List.of(culture)).problems()).containsExactly("citymustgrow:plains: no archer line");
    }

    @Test
    void a_village_is_of_the_culture_of_its_landscape_or_its_kin_or_the_default() {
        var tree = tree();
        assertThat(tree.cultureOf(Landscape.DESERT).orElseThrow().id()).isEqualTo(DESERT);
        assertThat(tree.cultureOf(Landscape.BADLANDS).orElseThrow().id()).isEqualTo(DESERT);
        assertThat(tree.cultureOf(Landscape.FOREST).orElseThrow().id()).isEqualTo(PLAINS);
        assertThat(tree.cultureOf(Landscape.SNOWY).orElseThrow().id()).isEqualTo(PLAINS);
        assertThat(TroopTree.EMPTY.cultureOf(Landscape.PLAINS)).isEmpty();
    }

    @Test
    void an_old_persona_is_the_troop_it_is_aliased_to() {
        assertThat(tree().troop(ResourceId.parse("citymustgrow:guard")).orElseThrow().id()).isEqualTo(id("plains", "footman"));
        assertThat(tree().troop(ResourceId.parse("citymustgrow:builder"))).isEmpty();
    }

    @Test
    void the_branch_is_what_the_garrison_lacks_most_by_its_culture() {
        var tree = tree();
        var militia = tree.troop(id("plains", "militia")).orElseThrow();
        // Nothing yet: the first branch listed.
        assertThat(tree.next(militia, Map.of(), Optional.empty()).orElseThrow().id()).isEqualTo(id("plains", "footman"));
        // Footmen and spearmen enough: archers then.
        assertThat(tree.next(militia, Map.of(TroopLine.INFANTRY, 2, TroopLine.POLEARM, 1, TroopLine.SKIRMISHER, 1),
                Optional.empty()).orElseThrow().id()).isEqualTo(id("plains", "hunter"));
        // The desert likes spears three to one: two spearmen and one archer, still a spearman.
        var desertMilitia = tree.troop(id("desert", "militia")).orElseThrow();
        assertThat(tree.next(desertMilitia, Map.of(TroopLine.POLEARM, 2, TroopLine.ARCHER, 1, TroopLine.INFANTRY, 1,
                TroopLine.SKIRMISHER, 1), Optional.empty()).orElseThrow().id()).isEqualTo(id("desert", "spearman"));
    }

    @Test
    void the_players_choice_is_honoured_when_it_is_a_branch() {
        var tree = tree();
        var militia = tree.troop(id("plains", "militia")).orElseThrow();
        assertThat(tree.next(militia, Map.of(), Optional.of(id("plains", "scout"))).orElseThrow().id())
                .isEqualTo(id("plains", "scout"));
        // Not one of its branches (a troop two tiers up, another culture's): what the garrison lacks.
        assertThat(tree.next(militia, Map.of(), Optional.of(id("plains", "man_at_arms"))).orElseThrow().id())
                .isEqualTo(id("plains", "footman"));
        assertThat(tree.next(tree.troop(id("plains", "man_at_arms")).orElseThrow(), Map.of(), Optional.empty())).isEmpty();
    }

    @Test
    void an_upgrade_needs_the_experience_and_the_whole_kit() {
        var tree = tree();
        var militia = tree.troop(id("plains", "militia")).orElseThrow();
        var stock = new Stockpile();
        stock.deposit(IRON, 2);
        assertThat(Upgrades.upgrade(tree, militia, 99, Map.of(), Optional.empty(), stock)).isEmpty();
        assertThat(Upgrades.upgrade(tree, militia, 150, Map.of(), Optional.empty(), stock)).isEmpty();
        assertThat(stock.amount(IRON)).as("nothing paid when it cannot pay it all").isEqualTo(2);
        stock.deposit(IRON, 1);
        var upgrade = Upgrades.upgrade(tree, militia, 150, Map.of(), Optional.empty(), stock).orElseThrow();
        assertThat(upgrade.to().id()).isEqualTo(id("plains", "footman"));
        assertThat(upgrade.xpLeft()).isEqualTo(50);
        assertThat(stock.amount(IRON)).isZero();
    }

    @Test
    void paying_is_all_or_nothing() {
        var stock = new Stockpile();
        stock.deposit(IRON, 5);
        assertThat(Upgrades.pay(stock, List.of(new Price(IRON, 3), new Price(BOW, 1)))).isFalse();
        assertThat(stock.amount(IRON)).isEqualTo(5);
        stock.deposit(BOW, 1);
        assertThat(Upgrades.pay(stock, List.of(new Price(IRON, 3), new Price(BOW, 1), new Price(IRON, 2)))).isTrue();
        assertThat(stock.amount(IRON)).isZero();
    }

    @Test
    void experience_comes_from_kills_by_their_threat_and_from_days_served_and_drilled() {
        assertThat(Experience.forKill(20)).isEqualTo(15);
        assertThat(Experience.forKill(100)).isEqualTo(55);
        assertThat(Experience.forDays(1, false)).isEqualTo(Experience.DAY);
        assertThat(Experience.forDays(1, true)).isEqualTo(Experience.DAY + Experience.DRILL);
        assertThat(Experience.forDays(30, false)).isEqualTo(Experience.MAX_DAYS_AT_ONCE * Experience.DAY);
        assertThat(Experience.forDays(-2, true)).isZero();
    }

    @Test
    void the_lines_of_a_garrison_are_counted_through_aliases() {
        var lines = tree().lines(List.of(id("plains", "hunter"), ResourceId.parse("citymustgrow:guard"), id("plains", "footman"),
                ResourceId.parse("citymustgrow:spotter")));
        assertThat(lines).containsExactlyInAnyOrderEntriesOf(Map.of(TroopLine.ARCHER, 1, TroopLine.INFANTRY, 2));
    }
}
