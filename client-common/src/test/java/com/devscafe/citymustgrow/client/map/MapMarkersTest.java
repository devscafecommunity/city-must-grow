package com.devscafe.citymustgrow.client.map;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.KingdomMap;
import com.devscafe.citymustgrow.protocol.Spoken;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

class MapMarkersTest {

    private static final Spoken TITLE = new Spoken("citymustgrow.quest.rivals.title", "", List.of());
    private static final KingdomMap.Point CENTER = new KingdomMap.Point(100, 200);

    private static KingdomMap map(List<KingdomMap.QuestPin> quests, List<KingdomMap.Party> parties) {
        var places = List.of(new KingdomMap.Place("Pedra Alta", 100, 200, 3, 40, 0, true),
                new KingdomMap.Place("Vale Fundo", -50, 10, 2, 30, 0, false),
                new KingdomMap.Place("Casal", 400, 400, 1, 24, -1, false));
        return new KingdomMap(places, List.of(new KingdomMap.Realm("Pedra Alta", 0x123456)), List.of(), List.of(), List.of(),
                Optional.empty(), "Casal").with(quests, parties);
    }

    private static List<MapMarker> markers(KingdomMap map) {
        return MapMarkers.of(new MapMarkers.Context(map, List.of(), Optional.empty(), spoken -> Component.literal(spoken.key())));
    }

    private static String key(Component line) {
        return ((TranslatableContents) line.getContents()).getKey();
    }

    private static KingdomMap.QuestPin offer(String origin) {
        return new KingdomMap.QuestPin(0, "rivals", origin, TITLE, "Pedra Alta", "Ana Reis", CENTER, List.of(), 5);
    }

    @Test
    void a_village_is_drawn_as_what_it_is_to_the_player() {
        var villages = MapMarkers.villages(new MapMarkers.Context(map(List.of(offer("a"), offer("b")), List.of()), List.of(),
                Optional.empty(), spoken -> Component.empty()));

        assertThat(villages).extracting(MapMarker::kind).containsExactly(MarkerKinds.CAPITAL, MarkerKinds.VILLAGE, MarkerKinds.HOME);
        assertThat(villages.get(1).colour()).as("a village of a kingdom wears its colour").isEqualTo(0xFF123456);
        assertThat(villages.get(2).colour()).as("home is home's colour").isEqualTo(0xFF000000 | MarkerKinds.HOME.colour());
        assertThat(villages.getFirst().details()).extracting(MapMarkersTest::key)
                .containsExactly("citymustgrow.map.level", "citymustgrow.map.capital_of", "citymustgrow.map.offers");
        assertThat(villages.getFirst().march()).contains(new KingdomMapState.Destination(100, 200, "Pedra Alta"));
        assertThat(villages.get(2).details()).extracting(MapMarkersTest::key).contains("citymustgrow.map.home");
    }

    @Test
    void missions_offered_in_one_village_stand_over_it_side_by_side() {
        var offers = markers(map(List.of(offer("a"), offer("b")), List.of())).stream()
                .filter(marker -> marker.kind() == MarkerKinds.QUEST_OFFER).toList();

        assertThat(offers).extracting(MapMarker::key).containsExactly("offer:a", "offer:b");
        assertThat(offers).extracting(MapMarker::dx).containsExactly(0, MapMarkers.SPACING);
        assertThat(offers).allMatch(marker -> marker.dy() == MapMarkers.RAISED && marker.x() == 100.5 && marker.z() == 200.5);
        assertThat(offers.getFirst().march()).contains(new KingdomMapState.Destination(100, 200, TITLE.key(), "offer:a"));
    }

