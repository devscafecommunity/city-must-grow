package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.List;
import java.util.function.Function;

/**
 * One origin of missions (decision missoes §3): reads a village for the problem it knows and
 * proposes a mission for each, with its parts and twist drawn from {@code random}; makes the plan of
 * one of them. Deterministic: the same village, day and random give the same offers.
 */
public interface QuestSource {

    /** Its name, saved with each mission it made ({@code rivals}). */
    String id();

    /** The missions this village's problems give, all of them; the board picks a few. */
    List<QuestOffer> offers(QuestContext context, SimRandom random);

    /** How {@code offer} goes; {@code names} names its people. */
    QuestPlan plan(QuestOffer offer, Function<InhabitantId, String> names);
}
