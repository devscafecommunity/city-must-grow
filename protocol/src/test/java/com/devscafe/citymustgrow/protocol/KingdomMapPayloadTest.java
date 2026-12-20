package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class KingdomMapPayloadTest {

    @Test
    void a_kingdoms_map_survives_the_wire() {
        var road = new KingdomMap.Line(List.of(new KingdomMap.Point(0, 0), new KingdomMap.Point(120, -40)));
        var map = new KingdomMap(
                List.of(new KingdomMap.Place("Pedra Alta", 10, 20, 4, 48, 0, true),
                        new KingdomMap.Place("Vale Fundo", 130, -40, 2, 30, -1, false)),
                List.of(new KingdomMap.Realm("Pedra Alta", 0xAA3322)),
                List.of(road),
                List.of(new KingdomMap.TradeRoute(road, "Pedra Alta", "Vale Fundo", 0.25F)),
                List.of(new KingdomMap.Mark("Steve", 5, 6)),
                Optional.of(new KingdomMap.Mark("", 7, 8)), "Pedra Alta");
        var buffer = new FriendlyByteBuf(Unpooled.buffer());

        KingdomMap.CODEC.encode(buffer, map);

        assertThat(KingdomMap.CODEC.decode(buffer)).isEqualTo(map);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(KingdomMap.TYPE.id().getPath()).endsWith("/v" + ProtocolVersion.CURRENT);
    }

    @Test
    void the_missions_and_other_parties_on_the_map_survive_the_wire() {
        var title = new Spoken("citymustgrow.quest.rivals.title", "",
                List.of(new Spoken.Part(Spoken.Kind.TEXT, "Ana Reis", 0), new Spoken.Part(Spoken.Kind.TEXT, "Rui Costa", 0)));
        var taken = new KingdomMap.QuestPin(7, "rivals", "rivals:a:b", title, "Pedra Alta", "Ana Reis", new KingdomMap.Point(10, 20),
                List.of(new KingdomMap.Target(false, "Rui Costa", new KingdomMap.Point(14, 25), true),
                        new KingdomMap.Target(false, "", new KingdomMap.Point(300, -40), true, "hideout"),
                        new KingdomMap.Target(true, "Ana Reis", new KingdomMap.Point(10, 20), false)), 3);
        var offered = new KingdomMap.QuestPin(0, "rumour", "rumour:c", title, "Vale Fundo", "Eva Lopes", new KingdomMap.Point(-5, 9),
                List.of(), 4);
        var map = KingdomMap.EMPTY.with(List.of(taken, offered),
                List.of(new KingdomMap.Party("bandits", "Os do Monte", -300, 120, "12")));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());

        KingdomMap.CODEC.encode(buffer, map);

        var read = KingdomMap.CODEC.decode(buffer);
        assertThat(read).isEqualTo(map);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(read.quests().getFirst().offered()).isFalse();
        assertThat(read.quests().getFirst().targets()).extracting(KingdomMap.Target::isPlace).containsExactly(false, true, false);
        assertThat(read.quests().getLast().offered()).isTrue();
        assertThat(read.quests().getFirst().goal()).as("a march heads for the most pressing target").isEqualTo(new KingdomMap.Point(14, 25));
        assertThat(read.quests().getLast().goal()).as("an offer is taken from its giver").isEqualTo(new KingdomMap.Point(-5, 9));
    }

    @Test
    void the_old_shape_of_the_map_has_no_missions_nor_parties() {
        var map = new KingdomMap(List.of(), List.of(), List.of(), List.of(), List.of(), Optional.empty(), "");
        assertThat(map.quests()).isEmpty();
        assertThat(map.parties()).isEmpty();
        assertThat(map).isEqualTo(KingdomMap.EMPTY);
    }

    @Test
    void a_bad_packet_cannot_ask_for_a_huge_land() {
        var map = new KingdomMap(List.of(new KingdomMap.Place("X", 0, 0, 1, 100_000, -1, false)), List.of(), List.of(),
                List.of(), List.of(), Optional.empty(), "");
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        KingdomMap.CODEC.encode(buffer, map);
        assertThat(KingdomMap.CODEC.decode(buffer).places().getFirst().radius()).isEqualTo(KingdomMap.MAX_RADIUS);
    }
}
