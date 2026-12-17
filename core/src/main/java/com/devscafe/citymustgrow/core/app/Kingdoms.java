package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.List;
import java.util.Optional;

/**
 * Kingdoms: a capital and the villages of its line (the village it came from, its colonies and
 * theirs; {@link ColonyBook}). The first village of a line to reach {@link VillageLevel#CAPITAL}
 * is crowned and keeps the crown while it stands; a village of no line is a kingdom of one. What a
 * kingdom does (tribute, common defense, borders) is not decided here: this only says who is of
 * which.
 */
public final class Kingdoms {

    private Kingdoms() {
    }

    /**
     * Crowns {@code village} the capital of its line if it has risen to a capital and the line has
     * none: it is written in its chronicle ({@link VillageProgress#CROWNED}, with the villages of
     * the kingdom) and in that of every other village of the line
     * ({@link VillageProgress#JOINED_KINGDOM}). The other villages of the new kingdom, in village
     * order; empty if nobody was crowned.
     */
    public static Optional<List<Village>> crown(Village village, VillageRepository villages, ColonyBook book) {
        if (village.level() < VillageLevel.CAPITAL || !book.crown(village.id())) {
            return Optional.empty();
        }
        long day = GameTime.day(village.simulatedUntil());
        var others = book.line(book.lineOf(village.id())).stream()
                .filter(member -> !member.equals(village.id()))
                .flatMap(member -> villages.find(member).stream())
                .toList();
        village.life().chronicle().record(day, VillageProgress.CROWNED, others.size() + 1);
        villages.save(village);
        others.forEach(other -> {
            other.life().chronicle().record(GameTime.day(other.simulatedUntil()), VillageProgress.JOINED_KINGDOM, 0);
            villages.save(other);
        });
        return Optional.of(others);
    }

    /** The villages of the kingdom {@code village} is of, the capital counted; 0 if its line has no capital. */
    public static int size(Village village, VillageRepository villages, ColonyBook book) {
        if (book.capitalOf(village.id()).isEmpty()) {
            return 0;
        }
        return (int) book.line(book.lineOf(village.id())).stream().filter(member -> villages.find(member).isPresent()).count();
    }
}