    @Test
    void a_mission_being_done_is_a_seal_of_its_kind_at_each_person_to_see() {
        var seen = new KingdomMap.Target(false, "Rui Costa", new KingdomMap.Point(130, 220), true);
        var away = new KingdomMap.Target(false, "Eva Lopes", CENTER, false);
        var settle = new KingdomMap.Target(true, "Ana Reis", CENTER, false);
        var taken = new KingdomMap.QuestPin(7, "rivals", "rivals:x", TITLE, "Pedra Alta", "Ana Reis", CENTER, List.of(seen, away, settle), 3);
        var other = new KingdomMap.QuestPin(8, "unknown", "u", TITLE, "Pedra Alta", "Ana Reis", CENTER,
                List.of(new KingdomMap.Target(false, "X", new KingdomMap.Point(0, 0), true)), 3);

        var quests = MapMarkers.quests(new MapMarkers.Context(map(List.of(taken, other), List.of()), List.of(), Optional.empty(),
                spoken -> Component.literal(spoken.key())));

        assertThat(quests).extracting(MapMarker::kind)
                .containsExactly(MarkerKinds.RIVALS, MarkerKinds.RIVALS, MarkerKinds.QUEST_SETTLE, MarkerKinds.QUEST);
        assertThat(quests.subList(0, 3)).allMatch(marker -> marker.key().equals("quest:7"));
        assertThat(quests.getFirst().dy()).as("someone in sight stands where they are").isZero();
        assertThat(quests.get(1).dy()).as("out of sight: over the village").isEqualTo(MapMarkers.RAISED);
        assertThat(quests.get(2).dx()).as("two over one village, side by side").isEqualTo(MapMarkers.SPACING);
        assertThat(quests.get(1).details()).extracting(MapMarkersTest::key)
                .containsExactly("citymustgrow.map.quest.talk", "citymustgrow.map.quest.unseen", "citymustgrow.map.quest.days_left");
        assertThat(quests.get(2).details()).extracting(MapMarkersTest::key).first().isEqualTo("citymustgrow.map.quest.settle");
        assertThat(quests).allMatch(marker -> marker.march().map(KingdomMapState.Destination::follows).orElse("").equals(marker.key()));
        assertThat(quests.getFirst().march().orElseThrow()).extracting(KingdomMapState.Destination::x, KingdomMapState.Destination::z)
                .containsExactly(130, 220);
    }

    @Test
    void a_party_of_a_kind_registered_later_wears_its_own_look() {
        var party = new KingdomMap.Party("raiders_of_test", "Os do Monte", 5, 6, "12 men");
        var plain = markers(map(List.of(), List.of(party))).stream().filter(marker -> marker.key().startsWith("party:")).findFirst()
                .orElseThrow();
        assertThat(plain.kind()).isEqualTo(MarkerKinds.PARTY);

        var raiders = MarkerKinds.register(new MarkerKind("party/raiders_of_test", MapLayer.PARTIES, MarkerIcon.PARTY, 0xAA0000,
                MarkerKind.Plate.BANNER, 55));
        var drawn = markers(map(List.of(), List.of(party))).stream().filter(marker -> marker.key().startsWith("party:")).findFirst()
                .orElseThrow();

        assertThat(drawn.kind()).isEqualTo(raiders);
        assertThat(drawn.label().getString()).isEqualTo("Os do Monte");
        assertThat(drawn.tooltip()).extracting(Component::getString).containsExactly("Os do Monte", "12 men");
        assertThat(MapLegend.entries()).extracting(MapLegend.Entry::key).contains("citymustgrow.map.kind.party.raiders_of_test");
    }

    @Test
    void markers_are_drawn_lowest_first_and_picked_nearest_the_pointer() {
        var all = markers(map(List.of(offer("a")), List.of()));
        assertThat(all).isSortedAccordingTo(java.util.Comparator.comparingInt(marker -> marker.kind().order()));

        var view = MapView.north(100, 200, 1, 50, 50);
        var village = MapMarkers.at(all, view, 50.5, 50.5, 7);
        var offer = MapMarkers.at(all, view, 50.5, 50.5 + MapMarkers.RAISED, 7);
        assertThat(village.map(MapMarker::key)).contains("village:Pedra Alta");
        assertThat(offer.map(MapMarker::key)).contains("offer:a");
        assertThat(MapMarkers.at(all, view, 90, 90, 7)).isEmpty();
    }

    @Test
    void a_missions_key_is_its_id_or_while_offered_its_origin() {
        assertThat(MapMarkers.questKey(offer("rivals:a"))).isEqualTo("offer:rivals:a");
        assertThat(MapMarkers.questKey(7, "rivals:a")).isEqualTo("quest:7");
    }
}
