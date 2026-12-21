package com.devscafe.citymustgrow.core.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.Wedding;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** What {@code debug social} tells of a person, a player and a village. */
class SocialReportTest {

    private static final UUID PLAYER = new UUID(7, 7);
    private static final Function<UUID, String> PLAYERS = player -> player.equals(PLAYER) ? "Steve" : "?";

    private static Inhabitant person(int n, String given) {
        return new Inhabitant(new InhabitantId(new UUID(n, n * 31L)), given, "Costa", List.of(), Optional.empty(), 0,
                Inhabitant.State.LIVING, 0, Optional.empty());
    }

    private static final List<Inhabitant> PEOPLE = IntStream.range(1, 40).mapToObj(n -> person(n, "P" + n)).toList();
    private static final Function<InhabitantId, String> NAMES = id -> PEOPLE.stream().filter(person -> person.id().equals(id))
            .map(Inhabitant::fullName).findFirst().orElse("?");

    @Test
    void a_person_is_told_by_temper_trade_and_tastes_with_their_friends_and_rivals() {
        var ana = PEOPLE.getFirst();
        var tastes = Tastes.of(ana.id(), Optional.of(ResourceId.parse("minecraft:farmer")));

        var lines = SocialReport.person(new SocialReport.Person(ana, Optional.of(ResourceId.parse("minecraft:farmer"))), PEOPLE);

        assertThat(lines.getFirst()).startsWith("P1 Costa (" + Temper.of(ana.id()).key() + ", farmer): loves "
                + tastes.loved().name().toLowerCase(java.util.Locale.ROOT));
        var friends = PEOPLE.stream().filter(other -> Bond.between(ana.id(), other.id()) == Bond.FRIENDS).map(Inhabitant::fullName)
                .toList();
        var rivals = PEOPLE.stream().filter(other -> Bond.between(ana.id(), other.id()) == Bond.RIVALS).map(Inhabitant::fullName)
                .toList();
        assertThat(friends).as("forty people make some friends").isNotEmpty();
        assertThat(lines.get(1)).isEqualTo("friends: " + String.join(", ", friends) + "; rivals: "
                + (rivals.isEmpty() ? "none" : String.join(", ", rivals)));
        assertThat(SocialReport.person(new SocialReport.Person(ana, Optional.empty()), List.of(ana)).get(1))
                .as("no one is their own friend").isEqualTo("friends: none; rivals: none");
    }

    @Test
    void how_a_person_stands_with_a_player_tells_the_relation_the_favour_and_what_they_keep() {
        var ana = PEOPLE.getFirst().id();
        var memory = new Memory(Memory.Kind.LOVED_GIFT, 9, Optional.of(ResourceId.parse("minecraft:cake")), true);
        var ties = new Ties(-1, -1, -1, Optional.of(memory), -1,
                Optional.of(new Ties.Refusal(Conversation.Topic.values()[0], 8)), 40);
        var favour = new Favour(ResourceId.parse("minecraft:bread"), 5, 2, 9);

        var lines = SocialReport.with(ana, new Relation(45, 10, 10, 2), Optional.of(favour), ties, Conduct.UNKNOWN, 10);

        assertThat(lines.getFirst()).isEqualTo("relation +45 (friend), last talk day 10, gifts today 2; first impression 0 (regard 0)");
        assertThat(lines.get(1)).isEqualTo("favour: 2/5 minecraft:bread asked on day 9");
        assertThat(lines.get(2)).isEqualTo("memory: loved_gift on day 9 (minecraft:cake), told; refused: "
                + Conversation.Topic.values()[0].name().toLowerCase(java.util.Locale.ROOT) + " on day 8; courting closed until day 40");
        // A stranger: nothing kept, the gifts of another day forgotten.
        var stranger = SocialReport.with(ana, new Relation(-20, -1, 3, 4), Optional.empty(), Ties.NONE, Conduct.UNKNOWN, 10);
        assertThat(stranger).containsExactly("relation -20 (wary), last talk never, gifts today 0; first impression 0 (regard 0)",
                "favour: none", "memory: none; refused: nothing; courting closed no");
        assertThat(SocialReport.with(ana, Relation.STRANGER, Optional.of(new Favour(ResourceId.parse("minecraft:bread"), 5, 0, 1)),
                Ties.NONE, Conduct.UNKNOWN, 10).get(1)).endsWith("(stale)");
    }

