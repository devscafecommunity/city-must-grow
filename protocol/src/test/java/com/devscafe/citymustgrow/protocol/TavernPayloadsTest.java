package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** The tavern's payloads (decision tavernas-e-mercenarios §8): the keeper's view and the player's hire. */
class TavernPayloadsTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    static TavernView tavern() {
        var gear = new Gear(List.of("minecraft:iron_sword", "minecraft:shield", "minecraft:iron_helmet", "", "", ""), 0x3C5A8C,
                Gear.Mount.NONE);
        var face = new Face("troop/plains/footman", new UUID(4, 2), ActorView.Sex.MAN);
        var band = new TavernView.Band(0, "citymustgrow:troop/plains/footman", 3, 4, 48, 2, face, gear, TavernView.Verdict.OK);
        var gone = new TavernView.Band(1, "citymustgrow:troop/desert/hunter", 3, 3, 36, 2, face, Gear.NONE, TavernView.Verdict.GONE);
        var hero = new TavernView.Hero("osk", "Osk", "citymustgrow:taiga", "citymustgrow:troop/taiga/man_at_arms",
                new Face("troop/taiga/man_at_arms", new UUID(7, 7), ActorView.Sex.MAN), gear, 3,
                List.of(new TavernView.Skill("combat", 10), new TavernView.Skill("riding", 3)), List.of("gruff", "brave"), 60, 4, 3,
                List.of("Zarifa"), List.of("Mirela"), TavernView.Verdict.LEVEL);
        return new TavernView("Pedra Alta", new UUID(1, 2).toString(), new MarketOffer.Anchor(10.5, 64, -3.5, 8), 75, 12, 3,
                2, 6, 5, 4, List.of(band, gone), List.of(hero));
    }

    @Test
    void a_tavern_survives_the_wire_with_its_bands_and_companions() {
        var view = tavern();
        var buffer = buffer();

        TavernView.CODEC.encode(buffer, view);

        assertThat(TavernView.CODEC.decode(buffer)).isEqualTo(view);
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void a_talk_in_the_tavern_survives_the_wire_with_the_tavern_and_what_was_said() {
        var view = tavern();
        var talks = List.of(
                new TavernTalk(TavernTalk.Subject.BAND, "0", "", view.bands().getFirst().face(), Gear.NONE, List.of(),
                        new MarketOffer.Anchor(1, 2, 3, 8), view),
                new TavernTalk(TavernTalk.Subject.BARD, "citymustgrow:bard", "citymustgrow.visitor.bard",
                        new Face("bard", new UUID(9, 9), ActorView.Sex.WOMAN), Gear.NONE,
                        List.of(new TavernTalk.Line("citymustgrow.tavern.talk.bard.news.1", List.of("Pedra Alta", "3"))),
                        new MarketOffer.Anchor(1, 2, 3, 8), view));
        for (var talk : talks) {
            var buffer = buffer();
            TavernTalk.CODEC.encode(buffer, talk);
            assertThat(TavernTalk.CODEC.decode(buffer)).isEqualTo(talk);
            assertThat(buffer.readableBytes()).isZero();
            assertThat(talk.type()).isEqualTo(TavernTalk.TYPE);
        }
        // The band and the companion talked to are found in the tavern; one that is not there is not.
        assertThat(talks.getFirst().band()).contains(view.bands().getFirst());
        assertThat(talks.getFirst().hero()).isEmpty();
        assertThat(talks.get(1).band()).isEmpty();
        var osk = new TavernTalk(TavernTalk.Subject.COMPANION, "osk", "", Face.NONE, Gear.NONE, List.of(), new MarketOffer.Anchor(0, 0, 0, 8),
                view);
        assertThat(osk.hero()).contains(view.companions().getFirst());
        assertThat(osk.band()).isEmpty();
        var nobody = new TavernTalk(TavernTalk.Subject.COMPANION, "kofi", "", Face.NONE, Gear.NONE, List.of(),
                new MarketOffer.Anchor(0, 0, 0, 8), view);
        assertThat(nobody.hero()).isEmpty();
        var hired = new TavernTalk(TavernTalk.Subject.BAND, "7", "", Face.NONE, Gear.NONE, List.of(), new MarketOffer.Anchor(0, 0, 0, 8),
                view);
        assertThat(hired.band()).isEmpty();
    }

    @Test
    void hiring_a_band_and_asking_a_companion_survive_the_wire() {
        for (var act : List.of(TavernAct.hire("v", 2), TavernAct.recruit("v", "osk"), TavernAct.listen("v", "citymustgrow:bard"),
                TavernAct.trade("v", "citymustgrow:bookseller"))) {
            var buffer = buffer();
            TavernAct.CODEC.encode(buffer, act);
            assertThat(TavernAct.CODEC.decode(buffer)).isEqualTo(act);
            assertThat(buffer.readableBytes()).isZero();
            assertThat(act.type()).isEqualTo(TavernAct.TYPE);
        }
        assertThat(TavernAct.recruit("v", "osk").band()).isNegative();
        assertThat(TavernAct.hire("v", 2).companion()).isEmpty();
        assertThat(TavernAct.listen("v", "citymustgrow:bard").action()).isEqualTo(TavernAct.Action.LISTEN);
        assertThat(TavernAct.trade("v", "citymustgrow:bookseller").action()).isEqualTo(TavernAct.Action.TRADE);
    }

    @Test
    void a_bad_act_or_verdict_is_refused() {
        var buffer = buffer();
        buffer.writeVarInt(TavernAct.Action.values().length);
        buffer.writeUtf("v");
        buffer.writeVarInt(0);
        buffer.writeUtf("");
        assertThatThrownBy(() -> TavernAct.CODEC.decode(buffer)).isInstanceOf(IllegalArgumentException.class);
        var band = buffer();
        TavernView.Band.CODEC.encode(band, tavern().bands().getFirst());
        band.writerIndex(band.writerIndex() - 1);
        band.writeVarInt(TavernView.Verdict.values().length);
        assertThatThrownBy(() -> TavernView.Band.CODEC.decode(band)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_tavern_rides_the_current_protocol() {
        assertThat(ProtocolVersion.CURRENT).isEqualTo(40);
        assertThat(TavernTalk.TYPE.id().getPath()).isEqualTo("tavern_talk/v40");
        assertThat(TavernAct.TYPE.id().getPath()).isEqualTo("tavern_act/v40");
        // The verdicts are the core's, by name and order.
        assertThat(TavernView.Verdict.values()).extracting(Enum::name)
                .containsExactly("OK", "GONE", "TAKEN", "WITH_YOU", "LEVEL", "FULL", "DISLIKES", "PURSE");
    }
}
