package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * What a village offers these days (decision missoes §6): of every mission its problems give, a few
 * ({@link #OFFERS}), drawn anew every {@link #EPOCH_DAYS} days from the village's own stream, never
 * two about the same person, none about a problem that rests or someone busy in another mission.
 */
public final class QuestBoard {

    public static final int OFFERS = 3;
    public static final int EPOCH_DAYS = 3;

    private QuestBoard() {
    }

    public static List<QuestOffer> offers(List<QuestSource> sources, QuestContext context, QuestLog log) {
        long epoch = Math.floorDiv(context.day(), EPOCH_DAYS);
        var id = context.village().value();
        var random = SimRandom.seeded(id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 7)).fork(epoch);
        var busy = log.busy(context.village());
        var candidates = new ArrayList<QuestOffer>();
        for (var source : sources) {
            source.offers(context, random.fork(source.id().hashCode())).stream()
                    .filter(offer -> log.open(offer.origin(), context.day()))
                    .filter(offer -> offer.roles().values().stream().noneMatch(busy::contains))
                    .forEach(candidates::add);
        }
        for (int i = candidates.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            candidates.set(i, candidates.set(j, candidates.get(i)));
        }
        var picked = new ArrayList<QuestOffer>();
        var involved = new LinkedHashSet<InhabitantId>();
        for (var offer : candidates) {
            if (picked.size() == OFFERS) {
                break;
            }
            if (offer.roles().values().stream().noneMatch(involved::contains)) {
                picked.add(offer);
                involved.addAll(offer.roles().values());
            }
        }
        return List.copyOf(picked);
    }
}