    @Test
    void a_player_is_told_by_conduct_traits_fame_and_heart() {
        var ana = PEOPLE.getFirst();
        var village = new VillageId(new UUID(1, 2));
        var brave = new Conduct(0, 0, -30, 60);

        var free = SocialReport.player("Steve", brave, Courtship.Heart.FREE, NAMES);
        var courting = SocialReport.player("Steve", Conduct.UNKNOWN,
                new Courtship.Heart(Optional.of(new Courtship(village, ana.id(), 40, 5, 3)), Optional.empty()), NAMES);
        var married = SocialReport.player("Steve", Conduct.UNKNOWN, new Courtship.Heart(Optional.empty(),
                Optional.of(new Courtship.Marriage(village, ana.id(), 12, true, Wedding.Kind.NOBLE))), NAMES);

        assertThat(free).containsExactly("Steve: generosity 0, honesty 0, mercy -30, valor +60; fame +7; traits: brave, cruel",
                "heart: free");
        assertThat(courting).containsExactly("Steve: generosity 0, honesty 0, mercy 0, valor 0; fame 0; traits: none",
                "courting P1 Costa: 40/100 since day 3, last scene day 5");
        assertThat(married.get(1)).isEqualTo("married to P1 Costa (noble) since day 12, widowed");
    }

    @Test
    void a_village_tells_its_mood_weddings_word_and_its_warmest_and_coldest_relations() {
        var people = PEOPLE.subList(0, 5);
        var weddings = IntStream.range(0, 5).mapToObj(n -> new Wedding(people.get(n).id(), people.get(n).given(),
                people.get((n + 1) % 5).id(), people.get((n + 1) % 5).given(), Wedding.Kind.VILLAGE, n, 50, false, n == 4 ? 9 : -1))
                .toList();
        var words = List.of(new Acquaintances.Word(people.getFirst().id(), PLAYER, Deed.HURT, 6, List.of(people.get(1).id())));
        var relations = IntStream.range(0, 5).mapToObj(n -> new Acquaintances.Entry(people.get(n).id(), PLAYER,
                new Relation(n * 20 - 40, -1, -1, 0), Optional.empty())).toList();

        var lines = SocialReport.village("Campo do Sol", Mood.AFRAID, weddings, words, relations, 10, NAMES, PLAYERS);

        assertThat(lines.getFirst()).isEqualTo("Campo do Sol: mood afraid, 5 relations with players, 1 words going round, 5 weddings");
        assertThat(lines).filteredOn(line -> line.startsWith("  wedding: ")).as("the last three").hasSize(SocialReport.SHOWN)
                .first().asString().startsWith("  wedding: P3 & P4 (village, day 2)");
        assertThat(lines).anyMatch(line -> line.startsWith("  wedding: P5 & P1") && line.endsWith(", ended day 9"));
        assertThat(lines).contains("  word: P1 Costa saw Steve hurt on day 6, 1 know");
        assertThat(lines).filteredOn(line -> line.startsWith("  warmest: ")).containsExactly(
                "  warmest: P5 Costa with Steve +40 (friendly)", "  warmest: P4 Costa with Steve +20 (friendly)",
                "  warmest: P3 Costa with Steve 0 (neutral)");
        assertThat(lines).filteredOn(line -> line.startsWith("  coldest: ")).containsExactly(
                "  coldest: P1 Costa with Steve -40 (wary)", "  coldest: P2 Costa with Steve -20 (wary)");
    }
}
