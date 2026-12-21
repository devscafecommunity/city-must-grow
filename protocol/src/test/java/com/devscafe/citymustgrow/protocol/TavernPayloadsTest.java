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
        assertThat(view.type()).isEqualTo(TavernView.TYPE);
    }

    @Test
    void hiring_a_band_and_asking_a_companion_survive_the_wire() {
        for (var act : List.of(TavernAct.hire("v", 2), TavernAct.recruit("v", "osk"))) {
            var buffer = buffer();
            TavernAct.CODEC.encode(buffer, act);
            assertThat(TavernAct.CODEC.decode(buffer)).isEqualTo(act);
            assertThat(buffer.readableBytes()).isZero();
            assertThat(act.type()).isEqualTo(TavernAct.TYPE);
        }
        assertThat(TavernAct.recruit("v", "osk").band()).isNegative();
        assertThat(TavernAct.hire("v", 2).companion()).isEmpty();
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
        assertThat(ProtocolVersion.CURRENT).isEqualTo(32);
        assertThat(TavernView.TYPE.id().getPath()).isEqualTo("tavern_view/v32");
        assertThat(TavernAct.TYPE.id().getPath()).isEqualTo("tavern_act/v32");
        // The verdicts are the core's, by name and order.
        assertThat(TavernView.Verdict.values()).extracting(Enum::name)
                .containsExactly("OK", "GONE", "TAKEN", "WITH_YOU", "LEVEL", "FULL", "DISLIKES", "PURSE");
    }
}
