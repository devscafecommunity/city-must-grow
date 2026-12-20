package com.devscafe.citymustgrow.core.reading;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class BookmarkTest {

    private static final UUID ME = new UUID(1, 2);

    @Test
    void reading_advances_up_to_the_last_page_and_no_further() {
        var mark = new Bookmark(ME, 1, 0, 1000);
        assertThat(mark.ready()).isFalse();
        var half = mark.advance(500);
        assertThat(half.read()).isEqualTo(500);
        assertThat(half.fraction()).isEqualTo(0.5);
        var done = half.advance(800);
        assertThat(done.read()).isEqualTo(1000);
        assertThat(done.ready()).isTrue();
        assertThat(done.fraction()).isEqualTo(1.0);
        assertThat(mark.advance(-5)).isEqualTo(mark);
    }

    @Test
    void a_bookmark_belongs_to_its_reader() {
        var mark = new Bookmark(ME, 1, 0, 1000);
        assertThat(mark.of(ME)).isTrue();
        assertThat(mark.of(new UUID(3, 4))).isFalse();
    }
}
