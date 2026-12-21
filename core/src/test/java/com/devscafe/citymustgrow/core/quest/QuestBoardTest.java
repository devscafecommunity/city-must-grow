package com.devscafe.citymustgrow.core.quest;

import static com.devscafe.citymustgrow.core.quest.QuestFixtures.PLAYER;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.List;
import org.junit.jupiter.api.Test;

class QuestBoardTest {

    private static final List<QuestSource> SOURCES = List.of(new RivalsSource(), new RumourSource());

    @Test
    void a_village_offers_a_few_missions_the_same_all_these_days_none_about_the_same_person() {
        var log = new QuestLog();
        var offers = QuestBoard.offers(SOURCES, village(30), log);
        assertThat(offers).hasSize(QuestBoard.OFFERS);
        var people = offers.stream().flatMap(offer -> offer.roles().values().stream()).toList();
        assertThat(people).doesNotHaveDuplicates();
        long epochStart = Math.floorDiv(QuestFixtures.DAY, QuestBoard.EPOCH_DAYS) * QuestBoard.EPOCH_DAYS;
        for (long day = epochStart; day < epochStart + QuestBoard.EPOCH_DAYS; day++) {
            assertThat(QuestBoard.offers(SOURCES, new QuestContext(QuestFixtures.VILLAGE, QuestFixtures.people(30), day), log))
                    .isEqualTo(offers);
        }
    }

    @Test
    void a_taken_mission_leaves_the_board_with_its_people() {
        var log = new QuestLog();
        var offers = QuestBoard.offers(SOURCES, village(30), log);
        var taken = offers.getFirst();
        log.accept(PLAYER, taken, QuestFixtures.DAY, 3);

        var after = QuestBoard.offers(SOURCES, village(30), log);

        assertThat(after).extracting(QuestOffer::origin).doesNotContain(taken.origin());
        List<InhabitantId> busy = List.copyOf(taken.roles().values());
        assertThat(after).allMatch(offer -> offer.roles().values().stream().noneMatch(busy::contains));
    }

    @Test
    void a_village_too_small_for_any_problem_offers_nothing() {
        assertThat(QuestBoard.offers(SOURCES, village(1), new QuestLog())).isEmpty();
    }
}
