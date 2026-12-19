package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** What a person wears and rides, for the screens that show them whole (decision ui-kit §figuras). */
class GearPayloadsTest {

    private static final Gear.Mount WARHORSE = new Gear.Mount("minecraft:horse", "minecraft:iron_horse_armor");
    private static final Gear KNIGHT = new Gear(List.of("minecraft:diamond_sword", "minecraft:shield", "minecraft:iron_helmet",
            "minecraft:iron_chestplate", "minecraft:iron_leggings", "minecraft:iron_boots"), 0xD8B040, WARHORSE);

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void a_knights_gear_and_his_horse_survive_the_wire() {
        var buffer = buffer();

        Gear.CODEC.encode(buffer, KNIGHT);
        Gear.CODEC.encode(buffer, Gear.NONE);

        assertThat(Gear.CODEC.decode(buffer)).isEqualTo(KNIGHT);
        assertThat(Gear.CODEC.decode(buffer)).isEqualTo(Gear.NONE);
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void gear_is_read_by_slot_and_says_whether_it_rides() {
        assertThat(KNIGHT.worn(Gear.Slot.MAINHAND)).isEqualTo("minecraft:diamond_sword");
        assertThat(KNIGHT.worn(Gear.Slot.OFFHAND)).isEqualTo("minecraft:shield");
        assertThat(KNIGHT.worn(Gear.Slot.HEAD)).isEqualTo("minecraft:iron_helmet");
        assertThat(KNIGHT.worn(Gear.Slot.FEET)).isEqualTo("minecraft:iron_boots");
        assertThat(KNIGHT.mounted()).isTrue();
        assertThat(KNIGHT.dyed()).isTrue();
        assertThat(Gear.NONE.mounted()).isFalse();
        assertThat(Gear.NONE.dyed()).isFalse();
        assertThat(Gear.NONE.worn(Gear.Slot.CHEST)).isEmpty();
        assertThat(Gear.Mount.NONE.shown()).isFalse();
        assertThat(WARHORSE.shown()).isTrue();
    }

    @Test
    void a_short_list_is_padded_with_nothing_and_a_long_one_refused() {
        var sword = new Gear(List.of("minecraft:iron_sword"), Gear.UNDYED, Gear.Mount.NONE);

        assertThat(sword.worn()).hasSize(Gear.Slot.values().length);
        assertThat(sword.worn(Gear.Slot.MAINHAND)).isEqualTo("minecraft:iron_sword");
        assertThat(sword.worn(Gear.Slot.HEAD)).isEmpty();
        assertThatThrownBy(() -> new Gear(List.of("a", "b", "c", "d", "e", "f", "g"), Gear.UNDYED, Gear.Mount.NONE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_card_the_census_and_the_garrison_carry_the_gear() {
        var anchor = new MarketOffer.Anchor(1.5, 64, -3.5, 8);
        var face = new Face("troop/plains/knight", new UUID(3, 4), ActorView.Sex.MAN);
        var census = new CensusPanel("Ribeira Alegre", 9, 4, 3, 2, List.of(
                new CensusPanel.Person(-1, "Duarte Pereira", "citymustgrow:troop/plains/knight", true, 0, false, "", false, 100,
                        face).withGear(KNIGHT)), anchor);
        var garrison = new GarrisonPanel("Ribeira Alegre", 4, 9, false, List.of(
                new GarrisonPanel.Guard(43, "Rui Reis", "citymustgrow:troop/plains/knight", false, "post", "minecraft:diamond_sword",
                        20, 100).withFace(face).withGear(KNIGHT)),
                0, List.of(), new VillageBook.Lately(0, 0, 0, 0), anchor);
        var card = new VillagerCard(42, "Rui Reis", "Ribeira Alegre", "citymustgrow:troop/plains/knight", 0, false, true, "", "",
                List.of(), 0, "serve", false, false, anchor, true, 0, "neutral", false, "gruff", List.of(), face).withGear(KNIGHT);
        var buffer = buffer();

        CensusPanel.CODEC.encode(buffer, census);
        GarrisonPanel.CODEC.encode(buffer, garrison);
        VillagerCard.CODEC.encode(buffer, card);

        assertThat(CensusPanel.CODEC.decode(buffer)).isEqualTo(census);
        assertThat(GarrisonPanel.CODEC.decode(buffer)).isEqualTo(garrison);
        assertThat(VillagerCard.CODEC.decode(buffer)).isEqualTo(card);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(census.people().getFirst().gear().mounted()).isTrue();
        assertThat(garrison.guards().getFirst().gear()).isEqualTo(KNIGHT);
        assertThat(garrison.guards().getFirst().face()).as("the gear keeps the face").isEqualTo(face);
        assertThat(card.gear()).isEqualTo(KNIGHT);
        assertThat(new CensusPanel.Person(1, "A", "", false, 0, false, "", false, 100).gear()).as("none by default")
                .isEqualTo(Gear.NONE);
    }

    @Test
    void the_gear_bumped_the_protocol() {
        assertThat(ProtocolVersion.CURRENT).isGreaterThanOrEqualTo(29);
    }
}
