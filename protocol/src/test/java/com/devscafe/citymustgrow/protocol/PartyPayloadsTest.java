package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** The caravan master's payloads (decision mestre-da-caravana) survive the wire. */
class PartyPayloadsTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    static PartyView party() {
        var face = new Face("troop/taiga/man_at_arms", new UUID(4, 2), ActorView.Sex.MAN);
        var gear = new Gear(List.of("minecraft:iron_sword", "minecraft:shield", "", "", "", ""), Gear.UNDYED, Gear.Mount.NONE);
        var osk = new PartyView.Member("osk", PartyView.Kind.COMPANION, "Osk", "citymustgrow:troop/taiga/man_at_arms",
                PartyView.Stance.FOLLOW, 42, face, gear, 30, 32, 4, 75, 180, 2, 1,
                List.of(new PartyView.Skill("combat", 10, true), new PartyView.Skill("riding", 20, false)), List.of());
        var footman = new PartyView.Member("m3", PartyView.Kind.MERCENARY, "", "citymustgrow:troop/plains/militia",
                PartyView.Stance.STASHED, -1, face, Gear.NONE, -1, -1, 1, 95, 90, 2, 0, List.of(),
                List.of(new PartyView.Upgrade("citymustgrow:troop/plains/footman", 3, 6, 2, true)));
        var looter = new PartyView.Captive("p0", "citymustgrow:bandit/looter", 1, 2, 4, 20, false, face, Gear.NONE);
        return new PartyView(true, 37, 6, 6, 3, true, List.of(osk, footman), List.of(looter), "Vila Teste");
    }

    @Test
    void a_party_survives_the_wire_with_members_skills_promotions_and_prisoners() {
        var party = party();
        var buffer = buffer();
        PartyView.CODEC.encode(buffer, party);
        assertThat(PartyView.CODEC.decode(buffer)).isEqualTo(party);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(party.member("m3")).isPresent();
        assertThat(party.member("nobody")).isEmpty();
    }

    @Test
    void every_act_survives_the_wire() {
        for (var act : List.of(PartyAct.open(), PartyAct.on(PartyAct.Action.STASH, "m3"),
                PartyAct.on(PartyAct.Action.SPEND, "osk", "combat"), PartyAct.on(PartyAct.Action.RANSOM, "p0"),
                PartyAct.on(PartyAct.Action.DONATE, "m3"))) {
            var buffer = buffer();
            PartyAct.CODEC.encode(buffer, act);
            assertThat(PartyAct.CODEC.decode(buffer)).isEqualTo(act);
            assertThat(buffer.readableBytes()).isZero();
        }
    }

    @Test
    void a_bad_act_or_stance_is_refused() {
        var buffer = buffer();
        buffer.writeVarInt(PartyAct.Action.values().length);
        buffer.writeUtf("x");
        buffer.writeUtf("");
        assertThatThrownBy(() -> PartyAct.CODEC.decode(buffer)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_partys_channels_carry_the_protocol_version() {
        assertThat(List.of(PartyView.TYPE.id(), PartyAct.TYPE.id())).allMatch(id -> id.getPath().endsWith("/v" + ProtocolVersion.CURRENT));
    }
}
