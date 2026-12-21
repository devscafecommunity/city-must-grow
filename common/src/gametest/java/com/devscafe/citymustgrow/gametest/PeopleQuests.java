package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.quest.Quests;
import com.devscafe.citymustgrow.core.quest.ErrandSource;
import com.devscafe.citymustgrow.core.quest.QuestOffer;
import java.util.List;

/**
 * The missions about the village's people only (rivals, rumour), out of what a board offers: the
 * tests of hearing people out at their cards need one, and a board may also show errands (decision
 * missoes §11), which ask for deeds out in the world.
 */
final class PeopleQuests {

    private PeopleQuests() {
    }

    static List<QuestOffer> of(List<QuestOffer> offers) {
        return offers.stream().filter(offer -> Quests.SOURCES.stream()
                .noneMatch(source -> source.id().equals(offer.source()) && source instanceof ErrandSource)).toList();
    }
}
