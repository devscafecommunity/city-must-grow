package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class SheetPayloadsTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    static PlayerSheetView sheet() {
        var spoken = new Spoken("citymustgrow.quest.rivals.title", "", List.of());
        var quest = new QuestView(3, "rivals:a:b", spoken, spoken, "Pedra Alta", "Ana Reis", List.of(), List.of(), 2,
                QuestView.State.ACTIVE, QuestView.NOTHING);
        return new PlayerSheetView("Rita", true, 3, 500, 2,
                List.of(new PlayerSheetView.SkillLine("combat", 5, 2300, 300, 700, 1),
                        new PlayerSheetView.SkillLine("riding", 20, 23_000, 0, 0, 0)),
                List.of(new PlayerSheetView.PerkLine("strong_arm", "combat", 0, 2, 0, PlayerSheetView.State.TAKEN,
                                List.of(new PlayerSheetView.Bonus("melee_damage", PlayerSheetView.Unit.PERCENT, 10))),
                        new PlayerSheetView.PerkLine("veteran", "combat", 2, 10, 6, PlayerSheetView.State.LOCKED,
                                List.of(new PlayerSheetView.Bonus("melee_damage", PlayerSheetView.Unit.PERCENT, 10),
                                        new PlayerSheetView.Bonus("max_health", PlayerSheetView.Unit.POINTS, 2)))),
                List.of(new PlayerSheetView.Stat("kills", 41)), List.of(quest));
    }

    @Test
    void a_character_sheet_survives_the_wire_with_skills_perks_statistics_and_missions() {
        var sheet = sheet();
        var buffer = buffer();

        PlayerSheetView.CODEC.encode(buffer, sheet);

        assertThat(PlayerSheetView.CODEC.decode(buffer)).isEqualTo(sheet);
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void opening_the_sheet_and_asking_for_a_perk_survive_the_wire() {
        for (var act : List.of(SheetAct.open(), SheetAct.take("strong_arm"))) {
            var buffer = buffer();
            SheetAct.CODEC.encode(buffer, act);
            assertThat(SheetAct.CODEC.decode(buffer)).isEqualTo(act);
            assertThat(buffer.readableBytes()).isZero();
        }
    }

    @Test
    void a_bad_act_or_perk_state_is_refused() {
        var buffer = buffer();
        buffer.writeVarInt(SheetAct.Action.values().length);
        buffer.writeUtf("x");
        assertThatThrownBy(() -> SheetAct.CODEC.decode(buffer)).isInstanceOf(IllegalArgumentException.class);
        var perk = buffer();
        perk.writeUtf("strong_arm");
        perk.writeUtf("combat");
        perk.writeVarInt(0);
        perk.writeVarInt(2);
        perk.writeVarInt(0);
        perk.writeVarInt(-1);
        assertThatThrownBy(() -> PlayerSheetView.PerkLine.CODEC.decode(perk)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_sheets_channels_carry_the_protocol_version() {
        assertThat(List.of(PlayerSheetView.TYPE.id(), SheetAct.TYPE.id()))
                .allMatch(id -> id.getPath().endsWith("/v" + ProtocolVersion.CURRENT));
    }
}
