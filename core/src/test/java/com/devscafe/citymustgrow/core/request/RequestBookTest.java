package com.devscafe.citymustgrow.core.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RequestBookTest {

    private static final ResourceId PICKAXE = ResourceId.parse("iron_pickaxe");
    private static final RequestRules.Limits LIMITS = new RequestRules.Limits(3, 2, 5, 4);
    private static final UUID SMITH = new UUID(1, 1);
    private static final UUID OTHER_SMITH = new UUID(1, 2);
    private static final UUID ANA = new UUID(2, 1);
    private static final UUID RUI = new UUID(2, 2);

    private final RequestBook book = new RequestBook();

    private Request place(UUID villager, UUID player, long now) {
        return book.place(villager, player, PICKAXE, 1, 10, 42, Optional.empty(), 0, now, 100, LIMITS);
    }

    @Test
    void a_request_is_collectable_only_by_its_player_with_its_villager_once_made() {
        var request = place(SMITH, ANA, 1000);

        assertThat(book.collect(request.id(), SMITH, ANA, 1099)).as("not made yet").isEmpty();
        assertThat(book.collect(request.id(), SMITH, RUI, 1100)).as("someone else's").isEmpty();
        assertThat(book.collect(request.id(), OTHER_SMITH, ANA, 1100)).as("another villager's").isEmpty();
        assertThat(book.collect(request.id() + 1, SMITH, ANA, 1100)).as("no such request").isEmpty();
        assertThat(book.queue(SMITH)).hasSize(1);

        assertThat(book.collect(request.id(), SMITH, ANA, 1100)).contains(request);
        assertThat(book.collect(request.id(), SMITH, ANA, 1100)).as("never twice").isEmpty();
        assertThat(book.queue(SMITH)).isEmpty();
    }

    @Test
    void the_queue_of_a_villager_is_bounded() {
        place(SMITH, ANA, 0);
        place(SMITH, RUI, 0);
        place(SMITH, new UUID(2, 3), 0);

        assertThat(book.check(SMITH, new UUID(2, 4), 0, LIMITS)).isEqualTo(RequestBook.Status.QUEUE_FULL);
        assertThat(book.check(OTHER_SMITH, ANA, 0, LIMITS)).as("another villager has its own queue").isEqualTo(RequestBook.Status.OK);
        assertThatThrownBy(() -> place(SMITH, new UUID(2, 4), 0)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void collecting_frees_a_place_in_the_queue_but_not_in_the_week() {
        var first = place(SMITH, ANA, 0);
        place(SMITH, RUI, 0);
        place(SMITH, new UUID(2, 3), 0);

        book.collect(first.id(), SMITH, ANA, 100);

        assertThat(book.check(SMITH, new UUID(2, 4), 100, LIMITS)).isEqualTo(RequestBook.Status.OK);
        assertThat(book.villagerWeek(SMITH, 100)).isEqualTo(3);
    }

    @Test
    void a_player_cannot_fill_a_villagers_queue_alone() {
        place(SMITH, ANA, 0);
        place(SMITH, ANA, 0);

        assertThat(book.check(SMITH, ANA, 0, LIMITS)).isEqualTo(RequestBook.Status.PLAYER_QUEUE_FULL);
        assertThat(book.check(SMITH, RUI, 0, LIMITS)).isEqualTo(RequestBook.Status.OK);
    }

    @Test
    void the_weekly_cap_per_villager_holds_until_the_week_turns() {
        var limits = new RequestRules.Limits(50, 50, 3, 50);
        for (int i = 0; i < 3; i++) {
            var request = book.place(SMITH, new UUID(5, i), PICKAXE, 0, 5, 1, Optional.empty(), 0, 0, 0, limits);
            book.collect(request.id(), SMITH, new UUID(5, i), 0);
        }

        assertThat(book.check(SMITH, ANA, 1, limits)).isEqualTo(RequestBook.Status.VILLAGER_WEEK);
        assertThat(book.check(OTHER_SMITH, ANA, 1, limits)).isEqualTo(RequestBook.Status.OK);
        long nextWeek = GameTime.TICKS_PER_DAY * RequestBook.WEEK_DAYS;
        assertThat(book.check(SMITH, ANA, nextWeek - 1, limits)).isEqualTo(RequestBook.Status.VILLAGER_WEEK);
        assertThat(book.check(SMITH, ANA, nextWeek, limits)).isEqualTo(RequestBook.Status.OK);
    }

    @Test
    void the_weekly_cap_per_player_holds_across_villagers() {
        var limits = new RequestRules.Limits(50, 50, 50, 2);
        for (int i = 0; i < 2; i++) {
            var villager = new UUID(7, i);
            var request = book.place(villager, ANA, PICKAXE, 0, 5, 1, Optional.empty(), 0, 0, 0, limits);
            book.collect(request.id(), villager, ANA, 0);
        }

        assertThat(book.check(new UUID(7, 9), ANA, 5, limits)).isEqualTo(RequestBook.Status.PLAYER_WEEK);
        assertThat(book.check(new UUID(7, 9), RUI, 5, limits)).isEqualTo(RequestBook.Status.OK);
        assertThat(book.playerWeek(ANA, 5)).isEqualTo(2);
    }

    @Test
    void a_restored_book_goes_on_where_it_left_off() {
        place(SMITH, ANA, 10);
        var restored = new RequestBook(book.all(), book.nextId(), book.week(), book.villagerWeeks(), book.playerWeeks());

        assertThat(restored.all()).isEqualTo(book.all());
        assertThat(restored.villagerWeek(SMITH, 10)).isEqualTo(1);
        var next = restored.place(SMITH, RUI, PICKAXE, 0, 5, 1, Optional.empty(), 0, 10, 0, LIMITS);
        assertThat(next.id()).isGreaterThan(book.all().getFirst().id());
    }
}
