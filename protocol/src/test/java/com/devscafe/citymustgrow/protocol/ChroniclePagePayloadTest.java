package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class ChroniclePagePayloadTest {

    private static VillageBook book() {
        return new VillageBook("Pedra Alta", 24, 3, 6, 41, 8, 10, 37, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "", 0, new VillageBook.Defense(2, 0, false, 0, 3, true), List.of(), 0,
                List.of(new VillageBook.Event(23, "died", 3)));
    }

    static ChroniclePage night() {
        return new ChroniclePage(22, 22, "steady", List.of(
                new ChroniclePage.Phrase("citymustgrow.day.sky.clear.night.0", List.of()),
                new ChroniclePage.Phrase("citymustgrow.day.attack.night.horde.1", List.of(new ChroniclePage.Arg(
                        ChroniclePage.Arg.Kind.FOES, List.of("minecraft:skeleton", "minecraft:zombie"), List.of(3L, 9L)))),
                new ChroniclePage.Phrase("citymustgrow.day.fallen.guard.many.2", List.of(
                        new ChroniclePage.Arg(ChroniclePage.Arg.Kind.NAMES, List.of("Rui Lobo", "Ana Lobo"), List.of(0L)),
                        new ChroniclePage.Arg(ChroniclePage.Arg.Kind.CAUSE, List.of("minecraft:zombie"), List.of())))));
    }

    @Test
    void the_book_carries_its_chronicle_told_in_prose() {
        var told = book().withDays(List.of(night(), new ChroniclePage(23, 26, "struggling", List.of(
                new ChroniclePage.Phrase("citymustgrow.day.quiet.struggling.0", List.of())))));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());

        VillageBook.CODEC.encode(buffer, told);

        assertThat(VillageBook.CODEC.decode(buffer)).isEqualTo(told);
        assertThat(told.days().get(1).folded()).isTrue();
        assertThat(told.days().getFirst().folded()).isFalse();
    }

    @Test
    void a_book_keeps_its_pages_when_the_market_or_its_fortune_is_said() {
        var told = book().withDays(List.of(night()));

        assertThat(told.withMarket(true).days()).isEqualTo(told.days());
        assertThat(told.withFortune(new VillageBook.Fortune("declining", 4)).days()).isEqualTo(told.days());
        assertThat(book().days()).isEmpty();
    }

    @Test
    void an_arg_reads_a_missing_number_as_none() {
        var arg = new ChroniclePage.Arg(ChroniclePage.Arg.Kind.NAMES, List.of("A"), List.of(2L));

        assertThat(arg.number(0)).isEqualTo(2);
        assertThat(arg.number(1)).isZero();
    }
}
